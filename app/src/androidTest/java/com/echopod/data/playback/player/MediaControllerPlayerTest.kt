package com.echopod.data.playback.player

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.testing.clearPlaybackService
import com.echopod.testing.writeSilentWav
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 真实的 [MediaControllerPlayer] 连真实的 PlaybackService：仓库在 App 里就是这样用它的。
 *
 * 用 `runBlocking` 而不是 `runTest`：要等真实的播放器回调（主线程），不能用虚拟时间。
 */
@RunWith(AndroidJUnit4::class)
class MediaControllerPlayerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val player = MediaControllerPlayer(context)
    private val media = PlayerMedia(
        episodeId = "e1",
        podcastId = "p1",
        title = "静音测试",
        podcastTitle = "测试电台",
        artworkUrl = null,
        audioUrl = Uri.fromFile(writeSilentWav(File(context.cacheDir, "player-test.wav"), seconds = 5)).toString(),
        durationMs = 0,
        episodeNumber = 87,
    )

    /** 断开并清空服务：服务在测试进程里只有一个，留着单集会影响后面的测试。 */
    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { player.release() }
        clearPlaybackService(context)
    }

    @Test
    fun setMedia_playsAndPublishesMetadataAndDuration() = runBlocking {
        player.setMedia(media, startPositionMs = 0, playWhenReady = true)

        val playing = withTimeout(10_000) { player.state.first { it.isPlaying } }
        assertEquals("e1", playing.media?.episodeId)
        assertEquals("p1", playing.media?.podcastId)      // extras 经过会话传回来了
        assertEquals(87, playing.media?.episodeNumber)
        assertEquals("测试电台", playing.media?.podcastTitle)
        assertEquals(5_000L, playing.durationMs)            // 播放器读到的真实时长，而不是 RSS 的 0
    }

    @Test
    fun pauseAndSeek_whilePaused_updateStateImmediately() = runBlocking {
        player.setMedia(media, startPositionMs = 0, playWhenReady = true)
        withTimeout(10_000) { player.state.first { it.isPlaying } }

        player.pause()
        val paused = withTimeout(5_000) { player.state.first { !it.playWhenReady } }
        assertFalse(paused.isPlaying)

        player.seekTo(3_000)
        assertTrue(player.state.value.positionMs >= 3_000)
    }

    /** 第一次绑定服务失败（系统拒绝等）：这次操作无效但不抛异常，下一次操作重新连接。 */
    @Test
    fun connectFailure_isIgnored_andNextCallReconnects() = runBlocking<Unit> {
        var rejected: ServiceConnection? = null
        val flaky = object : ContextWrapper(context) {
            override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean =
                if (rejected == null) false.also { rejected = conn } else super.bindService(service, conn, flags)

            // 真实系统里绑定失败的连接也能解绑；这里它没有登记过，直接忽略
            override fun unbindService(conn: ServiceConnection) {
                if (conn !== rejected) super.unbindService(conn)
            }
        }
        val player = MediaControllerPlayer(flaky)
        try {
            assertFalse(withTimeout(10_000) { player.loadIfEmpty(media, 0) })
            player.setMedia(media, startPositionMs = 0, playWhenReady = true)
            withTimeout(10_000) { player.state.first { it.isPlaying } }
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { player.release() }
        }
    }
}
