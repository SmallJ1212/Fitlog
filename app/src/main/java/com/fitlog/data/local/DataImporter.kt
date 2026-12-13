package com.fitlog.data.local

import android.util.Log
import androidx.room.withTransaction
import com.fitlog.data.local.dao.PlanDao
import com.fitlog.data.local.entity.CardioRecordEntity
import com.fitlog.data.local.entity.ExerciseEntity
import com.fitlog.data.local.entity.PlanDayEntity
import com.fitlog.data.local.entity.PlanExerciseEntity
import com.fitlog.data.local.entity.TrainingPlanEntity
import com.fitlog.data.local.entity.WorkoutExerciseEntity
import com.fitlog.data.local.entity.WorkoutSessionEntity
import com.fitlog.data.local.entity.WorkoutSetEntity
import org.json.JSONObject
import java.util.UUID

data class ImportResult(
    val plans: Int = 0,
    val planExercises: Int = 0,
    val weekDays: Int = 0,
    val sessions: Int = 0,
    val sets: Int = 0,
    val cardio: Int = 0,
    val customExercises: Int = 0,
    val skippedSessions: Int = 0
)

/**
 * JSON 导入：把外部记录（例如之前手写的训练日志）并进本地库。
 *
 * 设计取舍：
 * - 动作按名称精确匹配动作库，匹配不到就先建一条"自定义动作"，这样历史与计划都不会出现悬空引用；
 * - 历史记录保存动作名快照，之后改名/删除动作都不影响；
 * - 整个导入在一个事务里完成，失败不会留下半份数据；
 * - 同名计划已存在则复用，不重复创建。
 *
 * JSON 结构见 docs/import-format.md。
 */
class DataImporter(private val db: FitLogDatabase) {

    suspend fun importJson(text: String, plateKg: Double = 5.0): ImportResult = db.withTransaction {
        val root = JSONObject(text)
        var plans = 0
        var planExercises = 0
        var weekDays = 0
        var sessions = 0
        var sets = 0
        var cardio = 0
        var customExercises = 0
        var skippedSessions = 0
        // 同一天已有记录时：默认跳过；JSON 里 replaceSameDate=true 则覆盖当天（导入迁移用）。
        val replaceSameDate = root.optBoolean("replaceSameDate", false)

        val planIdByName = HashMap<String, Long>()
        val planDao = db.planDao()

        // 0) 自定义动作（导出文件里带的，先建好，后面按名称就能匹配上）
        root.optJSONArray("customExercises")?.let { array ->
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optString("id").ifBlank { "custom-${UUID.randomUUID()}" }
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue
                // 用 Upsert（UPDATE 语义），避免 REPLACE 先删行触发历史记录的外键约束
                db.exerciseDao().upsertAll(
                    listOf(
                        ExerciseEntity(
                            id = id,
                            name = name,
                            nameEn = name,
                            bodyPart = obj.optString("bodyPart").ifBlank { "full body" },
                            equipment = obj.optString("equipment").ifBlank { "dumbbell" },
                            category = obj.optString("category").ifBlank { "strength" },
                            isCustom = true,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                )
                customExercises++
            }
        }
        

        // 1) 计划
        root.optJSONArray("plans")?.let { array ->
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue
                val existing = planDao.planByName(name)
                if (existing != null) {
                    // 已存在同名计划：不重复建计划，也不重复追加动作。
                    planIdByName[name] = existing.id
                    continue
                }
                plans++
                val planId = planDao.insertPlan(
                    TrainingPlanEntity(name = name, note = obj.optString("note"))
                )
                planIdByName[name] = planId

                val exercises = obj.optJSONArray("exercises") ?: continue
                val startPosition = planDao.planExercises(planId).size
                for (j in 0 until exercises.length()) {
                    val slot = exercises.getJSONObject(j)
                    val slotName = slot.optString("exerciseName").ifBlank { slot.optString("name") }
                    if (slotName.isBlank()) continue
                    val resolved = resolveExercise(slotName, replace = false)
                    if (resolved.created) customExercises++
                    planDao.insertPlanExercise(
                        PlanExerciseEntity(
                            planId = planId,
                            exerciseId = resolved.id,
                            position = startPosition + j,
                            targetSets = slot.optInt("sets", 3).coerceIn(1, 20),
                            targetReps = slot.optInt("reps", 10).coerceIn(1, 100),
                            targetWeight = slot.optDoubleOrNull("weight"),
                            note = slot.optString("note")
                        )
                    )
                    planExercises++
                }
            }
        }

        // 2) 周安排
        root.optJSONArray("week")?.let { array ->
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val day = obj.optInt("dayOfWeek", 0)
                if (day !in 1..7) continue
                val planName = obj.optString("planName")
                val cardioType = obj.optString("cardioType").ifBlank { null }
                if (planName.isNotBlank()) {
                    val planId = planIdByName[planName] ?: planDao.planByName(planName)?.id
                    if (planId != null) {
                        putDay(planDao, day, planId, null, "")
                        weekDays++
                        continue
                    }
                }
                if (cardioType != null) {
                    putDay(planDao, day, null, cardioType, obj.optString("cardioNote"))
                } else {
                    putDay(planDao, day, null, null, "")
                }
                weekDays++
            }
        }

