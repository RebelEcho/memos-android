package com.whtis.memosly.core.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Anonymous comment identity (name / email / link) required by Artalk when no
 * login session exists. Persisted locally so the user only types it once.
 */
data class CommentIdentity(
    val name: String = "",
    val email: String = "",
    val link: String = "",
) {
    val isConfigured: Boolean get() = name.isNotBlank()
}

@Singleton
class CommentIdentityStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs by lazy {
        context.getSharedPreferences("memos_artalk_identity", Context.MODE_PRIVATE)
    }

    fun load(): CommentIdentity = CommentIdentity(
        name = prefs.getString(KEY_NAME, null).orEmpty(),
        email = prefs.getString(KEY_EMAIL, null).orEmpty(),
        link = prefs.getString(KEY_LINK, null).orEmpty(),
    )

    fun save(identity: CommentIdentity) {
        prefs.edit()
            .putString(KEY_NAME, identity.name.trim())
            .putString(KEY_EMAIL, identity.email.trim())
            .putString(KEY_LINK, identity.link.trim())
            .apply()
    }

    private companion object {
        const val KEY_NAME = "name"
        const val KEY_EMAIL = "email"
        const val KEY_LINK = "link"
    }
}
