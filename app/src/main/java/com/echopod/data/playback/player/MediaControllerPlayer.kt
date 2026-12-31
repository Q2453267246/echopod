package com.echopod.data.playback.player

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.echopod.data.playback.service.PLAYBACK_LOG_TAG
import com.echopod.data.playback.service.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 通过 [MediaController] 控制 [PlaybackService] 中的播放器，与通知栏和蓝牙设备共享播放会话。
 *
 * 首次执行播放命令时在主线程创建控制器，后续命令复用同一连接。
 * 连接断开后清空播放状态，下一条命令会重新发起连接。连接失败时当前命令无效，不抛异常，下一条命令再连。
 *
 * @param context 用于连接播放服务和获取主线程执行器的应用上下文。
 */
@Singleton
class MediaControllerPlayer @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PlayerController {

    /** 在主线程定时读取播放位置，生命周期独立于发起播放命令的协程。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlayerState())

    /** 最近一次发布的播放状态。仅订阅此流不会触发服务连接。 */
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** 缓存连接请求及其结果，让并发命令共享同一个控制器。 */
    private var controllerFuture: ListenableFuture<MediaController>? = null

    /** 当前的进度刷新任务，由 [updatePositionTicker] 根据实际播放状态启停。 */
    private var positionJob: Job? = null

    /** 每批播放器事件都触发一次状态同步，包括从通知栏或蓝牙设备发起的操作。 */
    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    /**
     * 替换当前单集并开始准备音频。方法返回时，音频可能仍在缓冲。
     *
     * @param media 要加载的单集，包含音频地址和通知栏展示所需的元数据。
     * @param startPositionMs 相对于单集开头的起始位置，单位为毫秒。
     * @param playWhenReady 为 true 时请求就绪后自动播放，为 false 时保持暂停。
     */
    override suspend fun setMedia(
        media: PlayerMedia,
        startPositionMs: Long,
        playWhenReady: Boolean
    ) =
        withController {
            setMediaItem(media.toMediaItem(), startPositionMs)
            prepare()
            this.playWhenReady = playWhenReady
        }

    override suspend fun loadIfEmpty(
        media: PlayerMedia,
        startPositionMs: Long
    ): Boolean =
        withContext(Dispatchers.Main.immediate) {
            val controller = controller() ?: return@withContext false
            if (controller.currentMediaItem != null) return@withContext false
            controller.setMediaItem(media.toMediaItem(), startPositionMs)
            publish(controller)
            true
        }


    /** 请求播放当前单集。播放器处于 [Player.STATE_IDLE] 时先调用 prepare() 准备音频。 */
    override suspend fun play() = withController {
        if (playbackState == Player.STATE_IDLE) prepare()
        play()
    }

    override suspend fun setSpeed(speed: Float) = withController {
        setPlaybackSpeed(speed)
        publish(this)
    }

    /** 暂停播放，保留当前单集和播放位置。 */
    override suspend fun pause() = withController { pause() }

    /**
     * 跳转后立即发布控制器报告的位置，让暂停时的进度条也能及时更新。
     *
     * 音频还没加载（冷启动恢复出来的单集、第一次加载就失败）时，播放器不开放"在当前单集内跳转"，
     * 普通的 seekTo 会被控制器直接丢掉；带序号的跳转不受限制，加载时会从新位置开始。
     * 加载失败停住、但用户仍想播放时，跳转顺便重新加载。
     *
     * @param positionMs 相对于单集开头的目标位置，单位为毫秒。
     */
    override suspend fun seekTo(positionMs: Long) = withController {
        if (isCurrentItemNotLoaded()) seekTo(currentMediaItemIndex, positionMs) else seekTo(positionMs)
        if (playWhenReady && playbackState == Player.STATE_IDLE) prepare()
        publish(this)
    }

    /**
     * 当前单集还没加载：空闲（没有 prepare 过，或者出错停住），或者正在加载、时间线里还只有占位。
     *
     * 只看占位不够：刚载入的十几毫秒里，控制器用的是自己临时拼的时间线，没有标成占位，但这时也还不能跳转。
     */
    private fun Player.isCurrentItemNotLoaded(): Boolean = !currentTimeline.isEmpty &&
        (playbackState == Player.STATE_IDLE ||
            currentTimeline.getWindow(currentMediaItemIndex, Timeline.Window()).isPlaceholder)

