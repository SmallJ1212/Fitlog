package com.fitlog.domain.ai

/**
 * AI 教练接口（V1 只留位置，不做网络与模型调用）。
 *
 * 后期接入时的约定：实现类返回"建议文本"，由 UI 展示给用户确认后再改计划/重量；
 * 本接口不直接写数据库，保证用户始终是最后决定者。
 */
interface AiCoachService {

    /** 当前环境是否可用（V1 恒为 false）。 */
    val available: Boolean

    /** 根据训练历史摘要，建议下一次练什么。 */
    suspend fun suggestNextWorkout(contextSummary: String): String?

    /** 根据某动作最近几组（重量, 次数），建议下一次加多少重量/次数。 */
    suspend fun suggestProgression(exerciseName: String, recentSets: List<Pair<Double, Int>>): String?
}

/** V1 的空实现：不联网、不产生任何建议。 */
class NoopAiCoachService : AiCoachService {
    override val available: Boolean = false
    override suspend fun suggestNextWorkout(contextSummary: String): String? = null
    override suspend fun suggestProgression(
        exerciseName: String,
        recentSets: List<Pair<Double, Int>>
    ): String? = null
}
