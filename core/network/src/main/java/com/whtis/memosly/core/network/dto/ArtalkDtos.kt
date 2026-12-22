package com.whtis.memosly.core.network.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/** Response of `GET /api/v2/comments`. */
@JsonClass(generateAdapter = true)
data class ArtalkCommentsResponse(
    val comments: List<ArtalkCommentDto> = emptyList(),
    val count: Int = 0,
    @Json(name = "roots_count") val rootsCount: Int = 0,
)

/** A single Artalk comment. Artalk keeps replies flat when `flat_mode=true`, linked by [rid]. */
@JsonClass(generateAdapter = true)
data class ArtalkCommentDto(
    val id: Int = 0,
    @Json(name = "rid") val rid: Int = 0,
    val content: String = "",
    val name: String = "",
    val email: String = "",
    val link: String = "",
    val ua: String = "",
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "is_pending") val isPending: Boolean = false,
    @Json(name = "is_pinned") val isPinned: Boolean = false,
    @Json(name = "is_collapsed") val isCollapsed: Boolean = false,
    @Json(name = "page_key") val pageKey: String = "",
    @Json(name = "site_name") val siteName: String = "",
)

/** Body of `POST /api/v2/comments` — anonymous identity triple + reply target. */
@JsonClass(generateAdapter = true)
data class ArtalkCreateCommentRequest(
    val content: String,
    val name: String,
    val email: String,
    val link: String,
    val rid: Int = 0,
    @Json(name = "page_key") val pageKey: String,
    @Json(name = "page_title") val pageTitle: String,
    @Json(name = "site_name") val siteName: String,
    val ua: String,
)

/** Response of `POST /api/v2/comments` — the created comment is wrapped in `comment`. */
@JsonClass(generateAdapter = true)
data class ArtalkCreateCommentResponse(
    val comment: ArtalkCommentDto? = null,
)

/** Response of `GET /api/v2/stats/page_comment` — `data` maps page key to comment count. */
@JsonClass(generateAdapter = true)
data class ArtalkStatsResponse(
    val data: Map<String, Int> = emptyMap(),
)
