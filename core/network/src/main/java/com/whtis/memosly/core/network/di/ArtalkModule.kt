package com.whtis.memosly.core.network.di

import com.squareup.moshi.Moshi
import com.whtis.memosly.core.network.api.ArtalkApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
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

    @Provides
    @Singleton
    fun provideArtalkApi(moshi: Moshi): ArtalkApi {
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
        val retrofit = Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi).asLenient())
            .build()
        return retrofit.create(ArtalkApi::class.java)
    }
}
