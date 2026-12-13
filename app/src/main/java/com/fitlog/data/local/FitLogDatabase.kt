package com.fitlog.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fitlog.data.local.dao.CardioDao
import com.fitlog.data.local.dao.ExerciseDao
import com.fitlog.data.local.dao.PlanDao
import com.fitlog.data.local.dao.WorkoutDao
import com.fitlog.data.local.entity.CardioRecordEntity
import com.fitlog.data.local.entity.ExerciseEntity
import com.fitlog.data.local.entity.PlanDayEntity
import com.fitlog.data.local.entity.PlanExerciseEntity
import com.fitlog.data.local.entity.TrainingPlanEntity
import com.fitlog.data.local.entity.WorkoutExerciseEntity
import com.fitlog.data.local.entity.WorkoutSessionEntity
import com.fitlog.data.local.entity.WorkoutSetEntity

/**
 * 本地数据库。所有业务数据都在这里，不依赖任何服务端。
 *
 * 升级规则见 docs/stage1-project-review.md §5.5：只允许增量 Migration，
 * 不允许 fallbackToDestructiveMigration（会丢用户训练记录）。
 */
@Database(
    entities = [
        ExerciseEntity::class,
        TrainingPlanEntity::class,
        PlanDayEntity::class,
        PlanExerciseEntity::class,
        WorkoutSessionEntity::class,
        WorkoutExerciseEntity::class,
        WorkoutSetEntity::class,
        CardioRecordEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class FitLogDatabase : RoomDatabase() {

    abstract fun exerciseDao(): ExerciseDao
    abstract fun planDao(): PlanDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun cardioDao(): CardioDao

    companion object {
        /** v1 → v2：周计划支持"有氧安排"（周几跑步/爬坡…），只加列，不动既有数据。 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plan_days ADD COLUMN cardioType TEXT")
                db.execSQL("ALTER TABLE plan_days ADD COLUMN cardioNote TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * v2 → v3：动作库精简为 501 条。真正的删除在 ExerciseSeeder 里做
         * （要按当前 assets 名单 + 计划引用过滤），这里只推进版本号，不动用户数据。
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 无结构变更
            }
        }

        @Volatile
        private var instance: FitLogDatabase? = null

        fun get(context: Context): FitLogDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                FitLogDatabase::class.java,
                "fitlog.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
                .also { instance = it }
        }
    }
}
