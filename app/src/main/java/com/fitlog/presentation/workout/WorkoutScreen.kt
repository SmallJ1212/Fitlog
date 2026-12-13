package com.fitlog.presentation.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitlog.AppContainer
import com.fitlog.data.local.entity.ExerciseEntity
import com.fitlog.data.prefs.AppSettings
import com.fitlog.domain.model.ExerciseDraft
import com.fitlog.domain.model.SetDraft
import com.fitlog.domain.model.WorkoutDraft
import com.fitlog.domain.usecase.StatsCalc
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.ui.components.CompactStepper
import com.fitlog.ui.components.NumberInputDialog
import com.fitlog.util.Dates
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WorkoutUiState(
    val draft: WorkoutDraft = WorkoutDraft(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null,
    /** 这次是恢复出来的未保存草稿。 */
    val restored: Boolean = false
)

class WorkoutViewModel(
    private val container: AppContainer,
    private val date: String,
    planId: Long?,
    private val sessionId: Long?
) : androidx.lifecycle.ViewModel() {

    private val _ui = MutableStateFlow(WorkoutUiState())
    val ui: StateFlow<WorkoutUiState> = _ui.asStateFlow()

    private var ready = false
    private var persistJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            // 自由训练：先看有没有当天的未保存草稿（退出页面/被杀都不丢）
            val saved = if (sessionId == null) container.draftStore.load()?.takeIf { it.date == date } else null
            val draft = when {
                sessionId != null -> container.workouts.loadDraft(sessionId)
                saved != null -> saved
                planId != null -> container.workouts.draftFromPlan(date, planId)
                else -> null
            } ?: container.workouts.emptyDraft(date)
            // 给每个动作补上"上次练它的数据"，训练时一眼能看到参考重量
            val withSummaries = draft.copy(
                exercises = draft.exercises.map { exercise ->
                    val id = exercise.exerciseId
                    if (id == null) exercise
                    else exercise.copy(
                        lastSummary = exercise.lastSummary ?: container.workouts.lastEntrySummary(id)
                    )
                }
            )
            ready = true
            _ui.update { it.copy(draft = withSummaries, loading = false, restored = saved != null) }
        }
    }

    /** 草稿防抖落盘：改动停下 300ms 后写一次，避免每次点加减都写文件。 */
    private fun persist(draft: WorkoutDraft) {
        if (sessionId != null) return // 编辑历史记录不需要草稿
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(300)
            container.draftStore.save(draft)
        }
    }

    private fun mutateDraft(block: (WorkoutDraft) -> WorkoutDraft) {
        val updated = block(_ui.value.draft)
        _ui.update { it.copy(draft = updated) }
        if (ready) persist(updated)
    }

    /** 放弃恢复出来的草稿。 */
    fun discardDraft() {
        persistJob?.cancel()
        viewModelScope.launch { container.draftStore.clear() }
        _ui.update { it.copy(draft = it.draft.copy(exercises = emptyList()), restored = false) }
    }

    fun updateSet(exerciseIndex: Int, setIndex: Int, block: (SetDraft) -> SetDraft) = mutateDraft { draft ->
        draft.copy(exercises = draft.exercises.mapIndexed { i, exercise ->
            if (i != exerciseIndex) exercise else exercise.copy(
                sets = exercise.sets.mapIndexed { j, set -> if (j != setIndex) set else block(set) }
            )
        })
    }

    /** 加一组：复制最后一组的重量与次数，健身房最常见。 */
    fun addSet(exerciseIndex: Int) = mutateDraft { draft ->
        container.restTimer.stop()
        draft.copy(exercises = draft.exercises.mapIndexed { i, exercise ->
            if (i != exerciseIndex) exercise
            else exercise.copy(sets = exercise.sets + (exercise.sets.lastOrNull() ?: SetDraft(reps = "10")))
        })
    }

    fun removeSet(exerciseIndex: Int, setIndex: Int) = mutateDraft { draft ->
        draft.copy(exercises = draft.exercises.mapIndexed { i, exercise ->
            if (i != exerciseIndex) exercise
            else exercise.copy(sets = exercise.sets.filterIndexed { j, _ -> j != setIndex })
        })
    }

    fun removeExercise(exerciseIndex: Int) = mutateDraft { draft ->
        draft.copy(exercises = draft.exercises.filterIndexed { i, _ -> i != exerciseIndex })
    }

    fun moveExercise(exerciseIndex: Int, up: Boolean) = mutateDraft { draft ->
        val list = draft.exercises.toMutableList()
        val target = if (up) exerciseIndex - 1 else exerciseIndex + 1
        if (exerciseIndex in list.indices && target in list.indices) {
            val item = list.removeAt(exerciseIndex)
            list.add(target, item)
        }
        draft.copy(exercises = list)
    }

    fun addExercise(entity: ExerciseEntity) {
        viewModelScope.launch {
            val lastWeight = container.workouts.bestWeight(entity.id)
            val summary = container.workouts.lastEntrySummary(entity.id)
            val weightText = lastWeight?.let { StatsCalc.formatWeight(it) } ?: ""
            mutateDraft { draft ->
                draft.copy(
                    exercises = draft.exercises + ExerciseDraft(
                        exerciseId = entity.id,
                        name = entity.name,
                        sets = listOf(SetDraft(weight = weightText, reps = "10")),
                        lastSummary = summary
                    )
                )
            }
        }
    }

    /** 把上一组的重量/次数复制到当前组（第一组无上一组，不做任何事）。 */
    fun copyPreviousSet(exerciseIndex: Int, setIndex: Int) = mutateDraft { draft ->
        container.restTimer.stop()
        draft.copy(exercises = draft.exercises.mapIndexed { i, exercise ->
            if (i != exerciseIndex) exercise
            else {
                val previous = exercise.sets.getOrNull(setIndex - 1) ?: return@mapIndexed exercise
                exercise.copy(
                    sets = exercise.sets.mapIndexed { j, set ->
                        if (j != setIndex) set else set.copy(weight = previous.weight, reps = previous.reps)
                    }
                )
            }
        })
    }

    /** 保存前把"有数据但没勾选"的组按已完成处理，避免用户填了数据却统计为 0。 */
    private fun normalizeCompleted(draft: WorkoutDraft): WorkoutDraft = draft.copy(
        exercises = draft.exercises.map { exercise ->
            exercise.copy(
                sets = exercise.sets.map { set ->
                    if (!set.completed && set.isValid()) set.copy(completed = true) else set
                }
            )
        }
    )

    fun save(onSaved: () -> Unit) {
        val draft = _ui.value.draft
        val validExercises = draft.exercises.filter { ex -> ex.sets.any { it.isValid() } }
        when {
            draft.exercises.isEmpty() -> {
                _ui.update { it.copy(error = "还没有添加动作") }
                return
            }
            validExercises.isEmpty() -> {
                _ui.update { it.copy(error = "没有任何有效组：请至少填写一次重量/次数") }
                return
            }
        }
        _ui.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                container.workouts.save(normalizeCompleted(draft))
                container.draftStore.clear()
                _ui.update { it.copy(saving = false) }
                onSaved()
            } catch (t: Throwable) {
                _ui.update { it.copy(saving = false, error = "保存失败：${t.message}") }
            }
        }
    }

    fun clearError() = _ui.update { it.copy(error = null) }
}