    /**
     * 断开连接（主线程调用）。App 里不调用（单例活到进程结束）；设备测试结束时调用，
     * 让服务在没有控制器、也没在播放时自己停掉，不影响后面的测试。
     */
    @VisibleForTesting
    fun release() {
        positionJob?.cancel()
        controllerFuture?.let(MediaController::releaseFuture)
        controllerFuture = null
        _state.value = PlayerState()
    }

    /** 切到主线程，等待控制器连接成功后，以该控制器为接收者执行 [block]；连不上时不执行。 */
    private suspend fun withController(block: MediaController.() -> Unit) =
        withContext<Unit>(Dispatchers.Main.immediate) { controller()?.block() }

    /**
     * 主线程调用。连接中再次调用会等同一个 future，不会重复连接。
     * 连接失败返回 null（原因由 [connect] 记日志），并丢掉失败的 future，下次调用重新连接：
     * 失败时没有 onDisconnected 回调，不丢掉的话之后每次都拿到同一个失败结果。
     */
    private suspend fun controller(): MediaController? {
        val future = controllerFuture ?: connect().also { controllerFuture = it }
        return try {
            future.await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 等待期间别处可能已经重新连接，只丢掉自己等的这一个
            if (controllerFuture === future) controllerFuture = null
            null
        }
    }

    /**
     * 异步连接 [PlaybackService] 的媒体会话。
     *
     * 连接成功后先注册监听器，再主动读取一次状态，以便立即同步服务中已有的播放内容。
     * 收到断开回调时，清除连接缓存、停止进度刷新并重置 [state]。
     *
     * @return 本次连接请求，成功后可从中取得 [MediaController]。
     */
    private fun connect(): ListenableFuture<MediaController> {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    Log.w(PLAYBACK_LOG_TAG, "与播放服务的连接断开")
                    controllerFuture = null
                    positionJob?.cancel()
                    _state.value = PlayerState()
                }
            })
            .buildAsync()
        future.addListener(
            {
                val controller = runCatching { future.get() }
                    .onFailure { Log.e(PLAYBACK_LOG_TAG, "播放失败：连不上播放服务", it) }
                    .getOrNull() ?: return@addListener
                Log.i(PLAYBACK_LOG_TAG, "已连接播放服务")
                controller.addListener(playerListener)
                publish(controller)
            },
            ContextCompat.getMainExecutor(context),
        )
        return future
    }

    /**
     * 将 [player] 的当前状态同步到 [state]，并检查是否需要定时刷新进度。
     *
     * 没有当前单集时恢复默认状态。播放位置最小为 0 毫秒，播放器尚未提供有效时长时
     * 使用 RSS 中的单集时长。缓冲期间播放请求仍可能有效，因此分别记录播放意图
     * [PlayerState.playWhenReady] 和实际播放状态 [PlayerState.isPlaying]。
     */
    private fun publish(player: Player) {
        val item = player.currentMediaItem
        _state.value = if (item == null) {
            PlayerState()
        } else {
            val media = item.toPlayerMedia()
            PlayerState(
                media = media,
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
                    ?: media.durationMs,
                speed = player.playbackParameters.speed,
                playWhenReady = player.playWhenReady,
                isPlaying = player.isPlaying,
                isEnded = player.playbackState == Player.STATE_ENDED,
            )
        }
        updatePositionTicker(player)
    }

    /**
     * 播放位置自然推进时不会持续触发播放器事件，因此播放期间每隔 [POSITION_UPDATE_MS]
     * 毫秒调用一次 [publish]。已有任务运行时直接复用，暂停、缓冲或播放结束时取消任务。
     */
    private fun updatePositionTicker(player: Player) {
        if (player.isPlaying) {
            if (positionJob?.isActive == true) return
            positionJob = scope.launch {
                while (isActive) {
                    delay(POSITION_UPDATE_MS)
                    publish(player)
                }
            }
        } else {
            positionJob?.cancel()
            positionJob = null
        }
    }

    /**
     * 已完成时直接读取结果，否则挂起当前协程，等待主线程回调传回结果或异常。
     * 取消等待的协程不会取消共享的连接请求，其他调用方仍可继续等待。
     */
    private suspend fun <T> ListenableFuture<T>.await(): T =
        if (isDone) get() else suspendCancellableCoroutine { cont ->
            addListener(
                { cont.resumeWith(runCatching { get() }) },
                ContextCompat.getMainExecutor(context),
            )
        }

    private companion object {
        /** 位置刷新间隔：迷你播放器的进度线、全屏播放器的时间每秒走一格。 */
        const val POSITION_UPDATE_MS = 1_000L
    }
}
