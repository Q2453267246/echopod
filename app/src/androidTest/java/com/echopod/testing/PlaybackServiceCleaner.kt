package com.echopod.testing

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.platform.app.InstrumentationRegistry
import com.echopod.data.playback.service.PlaybackService
import java.util.concurrent.TimeUnit

/**
 * 把播放服务里的内容清空：停止并移除所有单集，再断开。
 *
 * 播放服务在整个测试进程里只有一个，`release()` 只是断开连接，服务里的单集还在；
 * 不清空的话，后面期待"空播放器"的测试（PlaybackServiceTest）会因为测试顺序而失败。
 */
fun clearPlaybackService(context: Context) {
    val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    val controller = MediaController.Builder(context, token).buildAsync().get(10, TimeUnit.SECONDS)
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
        controller.stop()
        controller.clearMediaItems()
        controller.release()
    }
}
