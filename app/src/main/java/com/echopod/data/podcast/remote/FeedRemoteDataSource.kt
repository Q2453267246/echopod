package com.echopod.data.podcast.remote

import com.echopod.core.common.result.DataError
import com.echopod.core.common.result.DataResult
import com.echopod.data.podcast.remote.rss.RssFeed
import com.echopod.data.podcast.remote.rss.RssParseException
import com.echopod.data.podcast.remote.rss.RssParser
import com.echopod.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject


/** 下载并解析一个 feed。抽成接口，仓库测试里用 Fake 代替网络。 */
interface FeedRemoteDataSource {
    suspend fun fetch(feedUrl: String): DataResult<RssFeed>
}

/**
 * OkHttp 实现：在 IO 线程同步请求，边下载边解析（不把整个 XML 读进内存）。
 *
 * 错误映射：地址无法解析 → [DataError.InvalidUrl]；IO 异常（断网、超时）→ [DataError.Network]；
 * 非 2xx → [DataError.Http]；不是 RSS → [DataError.NotAFeed]。
 */
class OkHttpFeedRemoteDataSource @Inject constructor(
    private val client: OkHttpClient,
    private val parser: RssParser,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : FeedRemoteDataSource {

    override suspend fun fetch(feedUrl: String): DataResult<RssFeed> = withContext(ioDispatcher) {
        val url = feedUrl.toHttpUrlOrNull() ?: return@withContext DataResult.Failure(DataError.InvalidUrl)
        val request = Request.Builder().url(url).build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    DataResult.Failure(DataError.Http(response.code))
                } else {
                    DataResult.Success(parser.parse(response.body.byteStream()))
                }
            }
        } catch (e: RssParseException) {
            DataResult.Failure(DataError.NotAFeed)
        } catch (e: IOException) {
            DataResult.Failure(DataError.Network)
        }
    }
}