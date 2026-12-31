package com.echopod.data.playback.player

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.data.playback.service.PlaybackService
import com.echopod.testing.clearPlaybackService
import com.echopod.testing.writeSilentWav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.TimeUnit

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

    /** 冷启动恢复出来的单集还没加载音频：这时跳转也要生效，之后从新位置开始播。 */
    @Test
    fun seekBeforeLoaded_startsFromNewPosition() = runBlocking<Unit> {
        player.loadIfEmpty(media, startPositionMs = 1_000)

        player.seekTo(3_000)
        assertEquals(3_000L, player.state.value.positionMs)

        player.play()
        val playing = withTimeout(10_000) { player.state.first { it.isPlaying } }
        assertTrue("实际位置 ${playing.positionMs}", playing.positionMs >= 3_000)
    }

    /** 加载失败停住后点别的位置：重新加载，而不是停在原地。 */
    @Test
    fun seekAfterLoadFailure_loadsAgain() = runBlocking<Unit> {
        val file = File(context.cacheDir, "player-missing.wav").apply { delete() }
        player.setMedia(
            media.copy(audioUrl = Uri.fromFile(file).toString()),
            startPositionMs = 0,
            playWhenReady = true,
        )
        awaitLoadFailure()

        writeSilentWav(file, seconds = 5)
        player.seekTo(3_000)

        val playing = withTimeout(10_000) { player.state.first { it.isPlaying } }
        assertTrue("实际位置 ${playing.positionMs}", playing.positionMs >= 3_000)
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

    /** 仓库这一侧不公开出错状态，另连一个控制器看服务里的播放器是否已经因为错误停住。 */
    private suspend fun awaitLoadFailure() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val observer = MediaController.Builder(context, token).buildAsync().get(10, TimeUnit.SECONDS)
        try {
            withTimeout(10_000) {
                withContext(Dispatchers.Main) { while (observer.playerError == null) delay(50) }
            }
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { observer.release() }
        }
    }
}
