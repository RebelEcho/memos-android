package com.whtis.memosly.core.model

data class User(
    val name: String,
    val id: Int,
    val role: UserRole,
    val username: String,
    val email: String,
    val nickname: String,
    val avatarUrl: String,
    val description: String,
    val createTime: String,
    val updateTime: String,
) {
    /**
     * Resource id segment of [name], e.g. "admin" for "users/admin".
     * memos >= 26.10 no longer exposes a numeric id, so user-scoped API paths
     * must be built from this segment instead of [id].
     */
    val resourceId: String
        get() = name.substringAfterLast('/').ifBlank { username }

    /** Numeric id parsed from [name]; falls back to legacy [id]. */
    val numericId: Int
        get() = name.substringAfterLast('/').toIntOrNull() ?: id
}

enum class UserRole {
    HOST,
    ADMIN,
    USER,
    UNKNOWN,
}
