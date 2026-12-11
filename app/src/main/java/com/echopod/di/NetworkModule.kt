package com.echopod.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(
        @ApplicationContext context: Context,
        extraInterceptors: Set<@JvmSuppressWildcards Interceptor>,
    ): OkHttpClient {
        val versionName =
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "dev"
        val userAgent = "EchoPod/$versionName(Android)"
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .cache(Cache(File(context.cacheDir, "http"), HTTP_CACHE_BYTES))
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
            }
            .apply { extraInterceptors.forEach(::addInterceptor) }
            .build()
    }

    private const val HTTP_CACHE_BYTES = 10L * 1024 * 1024

}

/**
 * 额外的 OkHttp 拦截器。main 里是空集合；debug 源集的 `DebugNetworkModule` 往里加种子 feed 拦截器，
 * Release 包里没有任何额外拦截器。
 */
@Module
@InstallIn(SingletonComponent::class)
interface NetworkInterceptorsModule {
    @Multibinds
    fun extraInterceptors(): Set<Interceptor>
}