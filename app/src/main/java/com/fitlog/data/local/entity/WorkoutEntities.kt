package com.fitlog.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一次力量训练。一条记录对应一天，[date] 用本地日期字符串（yyyy-MM-dd），
 * 避免 UTC 存储导致跨日错位；[startedAt]/[finishedAt] 保留精确时间。
 */
@Entity(
    tableName = "sessions",
    indices = [Index("date"), Index("sourcePlanId")]
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val note: String = "",
    /** 仅记录"从哪个计划开始"，计划删除后置空。 */
    val sourcePlanId: Long? = null,
    /** 计划名快照，计划删除后历史展示仍然正确。 */
    val sourcePlanName: String = ""
)

/**
 * 训练中的一个动作。[exerciseName] 必填快照：动作改名或删除后，历史仍显示当时的名字；
 * [exerciseId] 可空，动作被硬删除时置空，不影响这条记录。
 */
@Entity(
    tableName = "session_exercises",
    indices = [Index("sessionId"), Index("exerciseId")],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: String? = null,
    val exerciseName: String,
    val position: Int,
    val note: String = ""
)

/** 一个训练组：每组一行，独立可增删改。 */
@Entity(
    tableName = "session_sets",
    indices = [Index("workoutExerciseId")],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutExerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val setIndex: Int,
    val weight: Double? = null,
    val reps: Int? = null,
    /** 计时类动作（平板支撑等）的秒数，普通动作留空。 */
    val durationSec: Int? = null,
    val isWarmup: Boolean = false,
    val isCompleted: Boolean = true,
    val note: String = ""
)

/** 有氧记录：与力量记录完全独立，距离可空。 */
@Entity(
    tableName = "cardio_records",
    indices = [Index("date"), Index("type")]
)
data class CardioRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    /** run / incline / ride / elliptical / swim / other */
    val type: String,
    val durationSec: Int,
    val distanceKm: Double? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