private data class EditTarget(val exerciseIndex: Int, val setIndex: Int, val isWeight: Boolean)

@Composable
fun WorkoutScreen(date: String, planId: Long?, sessionId: Long?, onBack: () -> Unit) {
    val container = appContainer()
    val vm: WorkoutViewModel = viewModel(factory = VmFactory { WorkoutViewModel(container, date, planId, sessionId) })
    val ui by vm.ui.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<EditTarget?>(null) }

    // 组间休息计时交给全局 RestTimerController：切到别的页面也能看到剩余时间。
    val appSettings by container.settings.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (ui.draft.isEditing) "编辑训练记录" else "记录训练",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    Dates.humanDate(ui.draft.date) +
                        if (ui.draft.planName.isNotBlank()) " · ${ui.draft.planName}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { vm.save(onBack) }, enabled = !ui.saving) {
                Text(if (ui.saving) "保存中…" else "保存")
            }
        }

        if (ui.restored) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "已恢复上次未保存的训练",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { vm.discardDraft() }) { Text("清空") }
            }
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
            itemsIndexed(ui.draft.exercises) { exerciseIndex, exercise ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                exercise.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { vm.moveExercise(exerciseIndex, up = true) }) { Text("↑") }
                            TextButton(onClick = { vm.moveExercise(exerciseIndex, up = false) }) { Text("↓") }
                            TextButton(onClick = { vm.removeExercise(exerciseIndex) }) { Text("删除") }
                        }
                        exercise.lastSummary?.let { summary ->
                            Text(
                                summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 12.dp, bottom = 2.dp)
                            )
                        }

                        // 列头
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp)
                        ) {
                            Text("组", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(28.dp))
                            Text("重量 kg", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(110.dp))
                            Text("次数", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(110.dp))
                            Text("完成", style = MaterialTheme.typography.labelSmall)
                        }

                        exercise.sets.forEachIndexed { setIndex, set ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${setIndex + 1}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.width(24.dp)
                                )
                                CompactStepper(
                                    value = set.weight,
                                    onValueChange = { value -> vm.updateSet(exerciseIndex, setIndex) { it.copy(weight = value) } },
                                    step = 2.5,
                                    decimals = true,
                                    onRequestEdit = { editTarget = EditTarget(exerciseIndex, setIndex, true) }
                                )
                                Spacer(Modifier.width(4.dp))
                                CompactStepper(
                                    value = set.reps,
                                    onValueChange = { value -> vm.updateSet(exerciseIndex, setIndex) { it.copy(reps = value) } },
                                    step = 1.0,
                                    onRequestEdit = { editTarget = EditTarget(exerciseIndex, setIndex, false) }
                                )
                                Checkbox(
                                    checked = set.completed,
                                    onCheckedChange = { checked ->
                                        vm.updateSet(exerciseIndex, setIndex) { it.copy(completed = checked) }
                                        if (checked && appSettings.restSeconds > 0) {
                                            container.restTimer.start(appSettings.restSeconds)
                                        }
                                    }
                                )
                                // 复制上一组：第一组没有上一组，置灰
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = setIndex > 0) {
                                            vm.copyPreviousSet(exerciseIndex, setIndex)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "⧉",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (setIndex > 0) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    )
                                }
                                IconButton(onClick = { vm.removeSet(exerciseIndex, setIndex) }) {
                                    Text("✕", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        TextButton(
                            onClick = { vm.addSet(exerciseIndex) },
                            modifier = Modifier.padding(start = 8.dp)
                        ) { Text("＋ 加一组") }
                        if (exercise.sets.size > 1) {
                            Text(
                                "点 ⧉ 复制上一组",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp))
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { showPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) { Text("＋ 添加动作（不按计划也可以）") }
                Spacer(Modifier.height(80.dp))
            }
        }


        // 底部汇总
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "训练量 ${StatsCalc.formatVolume(ui.draft.volume())} kg",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${ui.draft.doneSets()} 组已完成 · ${ui.draft.exercises.size} 个动作",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(onClick = { vm.save(onBack) }, enabled = !ui.saving) { Text("完成训练") }
        }
    }

    if (showPicker) {
        ExercisePickerDialog(onDismiss = { showPicker = false }, onPick = { vm.addExercise(it) })
    }

    editTarget?.let { target ->
        if (target.exerciseIndex in ui.draft.exercises.indices) {
            val exercise = ui.draft.exercises[target.exerciseIndex]
            if (target.setIndex in exercise.sets.indices) {
                val set = exercise.sets[target.setIndex]
                NumberInputDialog(
                    title = if (target.isWeight) "输入重量（kg）" else "输入次数",
                    initial = if (target.isWeight) set.weight else set.reps,
                    decimals = target.isWeight,
                    onConfirm = { value ->
                        vm.updateSet(target.exerciseIndex, target.setIndex) {
                            if (target.isWeight) it.copy(weight = value) else it.copy(reps = value)
                        }
                    },
                    onDismiss = { editTarget = null }
                )
            }
        }
    }

    ui.error?.let { message ->
        AlertDialog(
            onDismissRequest = { vm.clearError() },
            title = { Text("提示") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { vm.clearError() }) { Text("好") } }
        )
    }
}
