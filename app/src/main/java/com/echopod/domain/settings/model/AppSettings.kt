package com.echopod.domain.settings.model

/**
 * 用户设置。默认值来自设计稿 [13-设置.png]（跟随系统、1.0x、快进 30 秒 / 快退 15 秒、每 6 小时刷新等）。
 *
 * 本周只建好存取，设置页在第 8–9 周（阶段 12）。
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicCoverColor: Boolean = true,
    val defaultSpeed: Float = 1.0f,
    val skipForwardSeconds: Int = 30,
    val skipBackSeconds: Int = 15,
    val autoPlayNext: Boolean = true,
    val pauseOnHeadsetUnplug: Boolean = true,
    val wifiOnlyDownload: Boolean = true,
    val refreshIntervalHours: Int = 6,
    val autoDownloadNew: Boolean = false,
    val notificationPermissionAsked: Boolean = false
)

enum class ThemeMode { System, Light, Dark }