package com.echopod.data.playback.service

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 播放服务：用 [MediaController] 连接真实的 [PlaybackService]，和第 5 周界面的连接方式一样。
 *
 * [MediaController] 只能在创建它的线程（这里是主线程）上调用，所以所有操作都包在 [onMain] 里。
 * 音频是测试里现场生成的几秒静音 WAV，写到 cache 目录，仓库里不放音频文件。
 */
@RunWith(AndroidJUnit4::class)
class PlaybackServiceTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var controller: MediaController

    @Before
    fun connect() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        // buildAsync 在没有 Looper 的测试线程上调用时，回调和后续调用都在主线程
        controller = MediaController.Builder(context, token).buildAsync().get(10, TimeUnit.SECONDS)
    }

    @After
    fun release() {
        onMain {
            controller.stop()
            controller.release()
        }
    }

    @Test
    fun controllerConnects_toEmptyPlayer() {
        onMain {
            assertTrue(controller.isConnected)
            assertEquals(0, controller.mediaItemCount)
            assertEquals(Player.STATE_IDLE, controller.playbackState)
        }
    }

    @Test
    fun playAndPause_localWav() {
        val wav = writeSilentWav(File(context.cacheDir, "playback-test.wav"), seconds = 5)
        val playing = CountDownLatch(1)
        val paused = CountDownLatch(1)
        onMain {
            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) playing.countDown() else if (playing.count == 0L) paused.countDown()
                }
            })
            controller.setMediaItem(MediaItem.fromUri(Uri.fromFile(wav)))
            controller.prepare()
            controller.play()
        }

        assertTrue("没有开始播放", playing.await(10, TimeUnit.SECONDS))
        onMain { assertTrue(controller.isPlaying) }

        onMain { controller.pause() }

        assertTrue("没有暂停", paused.await(5, TimeUnit.SECONDS))
        onMain { assertFalse(controller.isPlaying) }
    }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    /** 8 kHz、单声道、16 位 PCM 的静音 WAV：44 字节文件头 + 全 0 采样。 */
    private fun writeSilentWav(file: File, seconds: Int): File {
        val sampleRate = 8_000
        val dataSize = sampleRate * 2 * seconds
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataSize); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)   // PCM、单声道
            putInt(sampleRate); putInt(sampleRate * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(dataSize)
        }
        file.outputStream().use {
            it.write(header.array())
            it.write(ByteArray(dataSize))
        }
        return file
    }
}
