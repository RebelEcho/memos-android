package com.whtis.memosly.core.data.repository

import com.whtis.memosly.core.model.User
import com.whtis.memosly.core.model.UserAccessToken
import com.whtis.memosly.core.model.UserStats
import com.whtis.memosly.core.model.Webhook

/**
 * User-scoped operations always take the *resource id* of the user
 * ("admin" for users/admin), never a numeric database id:
 * memos >= 26.10 has no numeric id at all.
 */
interface UserRepository {
    suspend fun getUser(id: String): User
    suspend fun updateUser(id: String, nickname: String?, email: String?, avatarUrl: String?, description: String?): User
    suspend fun getUserStats(id: String): UserStats
    suspend fun listAccessTokens(id: String): List<UserAccessToken>
    suspend fun createAccessToken(id: String, description: String, expiresAt: String?): Unit
    suspend fun deleteAccessToken(id: String, token: String)
    suspend fun listWebhooks(creatorId: String): List<Webhook>
    suspend fun createWebhook(name: String, url: String): Webhook
    suspend fun deleteWebhook(id: Int)
}
