package com.fitlog.presentation.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitlog.AppContainer
import com.fitlog.data.local.ImportResult
import com.fitlog.domain.model.CardioType
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.ui.components.ConfirmDialog
import com.fitlog.util.Dates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlanDayRow(
    val dayOfWeek: Int,
    val planId: Long?,
    val planName: String,
    val cardioType: String? = null,
    val cardioNote: String = ""
)

data class PlanItem(val id: Long, val name: String)

data class PlanUiState(
    val days: List<PlanDayRow> = emptyList(),
    val plans: List<PlanItem> = emptyList(),
    val assignDay: Int? = null,
    val showCreate: Boolean = false,
    val deleteTarget: PlanItem? = null,
    val importing: Boolean = false,
    val importResult: ImportResult? = null,
    val importError: String? = null
)

class PlanViewModel(private val container: AppContainer) : androidx.lifecycle.ViewModel() {

    private val _ui = MutableStateFlow(PlanUiState())
    val ui: StateFlow<PlanUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            combine(container.plans.observeDays(), container.plans.observePlans()) { days, plans ->
                val nameById = plans.associate { it.id to it.name }
                val rows = (1..7).map { day ->
                    val row = days.firstOrNull { it.dayOfWeek == day }
                    PlanDayRow(
                        dayOfWeek = day,
                        planId = row?.planId,
                        planName = row?.planId?.let { nameById[it] } ?: "",
                        cardioType = row?.cardioType,
                        cardioNote = row?.cardioNote ?: ""
                    )
                }
                rows to plans.map { PlanItem(it.id, it.name) }
            }.collect { (rows, plans) ->
                _ui.update { it.copy(days = rows, plans = plans) }
            }
        }
    }

    fun openAssign(day: Int) = _ui.update { it.copy(assignDay = day) }
    fun dismissAssign() = _ui.update { it.copy(assignDay = null) }

    fun assign(day: Int, planId: Long?) {
        viewModelScope.launch {
            container.plans.setDay(day, planId)
            _ui.update { it.copy(assignDay = null) }
        }
    }

    /** 有氧日：只记类型与说明，完成情况仍以真实有氧记录为准。 */
    fun assignCardio(day: Int, type: String) {
        val note = when (type) {
            "run" -> "轻松跑 20~30 分钟"
            "incline" -> "跑步机爬坡 15~25 分钟"
            "ride" -> "骑行 30 分钟"
            "elliptical" -> "椭圆机 20~30 分钟"
            "swim" -> "游泳 30 分钟"
            else -> ""
        }
        viewModelScope.launch {
            container.plans.setDay(day, null, type, note)
            _ui.update { it.copy(assignDay = null) }
        }
    }

    fun showCreate() = _ui.update { it.copy(showCreate = true) }
    fun dismissCreate() = _ui.update { it.copy(showCreate = false) }

    fun create(name: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = container.plans.createPlan(name)
            _ui.update { it.copy(showCreate = false) }
            onCreated(id)
        }
    }

    fun askDelete(item: PlanItem) = _ui.update { it.copy(deleteTarget = item) }
    fun dismissDelete() = _ui.update { it.copy(deleteTarget = null) }

    fun confirmDelete() {
        val target = _ui.value.deleteTarget ?: return
        viewModelScope.launch {
            container.plans.deletePlan(target.id)
            _ui.update { it.copy(deleteTarget = null) }
        }
    }

    /** 从 JSON 文件导入计划、周安排与历史记录。 */
    fun importJson(text: String) {
        _ui.update { it.copy(importing = true, importError = null, importResult = null) }
        viewModelScope.launch {
            val plateKg = container.settings.settings.first().plateKg
            runCatching { container.importer.importJson(text, plateKg) }
                .onSuccess { result ->
                    _ui.update { it.copy(importing = false, importResult = result) }
                }
                .onFailure { error ->
                    _ui.update { it.copy(importing = false, importError = error.message ?: "导入失败") }
                }
        }
    }

    fun importFailed(message: String) = _ui.update { it.copy(importError = message, importing = false) }

    fun clearImport() = _ui.update { it.copy(importResult = null, importError = null) }
}

