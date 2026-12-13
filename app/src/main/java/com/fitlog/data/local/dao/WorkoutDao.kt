package com.fitlog.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.fitlog.data.local.entity.WorkoutExerciseEntity
import com.fitlog.data.local.entity.WorkoutSessionEntity
import com.fitlog.data.local.entity.WorkoutSetEntity
import kotlinx.coroutines.flow.Flow

/** 单动作历史曲线上的一个点：某天的最大重量。 */
data class ExercisePointEntity(
    val date: String,
    val weight: Double?
)

/** 有训练记录的动作（用于统计页挑选动作）。 */
data class TrainedExercise(
    val id: String,
    val name: String
)

/** 某动作最近一次的概要（训练页"上次：25kg × 12 次 × 3 组"）。 */
data class LastExerciseEntry(
    val date: String,
    val topWeight: Double?,
    val reps: Int?,
    val setCount: Int
)

/** 某个身体部位在时间范围内的训练量。 */
data class BodyPartVolume(
    val bodyPart: String,
    val volume: Double
)

/** 一条训练记录里出现过的动作（历史页按动作筛选用）。 */
data class SessionExerciseRef(
    val sessionId: Long,
    val exerciseId: String?,
    val exerciseName: String
)

@Dao
interface WorkoutDao {

    @Insert
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun session(id: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeSession(id: Long): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM sessions ORDER BY date DESC, startedAt DESC LIMIT 300")
    fun observeSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY date, startedAt")
    suspend fun allSessions(): List<WorkoutSessionEntity>

    @Query("SELECT sessionId, exerciseId, exerciseName FROM session_exercises")
    fun observeAllSessionExercises(): Flow<List<SessionExerciseRef>>

    @Query("SELECT * FROM sessions ORDER BY date DESC, startedAt DESC LIMIT 1")
    fun observeLastSession(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM sessions WHERE date = :date")
    suspend fun sessionsOn(date: String): List<WorkoutSessionEntity>

    @Query("SELECT COUNT(*) FROM sessions WHERE date = :date")
    fun observeCountOn(date: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM sessions WHERE date = :date")
    suspend fun countOn(date: String): Int

    @Query("SELECT COUNT(*) FROM sessions WHERE date BETWEEN :from AND :to")
    suspend fun countBetween(from: String, to: String): Int

    @Insert
    suspend fun insertExercise(item: WorkoutExerciseEntity): Long

    @Insert
    suspend fun insertSets(items: List<WorkoutSetEntity>)

    @Query("DELETE FROM session_exercises WHERE sessionId = :sessionId")
    suspend fun deleteExercises(sessionId: Long)

    @Query("SELECT * FROM session_exercises WHERE sessionId = :sessionId ORDER BY position")
    suspend fun exercises(sessionId: Long): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM session_exercises WHERE sessionId = :sessionId ORDER BY position")
    fun observeExercises(sessionId: Long): Flow<List<WorkoutExerciseEntity>>

    @Query(
        """SELECT s.* FROM session_sets s
           JOIN session_exercises e ON s.workoutExerciseId = e.id
           WHERE e.sessionId = :sessionId
           ORDER BY s.workoutExerciseId, s.setIndex"""
    )
    suspend fun setsOf(sessionId: Long): List<WorkoutSetEntity>

    /** 力量训练量：所有有效组（已完成、非热身、重量与次数都大于 0）的重量 × 次数之和。 */
    @Query(
        """SELECT IFNULL(SUM(s.weight * s.reps), 0) FROM session_sets s
           JOIN session_exercises e ON s.workoutExerciseId = e.id
           JOIN sessions w ON e.sessionId = w.id
           WHERE s.isCompleted = 1 AND s.isWarmup = 0
             AND s.weight IS NOT NULL AND s.reps IS NOT NULL
             AND s.weight > 0 AND s.reps > 0
             AND w.date BETWEEN :from AND :to"""
    )
    suspend fun volumeBetween(from: String, to: String): Double

    /** 该动作历史上单次训练的最大已完成重量（用于预填下一次重量）。 */
    @Query(
        """SELECT MAX(s.weight) FROM session_sets s
           JOIN session_exercises e ON s.workoutExerciseId = e.id
           WHERE e.exerciseId = :exerciseId AND s.isCompleted = 1 AND s.isWarmup = 0
             AND s.weight IS NOT NULL"""
    )
    suspend fun bestWeight(exerciseId: String): Double?

    /** 单动作历史：每次训练的最大重量，按日期升序。 */
    @Query(
        """SELECT w.date AS date, MAX(s.weight) AS weight FROM session_sets s
           JOIN session_exercises e ON s.workoutExerciseId = e.id
           JOIN sessions w ON e.sessionId = w.id
           WHERE e.exerciseId = :exerciseId AND s.isCompleted = 1 AND s.isWarmup = 0
             AND s.weight IS NOT NULL
           GROUP BY w.date ORDER BY w.date"""
    )
    fun observeExerciseHistory(exerciseId: String): Flow<List<ExercisePointEntity>>

    /** 历史记录里引用到的动作 id（精简动作库时必须保留，否则统计曲线会断）。 */
    @Query("SELECT DISTINCT exerciseId FROM session_exercises WHERE exerciseId IS NOT NULL")
    suspend fun referencedExerciseIds(): List<String>

    /** 该动作最近一次训练的最大重量 / 最大次数 / 组数。 */
    @Query(
        """SELECT w.date AS date, MAX(s.weight) AS topWeight, MAX(s.reps) AS reps, COUNT(*) AS setCount
           FROM session_sets s
           JOIN session_exercises e ON s.workoutExerciseId = e.id
           JOIN sessions w ON e.sessionId = w.id
           WHERE e.exerciseId = :exerciseId AND s.isCompleted = 1 AND s.isWarmup = 0
             AND s.reps IS NOT NULL
           GROUP BY w.id
           ORDER BY w.date DESC
           LIMIT 1"""
    )
    suspend fun lastEntry(exerciseId: String): LastExerciseEntry?

    /** 按身体部位统计训练量（走 exercises.bodyPart；动作已删除的归到 unknown）。 */
    @Query(
        """SELECT IFNULL(e.bodyPart, 'unknown') AS bodyPart, IFNULL(SUM(s.weight * s.reps), 0) AS volume
           FROM session_sets s
           JOIN session_exercises se ON s.workoutExerciseId = se.id
           JOIN sessions w ON se.sessionId = w.id
           LEFT JOIN exercises e ON se.exerciseId = e.id
           WHERE s.isCompleted = 1 AND s.isWarmup = 0
             AND s.weight IS NOT NULL AND s.reps IS NOT NULL
             AND s.weight > 0 AND s.reps > 0
             AND w.date BETWEEN :from AND :to
           GROUP BY IFNULL(e.bodyPart, 'unknown')
           ORDER BY volume DESC"""
    )
    suspend fun volumeByBodyPart(from: String, to: String): List<BodyPartVolume>

    /** 有记录的动作列表（按名称排序）。 */
    @Query(
        """SELECT e.exerciseId AS id, MAX(e.exerciseName) AS name FROM session_exercises e
           WHERE e.exerciseId IS NOT NULL
           GROUP BY e.exerciseId ORDER BY name"""
    )
    fun observeTrainedExercises(): Flow<List<TrainedExercise>>
}
