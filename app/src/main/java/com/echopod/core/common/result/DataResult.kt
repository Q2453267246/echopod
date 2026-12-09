package com.echopod.core.common.result

/**
 * 可能失败的数据操作的结果（网络请求、解析）。纯 Kotlin，domain 层可以直接用。
 *
 * 不用 `kotlin.Result`：它的失败是任意 `Throwable`，调用方要猜类型；这里失败只有 [DataError] 几种，`when` 能穷举。
 */
sealed interface DataResult<out T> {
    data class Success<T>(val data: T) : DataResult<T>
    data class Failure(val error: DataError) : DataResult<Nothing>
}

/** 数据层能报告的错误。页面按类型给出文案（`UiMessage`，周四），不显示异常信息。 */
sealed interface DataError {
    /** 断网、超时、DNS 失败等。 */
    data object Network : DataError

    /** 服务器返回非 2xx。 */
    data class Http(val code: Int) : DataError

    /** 拿到了内容，但不是 RSS（网页、格式错误、被截断）。 */
    data object NotAFeed : DataError

    /** 地址格式不对，无法发起请求。 */
    data object InvalidUrl : DataError
}