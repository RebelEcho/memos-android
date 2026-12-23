package com.whtis.memosly.feature.memo

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whtis.memosly.core.data.repository.AuthRepository
import com.whtis.memosly.core.data.repository.CommentCaptchaRequiredException
import com.whtis.memosly.core.data.repository.CommentRepository
import com.whtis.memosly.core.data.repository.MemoRepository
import com.whtis.memosly.core.model.Memo
import com.whtis.memosly.core.model.Reaction
import com.whtis.memosly.core.network.ServerVersion
import com.whtis.memosly.core.network.TokenManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MemoDetailUiState(
    val memo: Memo? = null,
    val comments: List<Memo> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val commentText: String = "",
    val isSendingComment: Boolean = false,
    val showEmojiPicker: Boolean = false,
    /** Captcha image (`data:` URL) the server demands before accepting the comment. */
    val captchaImage: String? = null,
)

@HiltViewModel
class MemoDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val memoRepository: MemoRepository,
    private val commentRepository: CommentRepository,
    private val authRepository: AuthRepository,
    private val tokenManager: TokenManager,
) : ViewModel() {

    private val memoId: String = savedStateHandle["memoId"] ?: ""

    /** Comment held back by a captcha challenge, ready to be re-sent. */
    private var pendingComment: String? = null

    val serverUrl: String get() = tokenManager.serverUrl.value ?: ""

    val authHeaders: Map<String, String>
        get() = tokenManager.accessToken.value?.let { token ->
            when (tokenManager.serverVersion.value) {
                ServerVersion.V025 -> mapOf("Cookie" to "user_session=$token")
                else -> mapOf("Authorization" to "Bearer $token")
            }
        } ?: emptyMap()

    private val _uiState = MutableStateFlow(MemoDetailUiState())
    val uiState: StateFlow<MemoDetailUiState> = _uiState.asStateFlow()

    /** True if reactions or comments were modified, so parent list should refresh on back. */
    var hasChanges: Boolean = false
        private set

    init {
        loadMemo()
    }

    fun loadMemo() {
        if (memoId.isBlank()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val memo = memoRepository.getMemo(memoId)
                _uiState.value = _uiState.value.copy(
                    memo = memo,
                    isLoading = false,
                )
                val comments = try {
                    commentRepository.getComments(memoId)
                } catch (_: Exception) {
                    emptyList()
                }
                _uiState.value = _uiState.value.copy(comments = comments)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to load memo",
                )
            }
        }
    }

    fun updateCommentText(text: String) {
        _uiState.value = _uiState.value.copy(commentText = text)
    }

    fun sendComment() {
        val text = _uiState.value.commentText.trim()
        if (text.isBlank() || _uiState.value.isSendingComment) return
        pendingComment = text

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSendingComment = true)
            try {
                commentRepository.createComment(memoId, text)
                // Clear input immediately after successful creation
                hasChanges = true
                val comments = try {
                    commentRepository.getComments(memoId)
                } catch (_: Exception) {
                    _uiState.value.comments
                }
                _uiState.value = _uiState.value.copy(
                    commentText = "",
                    isSendingComment = false,
                    comments = comments,
                )
            } catch (e: CommentCaptchaRequiredException) {
                _uiState.value = _uiState.value.copy(
                    isSendingComment = false,
                    captchaImage = e.imageDataUrl,
                    error = CAPTCHA_HINT,
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSendingComment = false,
                    error = e.message ?: COMMENT_SEND_FAILED,
                )
            }
        }
    }

    /** Solves the pending challenge and re-sends the comment waiting behind it. */
    fun submitCaptcha(code: String) {
        val text = pendingComment ?: return
        if (_uiState.value.isSendingComment) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSendingComment = true, error = null)
            try {
                if (!commentRepository.verifyCaptcha(code)) {
                    val refreshed = runCatching { commentRepository.requestCaptcha() }.getOrNull()
                    _uiState.value = _uiState.value.copy(
                        isSendingComment = false,
                        captchaImage = refreshed ?: _uiState.value.captchaImage,
                        error = CAPTCHA_WRONG,
                    )
                    return@launch
                }
                pendingComment = null
                hasChanges = true
                val comments = try {
                    commentRepository.createComment(memoId, text).let {
                        commentRepository.getComments(memoId)
                    }
                } catch (_: Exception) {
                    _uiState.value.comments
                }
                _uiState.value = _uiState.value.copy(
                    commentText = "",
                    isSendingComment = false,
                    captchaImage = null,
                    error = null,
                    comments = comments,
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSendingComment = false,
                    error = e.message ?: COMMENT_SEND_FAILED,
                )
            }
        }
    }

    /** Drops the challenge; the pending comment is discarded as well. */
    fun dismissCaptcha() {
        pendingComment = null
        _uiState.value = _uiState.value.copy(captchaImage = null)
    }

    fun toggleEmojiPicker() {
        _uiState.value = _uiState.value.copy(showEmojiPicker = !_uiState.value.showEmojiPicker)
    }

    fun toggleReaction(reactionType: String) {
        _uiState.value = _uiState.value.copy(showEmojiPicker = false)
        hasChanges = true
        viewModelScope.launch {
            try {
                val currentUserName = authRepository.currentUser.value?.name
                val existingReaction = _uiState.value.memo?.reactions?.find {
                    it.reactionType == reactionType && it.creator == currentUserName
                }
                if (existingReaction != null) {
                    memoRepository.deleteReaction(existingReaction.id, memoId, existingReaction.uid)
                } else {
                    memoRepository.upsertReaction(memoId, reactionType)
                }
                val reactions = memoRepository.getReactions(memoId)
                _uiState.value = _uiState.value.copy(
                    memo = _uiState.value.memo?.copy(reactions = reactions),
                )
            } catch (_: Exception) {}
        }
    }

    fun archiveMemo(onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                memoRepository.archiveMemo(memoId)
                onDone()
            } catch (_: Exception) {}
        }
    }

    fun restoreMemo() {
        viewModelScope.launch {
            try {
                val updated = memoRepository.restoreMemo(memoId)
                _uiState.value = _uiState.value.copy(memo = updated)
            } catch (_: Exception) {}
        }
    }

    fun deleteMemo(onDeleted: () -> Unit) {
        viewModelScope.launch {
            try {
                memoRepository.deleteMemo(memoId)
                onDeleted()
            } catch (_: Exception) {}
        }
    }

    private companion object {
        const val COMMENT_SEND_FAILED = "评论发送失败"
        const val CAPTCHA_HINT = "评论站启用了图片验证码，请输入后重试"
        const val CAPTCHA_WRONG = "验证码不正确，已刷新，请重新输入"
    }
}
