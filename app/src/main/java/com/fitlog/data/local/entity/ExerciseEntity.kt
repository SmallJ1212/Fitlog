package com.fitlog.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 动作库条目。
 *
 * [id] 内置动作沿用 openGym catalogue 的稳定 id（如 "0032"），自定义动作用随机 id，
 * 保证历史记录引用不会因为自增主键重排而错位。
 */
@Entity(
    tableName = "exercises",
    indices = [Index("name"), Index("bodyPart"), Index("isCustom")]
)
data class ExerciseEntity(
    @PrimaryKey val id: String,
    /** 展示名，中文优先，缺失时回退英文名。 */
    val name: String,
    val nameEn: String,
    /** 身体部位：upper_legs / waist / back / shoulders / upper_arms / chest / full_body / lower_legs / lower_arms / cardio / neck */
    val bodyPart: String,
    val equipment: String,
    val category: String,
    val primaryMuscle: String = "",
    val isCustom: Boolean = false,
    /** 软删除：动作被"删除"后置 true，历史与计划引用保持不变。 */
    val isArchived: Boolean = false,
    val createdAt: Long = 0L
)
