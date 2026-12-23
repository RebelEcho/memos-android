package com.whtis.memosly.core.network.di

import com.squareup.moshi.Moshi
import com.whtis.memosly.core.network.api.ArtalkApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Artalk comments live on a different host/path than the memos API, so they get a
 * dedicated client: the shared [OkHttpClient] rewrites the host through
 * `ServerUrlInterceptor` and would break absolute Artalk URLs.
 */
@Module
@InstallIn(SingletonComponent::class)
object ArtalkModule {
    private const val PLACEHOLDER_BASE_URL = "https://artalk.invalid/"

    /**
     * Artalk derives its captcha / rate-limit bucket from the User-Agent, and the
     * backend can take several seconds to answer on a cold start, so requests are
     * sent with the same UA that the comment bodies advertise and with generous
     * timeouts.
     */
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) Memosly"

    @Provides
    @Singleton
    fun provideArtalkApi(moshi: Moshi): ArtalkApi {
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            // Artalk may hand out a captcha session cookie; keep it in memory so the
            // verified state is echoed back when the comment is finally posted.
            .cookieJar(MemoryCookieJar)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .build(),
                )
            }
            .build()
        val retrofit = Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi).asLenient())
            .build()
        return retrofit.create(ArtalkApi::class.java)
    }

    /** Process-wide cookie store; Artalk only needs it short-lived to carry the captcha session. */
    private object MemoryCookieJar : CookieJar {
        private val store = mutableMapOf<String, MutableList<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val host = url.host
            val bucket = store.getOrPut(host) { mutableListOf() }
            synchronized(bucket) {
                cookies.forEach { cookie ->
                    bucket.removeAll { it.name == cookie.name && it.path == cookie.path }
                    bucket += cookie
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val bucket = store[url.host] ?: return emptyList()
            return synchronized(bucket) { bucket.filter { it.matches(url) } }
        }
    }
}
