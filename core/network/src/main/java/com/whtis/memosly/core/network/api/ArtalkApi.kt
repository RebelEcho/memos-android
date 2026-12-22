package com.whtis.memosly.core.network.api

import com.whtis.memosly.core.network.dto.ArtalkCommentsResponse
import com.whtis.memosly.core.network.dto.ArtalkCreateCommentRequest
import com.whtis.memosly.core.network.dto.ArtalkCreateCommentResponse
import com.whtis.memosly.core.network.dto.ArtalkStatsResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Url

/**
 * Artalk v2 comment API.
 *
 * The caller supplies the absolute endpoint through [Url] because the Artalk
 * server is addressed relative to the configured memos origin, not through the
 * user-configurable base URL used by [MemoApi].
 */
interface ArtalkApi {
    @GET
    suspend fun getComments(
        @Url url: String,
        @Query("site_name") siteName: String,
        @Query("page_key") pageKey: String,
        @Query("limit") limit: Int = 100,
        @Query("flat_mode") flatMode: Boolean = true,
    ): ArtalkCommentsResponse

    @POST
    suspend fun createComment(
        @Url url: String,
        @Body request: ArtalkCreateCommentRequest,
    ): ArtalkCreateCommentResponse

    @GET
    suspend fun getPageCommentCounts(
        @Url url: String,
        @Query("site_name") siteName: String,
        @Query("page_keys") pageKeys: String,
    ): ArtalkStatsResponse
}
