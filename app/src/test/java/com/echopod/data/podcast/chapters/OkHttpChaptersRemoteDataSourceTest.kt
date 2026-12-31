package com.echopod.data.podcast.chapters

import com.echopod.domain.podcast.model.Chapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 和 OkHttpFeedRemoteDataSourceTest 一样，用拦截器直接返回响应，不发真实请求。 */
class OkHttpChaptersRemoteDataSourceTest {

    private val url = "https://example.com/142.json"

    private fun dataSource(respond: (Interceptor.Chain) -> Response) =
        OkHttpChaptersRemoteDataSource(OkHttpClient.Builder().addInterceptor(Interceptor { respond(it) }).build())

    private fun Interceptor.Chain.respond(code: Int, body: String): Response =
        Response.Builder()
            .request(request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("test")
            .body(body.toResponseBody("application/json+chapters".toMediaType()))
            .build()

    @Test
    fun success_parses_everyFailureIsEmpty() = runTest {
        val body = """{"chapters":[{"startTime":0,"title":"开场"}]}"""

        assertEquals(listOf(Chapter(0, "开场")), dataSource { it.respond(200, body) }.fetch(url))
        assertEquals(emptyList<Chapter>(), dataSource { it.respond(404, body) }.fetch(url))
        assertEquals(emptyList<Chapter>(), dataSource { throw IOException("offline") }.fetch(url))
        assertEquals(emptyList<Chapter>(), dataSource { error("不应该发请求") }.fetch("not a url"))
    }

    @Test
    fun cancelled_abandonsRequestImmediately() = runTest {
        val started = CompletableFuture<Call>()
        val release = CountDownLatch(1)
        val source = dataSource { chain ->
            started.complete(chain.call())
            release.await(10, TimeUnit.SECONDS)      // 服务器一直不回
            throw IOException("closed")
        }

        val job = async(Dispatchers.Default) { source.fetch(url) }
        val call = withContext(Dispatchers.IO) { started.get(5, TimeUnit.SECONDS) }
        job.cancel()
        job.join()                                   // 不用等服务器

        assertTrue(call.isCanceled())
        assertEquals(1L, release.count)
        release.countDown()
    }
}
