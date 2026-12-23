package com.echopod.data.podcast

private const val HTTP_PREFIX = "http://"

/**
 * `http://` → `https://`，其他地址原样返回。
 *
 * 一些 feed 里的音频、封面仍写着 `http://`，而 Android 9 起系统默认禁止明文流量，直接请求会失败；
 * App 不开明文 HTTP（见第 3 周计划设计决定 7），所以和 feed 地址一样统一改用 https。
 * 服务器不支持 https 时仍会失败，原因看 `EchoPodPlayer` 日志。
 */
internal fun String.withHttps(): String =
    if (startsWith(HTTP_PREFIX, ignoreCase = true)) "https://" + substring(HTTP_PREFIX.length) else this
