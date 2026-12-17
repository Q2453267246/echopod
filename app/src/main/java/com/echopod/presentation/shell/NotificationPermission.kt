package com.echopod.presentation.shell

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * 是否要弹出通知权限对话框。纯函数，JVM 单测直接测。
 *
 * - Android 12 及以下没有这个运行时权限；
 * - 已经授权不用问；
 * - 问过一次（不管同意还是拒绝）不再问：拒绝了照常播放，只是通知栏没有控制按钮，不反复打扰。
 */
internal fun shouldRequestNotificationPermission(sdkInt: Int, granted: Boolean, alreadyAsked: Boolean): Boolean =
    sdkInt >= Build.VERSION_CODES.TIRAMISU && !granted && !alreadyAsked

/**
 * 返回一个函数：第一次播放前调用，需要时弹出系统的通知权限对话框（Android 13+）。
 *
 * "问过没有"由调用方保存并传入（[alreadyAsked]、[onAsked]）：要跨进程记住，第 5 周接入时存到设置里
 * （`MainShellViewModel` 收到第一次播放时读写）。这里不自己存，避免界面层直接读写存储。
 *
 * 结果不用处理：拒绝也能播放。
 */
@Composable
fun rememberNotificationPermissionRequester(alreadyAsked: Boolean, onAsked: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val currentAlreadyAsked by rememberUpdatedState(alreadyAsked)
    val currentOnAsked by rememberUpdatedState(onAsked)
    return remember(context, launcher) {
        {
            val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (shouldRequestNotificationPermission(Build.VERSION.SDK_INT, granted, currentAlreadyAsked)) {
                currentOnAsked()
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
