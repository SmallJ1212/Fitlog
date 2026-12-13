package com.fitlog.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fitlog.domain.model.ExerciseDraft
import com.fitlog.domain.model.SetDraft
import com.fitlog.domain.model.WorkoutDraft
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.draftDataStore by preferencesDataStore(name = "fitlog_workout_draft")

/**
 * 训练草稿的持久化。
 *
 * 训练页每次改动都会（防抖）写一份 JSON，退出页面、切后台、App 被杀都不会丢；
 * 下次进自由训练时若有当天草稿会自动恢复，保存成功后清空。
 */
class WorkoutDraftStore(private val context: Context) {

    private val key = stringPreferencesKey("draft_json")

    suspend fun save(draft: WorkoutDraft) {
        context.draftDataStore.edit { prefs -> prefs[key] = encode(draft) }
    }

    suspend fun load(): WorkoutDraft? {
        val text = context.draftDataStore.data.first()[key] ?: return null
        return runCatching { decode(text) }.getOrNull()
    }

    suspend fun clear() {
        context.draftDataStore.edit { prefs -> prefs.remove(key) }
    }

    private fun encode(draft: WorkoutDraft): String {
        val root = JSONObject()
        root.put("date", draft.date)
        root.put("startedAt", draft.startedAt)
        root.put("note", draft.note)
        draft.planId?.let { root.put("planId", it) }
        root.put("planName", draft.planName)
        val exercises = JSONArray()
        draft.exercises.forEach { exercise ->
            exercises.put(
                JSONObject().apply {
                    exercise.exerciseId?.let { put("exerciseId", it) }
                    put("name", exercise.name)
                    put("note", exercise.note)
                    exercise.lastSummary?.let { put("lastSummary", it) }
                    val sets = JSONArray()
                    exercise.sets.forEach { set ->
                        sets.put(
                            JSONObject().apply {
                                put("weight", set.weight)
                                put("reps", set.reps)
                                put("duration", set.duration)
                                put("completed", set.completed)
                            }
                        )
                    }
                    put("sets", sets)
                }
            )
        }
        root.put("exercises", exercises)
        root.put("savedAt", System.currentTimeMillis())
        return root.toString()
    }

    private fun decode(text: String): WorkoutDraft {
        val root = JSONObject(text)
        val exercisesArray = root.optJSONArray("exercises") ?: JSONArray()
        val exercises = ArrayList<ExerciseDraft>(exercisesArray.length())
        for (i in 0 until exercisesArray.length()) {
            val obj = exercisesArray.getJSONObject(i)
            val setsArray = obj.optJSONArray("sets") ?: JSONArray()
            val sets = ArrayList<SetDraft>(setsArray.length())
            for (j in 0 until setsArray.length()) {
                val set = setsArray.getJSONObject(j)
                sets.add(
                    SetDraft(
                        weight = set.optString("weight"),
                        reps = set.optString("reps"),
                        duration = set.optString("duration"),
                        completed = set.optBoolean("completed", false)
                    )
                )
            }
            exercises.add(
                ExerciseDraft(
                    exerciseId = obj.optString("exerciseId").ifBlank { null },
                    name = obj.optString("name"),
                    note = obj.optString("note"),
                    sets = sets,
                    lastSummary = obj.optString("lastSummary").ifBlank { null }
                )
            )
        }
        return WorkoutDraft(
            sessionId = null,
            date = root.optString("date"),
            startedAt = root.optLong("startedAt", System.currentTimeMillis()),
            note = root.optString("note"),
            planId = if (root.has("planId") && !root.isNull("planId")) root.optLong("planId") else null,
            planName = root.optString("planName"),
            exercises = exercises
        )
    }
}
