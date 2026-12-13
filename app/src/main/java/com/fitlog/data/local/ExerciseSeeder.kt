package com.fitlog.data.local

import android.content.Context
import android.util.Log
import com.fitlog.data.local.entity.ExerciseEntity
import com.fitlog.data.local.entity.PlanDayEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * 首次启动把 assets/exercises.json 里的动作导入 Room，并建立 7 行空的周排课。
 *
 * 动作数据来自 openGym 的 catalogue（AGPL-3.0；其中 1324 条文本来源 ExerciseDB v1，MIT）。
 * 这里只导入文字字段，不包含任何动作图片/动画（媒体由 Gym visual 单独授权，未随本应用分发）。
 */
object ExerciseSeeder {

    private const val TAG = "ExerciseSeeder"
    private const val ASSET = "exercises.json"

    suspend fun seedIfNeeded(context: Context, db: FitLogDatabase) = withContext(Dispatchers.IO) {
        try {
            val exerciseDao = db.exerciseDao()
            val items = parse(context)
            if (exerciseDao.count() == 0) {
                exerciseDao.upsertAll(items)
                Log.i(TAG, "seeded ${items.size} exercises")
            } else if (exerciseDao.builtinCount() != items.size) {
                // 动作库版本变化：删掉不在当前名单里的内置动作。
                // 计划与历史引用的动作必须保留，否则外键会阻止删除 / 统计曲线会断。
                val keep = (
                    items.map { it.id } +
                        db.planDao().referencedExerciseIds() +
                        db.workoutDao().referencedExerciseIds()
                    ).distinct()
                exerciseDao.pruneBuiltins(keep)
                exerciseDao.upsertAll(items)
                Log.i(TAG, "pruned builtin exercises to ${items.size} (kept ${keep.size})")
            }
            seedWeek(db)
        } catch (t: Throwable) {
            Log.e(TAG, "seed failed", t)
        }
    }

    private fun parse(context: Context): List<ExerciseEntity> {
        val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
        val array = JSONArray(text)
        val result = ArrayList<ExerciseEntity>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isEmpty()) continue
            result.add(
                ExerciseEntity(
                    id = id,
                    name = o.optString("name").ifEmpty { o.optString("nameEn") },
                    nameEn = o.optString("nameEn"),
                    bodyPart = o.optString("body", "full_body"),
                    equipment = o.optString("equip"),
                    category = o.optString("cat"),
                    primaryMuscle = o.optString("target")
                )
            )
        }
        return result
    }

    /** 保证一周 7 行都存在；初始全部是休息日。 */
    private suspend fun seedWeek(db: FitLogDatabase) {
        val dao = db.planDao()
        for (day in 1..7) {
            if (dao.day(day) == null) dao.putDay(PlanDayEntity(dayOfWeek = day, planId = null))
        }
    }
}
