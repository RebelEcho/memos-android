package com.whtis.memosly.core.network.dto

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class PasswordCredentials(
    val username: String,
    val password: String,
)

@JsonClass(generateAdapter = true)
data class SignInRequestBody(
    val passwordCredentials: PasswordCredentials,
    val neverExpire: Boolean = true,
)

/**
 * memos >= 26.10 sign-in body. The legacy `neverExpire` flag no longer exists
 * and the gateway rejects unknown fields, so it must not be sent.
 */
@JsonClass(generateAdapter = true)
data class SignInRequestBodyModern(
    val passwordCredentials: PasswordCredentials,
)

@JsonClass(generateAdapter = true)
data class SignInResponseV026(
    val user: UserDto? = null,
    val accessToken: String? = null,
    val accessTokenExpiresAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class SessionResponse(
    val user: UserDto? = null,
    val lastAccessedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class GetCurrentUserResponse(
    val user: UserDto? = null,
)
