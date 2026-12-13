package com.fitlog.presentation.history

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
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.fitlog.data.local.entity.WorkoutExerciseEntity
import com.fitlog.data.local.entity.WorkoutSessionEntity
import com.fitlog.data.local.entity.WorkoutSetEntity
import com.fitlog.domain.usecase.StatsCalc
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.ui.components.ConfirmDialog
import com.fitlog.util.Dates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExerciseRow(
    val name: String,
    val sets: List<WorkoutSetEntity>
)

data class SessionDetailUiState(
    val session: WorkoutSessionEntity? = null,
    val rows: List<ExerciseRow> = emptyList(),
    val volume: Double = 0.0
)

class HistoryDetailViewModel(
    private val container: AppContainer,
    private val sessionId: Long
) : androidx.lifecycle.ViewModel() {

    private val _ui = MutableStateFlow(SessionDetailUiState())
    val ui: StateFlow<SessionDetailUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            container.workouts.observeSession(sessionId).collect { session ->
                if (session == null) {
                    _ui.value = SessionDetailUiState()
                    return@collect
                }
                val exercises = container.workouts.exercises(sessionId)
                val sets = container.workouts.setsOf(sessionId).groupBy { it.workoutExerciseId }
                val rows = exercises.sortedBy { it.position }.map { row ->
                    ExerciseRow(
                        name = row.exerciseName,
                        sets = (sets[row.id] ?: emptyList()).sortedBy { it.setIndex }
                    )
                }
                val volume = rows.sumOf { row ->
                    row.sets.filter { it.isCompleted && !it.isWarmup }
                        .sumOf { StatsCalc.setVolume(it.weight, it.reps) }
                }
                _ui.value = SessionDetailUiState(session = session, rows = rows, volume = volume)
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            container.workouts.deleteSession(sessionId)
            onDone()
        }
    }
}

@Composable
fun HistoryDetailScreen(sessionId: Long, onEdit: (Long, String) -> Unit, onBack: () -> Unit) {
    val container = appContainer()
    val vm: HistoryDetailViewModel = viewModel(factory = VmFactory { HistoryDetailViewModel(container, sessionId) })
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }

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
            Text("训练详情", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(
                onClick = {
                    val session = ui.session ?: return@TextButton
                    onEdit(session.id, session.date)
                }
            ) { Text("编辑") }
            TextButton(onClick = { confirmDelete = true }) { Text("删除") }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            val session = ui.session
            if (session == null) {
                Text("记录不存在或已被删除")
                return@Column
            }
            Text(
                Dates.humanDate(session.date),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                session.sourcePlanName.ifBlank { "自由训练" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "训练量 ${StatsCalc.formatVolume(ui.volume)} kg",
                style = MaterialTheme.typography.bodyMedium
            )
            if (session.note.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("备注：${session.note}", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()

            ui.rows.forEach { row ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(row.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        row.sets.forEach { set ->
                            Row(modifier = Modifier.padding(vertical = 2.dp)) {
                                Text(
                                    "第 ${set.setIndex + 1} 组",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(0.4f)
                                )
                                Text(
                                    buildString {
                                        val weightText = set.weight?.let { StatsCalc.formatWeight(it) }
                                        when {
                                            weightText != null -> append("$weightText kg")
                                            // 器械配重块等没有 kg 数值时，用记录里的原文代替，避免误读成自重
                                            set.note.isNotBlank() -> append(set.note)
                                            else -> append("自重")
                                        }
                                        append(" × ")
                                        append(set.reps ?: 0)
                                        append(" 次")
                                        if ((set.durationSec ?: 0) > 0) append(" · ${set.durationSec}s")
                                        if (weightText != null && set.note.isNotBlank()) {
                                            append(" · ${set.note}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(0.6f)
                                )
                            }
                        }
                        if (row.sets.isEmpty()) {
                            Text("没有有效组", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除记录",
            text = "删除这次训练记录？删除后无法恢复，统计会同步减少。",
            onConfirm = { vm.delete(onBack) },
            onDismiss = { confirmDelete = false }
        )
    }
}
