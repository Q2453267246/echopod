package com.echopod.data.podcast.remote

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.data.podcast.remote.rss.RssParser
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.IOException

/**
 * 不发真实请求：用 OkHttp 拦截器直接返回构造好的响应，覆盖错误映射。
 * 这样不需要 MockWebServer。
 */
class OkHttpFeedRemoteDataSourceTest {

    private fun TestScope.dataSource(respond: (Interceptor.Chain) -> Response): OkHttpFeedRemoteDataSource {
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { respond(it) }).build()
        return OkHttpFeedRemoteDataSource(client, RssParser { KXmlParser() }, StandardTestDispatcher(testScheduler))
    }

    private fun Interceptor.Chain.respond(code: Int, body: String): Response =
        Response.Builder()
            .request(request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("test")
            .body(body.toResponseBody("application/rss+xml".toMediaType()))
            .build()

    private val rss = """<rss version="2.0"><channel><title>节目</title></channel></rss>"""

    @Test
    fun success_parsesFeed() = runTest {
        val source = dataSource { it.respond(200, rss) }

        val result = source.fetch("https://example.com/feed.xml")

        assertEquals("节目", (result as DataResult.Success).data.title)
    }

    @Test
    fun httpError_mapsToHttp() = runTest {
        val result = dataSource { it.respond(404, "not found") }.fetch("https://example.com/feed.xml")

        assertEquals(DataResult.Failure(DataError.Http(404)), result)
    }

    @Test
    fun htmlPage_mapsToNotAFeed() = runTest {
        val result = dataSource { it.respond(200, "<!DOCTYPE html><html><body>主页</body></html>") }
            .fetch("https://example.com/")

        assertEquals(DataResult.Failure(DataError.NotAFeed), result)
    }

    @Test
    fun ioException_mapsToNetwork() = runTest {
        val result = dataSource { throw IOException("offline") }.fetch("https://example.com/feed.xml")

        assertEquals(DataResult.Failure(DataError.Network), result)
    }

    @Test
    fun malformedUrl_mapsToInvalidUrl() = runTest {
        val result = dataSource { error("不应该发请求") }.fetch("not a url")

        assertEquals(DataResult.Failure(DataError.InvalidUrl), result)
    }
}