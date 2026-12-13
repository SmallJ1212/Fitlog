package com.fitlog.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fitlog.data.local.entity.PlanDayEntity
import com.fitlog.data.local.entity.PlanExerciseEntity
import com.fitlog.data.local.entity.TrainingPlanEntity
import kotlinx.coroutines.flow.Flow

/** 计划槽位 + 动作显示名（LEFT JOIN，动作被隐藏时仍能显示快照 id）。 */
data class PlanExerciseWithName(
    val id: Long,
    val exerciseId: String,
    val name: String,
    val targetSets: Int,
    val targetReps: Int,
    val targetWeight: Double?
)

@Dao
interface PlanDao {

    @Query(
        """SELECT pe.id AS id, pe.exerciseId AS exerciseId, IFNULL(e.name, pe.exerciseId) AS name,
                  pe.targetSets AS targetSets, pe.targetReps AS targetReps, pe.targetWeight AS targetWeight
           FROM plan_exercises pe LEFT JOIN exercises e ON e.id = pe.exerciseId
           WHERE pe.planId = :planId ORDER BY pe.position"""
    )
    fun observePlanExercisesWithName(planId: Long): Flow<List<PlanExerciseWithName>>

    @Query("SELECT * FROM plans ORDER BY name")
    fun observePlans(): Flow<List<TrainingPlanEntity>>

    @Query("SELECT * FROM plans ORDER BY name")
    suspend fun allPlans(): List<TrainingPlanEntity>

    /** 计划里引用到的动作 id（精简动作库时必须保留）。 */
    @Query("SELECT DISTINCT exerciseId FROM plan_exercises")
    suspend fun referencedExerciseIds(): List<String>

    @Query("SELECT * FROM plans WHERE id = :id")
    suspend fun plan(id: Long): TrainingPlanEntity?

    @Query("SELECT * FROM plans WHERE name = :name LIMIT 1")
    suspend fun planByName(name: String): TrainingPlanEntity?

    @Insert
    suspend fun insertPlan(plan: TrainingPlanEntity): Long

    @Update
    suspend fun updatePlan(plan: TrainingPlanEntity)

    @Query("DELETE FROM plans WHERE id = :id")
    suspend fun deletePlan(id: Long)

    @Query("SELECT * FROM plan_days ORDER BY dayOfWeek")
    fun observeDays(): Flow<List<PlanDayEntity>>

    @Query("SELECT * FROM plan_days WHERE dayOfWeek = :day")
    suspend fun day(day: Int): PlanDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDay(planDay: PlanDayEntity)

    /** 设置某天的安排：力量计划 / 有氧 / 休息（全空）。 */
    @Query("UPDATE plan_days SET planId = :planId, cardioType = :cardioType, cardioNote = :cardioNote WHERE dayOfWeek = :day")
    suspend fun setDay(day: Int, planId: Long?, cardioType: String?, cardioNote: String)

    @Query("SELECT * FROM plan_exercises WHERE planId = :planId ORDER BY position")
    fun observePlanExercises(planId: Long): Flow<List<PlanExerciseEntity>>

    @Query("SELECT * FROM plan_exercises WHERE planId = :planId ORDER BY position")
    suspend fun planExercises(planId: Long): List<PlanExerciseEntity>

    @Insert
    suspend fun insertPlanExercise(item: PlanExerciseEntity): Long

    @Update
    suspend fun updatePlanExercise(item: PlanExerciseEntity)

    @Query("DELETE FROM plan_exercises WHERE id = :id")
    suspend fun deletePlanExercise(id: Long)

    @Query("DELETE FROM plan_exercises WHERE planId = :planId")
    suspend fun deletePlanExercises(planId: Long)

    @Query("UPDATE plan_exercises SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)
}
