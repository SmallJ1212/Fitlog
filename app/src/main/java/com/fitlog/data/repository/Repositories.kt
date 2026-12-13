package com.fitlog.data.repository

import androidx.room.withTransaction
import com.fitlog.data.local.FitLogDatabase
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
import com.fitlog.domain.model.ExerciseDraft
import com.fitlog.domain.model.SetDraft
import com.fitlog.domain.model.WeekStats
import com.fitlog.domain.model.WorkoutDraft
import com.fitlog.domain.usecase.StatsCalc
import java.util.UUID

/** 动作库：内置动作来自 assets，自定义动作可增删改；删除一律软删除，保护历史记录。 */
class ExerciseRepository(private val dao: ExerciseDao) {

    fun observeAll() = dao.observeAll()

    fun observeTotal() = dao.observeTotal()

    fun search(query: String, bodyPart: String) = dao.search(query.trim(), bodyPart)

    fun observeOne(id: String) = dao.observeOne(id)

    suspend fun byId(id: String) = dao.byId(id)

    suspend fun createCustom(
        name: String,
        bodyPart: String,
        equipment: String,
        category: String,
        primaryMuscle: String
    ): String {
        val id = "custom-${UUID.randomUUID()}"
        dao.upsert(
            ExerciseEntity(
                id = id,
                name = name.trim(),
                nameEn = name.trim(),
                bodyPart = bodyPart,
                equipment = equipment,
                category = category,
                primaryMuscle = primaryMuscle,
                isCustom = true,
                createdAt = System.currentTimeMillis()
            )
        )
        return id
    }

    suspend fun updateCustom(
        id: String,
        name: String,
        bodyPart: String,
        equipment: String,
        category: String,
        primaryMuscle: String
    ) {
        val old = dao.byId(id) ?: return
        if (!old.isCustom) return
        dao.upsert(
            old.copy(
                name = name.trim(),
                nameEn = name.trim(),
                bodyPart = bodyPart,
                equipment = equipment,
                category = category,
                primaryMuscle = primaryMuscle
            )
        )
    }

    suspend fun delete(id: String) = dao.setArchived(id, true)
}

/** 训练计划：计划模板 + 周排课 + 槽位编辑。 */
class PlanRepository(private val db: FitLogDatabase) {

    private val dao: PlanDao = db.planDao()

    fun observePlans() = dao.observePlans()

    fun observeDays() = dao.observeDays()

    suspend fun plan(id: Long) = dao.plan(id)

    fun observePlanExercises(planId: Long) = dao.observePlanExercises(planId)

    suspend fun planExercises(planId: Long) = dao.planExercises(planId)

    suspend fun createPlan(name: String): Long =
        dao.insertPlan(TrainingPlanEntity(name = name.trim().ifEmpty { "新计划" }))

    suspend fun renamePlan(id: Long, name: String, note: String) {
        val plan = dao.plan(id) ?: return
        dao.updatePlan(plan.copy(name = name.trim(), note = note, updatedAt = System.currentTimeMillis()))
    }

    /** 删除计划：槽位级联删除，周排课由外键 SET NULL 自动变回休息日，历史记录不受影响。 */
    suspend fun deletePlan(id: Long) = dao.deletePlan(id)

    suspend fun addExercise(planId: Long, exerciseId: String, sets: Int, reps: Int, weight: Double?) {
        val existing = dao.planExercises(planId)
        dao.insertPlanExercise(
            PlanExerciseEntity(
                planId = planId,
                exerciseId = exerciseId,
                position = existing.size,
                targetSets = sets,
                targetReps = reps,
                targetWeight = weight
            )
        )
    }

    suspend fun updateSlot(slot: PlanExerciseEntity) = dao.updatePlanExercise(slot)

    suspend fun deleteSlot(id: Long) = dao.deletePlanExercise(id)

    /** 上移/下移一个槽位（交换 position）。 */
    suspend fun moveSlot(planId: Long, slotId: Long, up: Boolean) {
        val list = dao.planExercises(planId)
        val index = list.indexOfFirst { it.id == slotId }
        if (index < 0) return
        val target = if (up) index - 1 else index + 1
        if (target !in list.indices) return
        dao.setPosition(list[index].id, target)
        dao.setPosition(list[target].id, index)
    }

