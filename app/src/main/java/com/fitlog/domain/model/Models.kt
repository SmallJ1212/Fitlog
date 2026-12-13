package com.fitlog.domain.model

/** 一组草稿。重量/次数用字符串承载输入框内容，保存时统一解析，空值不会写成 0。 */
data class SetDraft(
    val weight: String = "",
    val reps: String = "",
    val duration: String = "",
    /** 新建训练默认未完成；用户做完一组打勾才开始组间休息。 */
    val completed: Boolean = false
) {
    fun weightOrNull(): Double? = weight.trim().toDoubleOrNull()
    fun repsOrNull(): Int? = reps.trim().toIntOrNull()
    fun durationOrNull(): Int? = duration.trim().toIntOrNull()

    /** 有效组：有次数，或有计时秒数（计时动作靠时长记录）。 */
    fun isValid(): Boolean = (repsOrNull() ?: 0) > 0 || (durationOrNull() ?: 0) > 0

    fun volume(): Double {
        val w = weightOrNull() ?: return 0.0
        val r = repsOrNull() ?: return 0.0
        return if (w > 0 && r > 0) w * r else 0.0
    }
}

/** 一次训练里的一个动作。 */
data class ExerciseDraft(
    val exerciseId: String?,
    val name: String,
    val note: String = "",
    val sets: List<SetDraft> = emptyList(),
    /** "上次 12月10日 · 25kg × 12 次 × 3 组"，仅用于提示，不参与保存。 */
    val lastSummary: String? = null
) {
    fun volume(): Double = sets.filter { it.completed }.sumOf { it.volume() }

    fun doneSets(): Int = sets.count { it.completed && it.isValid() }
}

/** 训练草稿：新建或编辑历史记录都用它。 */
data class WorkoutDraft(
    val sessionId: Long? = null,
    val date: String = "",
    val startedAt: Long = System.currentTimeMillis(),
    val note: String = "",
    val planId: Long? = null,
    val planName: String = "",
    val exercises: List<ExerciseDraft> = emptyList()
) {
    fun volume(): Double = exercises.sumOf { it.volume() }
    fun doneSets(): Int = exercises.sumOf { it.doneSets() }
    val isEditing: Boolean get() = sessionId != null
}

/** 首页"今天要练什么"。 */
data class TodayPlan(
    val dayOfWeek: Int,
    val planId: Long? = null,
    val planName: String = "",
    val exerciseCount: Int = 0,
    val cardioType: String? = null,
    val cardioNote: String = "",
    /** 有氧目标分钟数（从说明里解析，例如"爬坡 30 分钟"→30）。 */
    val cardioTargetMinutes: Int? = null
) {
    val isRest: Boolean get() = planId == null && cardioType == null
    val isCardio: Boolean get() = cardioType != null
}

/** 一周统计。 */
data class WeekStats(
    val strengthCount: Int = 0,
    val cardioCount: Int = 0,
    val cardioSeconds: Long = 0,
    val volume: Double = 0.0
) {
    val totalCount: Int get() = strengthCount + cardioCount
}

/** 有氧类型。 */
enum class CardioType(val key: String, val label: String) {
    RUN("run", "跑步"),
    INCLINE("incline", "爬坡"),
    RIDE("ride", "骑行"),
    ELLIPTICAL("elliptical", "椭圆机"),
    SWIM("swim", "游泳"),
    OTHER("other", "其他");

    companion object {
        fun of(key: String): CardioType = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

/** 动作库的身体部位（沿用 openGym 的分类键，便于导入与统计对齐）。 */
object BodyParts {
    const val CHEST = "chest"
    const val BACK = "back"
    const val SHOULDERS = "shoulders"
    const val UPPER_ARMS = "upper arms"
    const val LOWER_ARMS = "lower arms"
    const val UPPER_LEGS = "upper legs"
    const val LOWER_LEGS = "lower legs"
    const val WAIST = "waist"
    const val NECK = "neck"
    const val CARDIO = "cardio"
    const val FULL_BODY = "full body"

    val all = listOf(CHEST, BACK, SHOULDERS, UPPER_ARMS, LOWER_ARMS, UPPER_LEGS, LOWER_LEGS, WAIST, NECK, CARDIO, FULL_BODY)

    fun label(key: String): String = when (key) {
        CHEST -> "胸部"
        BACK -> "背部"
        SHOULDERS -> "肩部"
        UPPER_ARMS -> "上臂"
        LOWER_ARMS -> "小臂"
        UPPER_LEGS -> "大腿"
        LOWER_LEGS -> "小腿"
        WAIST -> "腰腹"
        NECK -> "颈部"
        CARDIO -> "有氧"
        FULL_BODY -> "全身"
        else -> key
    }
}
