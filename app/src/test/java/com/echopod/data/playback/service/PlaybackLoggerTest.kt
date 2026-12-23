package com.echopod.data.playback.service

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

/** 播放日志里失败原因的文字。监听器本身要真实的播放器，靠模拟器上看 logcat 验证。 */
class PlaybackLoggerTest {

    @Test
    fun causeChain_listsEveryCauseFromOuterToInner() {
        val error = IOException("source error", UnknownHostException("no host"))

        assertEquals("IOException: source error ← UnknownHostException: no host", causeChain(error))
    }

    @Test
    fun causeChain_stopsWhenCausesFormALoop() {
        val outer = IOException("outer")
        val inner = IOException("inner", outer)
        outer.initCause(inner)

        assertTrue(causeChain(outer).startsWith("IOException: outer ← IOException: inner"))
    }

    @Test
    fun errorHint_explainsCommonFailures_andFallsBackForUnknownCode() {
        assertTrue(playbackErrorHint(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS).contains("404"))
        assertTrue(playbackErrorHint(PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED).contains("http://"))
        assertEquals("未归类，看错误码和异常链", playbackErrorHint(-1))
    }
}
