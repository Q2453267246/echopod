package com.echopod.debug

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import javax.inject.Inject

/**
 * 把种子节目的地址（`https://seed.echopod.debug/<文件名>`）映射到 `assets/seed/<文件名>`，不走网络。
 *
 * 种子节目订阅后也能下拉刷新：配合 [DebugSeeder.trimLatest]，没有网络、没有真实更新也能演示"刷新出新单集"。
 * 其他地址原样放行。只在 debug 构建里存在（见 [DebugNetworkModule]）。
 */
class SeedFeedInterceptor @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != DebugSeeder.SEED_HOST) return chain.proceed(request)

        val file = request.url.pathSegments.last()
        val bytes = try {
            context.assets.open("${DebugSeeder.SEED_DIR}/$file").use { it.readBytes() }
        } catch (e: IOException) {
            null
        }
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(if (bytes != null) 200 else 404)
            .message(if (bytes != null) "OK" else "Not Found")
            .body((bytes ?: ByteArray(0)).toResponseBody(RSS))
            .build()
    }

    private companion object {
        val RSS = "application/rss+xml; charset=utf-8".toMediaType()
    }
}
