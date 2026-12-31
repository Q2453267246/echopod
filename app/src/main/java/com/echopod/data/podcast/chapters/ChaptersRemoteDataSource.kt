package com.echopod.data.podcast.chapters

import com.echopod.domain.podcast.model.Chapter
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.resume

/** 下载并解析一个章节文件。抽成接口，仓库测试里用 Fake 代替网络。 */
interface ChaptersRemoteDataSource {
    /** 章节是锦上添花：地址不对、断网、不是章节文件都返回空列表，不区分原因。 */
    suspend fun fetch(url: String): List<Chapter>
}

/**
 * OkHttp 实现。用异步请求而不是像 feed 那样在 IO 线程里同步等：换集时协程被取消，要能立刻放弃上一集的下载，
 * 否则新一集的章节要等旧请求超时（最长 30 秒）才开始取。
 */
class OkHttpChaptersRemoteDataSource @Inject constructor(
    private val client: OkHttpClient,
) : ChaptersRemoteDataSource {

    override suspend fun fetch(url: String): List<Chapter> {
        val httpUrl = url.toHttpUrlOrNull() ?: return emptyList()
        val call = client.newCall(Request.Builder().url(httpUrl).build())
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resume(emptyList())

                override fun onResponse(call: Call, response: Response) = continuation.resume(
                    try {
                        response.use {
                            // 只读前 1 MB：地址可能指向一个大文件。截断的 JSON 解析不了，得到空列表
                            if (it.isSuccessful) parseChaptersJson(it.peekBody(MAX_BYTES).string()) else emptyList()
                        }
                    } catch (_: IOException) {
                        emptyList()
                    },
                )
            })
        }
    }

    private companion object {
        const val MAX_BYTES = 1024L * 1024
    }
}