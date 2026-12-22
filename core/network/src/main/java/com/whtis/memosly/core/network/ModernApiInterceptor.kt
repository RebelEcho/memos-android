package com.whtis.memosly.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Translates the legacy `/api/v1/...` routes baked into the Retrofit interfaces
 * into the unversioned `/api/...` REST surface served by memos >= 26.10.
 *
 * memos 26.10 dropped the versioned gateway entirely and answers
 * `410 Gone - API v1 has been removed` for it. Path segments that were renamed
 * by that release are remapped here:
 *
 *  - `/api/v1/resources`                        -> `/api/attachments`
 *  - `/api/v1/identityProviders`                -> `/api/identity-providers`
 *  - `/api/v1/workspace/profile`                -> `/api/instance/profile`
 *  - `/api/v1/workspace/setting`                -> `/api/instance/settings/GENERAL`
 *  - `/api/v1/users/{id}/setting`               -> `/api/users/{id}/settings/GENERAL`
 *
 * Anything else (memos, users, auth, reactions, attachments ...) keeps the same
 * relative path once the `/v1` segment is gone. Requests against non-modern
 * servers, and requests to third-party hosts, pass through untouched.
 */
@Singleton
class ModernApiInterceptor @Inject constructor(
    private val tokenManager: TokenManager,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!tokenManager.serverVersion.value.isModernApi) return chain.proceed(request)
        if (!isMemosServerHost(request.url)) return chain.proceed(request)

        val legacyPath = request.url.encodedPath
        val modernPath = toModernPath(legacyPath)
        if (modernPath == null || modernPath == legacyPath) return chain.proceed(request)

        val newUrl = request.url.newBuilder().encodedPath(modernPath).build()
        return chain.proceed(request.newBuilder().url(newUrl).build())
    }

    /** Returns null when the legacy route has no modern equivalent (call is dropped). */
    private fun toModernPath(legacyPath: String): String? {
        if (!legacyPath.startsWith("/api/v1/")) return null
        val path = "/api/" + legacyPath.removePrefix("/api/v1/")
            .replace("/identityProviders", "/identity-providers")
            .replace("/resources", "/attachments")

        // The inbox service disappeared in 26.10; the UI degrades to "empty".
        if (path == "/api/inbox" || path.startsWith("/api/inbox/")) return null

        if (path == "/api/workspace/profile" || path.startsWith("/api/workspace/profile/")) {
            return path.replaceFirst("/api/workspace/profile", "/api/instance/profile")
        }
        if (path == "/api/workspace/setting" || path.startsWith("/api/workspace/setting/")) {
            return path.replaceFirst("/api/workspace/setting", "/api/instance/settings/GENERAL")
        }

        val userSetting = Regex("^(/api/users/[^/]+)/setting$").find(path)
        if (userSetting != null) {
            return "${userSetting.groupValues[1]}/settings/GENERAL"
        }

        // memos >= 26.10 addresses a single memo by its full resource name
        // ("memos/{uid}"), while the legacy code only carries the bare uid.
        val memoResource = Regex("^/api/memos/(?!memos/)([^/]+)(/.*)?$").find(path)
        if (memoResource != null) {
            val uid = memoResource.groupValues[1]
            val rest = memoResource.groupValues[2]
            return "/api/memos/memos/$uid$rest"
        }
        return path
    }

    private fun isMemosServerHost(url: HttpUrl): Boolean {
        if (url.host == PLACEHOLDER_HOST) return true
        val configured = tokenManager.serverUrl.value ?: return false
        val configuredHost = configured.toHttpUrlOrNull()?.host
            ?: "https://$configured".toHttpUrlOrNull()?.host
            ?: return false
        return url.host.equals(configuredHost, ignoreCase = true)
    }
}
