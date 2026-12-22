package com.echopod.testing

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 写一个 8 kHz、单声道、16 位 PCM 的静音 WAV：44 字节文件头 + 全 0 采样。
 * 播放相关的设备测试共用，仓库里不放音频文件（第 4 周周五决定 8）。
 */
fun writeSilentWav(file: File, seconds: Int): File {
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
