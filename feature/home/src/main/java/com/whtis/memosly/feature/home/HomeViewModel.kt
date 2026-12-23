package com.whtis.memosly.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.whtis.memosly.core.common.escapeCelStringLiteral
import com.whtis.memosly.core.data.repository.AuthRepository
import com.whtis.memosly.core.data.repository.CommentCaptchaRequiredException
import com.whtis.memosly.core.data.repository.CommentRepository
import com.whtis.memosly.core.data.repository.MemoRepository
import com.whtis.memosly.core.data.repository.UserRepository
import com.whtis.memosly.core.network.ServerVersion
import com.whtis.memosly.core.network.TokenManager
import com.whtis.memosly.core.model.Memo
import com.whtis.memosly.core.model.Reaction
import com.whtis.memosly.core.model.User
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val memoRepository: MemoRepository,
    private val commentRepository: CommentRepository,
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val tokenManager: TokenManager,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val currentUser: StateFlow<User?> = authRepository.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val serverUrl: String get() = authRepository.serverUrl ?: ""

    val authHeaders: Map<String, String>
        get() = tokenManager.accessToken.value?.let { token ->
            when (tokenManager.serverVersion.value) {
                ServerVersion.V025 -> mapOf("Cookie" to "user_session=$token")
                else -> mapOf("Authorization" to "Bearer $token")
            }
        } ?: emptyMap()

    private val _reactionOverrides = MutableStateFlow<Map<String, List<Reaction>>>(emptyMap())
    val reactionOverrides: StateFlow<Map<String, List<Reaction>>> = _reactionOverrides.asStateFlow()

    private val _emojiPickerMemoId = MutableStateFlow<String?>(null)
    val emojiPickerMemoId: StateFlow<String?> = _emojiPickerMemoId.asStateFlow()

    private val _commentSheetMemoId = MutableStateFlow<String?>(null)
    val commentSheetMemoId: StateFlow<String?> = _commentSheetMemoId.asStateFlow()

    private val _commentPreviews = MutableStateFlow<Map<String, List<Memo>>>(emptyMap())
    val commentPreviews: StateFlow<Map<String, List<Memo>>> = _commentPreviews.asStateFlow()

    private val _commentCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val commentCounts: StateFlow<Map<String, Int>> = _commentCounts.asStateFlow()

    private val _commentSubmitting = MutableStateFlow(false)
    val commentSubmitting: StateFlow<Boolean> = _commentSubmitting.asStateFlow()

    private val _commentError = MutableStateFlow<String?>(null)
    val commentError: StateFlow<String?> = _commentError.asStateFlow()

    /** Image captcha the server demands before the pending comment is accepted. */
    private val _captchaImage = MutableStateFlow<String?>(null)
    val captchaImage: StateFlow<String?> = _captchaImage.asStateFlow()

    /** Comment held back by the captcha challenge, ready to be re-sent. */
    private var pendingComment: Pair<String, String>? = null

    private val _creatorNames = MutableStateFlow<Map<String, String>>(emptyMap())
    val creatorNames: StateFlow<Map<String, String>> = _creatorNames.asStateFlow()

    private val _filter = MutableStateFlow<String?>(null)
    val filter: StateFlow<String?> = _filter.asStateFlow()

    private val _activeTag = MutableStateFlow<String?>(null)
    val activeTag: StateFlow<String?> = _activeTag.asStateFlow()

    private val _showArchived = MutableStateFlow(false)
    val showArchived: StateFlow<Boolean> = _showArchived.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Increment to force paging refresh
    private val _refreshTrigger = MutableStateFlow(0)

    init {
        savedStateHandle.get<String>("tag")?.let { tag -> setTagFilter(tag) }
    }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val memos: Flow<PagingData<Memo>> = combine(
        _filter,
        _showArchived,
        _searchQuery.debounce(300),
        _refreshTrigger,
    ) { filter, archived, query, _ ->
        Triple(filter, archived, query)
    }.flatMapLatest { (filter, archived, query) ->
        val currentUser = authRepository.currentUser.value
        val combinedFilter = buildFilter(filter, query, currentUser)
        memoRepository.getMemosPaged(
            filter = combinedFilter,
            state = if (archived) "ARCHIVED" else null,
        )
    }.cachedIn(viewModelScope)

    fun setFilter(filter: String?) {
        _filter.value = filter
    }

    fun setTagFilter(tag: String) {
        _activeTag.value = tag
        updateFilter()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleArchived() {
        _showArchived.value = !_showArchived.value
        updateFilter()
    }

    fun setArchived(archived: Boolean) {
        if (_showArchived.value != archived) {
            _showArchived.value = archived
            updateFilter()
        }
    }

    fun clearFilter() {
        _activeTag.value = null
        _showArchived.value = false
        _filter.value = null
    }

    private val _scrollToTop = MutableStateFlow(false)
    val scrollToTop: StateFlow<Boolean> = _scrollToTop.asStateFlow()

    fun refresh() {
        _reactionOverrides.value = emptyMap()
        _commentPreviews.value = emptyMap()
        _commentCounts.value = emptyMap()
        _creatorNames.value = emptyMap()
        _refreshTrigger.value++
    }

    fun refreshAndScrollToTop() {
        refresh()
        _scrollToTop.value = true
    }

    fun consumeScrollToTop() {
        _scrollToTop.value = false
    }

    fun loadCommentPreviews(memos: List<Memo>) {
        if (memos.isEmpty()) return
        viewModelScope.launch {
            val uncounted = memos.map { it.uid }.filter { it !in _commentCounts.value }
            if (uncounted.isNotEmpty()) {
                try {
                    val counts = commentRepository.getCommentCounts(uncounted)
                    if (counts.isNotEmpty()) {
                        _commentCounts.value = _commentCounts.value + counts
                    }
                } catch (_: Exception) {}
            }
            val targets = memos.filter { memo ->
                memo.uid !in _commentPreviews.value && (_commentCounts.value[memo.uid] ?: 0) > 0
            }
            for (memo in targets) {
                try {
                    val comments = commentRepository.getComments(memo.uid)
                    _commentPreviews.value = _commentPreviews.value +
                        (memo.uid to comments.take(3))
                } catch (_: Exception) {}
            }
        }
    }

    fun toggleReaction(memoUid: String, reactionType: String) {
        _emojiPickerMemoId.value = null
        viewModelScope.launch {
            try {
                val currentUserName = authRepository.currentUser.value?.name
                val currentReactions = _reactionOverrides.value[memoUid]
                    ?: memoRepository.getReactions(memoUid)
                val existing = currentReactions.find {
                    it.reactionType == reactionType && it.creator == currentUserName
                }
                if (existing != null) {
                    memoRepository.deleteReaction(existing.id, memoUid, existing.uid)
                } else {
                    memoRepository.upsertReaction(memoUid, reactionType)
                }
                val reactions = memoRepository.getReactions(memoUid)
                _reactionOverrides.value = _reactionOverrides.value + (memoUid to reactions)
            } catch (_: Exception) {}
        }
    }

    fun toggleEmojiPicker(memoUid: String) {
        _emojiPickerMemoId.value = if (_emojiPickerMemoId.value == memoUid) null else memoUid
    }

    fun openCommentSheet(memoUid: String) {
        _commentSheetMemoId.value = memoUid
    }

    fun closeCommentSheet() {
        _commentSheetMemoId.value = null
    }

    fun sendComment(memoUid: String, content: String) {
        if (content.isBlank() || _commentSubmitting.value) return
        pendingComment = memoUid to content
        viewModelScope.launch {
            _commentSubmitting.value = true
            _commentError.value = null
            try {
                publishComment(memoUid, content)
            } catch (e: CommentCaptchaRequiredException) {
                _captchaImage.value = e.imageDataUrl
                _commentError.value = CAPTCHA_HINT
            } catch (e: Exception) {
                _commentError.value = e.message ?: COMMENT_SEND_FAILED
            } finally {
                _commentSubmitting.value = false
            }
        }
    }

    /** Solves the pending challenge and re-sends the comment waiting behind it. */
    fun submitCaptcha(code: String) {
        val pending = pendingComment ?: return
        if (_commentSubmitting.value) return
        viewModelScope.launch {
            _commentSubmitting.value = true
            _commentError.value = null
            try {
                if (!commentRepository.verifyCaptcha(code)) {
                    _commentError.value = CAPTCHA_WRONG
                    _captchaImage.value = runCatching { commentRepository.requestCaptcha() }
                        .getOrNull() ?: _captchaImage.value
                    return@launch
                }
                _captchaImage.value = null
                publishComment(pending.first, pending.second)
            } catch (e: CommentCaptchaRequiredException) {
                _captchaImage.value = e.imageDataUrl
                _commentError.value = CAPTCHA_HINT
            } catch (e: Exception) {
                _commentError.value = e.message ?: COMMENT_SEND_FAILED
            } finally {
                _commentSubmitting.value = false
            }
        }
    }

    /** Drops the challenge; the pending comment is discarded as well. */
    fun dismissCaptcha() {
        _captchaImage.value = null
        pendingComment = null
        _commentError.value = null
    }

    private suspend fun publishComment(memoUid: String, content: String) {
        commentRepository.createComment(memoUid, content)
        pendingComment = null
        _commentSheetMemoId.value = null
        val comments = commentRepository.getComments(memoUid)
        _commentPreviews.value = _commentPreviews.value + (memoUid to comments.take(3))
        _commentCounts.value = _commentCounts.value + (memoUid to comments.size)
    }

    fun clearCommentError() {
        _commentError.value = null
    }

    fun archiveMemo(memoUid: String) {
        viewModelScope.launch {
            try {
                if (_showArchived.value) {
                    memoRepository.restoreMemo(memoUid)
                } else {
                    memoRepository.archiveMemo(memoUid)
                }
                refresh()
            } catch (_: Exception) {}
        }
    }

    fun deleteMemo(memoUid: String) {
        viewModelScope.launch {
            try {
                memoRepository.deleteMemo(memoUid)
                refresh()
            } catch (_: Exception) {}
        }
    }

    private fun updateFilter() {
        val parts = mutableListOf<String>()
        _activeTag.value?.let { parts.add("tag in [\"$it\"]") }
        _filter.value = if (parts.isEmpty()) null else parts.joinToString(" && ")
    }

    private fun buildFilter(tagFilter: String?, searchQuery: String, user: User?): String? {
        val parts = mutableListOf<String>()
        // memos >= 26.10 compares creator against the user resource name
        // ("users/alice"); older servers take the numeric creator id instead.
        user?.let {
            if (tokenManager.serverVersion.value.isModernApi) {
                parts.add("creator == \"${it.name.escapeCelStringLiteral()}\"")
            } else {
                parts.add("creator_id == ${it.numericId}")
            }
        }
        tagFilter?.let { parts.add(it) }
        if (searchQuery.isNotBlank()) {
            parts.add("content.contains(\"${searchQuery.escapeCelStringLiteral()}\")")
        }
        return if (parts.isEmpty()) null else parts.joinToString(" && ")
    }

    private companion object {
        const val COMMENT_SEND_FAILED = "评论发送失败"
        const val CAPTCHA_HINT = "评论站启用了图片验证码，请输入后重试"
        const val CAPTCHA_WRONG = "验证码不正确，已刷新，请重新输入"
    }
}
