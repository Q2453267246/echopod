package com.echopod

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class EchoPodApplication : Application(), SingletonImageLoader.Factory {

    /** 和 RSS 下载共用一个 [OkHttpClient]（连接池、User-Agent）。`Lazy`：第一次加载图片时才创建。 */
    @Inject
    lateinit var okHttpClient: Lazy<OkHttpClient>

    /** Coil 全局 ImageLoader：走共享的 OkHttp；淡入 200ms（AGENTS.md 选择态动效时长）。 */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient.get() })) }
            .crossfade(200)
            .build()
}