@Composable
fun PlanScreen(onEditPlan: (Long) -> Unit, onOpenExercises: () -> Unit) {
    val container = appContainer()
    val vm: PlanViewModel = viewModel(factory = VmFactory { PlanViewModel(container) })
    val ui by vm.ui.collectAsStateWithLifecycle()
    var newPlanName by remember { mutableStateOf("") }

    val context = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (text.isNullOrBlank()) vm.importFailed("文件是空的") else vm.importJson(text)
            }.onFailure { error ->
                vm.importFailed(error.message ?: "读取文件失败")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "训练计划",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                enabled = !ui.importing
            ) { Text(if (ui.importing) "导入中…" else "导入") }
            TextButton(onClick = onOpenExercises) { Text("动作库") }
        }

        // 每周安排
        Card(modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    "每周安排（默认每周重复）",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
                ui.days.forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.openAssign(row.dayOfWeek) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            Dates.weekDayName(row.dayOfWeek),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(0.3f)
                        )
                        Text(
                            when {
                                row.planId != null -> row.planName
                                row.cardioType != null -> {
                                    val label = CardioType.of(row.cardioType).label
                                    if (row.cardioNote.isBlank()) label else "$label · ${row.cardioNote}"
                                }
                                else -> "休息"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (row.planId == null && row.cardioType == null) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(0.7f)
                        )
                        Text("更换", style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                }
            }
        }

        // 计划列表
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("我的计划", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.showCreate() }) { Text("新建") }
        }

        if (ui.plans.isEmpty()) {
            Text(
                "还没有训练计划，先新建一个",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }

        ui.plans.forEach { plan ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable { onEditPlan(plan.id) }
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(plan.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onEditPlan(plan.id) }) { Text("编辑") }
                    TextButton(onClick = { vm.askDelete(plan) }) { Text("删除") }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { vm.showCreate() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) { Text("新建训练计划") }
    }

    // 设为休息 / 选择计划
    val assignDay = ui.assignDay
    if (assignDay != null) {
        AlertDialog(
            onDismissRequest = { vm.dismissAssign() },
            title = { Text("${Dates.weekDayName(assignDay)}安排") },
            text = {
                Column {
                    TextButton(onClick = { vm.assign(assignDay, null) }) { Text("设为休息日") }
                    ui.plans.forEach { plan ->
                        TextButton(onClick = { vm.assign(assignDay, plan.id) }) { Text(plan.name) }
                    }
                    if (ui.plans.isEmpty()) {
                        Text("还没有计划", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "有氧安排",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CardioType.entries.forEach { type ->
                        TextButton(onClick = { vm.assignCardio(assignDay, type.key) }) {
                            Text(type.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.dismissAssign() }) { Text("取消") } }
        )
    }

    if (ui.showCreate) {
        AlertDialog(
            onDismissRequest = { vm.dismissCreate() },
            title = { Text("新建计划") },
            text = {
                OutlinedTextField(
                    value = newPlanName,
                    onValueChange = { newPlanName = it },
                    placeholder = { Text("例如：推 / 拉 / 腿") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = newPlanName.trim()
                    newPlanName = ""
                    vm.create(name) { id -> onEditPlan(id) }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { vm.dismissCreate() }) { Text("取消") } }
        )
    }

    if (ui.deleteTarget != null) {
        ConfirmDialog(
            title = "删除计划",
            text = "删除「${ui.deleteTarget?.name}」？已安排该计划的星期会变回休息日，历史训练记录不受影响。",
            onConfirm = { vm.confirmDelete() },
            onDismiss = { vm.dismissDelete() }
        )
    }

    ui.importResult?.let { result ->
        AlertDialog(
            onDismissRequest = { vm.clearImport() },
            title = { Text("导入完成") },
            text = {
                Column {
                    Text("计划 ${result.plans} 个（动作 ${result.planExercises} 个）")
                    Text("周安排 ${result.weekDays} 天")
                    Text("训练记录 ${result.sessions} 次（${result.sets} 组）")
                    Text("有氧记录 ${result.cardio} 条")
                    if (result.customExercises > 0) {
                        Text("动作库中没有的动作已建成自定义动作 ${result.customExercises} 个")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.clearImport() }) { Text("好") } }
        )
    }

    ui.importError?.let { message ->
        AlertDialog(
            onDismissRequest = { vm.clearImport() },
            title = { Text("导入失败") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { vm.clearImport() }) { Text("好") } }
        )
    }
}
