package com.fitlog

import android.app.Application
import android.content.Context
import com.fitlog.data.local.ExerciseSeeder
import com.fitlog.data.local.FitLogDatabase
import com.fitlog.data.repository.CardioRepository
import com.fitlog.data.repository.ExerciseRepository
import com.fitlog.data.repository.PlanRepository
import com.fitlog.data.repository.StatsRepository
import com.fitlog.data.repository.WorkoutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 手动装配依赖：V1 不引入 DI 框架，够用且少一层。 */
class AppContainer(context: Context) {
    val db: FitLogDatabase = FitLogDatabase.get(context)
    val exercises = ExerciseRepository(db.exerciseDao())
    val plans = PlanRepository(db)
    val workouts = WorkoutRepository(db)
    val cardio = CardioRepository(db.cardioDao())
    val stats = StatsRepository(db)
    val settings = com.fitlog.data.prefs.SettingsRepository(context.applicationContext)
    val importer = com.fitlog.data.local.DataImporter(db)
    val exporter = com.fitlog.data.local.DataExporter(db)
    /** 组间休息计时器：全局一份，切页面也能看到剩余时间。 */
    val restTimer = com.fitlog.data.RestTimerController()
    /** 训练草稿：退出页面不丢，进自由训练自动恢复。 */
    val draftStore = com.fitlog.data.local.WorkoutDraftStore(context.applicationContext)
    /** AI 教练：V1 只有空实现，后期替换成真实实现即可，UI 与数据层不用改。 */
    val aiCoach: com.fitlog.domain.ai.AiCoachService = com.fitlog.domain.ai.NoopAiCoachService()
}

class FitLogApp : Application() {

    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // 首次启动导入动作库（assets/exercises.json），失败不影响其它表。
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            ExerciseSeeder.seedIfNeeded(this@FitLogApp, container.db)
        }
    }
}
