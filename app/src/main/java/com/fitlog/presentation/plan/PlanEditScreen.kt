package com.fitlog.presentation.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitlog.AppContainer
import com.fitlog.data.local.entity.ExerciseEntity
import com.fitlog.data.local.entity.PlanExerciseEntity
import com.fitlog.domain.usecase.StatsCalc
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.presentation.workout.ExercisePickerDialog
import com.fitlog.ui.components.ConfirmDialog
import com.fitlog.ui.components.NumberStepper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SlotRow(
    val id: Long,
    val exerciseId: String,
    val name: String,
    val sets: Int,
    val reps: Int,
    val weight: Double?
)

data class PlanEditUiState(
    val planName: String = "",
    val note: String = "",
    val slots: List<SlotRow> = emptyList(),
    val loading: Boolean = true,
    val showPicker: Boolean = false,
    val editing: SlotRow? = null,
    val confirmDeletePlan: Boolean = false
)

class PlanEditViewModel(
    private val container: AppContainer,
    private val planId: Long
) : androidx.lifecycle.ViewModel() {

    private val _ui = MutableStateFlow(PlanEditUiState())
    val ui: StateFlow<PlanEditUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            container.plans.plan(planId)?.let { plan ->
                _ui.update { it.copy(planName = plan.name, note = plan.note) }
            }
        }
        viewModelScope.launch {
            container.db.planDao().observePlanExercisesWithName(planId).collect { rows ->
                _ui.update { state ->
                    state.copy(
                        slots = rows.map {
                            SlotRow(it.id, it.exerciseId, it.name, it.targetSets, it.targetReps, it.targetWeight)
                        },
                        loading = false
                    )
                }
            }
        }
    }

    fun saveHeader(name: String, note: String) {
        viewModelScope.launch {
            container.plans.renamePlan(planId, name, note)
            _ui.update { it.copy(planName = name, note = note) }
        }
    }

    fun openPicker() = _ui.update { it.copy(showPicker = true) }
    fun closePicker() = _ui.update { it.copy(showPicker = false) }

    fun addExercise(exercise: ExerciseEntity) {
        viewModelScope.launch {
            container.plans.addExercise(planId, exercise.id, sets = 3, reps = 10, weight = null)
        }
    }

    fun openEdit(slot: SlotRow) = _ui.update { it.copy(editing = slot) }
    fun closeEdit() = _ui.update { it.copy(editing = null) }

    fun saveSlot(slot: SlotRow, sets: Int, reps: Int, weight: Double?) {
        viewModelScope.launch {
            val current = container.plans.planExercises(planId).firstOrNull { it.id == slot.id } ?: return@launch
            container.plans.updateSlot(
                PlanExerciseEntity(
                    id = current.id,
                    planId = current.planId,
                    exerciseId = current.exerciseId,
                    position = current.position,
                    targetSets = sets.coerceIn(1, 20),
                    targetReps = reps.coerceIn(1, 100),
                    targetWeight = weight,
                    note = current.note
                )
            )
            _ui.update { it.copy(editing = null) }
        }
    }

    fun move(slot: SlotRow, up: Boolean) {
        viewModelScope.launch { container.plans.moveSlot(planId, slot.id, up) }
    }

    fun deleteSlot(slot: SlotRow) {
        viewModelScope.launch { container.plans.deleteSlot(slot.id) }
    }

    fun askDeletePlan() = _ui.update { it.copy(confirmDeletePlan = true) }
    fun dismissDeletePlan() = _ui.update { it.copy(confirmDeletePlan = false) }

    fun deletePlan(onDone: () -> Unit) {
        viewModelScope.launch {
            container.plans.deletePlan(planId)
            _ui.update { it.copy(confirmDeletePlan = false) }
            onDone()
        }
    }
}

@Composable
fun PlanEditScreen(planId: Long, onBack: () -> Unit) {
    val container = appContainer()
    val vm: PlanEditViewModel = viewModel(factory = VmFactory { PlanEditViewModel(container, planId) })
    val ui by vm.ui.collectAsStateWithLifecycle()

    var name by remember(ui.planName) { mutableStateOf(ui.planName) }
    var note by remember(ui.note) { mutableStateOf(ui.note) }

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
            Text("编辑计划", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.saveHeader(name, note) }) { Text("保存") }
        }

        Column(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("计划名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("动作（${ui.slots.size}）", style = MaterialTheme.typography.titleSmall)
            }

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(ui.slots, key = { it.id }) { slot ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(slot.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${slot.sets} 组 × ${slot.reps} 次" +
                                        (slot.weight?.let { " · ${StatsCalc.formatWeight(it)} kg" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { vm.move(slot, up = true) }) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "上移")
                            }
                            IconButton(onClick = { vm.move(slot, up = false) }) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "下移")
                            }
                            TextButton(onClick = { vm.openEdit(slot) }) { Text("编辑") }
                            TextButton(onClick = { vm.deleteSlot(slot) }) { Text("删除") }
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { vm.openPicker() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) { Text("添加动作") }
                    TextButton(
                        onClick = { vm.askDeletePlan() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) { Text("删除这个计划") }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (ui.showPicker) {
        ExercisePickerDialog(onDismiss = { vm.closePicker() }, onPick = { vm.addExercise(it) })
    }

    val editing = ui.editing
    if (editing != null) {
        var sets by remember(editing.id) { mutableStateOf(editing.sets.toString()) }
        var reps by remember(editing.id) { mutableStateOf(editing.reps.toString()) }
        var weight by remember(editing.id) { mutableStateOf(editing.weight?.let { StatsCalc.formatWeight(it) } ?: "") }

        AlertDialog(
            onDismissRequest = { vm.closeEdit() },
            title = { Text(editing.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("组数", modifier = Modifier.weight(1f))
                        NumberStepper(value = sets, onValueChange = { sets = it }, step = 1.0)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("次数", modifier = Modifier.weight(1f))
                        NumberStepper(value = reps, onValueChange = { reps = it }, step = 1.0)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("参考重量", modifier = Modifier.weight(1f))
                        NumberStepper(
                            value = weight,
                            onValueChange = { weight = it },
                            step = 2.5,
                            decimals = true,
                            placeholder = "可选"
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.saveSlot(
                        editing,
                        sets.trim().toIntOrNull() ?: editing.sets,
                        reps.trim().toIntOrNull() ?: editing.reps,
                        weight.trim().toDoubleOrNull()
                    )
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { vm.closeEdit() }) { Text("取消") } }
        )
    }

    if (ui.confirmDeletePlan) {
        ConfirmDialog(
            title = "删除计划",
            text = "删除「${ui.planName}」？安排到该计划的星期会变回休息日，历史训练记录不受影响。",
            onConfirm = { vm.deletePlan(onBack) },
            onDismiss = { vm.dismissDeletePlan() }
        )
    }
}