        // 3) 力量训练记录
        root.optJSONArray("sessions")?.let { array ->
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val date = obj.optString("date")
                if (date.isBlank()) continue
                val existing = db.workoutDao().sessionsOn(date)
                if (existing.isNotEmpty()) {
                    if (!replaceSameDate) {
                        skippedSessions++
                        continue
                    }
                    existing.forEach { db.workoutDao().deleteSession(it.id) }
                }
                val sessionId = db.workoutDao().insertSession(
                    WorkoutSessionEntity(
                        date = date,
                        startedAt = 0L,
                        finishedAt = 0L,
                        note = obj.optString("note"),
                        sourcePlanName = obj.optString("planName")
                    )
                )
                sessions++

                val exercises = obj.optJSONArray("exercises") ?: obj.optJSONArray("items") ?: continue
                for (j in 0 until exercises.length()) {
                    val entry = exercises.getJSONObject(j)
                    val name = entry.optString("exerciseName").ifBlank { entry.optString("name") }
                    if (name.isBlank()) continue
                    val resolved = resolveExercise(name, replace = false)
                    if (resolved.created) customExercises++
                    val rowId = db.workoutDao().insertExercise(
                        WorkoutExerciseEntity(
                            sessionId = sessionId,
                            exerciseId = resolved.id,
                            exerciseName = name,
                            position = j,
                            note = entry.optString("note")
                        )
                    )
                    val setArray = entry.optJSONArray("sets") ?: continue
                    val rows = ArrayList<WorkoutSetEntity>()
                    for (k in 0 until setArray.length()) {
                        val set = setArray.getJSONObject(k)
                        val reps = set.optIntOrNull("reps")
                        val noteText = set.optString("note").ifBlank { entry.optString("note") }
                        // 有 kg 就用 kg；只有"配重块 N 块"时按设置里的单片重量折算。
                        val weight = set.optDoubleOrNull("weight") ?: blockWeight(noteText, plateKg)
                        val duration = set.optIntOrNull("durationSec")
                        if ((reps ?: 0) <= 0 && (duration ?: 0) <= 0) continue
                        rows.add(
                            WorkoutSetEntity(
                                workoutExerciseId = rowId,
                                setIndex = k,
                                weight = weight,
                                reps = reps,
                                durationSec = duration,
                                isWarmup = set.optBoolean("warmup", false),
                                isCompleted = set.optBoolean("completed", true),
                                note = noteText
                            )
                        )
                    }
                    if (rows.isNotEmpty()) {
                        db.workoutDao().insertSets(rows)
                        sets += rows.size
                    }
                }
            }
        }

        // 4) 有氧记录
        root.optJSONArray("cardio")?.let { array ->
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val date = obj.optString("date")
                val minutes = obj.optInt("minutes", 0)
                if (date.isBlank() || minutes <= 0) continue
                db.cardioDao().insert(
                    CardioRecordEntity(
                        date = date,
                        type = obj.optString("type").ifBlank { "other" },
                        durationSec = minutes * 60,
                        distanceKm = obj.optDoubleOrNull("distanceKm"),
                        note = obj.optString("note")
                    )
                )
                cardio++
            }
        }

        ImportResult(
            plans = plans,
            planExercises = planExercises,
            weekDays = weekDays,
            sessions = sessions,
            sets = sets,
            cardio = cardio,
            customExercises = customExercises,
            skippedSessions = skippedSessions
        )
    }

    private data class Resolved(val id: String, val created: Boolean)

    /** 精确匹配 → 模糊匹配 → 新建自定义动作。 */
    private suspend fun resolveExercise(name: String, replace: Boolean): Resolved {
        val dao = db.exerciseDao()
        dao.byName(name)?.let { return Resolved(it.id, false) }
        val trimmed = name.trim()
        dao.byNameLike(trimmed)?.let { return Resolved(it.id, false) }
        val id = "custom-${UUID.randomUUID()}"
        dao.upsert(
            ExerciseEntity(
                id = id,
                name = trimmed,
                nameEn = trimmed,
                bodyPart = "full body",
                equipment = "导入",
                category = "strength",
                isCustom = true,
                createdAt = System.currentTimeMillis()
            )
        )
        Log.i("DataImporter", "created custom exercise: $trimmed")
        return Resolved(id, true)
    }
}

/** 周安排写入：行不存在则插入，存在则更新（三种状态统一走这里）。 */
private suspend fun putDay(
    dao: PlanDao,
    day: Int,
    planId: Long?,
    cardioType: String?,
    cardioNote: String
) {
    if (dao.day(day) == null) {
        dao.putDay(
            PlanDayEntity(
                dayOfWeek = day,
                planId = planId,
                cardioType = cardioType,
                cardioNote = cardioNote
            )
        )
    } else {
        dao.setDay(day, planId, cardioType, cardioNote)
    }
}

private fun JSONObject.optDoubleOrNull(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val value = optDouble(key, Double.NaN)
    return if (value.isNaN()) null else value
}

private fun JSONObject.optIntOrNull(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    val value = optInt(key, Int.MIN_VALUE)
    return if (value == Int.MIN_VALUE) null else value
}

/** "配重块 5 块" / "5配重" / "4个配重块" → N × 单片重量；匹配不到返回 null。 */
private val blockPatterns = listOf(
    Regex("(\\d+)\\s*个?\\s*配重"),        // 5配重 / 4个配重块
    Regex("配重块?\\s*(\\d+)\\s*块")        // 配重块 5 块
)

private fun blockWeight(note: String, plateKg: Double): Double? {
    for (pattern in blockPatterns) {
        val count = pattern.find(note)?.groupValues?.get(1)?.toIntOrNull() ?: continue
        return count * plateKg
    }
    return null
}
