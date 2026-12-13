package com.fitlog.data.local

import com.fitlog.data.local.dao.CardioDao
import com.fitlog.data.local.dao.ExerciseDao
import com.fitlog.data.local.dao.PlanDao
import com.fitlog.data.local.dao.WorkoutDao
import org.json.JSONArray
import org.json.JSONObject

/**
 * 把本地库整体导出成与导入格式一致的 JSON（换设备时导出→新机导入即可）。
 *
 * 结构见 docs/import-format.md；重量保留 kg 原值，配重块折算后的重量也一并导出，
 * 备注里仍保留"配重块 N 块"原文，导入端不会重复折算。
 */
class DataExporter(
    private val db: FitLogDatabase
) {
    private val exerciseDao: ExerciseDao = db.exerciseDao()
    private val planDao: PlanDao = db.planDao()
    private val workoutDao: WorkoutDao = db.workoutDao()
    private val cardioDao: CardioDao = db.cardioDao()

    suspend fun exportJson(): String {
        val root = JSONObject()
        root.put("replaceSameDate", true)

        // 自定义动作（内置动作由 App 自带，无需导出）
        val customArr = JSONArray()
        exerciseDao.customExercises().forEach { exercise ->
            customArr.put(
                JSONObject().apply {
                    put("id", exercise.id)
                    put("name", exercise.name)
                    put("bodyPart", exercise.bodyPart)
                    put("equipment", exercise.equipment)
                    put("category", exercise.category)
                }
            )
        }
        root.put("customExercises", customArr)

        // 计划
        val plansArr = JSONArray()
        planDao.allPlans().forEach { plan ->
            val planObj = JSONObject().apply {
                put("name", plan.name)
                put("note", plan.note)
            }
            val exercisesArr = JSONArray()
            planDao.planExercises(plan.id).forEach { slot ->
                val exercise = exerciseDao.byId(slot.exerciseId)
                exercisesArr.put(
                    JSONObject().apply {
                        put("exerciseName", exercise?.name ?: slot.exerciseId)
                        put("sets", slot.targetSets)
                        put("reps", slot.targetReps)
                        slot.targetWeight?.let { put("weight", it) }
                        if (slot.note.isNotBlank()) put("note", slot.note)
                    }
                )
            }
            planObj.put("exercises", exercisesArr)
            plansArr.put(planObj)
        }
        root.put("plans", plansArr)

        // 周安排
        val weekArr = JSONArray()
        for (day in 1..7) {
            val row = planDao.day(day) ?: continue
            val dayObj = JSONObject().apply { put("dayOfWeek", day) }
            if (row.planId != null) {
                planDao.plan(row.planId)?.let { dayObj.put("planName", it.name) }
            } else if (row.cardioType != null) {
                dayObj.put("cardioType", row.cardioType)
                dayObj.put("cardioNote", row.cardioNote)
            }
            weekArr.put(dayObj)
        }
        root.put("week", weekArr)

        // 训练记录
        val sessionsArr = JSONArray()
        workoutDao.allSessions().forEach { session ->
            val exerciseRows = workoutDao.exercises(session.id)
            val setsByExercise = workoutDao.setsOf(session.id).groupBy { it.workoutExerciseId }
            val sessionObj = JSONObject().apply {
                put("date", session.date)
                put("note", session.note)
                if (session.sourcePlanName.isNotBlank()) put("planName", session.sourcePlanName)
            }
            val exercisesArr = JSONArray()
            exerciseRows.sortedBy { it.position }.forEach { row ->
                val entryObj = JSONObject().apply {
                    put("exerciseName", row.exerciseName)
                    if (row.note.isNotBlank()) put("note", row.note)
                }
                val setsArr = JSONArray()
                (setsByExercise[row.id] ?: emptyList()).sortedBy { it.setIndex }.forEach { set ->
                    setsArr.put(
                        JSONObject().apply {
                            set.weight?.let { put("weight", it) }
                            set.reps?.let { put("reps", it) }
                            set.durationSec?.let { put("durationSec", it) }
                            put("completed", set.isCompleted)
                            if (set.isWarmup) put("warmup", true)
                            if (set.note.isNotBlank()) put("note", set.note)
                        }
                    )
                }
                entryObj.put("sets", setsArr)
                exercisesArr.put(entryObj)
            }
            sessionObj.put("exercises", exercisesArr)
            sessionsArr.put(sessionObj)
        }
        root.put("sessions", sessionsArr)

        // 有氧
        val cardioArr = JSONArray()
        cardioDao.all().forEach { record ->
            cardioArr.put(
                JSONObject().apply {
                    put("date", record.date)
                    put("type", record.type)
                    put("minutes", (record.durationSec / 60).coerceAtLeast(1))
                    record.distanceKm?.let { put("distanceKm", it) }
                    if (record.note.isNotBlank()) put("note", record.note)
                }
            )
        }
        root.put("cardio", cardioArr)

        return root.toString(2)
    }
}
