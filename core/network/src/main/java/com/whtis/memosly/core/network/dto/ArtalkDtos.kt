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
    /** Artalk 2.10 exposes the display name as `nick`; older payloads use `name`. */
    val nick: String = "",
    val email: String = "",
    val link: String = "",
    val ua: String = "",
    @Json(name = "created_at") val createdAt: String = "",
    /** Artalk 2.10 renders the timestamp as a plain `date` string. */
    val date: String = "",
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

/**
 * Response of `POST /api/v2/comments`.
 *
 * Artalk 2.10 answers with the bare comment object (`id`, `content`, `created_at`, …),
 * older builds wrapped it in `comment`. Both shapes are accepted here, and the flat
 * fields double as the fields of the `400` / `403` error body (`msg`, `img_data`).
 */
@JsonClass(generateAdapter = true)
data class ArtalkCreateCommentResponse(
    val comment: ArtalkCommentDto? = null,
    val id: Int = 0,
    val content: String = "",
    val name: String = "",
    val nick: String = "",
    val msg: String = "",
    @Json(name = "img_data") val imgData: String = "",
    @Json(name = "created_at") val createdAt: String = "",
    val date: String = "",
)

/** Response of `GET /api/v2/captcha` — `img_data` is a `data:image/png;base64,…` payload. */
@JsonClass(generateAdapter = true)
data class ArtalkCaptchaResponse(
    @Json(name = "img_data") val imgData: String = "",
)

/** Body of `POST /api/v2/captcha/verify`. */
@JsonClass(generateAdapter = true)
data class ArtalkCaptchaVerifyRequest(
    val value: String,
)

/** Response of `POST /api/v2/captcha/verify` and `GET /api/v2/captcha/status`. */
@JsonClass(generateAdapter = true)
data class ArtalkCaptchaVerifyResponse(
    val success: Boolean = false,
    val msg: String = "",
    @Json(name = "is_pass") val isPass: Boolean = false,
)

/** Response of `GET /api/v2/stats/page_comment` — `data` maps page key to comment count. */
@JsonClass(generateAdapter = true)
data class ArtalkStatsResponse(
    val data: Map<String, Int> = emptyMap(),
)
