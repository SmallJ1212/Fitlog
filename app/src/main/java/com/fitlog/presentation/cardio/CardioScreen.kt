package com.fitlog.presentation.cardio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitlog.AppContainer
import com.fitlog.domain.model.CardioType
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.ui.components.ChipRow
import com.fitlog.ui.components.ConfirmDialog
import com.fitlog.ui.components.NumberStepper
import com.fitlog.util.Dates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CardioUiState(
    val type: String = CardioType.RUN.key,
    val minutes: String = "30",
    val distance: String = "",
    val note: String = "",
    val isEditing: Boolean = false,
    val error: String? = null
)

class CardioViewModel(
    private val container: AppContainer,
    private val cardioId: Long?,
    private val date: String,
    initialType: String? = null
) : androidx.lifecycle.ViewModel() {

    private val _ui = MutableStateFlow(CardioUiState(type = initialType ?: CardioType.RUN.key))
    val ui: StateFlow<CardioUiState> = _ui.asStateFlow()

    init {
        if (cardioId != null) {
            viewModelScope.launch {
                container.cardio.byId(cardioId)?.let { record ->
                    _ui.update {
                        it.copy(
                            type = record.type,
                            minutes = (record.durationSec / 60).toString(),
                            distance = record.distanceKm?.let { km -> trimNumber(km) } ?: "",
                            note = record.note,
                            isEditing = true
                        )
                    }
                }
            }
        }
    }

    private fun trimNumber(value: Double): String =
        if (value == value.toInt().toDouble()) value.toInt().toString() else value.toString()

    fun setType(type: String) = _ui.update { it.copy(type = type) }
    fun setMinutes(value: String) = _ui.update { it.copy(minutes = value) }
    fun setDistance(value: String) = _ui.update { it.copy(distance = value) }
    fun setNote(value: String) = _ui.update { it.copy(note = value) }
    fun clearError() = _ui.update { it.copy(error = null) }

    fun save(onDone: () -> Unit) {
        val state = _ui.value
        val minutes = state.minutes.trim().toIntOrNull() ?: 0
        if (minutes <= 0) {
            _ui.update { it.copy(error = "请填写训练时长（分钟）") }
            return
        }
        viewModelScope.launch {
            container.cardio.save(
                id = cardioId,
                date = date,
                type = state.type,
                minutes = minutes,
                distanceKm = state.distance.trim().toDoubleOrNull(),
                note = state.note
            )
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = cardioId ?: return
        viewModelScope.launch {
            container.cardio.delete(id)
            onDone()
        }
    }
}

@Composable
fun CardioScreen(date: String, cardioId: Long?, initialType: String? = null, onBack: () -> Unit) {
    val container = appContainer()
    val vm: CardioViewModel = viewModel(
        factory = VmFactory { CardioViewModel(container, cardioId, date, initialType) }
    )
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
            Column(modifier = Modifier.weight(1f)) {
                Text(if (ui.isEditing) "编辑有氧记录" else "记录有氧", style = MaterialTheme.typography.titleMedium)
                Text(
                    Dates.humanDate(date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { vm.save(onBack) }) { Text("保存") }
        }

        Text(
            "类型",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
        )
        ChipRow(
            options = CardioType.entries.map { it.key to it.label },
            selected = ui.type,
            onSelect = { vm.setType(it) }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("时长（分钟）", modifier = Modifier.weight(1f))
            NumberStepper(value = ui.minutes, onValueChange = { vm.setMinutes(it) }, step = 5.0)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("距离（可选，km）", modifier = Modifier.weight(1f))
            NumberStepper(
                value = ui.distance,
                onValueChange = { vm.setDistance(it) },
                step = 0.5,
                decimals = true,
                placeholder = "不填"
            )
        }

        OutlinedTextField(
            value = ui.note,
            onValueChange = { vm.setNote(it) },
            label = { Text("备注（可选）") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { vm.save(onBack) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) { Text("保存有氧记录") }

        if (ui.isEditing) {
            TextButton(
                onClick = { confirmDelete = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) { Text("删除这条记录") }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除记录",
            text = "删除这条有氧记录？统计会同步减少。",
            onConfirm = { vm.delete(onBack) },
            onDismiss = { confirmDelete = false }
        )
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