    /** 设置某天的安排：力量计划 / 有氧（类型+说明）/ 休息（都为空）。 */
    suspend fun setDay(dayOfWeek: Int, planId: Long?, cardioType: String? = null, cardioNote: String = "") {
        if (dao.day(dayOfWeek) == null) {
            dao.putDay(
                PlanDayEntity(
                    dayOfWeek = dayOfWeek,
                    planId = planId,
                    cardioType = cardioType,
                    cardioNote = cardioNote
                )
            )
        } else {
            dao.setDay(dayOfWeek, planId, cardioType, cardioNote)
        }
    }

    suspend fun exercisesOfPlan(planId: Long): List<ExerciseEntity> =
        dao.planExercises(planId).mapNotNull { db.exerciseDao().byId(it.exerciseId) }
}

/** 力量训练记录：草稿组装 + 事务保存 + 历史查询。 */
class WorkoutRepository(private val db: FitLogDatabase) {

    private val dao: WorkoutDao = db.workoutDao()

    fun observeSessions() = dao.observeSessions()

    fun observeLastSession() = dao.observeLastSession()

    fun observeSession(id: Long) = dao.observeSession(id)

    fun observeExercises(sessionId: Long) = dao.observeExercises(sessionId)

    fun observeCountOn(date: String) = dao.observeCountOn(date)

    fun observeExerciseHistory(exerciseId: String) = dao.observeExerciseHistory(exerciseId)

    suspend fun session(id: Long) = dao.session(id)

    suspend fun exercises(sessionId: Long) = dao.exercises(sessionId)

    suspend fun setsOf(sessionId: Long) = dao.setsOf(sessionId)

    /** 该动作历史最大已完成重量（新建草稿时预填）。 */
    suspend fun bestWeight(exerciseId: String): Double? = dao.bestWeight(exerciseId)

    /** "上次 12月10日 · 25kg × 12 次 × 3 组"；没有历史时返回 null。 */
    suspend fun lastEntrySummary(exerciseId: String): String? {
        val entry = dao.lastEntry(exerciseId) ?: return null
        val weight = entry.topWeight?.let { StatsCalc.formatWeight(it) }
        val reps = entry.reps ?: 0
        val date = com.fitlog.util.Dates.humanDate(entry.date)
        return buildString {
            append("上次 ")
            append(date)
            append(" · ")
            if (weight != null) append("$weight kg × ") else append("自重 × ")
            append(reps)
            append(" 次 × ")
            append(entry.setCount)
            append(" 组")
        }
    }

    suspend fun deleteSession(id: Long) = dao.deleteSession(id)

    /**
     * 用一个计划生成训练草稿：
     * - 组数/次数取自计划；
     * - 重量取"该动作历史最大重量"，没有历史时用计划里的参考重量；
     * - 计划本身不被修改。
     */
    suspend fun draftFromPlan(date: String, planId: Long): WorkoutDraft {
        val plan = db.planDao().plan(planId)
        val slots = db.planDao().planExercises(planId)
        val exercises = slots.map { slot ->
            val exercise = db.exerciseDao().byId(slot.exerciseId)
            val lastWeight = dao.bestWeight(slot.exerciseId) ?: slot.targetWeight
            val weightText = lastWeight?.let { StatsCalc.formatWeight(it) } ?: ""
            ExerciseDraft(
                exerciseId = slot.exerciseId,
                name = exercise?.name ?: slot.exerciseId,
                note = slot.note,
                sets = List(slot.targetSets.coerceIn(1, 12)) {
                    SetDraft(weight = weightText, reps = slot.targetReps.toString())
                }
            )
        }
        return WorkoutDraft(
            date = date,
            startedAt = System.currentTimeMillis(),
            planId = planId,
            planName = plan?.name ?: "",
            exercises = exercises
        )
    }

    /** 空草稿（自由训练）。 */
    fun emptyDraft(date: String): WorkoutDraft =
        WorkoutDraft(date = date, startedAt = System.currentTimeMillis())

