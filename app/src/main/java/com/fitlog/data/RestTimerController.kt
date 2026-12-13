package com.fitlog.data

import com.fitlog.domain.model.RestState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 全局组间休息计时器：训练页开始，任何页面都能看到剩余时间并跳过。
 *
 * 只存状态，不跑协程；UI 每秒读一次剩余秒数，到 0 时由 UI 停止并震动。
 */
class RestTimerController {

    private val _state = MutableStateFlow(RestState())
    val state: StateFlow<RestState> = _state.asStateFlow()

    fun start(seconds: Int) {
        if (seconds <= 0) return
        val now = System.currentTimeMillis()
        _state.value = RestState(endAt = now + seconds * 1000L, totalSeconds = seconds)
    }

    fun extend(seconds: Int) {
        val current = _state.value
        if (!current.isRunning()) return
        _state.value = current.copy(
            endAt = current.endAt + seconds * 1000L,
            totalSeconds = current.totalSeconds + seconds
        )
    }

    fun stop() {
        if (_state.value.endAt != 0L) _state.value = RestState()
    }
}
