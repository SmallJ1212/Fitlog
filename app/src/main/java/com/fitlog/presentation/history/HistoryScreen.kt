package com.fitlog.presentation.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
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
import com.fitlog.domain.model.CardioType
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.ui.components.EmptyHint
import com.fitlog.util.Dates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** 历史列表项：力量训练与有氧记录合并成一条时间线。 */
data class HistoryEntry(
    val kind: Int, // 0 = 力量，1 = 有氧
    val id: Long,
    val date: String,
    val title: String,
    val subtitle: String
)

/** 可按动作筛选的选项。 */
data class HistoryFilterOption(val id: String, val name: String)

class HistoryViewModel(container: AppContainer) : androidx.lifecycle.ViewModel() {

    private val _selectedId = MutableStateFlow<String?>(null)
    val selectedId: StateFlow<String?> = _selectedId.asStateFlow()

    /** 有训练记录的动作（去重、按名称排序）。 */
    val options: StateFlow<List<HistoryFilterOption>> = container.db.workoutDao()
        .observeAllSessionExercises()
        .map { refs ->
            refs.mapNotNull { ref -> ref.exerciseId?.let { id -> HistoryFilterOption(id, ref.exerciseName) } }
                .distinctBy { it.id }
                .sortedBy { it.name }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val entries: StateFlow<List<HistoryEntry>> = combine(
        container.workouts.observeSessions(),
        container.cardio.observeAll(),
        container.db.workoutDao().observeAllSessionExercises(),
        _selectedId
    ) { sessions, cardio, refs, selected ->
        val idsBySession = refs.groupBy({ it.sessionId }, { it.exerciseId })
        val list = ArrayList<HistoryEntry>(sessions.size + cardio.size)
        sessions.forEach { session ->
            val ids = idsBySession[session.id].orEmpty()
            if (selected == null || ids.contains(selected)) {
                list.add(
                    HistoryEntry(
                        kind = 0,
                        id = session.id,
                        date = session.date,
                        title = session.sourcePlanName.ifBlank { "自由训练" },
                        subtitle = "力量训练"
                    )
                )
            }
        }
        // 按动作筛选时只留力量记录，有氧没有动作可筛
        if (selected == null) {
            cardio.forEach { record ->
                val distance = record.distanceKm?.let { km -> " · ${String.format("%.2f", km)} km" } ?: ""
                list.add(
                    HistoryEntry(
                        kind = 1,
                        id = record.id,
                        date = record.date,
                        title = CardioType.of(record.type).label,
                        subtitle = Dates.humanDuration(record.durationSec.toLong()) + distance
                    )
                )
            }
        }
        list.sortedWith(compareByDescending<HistoryEntry> { it.date }.thenBy { it.kind })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun select(id: String?) {
        _selectedId.value = id
    }
}

@Composable
fun HistoryScreen(
    onOpenSession: (Long) -> Unit,
    onOpenCardio: (Long, String) -> Unit,
    onAddCardio: (String) -> Unit
) {
    val container = appContainer()
    val vm: HistoryViewModel = viewModel(factory = VmFactory { HistoryViewModel(container) })
    val entries by vm.entries.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()
    val selectedId by vm.selectedId.collectAsStateWithLifecycle()
    var showFilter by remember { mutableStateOf(false) }

    val selectedName = options.firstOrNull { it.id == selectedId }?.name

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "训练记录",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { showFilter = true }) { Text("筛选") }
            TextButton(onClick = { onAddCardio(Dates.format(Dates.today())) }) { Text("＋ 有氧") }
        }

        if (selectedName != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "只看：$selectedName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { vm.select(null) }) { Text("清除") }
            }
        }

        if (entries.isEmpty()) {
            EmptyHint(
                if (selectedId == null) "还没有训练记录，回首页开始一次训练" else "这个动作还没有记录"
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(entries, key = { "${it.kind}-${it.id}" }) { entry ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clickable {
                                if (entry.kind == 0) onOpenSession(entry.id)
                                else onOpenCardio(entry.id, entry.date)
                            }
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    entry.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                Dates.humanDate(entry.date),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilter) {
        AlertDialog(
            onDismissRequest = { showFilter = false },
            title = { Text("按动作筛选") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    item {
                        TextButton(onClick = {
                            vm.select(null)
                            showFilter = false
                        }) { Text("全部记录") }
                        HorizontalDivider()
                    }
                    items(options, key = { it.id }) { option ->
                        TextButton(onClick = {
                            vm.select(option.id)
                            showFilter = false
                        }) { Text(option.name) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFilter = false }) { Text("关闭") }
            }
        )
    }
}
