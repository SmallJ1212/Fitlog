package com.fitlog.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 训练计划（模板）。计划与历史记录完全独立：历史只保存名称快照。 */
@Entity(tableName = "plans")
data class TrainingPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 一周七天的排课。固定 7 行，[dayOfWeek] 1..7（周一=1）。
 * 三种状态：力量计划（[planId] 非空）、有氧安排（[cardioType] 非空）、休息（两者都空）。
 */
@Entity(
    tableName = "plan_days",
    indices = [Index(value = ["dayOfWeek"], unique = true), Index("planId")],
    foreignKeys = [
        ForeignKey(
            entity = TrainingPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
data class PlanDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayOfWeek: Int,
    val planId: Long? = null,
    /** 有氧类型（run / incline / ride / elliptical / swim / other），与 planId 互斥。 */
    val cardioType: String? = null,
    /** 有氧安排说明，例如"轻松慢跑 20~30 分钟"。 */
    val cardioNote: String = ""
)

/** 计划内的动作槽位：顺序、组数、次数、参考重量、备注。 */
@Entity(
    tableName = "plan_exercises",
    indices = [Index(value = ["planId", "position"]), Index("exerciseId")],
    foreignKeys = [
        ForeignKey(
            entity = TrainingPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class PlanExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val exerciseId: String,
    val position: Int,
    val targetSets: Int = 3,
    val targetReps: Int = 10,
    val targetWeight: Double? = null,
    val note: String = ""
)
