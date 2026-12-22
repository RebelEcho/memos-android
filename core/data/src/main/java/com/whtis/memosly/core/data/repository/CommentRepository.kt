package com.whtis.memosly.core.data.repository

import com.whtis.memosly.core.model.Memo

/** Comment authors are synthetic users; UIs must not resolve them through the memos user API. */
const val ARTALK_CREATOR_PREFIX = "artalk/"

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

    fun getIdentity(): CommentIdentity

    fun saveIdentity(identity: CommentIdentity)
}