    /** 读取已有记录为草稿（编辑历史用）。 */
    suspend fun loadDraft(sessionId: Long): WorkoutDraft? {
        val session = dao.session(sessionId) ?: return null
        val exerciseRows = dao.exercises(sessionId)
        val setRows = dao.setsOf(sessionId).groupBy { it.workoutExerciseId }
        return WorkoutDraft(
            sessionId = session.id,
            date = session.date,
            startedAt = session.startedAt,
            note = session.note,
            planId = session.sourcePlanId,
            planName = session.sourcePlanName,
            exercises = exerciseRows.map { row ->
                ExerciseDraft(
                    exerciseId = row.exerciseId,
                    name = row.exerciseName,
                    note = row.note,
                    sets = (setRows[row.id] ?: emptyList())
                        .sortedBy { it.setIndex }
                        .map {
                            SetDraft(
                                weight = it.weight?.let { w -> StatsCalc.formatWeight(w) } ?: "",
                                reps = it.reps?.toString() ?: "",
                                duration = it.durationSec?.toString() ?: "",
                                completed = it.isCompleted
                            )
                        }
                )
            }
        )
    }

    /** 保存草稿：新建或覆盖编辑；整个过程在一个事务里，避免半条记录。 */
    suspend fun save(draft: WorkoutDraft): Long = db.withTransaction {
        val finishedAt = System.currentTimeMillis()
        val sessionId: Long
        if (draft.sessionId == null) {
            sessionId = dao.insertSession(
                WorkoutSessionEntity(
                    date = draft.date,
                    startedAt = draft.startedAt,
                    finishedAt = finishedAt,
                    note = draft.note,
                    sourcePlanId = draft.planId,
                    sourcePlanName = draft.planName
                )
            )
        } else {
            sessionId = draft.sessionId
            val old = dao.session(sessionId) ?: error("训练记录不存在")
            dao.updateSession(
                old.copy(
                    date = draft.date,
                    finishedAt = finishedAt,
                    note = draft.note,
                    sourcePlanId = draft.planId,
                    sourcePlanName = draft.planName
                )
            )
            dao.deleteExercises(sessionId)
        }

        draft.exercises.forEachIndexed { position, exercise ->
            if (exercise.name.isBlank()) return@forEachIndexed
            val rowId = dao.insertExercise(
                WorkoutExerciseEntity(
                    sessionId = sessionId,
                    exerciseId = exercise.exerciseId,
                    exerciseName = exercise.name,
                    position = position,
                    note = exercise.note
                )
            )
            val rows = exercise.sets.mapIndexedNotNull { index, set ->
                if (!set.isValid()) return@mapIndexedNotNull null
                WorkoutSetEntity(
                    workoutExerciseId = rowId,
                    setIndex = index,
                    weight = set.weightOrNull(),
                    reps = set.repsOrNull(),
                    durationSec = set.durationOrNull(),
                    isCompleted = set.completed
                )
            }
            if (rows.isNotEmpty()) dao.insertSets(rows)
        }
        sessionId
    }
}

/** 有氧记录。 */
class CardioRepository(private val dao: CardioDao) {

    fun observeAll() = dao.observeAll()

    fun observeLast() = dao.observeLast()

    fun observeCountOn(date: String) = dao.observeCountOn(date)

    /** 当天有氧总时长（秒），首页进度环用。 */
    fun observeDurationOn(date: String) = dao.observeDurationOn(date)

    suspend fun byId(id: Long) = dao.byId(id)

    suspend fun save(
        id: Long?,
        date: String,
        type: String,
        minutes: Int,
        distanceKm: Double?,
        note: String
    ): Long {
        val seconds = minutes.coerceAtLeast(1) * 60
        return if (id == null) {
            dao.insert(
                CardioRecordEntity(
                    date = date,
                    type = type,
                    durationSec = seconds,
                    distanceKm = distanceKm,
                    note = note
                )
            )
        } else {
            val old = dao.byId(id) ?: error("有氧记录不存在")
            dao.update(
                old.copy(date = date, type = type, durationSec = seconds, distanceKm = distanceKm, note = note)
            )
            id
        }
    }

    suspend fun delete(id: Long) = dao.delete(id)
}

/** 统计：全部来自真实训练记录，计划数据不参与。 */
class StatsRepository(
    private val db: FitLogDatabase
) {

    suspend fun week(from: String, to: String): WeekStats {
        val workoutDao = db.workoutDao()
        val cardioDao = db.cardioDao()
        return WeekStats(
            strengthCount = workoutDao.countBetween(from, to),
            cardioCount = cardioDao.countBetween(from, to),
            cardioSeconds = cardioDao.durationBetween(from, to),
            volume = workoutDao.volumeBetween(from, to)
        )
    }

    /** 每个身体部位在时间范围内的训练量。 */
    suspend fun bodyPartVolumes(from: String, to: String) =
        db.workoutDao().volumeByBodyPart(from, to)
}
