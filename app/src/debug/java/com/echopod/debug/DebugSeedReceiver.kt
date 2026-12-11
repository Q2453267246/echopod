package com.echopod.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Debug 种子数据：没有网络时也能看到首页有内容。
 *
 * ```sh
 * # 写入样本节目
 * adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver
 * # 删掉每个已订阅节目最新的一集，之后下拉刷新可以看到"新单集"（第 4 周）
 * adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver --es command trim-latest
 * ```
 *
 * 写什么由 [DebugSeeder] 决定；这里只负责 [goAsync] 和切到 IO 线程。
 */
@AndroidEntryPoint
class DebugSeedReceiver : BroadcastReceiver() {

    @Inject lateinit var seeder: DebugSeeder

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.getStringExtra(EXTRA_COMMAND)) {
                    COMMAND_TRIM_LATEST -> Log.i(TAG, "已删除 ${seeder.trimLatest()} 个节目的最新一集")
                    else -> Log.i(TAG, "已写入 ${seeder.seed(context.assets)} 个样本节目")
                }
            } catch (e: Exception) {
                Log.e(TAG, "种子命令执行失败", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "DebugSeed"
        const val EXTRA_COMMAND = "command"
        const val COMMAND_TRIM_LATEST = "trim-latest"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
