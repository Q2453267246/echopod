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
 * adb shell am broadcast -n com.echopod/.debug.DebugSeedReceiver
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
                val count = seeder.seed(context.assets)
                Log.i(TAG, "已写入 $count 个样本节目")
            } catch (e: Exception) {
                Log.e(TAG, "种子数据写入失败", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "DebugSeed"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
