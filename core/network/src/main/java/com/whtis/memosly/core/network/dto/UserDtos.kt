package com.whtis.memosly.core.network.dto

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class UserDto(
    // memos >= 26.10 omits `nickname` and may omit `email`; every field carries
    // a default so the adapter never fails on a missing key.
    val name: String = "",
    val role: String = "USER",
    val username: String = "",
    val email: String = "",
    val nickname: String = "",
    val displayName: String = "",
    val avatarUrl: String = "",
    val description: String = "",
    val createTime: String = "",
    val updateTime: String = "",
)

@JsonClass(generateAdapter = true)
data class UpdateUserRequest(
    val nickname: String? = null,
    val email: String? = null,
    val avatarUrl: String? = null,
    val description: String? = null,
    val password: String? = null,
)

@JsonClass(generateAdapter = true)
data class UserStatsDto(
    // memos >= 26.10 returns a flat `totalMemoCount` instead of a timestamp array,
    // and moved the tag/memo-type counters under a longer name. Every field is
    // optional so the adapter survives whichever shape the server sends.
    val totalMemoCount: Int? = null,
    val memoDisplayTimestamps: List<String>? = null,
    val memoCreatedTimestamps: List<String>? = null,
    val memoUpdatedTimestamps: List<String>? = null,
    val memoTypeStats: Map<String, Int>? = null,
    val tagCount: Map<String, Int>? = null,
    val tagCounts: Map<String, Int>? = null,
)

@JsonClass(generateAdapter = true)
data class UserSettingDto(
    val locale: String?,
    val appearance: String?,
    val memoVisibility: String?,
)

@JsonClass(generateAdapter = true)
data class UpdateUserSettingRequest(
    val locale: String? = null,
    val appearance: String? = null,
    val memoVisibility: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreateAccessTokenRequest(
    val description: String,
    val expiresAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ListAccessTokensResponse(
    val accessTokens: List<AccessTokenDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AccessTokenDto(
    val accessToken: String = "",
    val description: String = "",
    val issuedAt: String = "",
    val expiresAt: String? = null,
    // memos >= 26.10 personal access token shape
    val name: String = "",
    val createTime: String? = null,
    val expireTime: String? = null,
)

/** memos >= 26.10: `POST /api/users/{user}/personalAccessTokens` body. */
@JsonClass(generateAdapter = true)
data class CreatePersonalAccessTokenRequestModern(
    val description: String? = null,
    /** 0 means "never expires". */
    val expiresInDays: Int? = null,
)

@JsonClass(generateAdapter = true)
data class PersonalAccessTokenDtoModern(
    val name: String = "",
    val description: String? = null,
    val createTime: String? = null,
    val expireTime: String? = null,
    val lastUseTime: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreatePersonalAccessTokenResponseModern(
    val personalAccessToken: PersonalAccessTokenDtoModern? = null,
    /** The secret. Only returned by the create call. */
    val token: String? = null,
)

@JsonClass(generateAdapter = true)
data class ListPersonalAccessTokensResponseModern(
    val personalAccessTokens: List<PersonalAccessTokenDtoModern> = emptyList(),
    val nextPageToken: String? = null,
)
