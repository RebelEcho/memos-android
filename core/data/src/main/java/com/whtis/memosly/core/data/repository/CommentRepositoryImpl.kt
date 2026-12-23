package com.whtis.memosly.core.data.repository

import com.whtis.memosly.core.model.Memo
import com.whtis.memosly.core.model.MemoState
import com.whtis.memosly.core.model.Visibility
import com.whtis.memosly.core.network.SessionPreferences
import com.whtis.memosly.core.network.api.ArtalkApi
import com.whtis.memosly.core.network.dto.ArtalkCaptchaVerifyRequest
import com.whtis.memosly.core.network.dto.ArtalkCommentDto
import com.whtis.memosly.core.network.dto.ArtalkCreateCommentRequest
import com.whtis.memosly.core.network.dto.ArtalkCreateCommentResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommentRepositoryImpl @Inject constructor(
    private val artalkApi: ArtalkApi,
    private val sessionPreferences: SessionPreferences,
    private val identityStore: CommentIdentityStore,
) : CommentRepository {

    override suspend fun getComments(memoUid: String): List<Memo> = withContext(Dispatchers.IO) {
        val pageKey = pageKeyOf(memoUid)
        val response = artalkApi.getComments(
            url = endpoint("comments"),
            siteName = siteName(),
            pageKey = pageKey,
            limit = COMMENT_PAGE_LIMIT,
            flatMode = true,
        )
        nest(response.comments, pageKey)
    }

    override suspend fun createComment(
        memoUid: String,
        content: String,
        replyToId: Int?,
    ): Memo = withContext(Dispatchers.IO) {
        val pageKey = pageKeyOf(memoUid)
        val identity = resolveIdentity()
        val created = try {
            artalkApi.createComment(
                url = endpoint("comments"),
                request = ArtalkCreateCommentRequest(
                    content = content.trim(),
                    name = identity.name,
                    // Artalk rejects anonymous posts without an email ("邮箱必须填写").
                    email = identity.email.ifBlank { DEFAULT_AUTHOR_EMAIL },
                    link = identity.link,
                    rid = replyToId ?: 0,
                    pageKey = pageKey,
                    pageTitle = pageKey,
                    siteName = siteName(),
                    ua = USER_AGENT,
                ),
            )
        } catch (e: HttpException) {
            throw translate(e)
        } catch (e: IOException) {
            throw CommentSubmitException(NETWORK_FAILED)
        }
        created.comment?.toMemo(pageKey, parentCreator = null)
            ?: created.toMemoOrNull(pageKey, identity.name)
            ?: throw CommentSubmitException(CREATE_FAILED)
    }

    override suspend fun requestCaptcha(): String = withContext(Dispatchers.IO) {
        val response = try {
            artalkApi.getCaptcha(endpoint("captcha"))
        } catch (e: HttpException) {
            throw translate(e)
        } catch (e: IOException) {
            throw CommentSubmitException(NETWORK_FAILED)
        }
        response.imgData.ifBlank { throw CommentSubmitException(CAPTCHA_UNAVAILABLE) }
    }

    override suspend fun verifyCaptcha(code: String): Boolean = withContext(Dispatchers.IO) {
        if (code.isBlank()) return@withContext false
        val response = try {
            artalkApi.verifyCaptcha(
                url = endpoint("captcha/verify"),
                request = ArtalkCaptchaVerifyRequest(code.trim()),
            )
        } catch (e: HttpException) {
            throw translate(e)
        } catch (e: IOException) {
            throw CommentSubmitException(NETWORK_FAILED)
        }
        response.isPass || response.success || response.msg.equals("success", ignoreCase = true)
    }

    override suspend fun getCommentCounts(memoUids: List<String>): Map<String, Int> {
        val uids = memoUids.filter { it.isNotBlank() }.distinct()
        if (uids.isEmpty()) return emptyMap()
        val pageKeys = uids.associateWith { pageKeyOf(it) }
        val counts = mutableMapOf<String, Int>()
        withContext(Dispatchers.IO) {
            pageKeys.entries.chunked(STATS_CHUNK_SIZE).forEach { chunk ->
                val response = artalkApi.getPageCommentCounts(
                    url = endpoint("stats/page_comment"),
                    siteName = siteName(),
                    pageKeys = chunk.joinToString(",") { it.value },
                )
                chunk.forEach { (uid, pageKey) ->
                    counts[uid] = response.data[pageKey] ?: 0
                }
            }
        }
        return counts
    }

    override fun getIdentity(): CommentIdentity = identityStore.load()

    override fun saveIdentity(identity: CommentIdentity) = identityStore.save(identity)

    private fun resolveIdentity(): CommentIdentity {
        val stored = identityStore.load()
        return if (stored.name.isNotBlank()) {
            stored
        } else {
            stored.copy(name = DEFAULT_AUTHOR_NAME).also { identityStore.save(it) }
        }
    }

    /** Roots in id order, each followed by its own replies. */
    private fun nest(comments: List<ArtalkCommentDto>, pageKey: String): List<Memo> {
        val parents = comments.filter { it.rid == 0 }.sortedBy { it.id }
        val repliesByParent = comments.filter { it.rid != 0 }.groupBy { it.rid }
        val ordered = mutableListOf<Memo>()
        parents.forEach { parent ->
            ordered += parent.toMemo(pageKey, parentCreator = null)
            repliesByParent[parent.id].orEmpty()
                .sortedBy { it.id }
                .forEach { reply ->
                    ordered += reply.toMemo(pageKey, parentCreator = parent.displayAuthor())
                }
        }
        // Orphans (parent hidden / deleted) are still worth showing.
        val known = ordered.map { it.uid }.toSet()
        comments.filter { it.id.toString() !in known }.sortedBy { it.id }.forEach { orphan ->
            ordered += orphan.toMemo(pageKey, parentCreator = null)
        }
        return ordered
    }

    private fun ArtalkCommentDto.displayAuthor(): String =
        name.ifBlank { nick }.trim().ifBlank { DEFAULT_AUTHOR_NAME }.replace('/', '／')

    /** Artalk 2.10 sends `date`, older builds `created_at`; either one is fine. */
    private fun ArtalkCommentDto.timestamp(): String = createdAt.ifBlank { date }

    private fun ArtalkCommentDto.toMemo(pageKey: String, parentCreator: String?): Memo {
        val author = displayAuthor()
        val text = content.trim().let { body ->
            if (parentCreator.isNullOrBlank()) body else "回复 @$parentCreator：$body"
        }
        return Memo(
            name = "artalk/comments/$id",
            uid = id.toString(),
            creator = "artalk/$author",
            createTime = timestamp(),
            updateTime = timestamp(),
            displayTime = timestamp(),
            content = text,
            visibility = Visibility.PUBLIC,
            state = MemoState.NORMAL,
            pinned = isPinned,
            resources = emptyList(),
            relations = emptyList(),
            reactions = emptyList(),
            tags = emptyList(),
            snippet = text.take(SNIPPET_LENGTH),
        )
    }

    /**
     * Artalk answers a rejected post with a JSON body: `msg` carries the reason and
     * `img_data` signals that an image captcha has to be solved first.
     */
    private fun translate(error: HttpException): Exception {
        val body = runCatching { error.response()?.errorBody()?.string() }.getOrNull().orEmpty()
        val captchaImage = jsonField(body, "img_data")
        if (!captchaImage.isNullOrBlank()) return CommentCaptchaRequiredException(captchaImage)
        val message = jsonField(body, "msg") ?: jsonField(body, "message")
        return CommentSubmitException(
            message?.takeIf { it.isNotBlank() } ?: "评论提交失败（HTTP ${error.code()}）",
        )
    }

    /** Reads a flat string field without pulling a JSON parser into the repository. */
    private fun jsonField(body: String, field: String): String? {
        if (body.isBlank()) return null
        val pattern = Regex("\"$field\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        return pattern.find(body)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
    }

    /** Artalk 2.10 echoes the created comment at the top level instead of nesting it. */
    private fun ArtalkCreateCommentResponse.toMemoOrNull(pageKey: String, author: String): Memo? {
        if (id <= 0) return null
        return ArtalkCommentDto(
            id = id,
            content = content,
            name = author,
            createdAt = createdAt.ifBlank { date },
        ).toMemo(pageKey, parentCreator = null)
    }

    private fun endpoint(path: String): String = "${origin()}$ARTALK_API_PATH/$path"

    private fun origin(): String {
        val serverUrl = sessionPreferences.serverUrl?.trim().orEmpty()
        if (serverUrl.isNotBlank()) {
            runCatching {
                val uri = URI(serverUrl)
                val scheme = uri.scheme
                if (!scheme.isNullOrBlank() && !uri.authority.isNullOrBlank()) {
                    return "$scheme://${uri.authority}"
                }
            }
        }
        return DEFAULT_ORIGIN
    }

    private fun siteName(): String = SITE_NAME

    private fun pageKeyOf(memoUid: String): String {
        val uid = memoUid.trim().substringAfterLast('/')
        return "/memos/$uid"
    }

    private companion object {
        const val ARTALK_API_PATH = "/artalk-api/api/v2"
        const val DEFAULT_ORIGIN = "https://memos.rebelecho.vip"
        const val SITE_NAME = "RebelEcho"
        const val DEFAULT_AUTHOR_NAME = "匿名访客"
        const val DEFAULT_AUTHOR_EMAIL = "anonymous@example.com"
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) Memosly"
        const val COMMENT_PAGE_LIMIT = 100
        const val STATS_CHUNK_SIZE = 50
        const val SNIPPET_LENGTH = 80
        const val CREATE_FAILED = "评论提交失败，请检查网络或评论配置"
        const val CAPTCHA_UNAVAILABLE = "验证码加载失败，请稍后重试"
        const val NETWORK_FAILED = "网络异常，评论未发送"
    }
}
