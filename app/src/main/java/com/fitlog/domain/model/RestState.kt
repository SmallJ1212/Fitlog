package com.fitlog.domain.model

/**
 * 组间休息计时状态（应用级单例，见 AppContainer.restTimer）。
 *
 * 用"结束时间戳"而不是剩余秒数：切页面、重组、息屏回来都能算对，
 * 也不会因为协程被取消而停在半路。
 */
data class RestState(
    val endAt: Long = 0L,
    val totalSeconds: Int = 0
) {
    fun isRunning(now: Long = System.currentTimeMillis()): Boolean = endAt > now

    fun remainingSeconds(now: Long = System.currentTimeMillis()): Int =
        ((endAt - now) / 1000L).toInt().coerceAtLeast(0)
}
