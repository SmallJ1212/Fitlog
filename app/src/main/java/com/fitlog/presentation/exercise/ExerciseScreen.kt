package com.fitlog.presentation.exercise

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitlog.AppContainer
import com.fitlog.data.local.entity.ExerciseEntity
import com.fitlog.domain.model.BodyParts
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.ui.components.ChipRow
import com.fitlog.ui.components.ConfirmDialog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExerciseUiState(
    val query: String = "",
    val body: String = "",
    val detail: ExerciseEntity? = null,
    val editorOpen: Boolean = false,
    val editingId: String? = null,
    val editorName: String = "",
    val editorBody: String = BodyParts.CHEST,
    val editorEquipment: String = "",
    val editorCategory: String = "strength",
    val confirmDeleteId: String? = null,
    val message: String? = null
)

class ExerciseViewModel(private val container: AppContainer) : androidx.lifecycle.ViewModel() {

    private val _ui = MutableStateFlow(ExerciseUiState())
    val ui: StateFlow<ExerciseUiState> = _ui.asStateFlow()

    private val filters = MutableStateFlow("" to "")

    val items: StateFlow<List<ExerciseEntity>> = filters
        .flatMapLatest { (query, body) -> container.exercises.search(query, body) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val total: StateFlow<Int> = container.exercises.observeTotal()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun setQuery(value: String) {
        _ui.update { it.copy(query = value) }
        filters.value = value to _ui.value.body
    }

    fun setBody(value: String) {
        _ui.update { it.copy(body = value) }
        filters.value = _ui.value.query to value
    }

    fun openDetail(exercise: ExerciseEntity) = _ui.update { it.copy(detail = exercise) }
    fun closeDetail() = _ui.update { it.copy(detail = null) }

    fun openCreate() = _ui.update {
        it.copy(
            editorOpen = true,
            editingId = null,
            editorName = "",
            editorBody = BodyParts.CHEST,
            editorEquipment = "",
            editorCategory = "strength"
        )
    }

    fun openEdit(exercise: ExerciseEntity) = _ui.update {
        it.copy(
            detail = null,
            editorOpen = true,
            editingId = exercise.id,
            editorName = exercise.name,
            editorBody = exercise.bodyPart,
            editorEquipment = exercise.equipment,
            editorCategory = exercise.category
        )
    }

    fun closeEditor() = _ui.update { it.copy(editorOpen = false) }

    fun setName(value: String) = _ui.update { it.copy(editorName = value) }
    fun setEditorBody(value: String) = _ui.update { it.copy(editorBody = value) }
    fun setEquipment(value: String) = _ui.update { it.copy(editorEquipment = value) }
    fun setCategory(value: String) = _ui.update { it.copy(editorCategory = value) }

    fun saveEditor() {
        val state = _ui.value
        if (state.editorName.isBlank()) {
            _ui.update { it.copy(message = "请填写动作名称") }
            return
        }
        viewModelScope.launch {
            if (state.editingId == null) {
                container.exercises.createCustom(
                    name = state.editorName,
                    bodyPart = state.editorBody,
                    equipment = state.editorEquipment.ifBlank { "自重" },
                    category = state.editorCategory.ifBlank { "strength" },
                    primaryMuscle = ""
                )
            } else {
                container.exercises.updateCustom(
                    id = state.editingId,
                    name = state.editorName,
                    bodyPart = state.editorBody,
                    equipment = state.editorEquipment.ifBlank { "自重" },
                    category = state.editorCategory.ifBlank { "strength" },
                    primaryMuscle = ""
                )
            }
            _ui.update { it.copy(editorOpen = false, message = "已保存") }
        }
    }

    fun askDelete(id: String) = _ui.update { it.copy(confirmDeleteId = id, detail = null) }
    fun dismissDelete() = _ui.update { it.copy(confirmDeleteId = null) }

    fun confirmDelete() {
        val id = _ui.value.confirmDeleteId ?: return
        viewModelScope.launch {
            container.exercises.delete(id)
            _ui.update { it.copy(confirmDeleteId = null, message = "已删除（历史记录保留名称）") }
        }
    }

    fun clearMessage() = _ui.update { it.copy(message = null) }
}

@Composable
fun ExerciseLibraryScreen(onBack: () -> Unit) {
    val container = appContainer()
    val vm: ExerciseViewModel = viewModel(factory = VmFactory { ExerciseViewModel(container) })
    val ui by vm.ui.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()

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
            Text("动作库", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.openCreate() }) { Text("＋ 自定义") }
        }

        OutlinedTextField(
            value = ui.query,
            onValueChange = { vm.setQuery(it) },
            placeholder = { Text("搜索动作（中/英文）") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        ChipRow(
            options = listOf("" to "全部") + BodyParts.all.map { it to BodyParts.label(it) },
            selected = ui.body,
            onSelect = { vm.setBody(it) }
        )

        Text(
            "共 $total 个动作，当前显示 ${items.size} 个",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(items, key = { it.id }) { exercise ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.openDetail(exercise) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(exercise.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (exercise.isCustom) {
                            Text(
                                "自定义",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        listOf(
                            BodyParts.label(exercise.bodyPart),
                            exercise.equipment,
                            exercise.category
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider()
            }
        }
    }

    ui.detail?.let { exercise ->
        AlertDialog(
            onDismissRequest = { vm.closeDetail() },
            title = { Text(exercise.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("英文名：${exercise.nameEn.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall)
                    Text("部位：${BodyParts.label(exercise.bodyPart)}")
                    Text("器材：${exercise.equipment.ifBlank { "-" }}")
                    Text("类别：${exercise.category.ifBlank { "-" }}")
                    Text("来源：${if (exercise.isCustom) "自定义" else "内置动作库"}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                if (exercise.isCustom) {
                    TextButton(onClick = { vm.openEdit(exercise) }) { Text("编辑") }
                } else {
                    TextButton(onClick = { vm.closeDetail() }) { Text("关闭") }
                }
            },
            dismissButton = {
                if (exercise.isCustom) {
                    TextButton(onClick = { vm.askDelete(exercise.id) }) { Text("删除") }
                } else {
                    TextButton(onClick = { vm.closeDetail() }) { Text("好") }
                }
            }
        )
    }

    if (ui.editorOpen) {
        AlertDialog(
            onDismissRequest = { vm.closeEditor() },
            title = { Text(if (ui.editingId == null) "新建自定义动作" else "编辑自定义动作") },
            text = {
                Column {
                    OutlinedTextField(
                        value = ui.editorName,
                        onValueChange = { vm.setName(it) },
                        label = { Text("动作名称") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("部位", style = MaterialTheme.typography.labelSmall)
                    ChipRow(
                        options = BodyParts.all.map { it to BodyParts.label(it) },
                        selected = ui.editorBody,
                        onSelect = { vm.setEditorBody(it) }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = ui.editorEquipment,
                        onValueChange = { vm.setEquipment(it) },
                        label = { Text("器材（可选）") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = ui.editorCategory,
                        onValueChange = { vm.setCategory(it) },
                        label = { Text("类别（可选）") },
                        singleLine = true
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.saveEditor() }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { vm.closeEditor() }) { Text("取消") } }
        )
    }

    if (ui.confirmDeleteId != null) {
        ConfirmDialog(
            title = "删除动作",
            text = "删除后动作库不再显示它，但历史训练记录里的动作名称会保留。",
            onConfirm = { vm.confirmDelete() },
            onDismiss = { vm.dismissDelete() }
        )
    }

    ui.message?.let { message ->
        AlertDialog(
            onDismissRequest = { vm.clearMessage() },
            title = { Text("提示") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { vm.clearMessage() }) { Text("好") } }
        )
    }
}
