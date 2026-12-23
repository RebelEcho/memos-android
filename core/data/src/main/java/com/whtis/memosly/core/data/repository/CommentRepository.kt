package com.whtis.memosly.core.data.repository

import com.whtis.memosly.core.model.Memo

/** Comment authors are synthetic users; UIs must not resolve them through the memos user API. */
const val ARTALK_CREATOR_PREFIX = "artalk/"

/** Comment submission failed with a message that can be shown to the user as-is. */
class CommentSubmitException(message: String) : Exception(message)

/**
 * The server refuses the comment until an image captcha is solved.
 *
 * [imageDataUrl] is the `data:image/png;base64,…` challenge to render; after the
 * answer is accepted with [CommentRepository.verifyCaptcha] the same content can be
 * posted again.
 */
class CommentCaptchaRequiredException(val imageDataUrl: String) :
    Exception("请先完成验证码校验")

/**
 * Comments are served by Artalk, not by the memos API, so the app can read and
 * write the very same threads the website shows.
 *
 * Results are mapped onto [Memo] to keep the existing card / detail rendering
 * untouched.
 */
interface CommentRepository {
    /** Comment thread of a memo, roots first with their replies nested right after. */
    suspend fun getComments(memoUid: String): List<Memo>

    /** Publishes an anonymous comment; [replyToId] targets an existing comment id. */
    suspend fun createComment(memoUid: String, content: String, replyToId: Int? = null): Memo

    /** Comment counts for the given memo uids, keyed by uid. */
    suspend fun getCommentCounts(memoUids: List<String>): Map<String, Int>

    /** Fresh captcha challenge as a `data:` URL, ready to be rendered. */
    suspend fun requestCaptcha(): String

    /** Solves the pending challenge; `false` means the characters did not match. */
    suspend fun verifyCaptcha(code: String): Boolean

    fun getIdentity(): CommentIdentity

    fun saveIdentity(identity: CommentIdentity)
}
