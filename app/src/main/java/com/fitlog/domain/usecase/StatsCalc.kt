package com.fitlog.domain.usecase

import com.fitlog.domain.model.SetDraft

/**
 * 统计与换算的纯函数，便于单元测试。
 *
 * 口径（与阶段一文档一致）：
 * - 训练量 = 所有有效组（已完成、非热身、重量>0、次数>0）的重量 × 次数之和；
 * - 计划里的目标组数绝不参与统计，统计只读取真实保存的训练记录；
 * - 1RM 用 Epley 估算，仅作参考展示。
 */
object StatsCalc {

    /** 单组训练量；无效输入返回 0。 */
    fun setVolume(weight: Double?, reps: Int?): Double {
        if (weight == null || reps == null) return 0.0
        return if (weight > 0 && reps > 0) weight * reps else 0.0
    }

    /** 一组草稿的训练量（草稿里换算，不查库）。 */
    fun draftVolume(set: SetDraft): Double =
        if (set.completed) setVolume(set.weightOrNull(), set.repsOrNull()) else 0.0

    /** Epley 估算 1RM。 */
    fun estimate1RM(weight: Double, reps: Int): Double =
        if (weight <= 0 || reps <= 0) 0.0 else weight * (1 + reps / 30.0)

    /** 重量显示：整数不带 .0。 */
    fun formatWeight(value: Double?): String {
        if (value == null) return "-"
        return if (value == Math.floor(value)) value.toInt().toString() else String.format("%.1f", value)
    }

    /** 训练量显示：超过 1000 加千分位。 */
    fun formatVolume(value: Double): String = "%,.0f".format(value)
}
