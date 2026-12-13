package com.fitlog.presentation.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitlog.AppContainer
import com.fitlog.data.local.dao.BodyPartVolume
import com.fitlog.data.local.dao.ExercisePointEntity
import com.fitlog.data.local.dao.TrainedExercise
import com.fitlog.domain.model.BodyParts
import com.fitlog.domain.model.WeekStats
import com.fitlog.domain.usecase.StatsCalc
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.ui.components.StatRow
import com.fitlog.util.Dates
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StatsUiState(
    val week: WeekStats = WeekStats(),
    val month: WeekStats = WeekStats(),
    val trained: List<TrainedExercise> = emptyList(),
    val selectedId: String? = null,
    val selectedName: String = "",
    val points: List<ExercisePointEntity> = emptyList(),
    val bodyParts: List<BodyPartVolume> = emptyList()
)

class StatsViewModel(private val container: AppContainer) : androidx.lifecycle.ViewModel() {

    private val _ui = MutableStateFlow(StatsUiState())
    val ui: StateFlow<StatsUiState> = _ui.asStateFlow()

    private var historyJob: Job? = null

    init {
        // 统计跟着真实记录变化重算：任何一次训练/有氧的保存或删除都会触发。
        viewModelScope.launch {
            combine(container.workouts.observeSessions(), container.cardio.observeAll()) { _, _ -> Unit }
                .collect {
                    val today = Dates.today()
                    val (weekFrom, weekTo) = Dates.weekRange(today)
                    val (monthFrom, monthTo) = Dates.monthRange(today)
                    val week = container.stats.week(weekFrom, weekTo)
                    val month = container.stats.week(monthFrom, monthTo)
                    val bodyParts = container.stats.bodyPartVolumes(weekFrom, weekTo)
                    _ui.update { it.copy(week = week, month = month, bodyParts = bodyParts) }
                }
        }
        viewModelScope.launch {
            container.db.workoutDao().observeTrainedExercises().collect { list ->
                val current = _ui.value.selectedId
                val target = list.firstOrNull { it.id == current } ?: list.firstOrNull()
                _ui.update {
                    it.copy(
                        trained = list,
                        selectedId = target?.id,
                        selectedName = target?.name ?: ""
                    )
                }
                if (target != null && current != target.id) {
                    select(target.id, target.name)
                } else if (target == null) {
                    _ui.update { it.copy(points = emptyList()) }
                }
            }
        }
    }

    fun select(id: String, name: String) {
        _ui.update { it.copy(selectedId = id, selectedName = name) }
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            container.workouts.observeExerciseHistory(id).collect { points ->
                _ui.update { it.copy(points = points) }
            }
        }
    }
}

@Composable
fun StatsScreen() {
    val container = appContainer()
    val vm: StatsViewModel = viewModel(factory = VmFactory { StatsViewModel(container) })
    val ui by vm.ui.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Text(
            "数据统计",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("本周", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                StatRow("训练次数", "${ui.week.totalCount} 次")
                StatRow("力量训练", "${ui.week.strengthCount} 次")
                StatRow("有氧训练", "${ui.week.cardioCount} 次")
                StatRow("有氧时长", Dates.humanDuration(ui.week.cardioSeconds))
                StatRow("力量训练量", "${StatsCalc.formatVolume(ui.week.volume)} kg")
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("本月", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                StatRow("训练次数", "${ui.month.totalCount} 次")
                StatRow("力量训练", "${ui.month.strengthCount} 次")
                StatRow("有氧训练", "${ui.month.cardioCount} 次")
                StatRow("有氧时长", Dates.humanDuration(ui.month.cardioSeconds))
                StatRow("力量训练量", "${StatsCalc.formatVolume(ui.month.volume)} kg")
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("本周各部位训练量", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (ui.bodyParts.isEmpty()) {
                    Text(
                        "本周还没有带重量的训练组",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                } else {
                    val maxVolume = ui.bodyParts.maxOf { it.volume }.coerceAtLeast(1.0)
                    Spacer(Modifier.height(8.dp))
                    ui.bodyParts.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                BodyParts.label(item.bodyPart),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.width(56.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((item.volume / maxVolume).toFloat().coerceIn(0.02f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                            Text(
                                StatsCalc.formatVolume(item.volume),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .width(64.dp)
                                    .padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                Text(
                    "单个动作重量变化",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                if (ui.trained.isEmpty()) {
                    Text(
                        "还没有力量训练记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    return@Column
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ui.trained.take(40).forEach { exercise ->
                        FilterChip(
                            selected = ui.selectedId == exercise.id,
                            onClick = { vm.select(exercise.id, exercise.name) },
                            label = { Text(exercise.name) }
                        )
                    }
                }

                Text(
                    ui.selectedName,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                val points = ui.points.mapNotNull { it.weight }
                if (points.size >= 2) {
                    WeightChart(values = points, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${ui.points.first().date} · ${StatsCalc.formatWeight(ui.points.first().weight)} kg",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "${ui.points.last().date} · ${StatsCalc.formatWeight(ui.points.last().weight)} kg",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    Text(
                        "至少需要两次记录才能画曲线（当前 ${points.size} 次）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WeightChart(values: List<Double>, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val dotColor = MaterialTheme.colorScheme.tertiary
    Canvas(modifier = modifier
        .fillMaxWidth()
        .height(150.dp)) {
        val max = values.max()
        val min = values.min()
        val span = (max - min).coerceAtLeast(1.0)
        val stepX = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = index * stepX
            val normalized = ((value - min) / span).toFloat()
            val y = size.height - normalized * (size.height * 0.8f) - size.height * 0.1f
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = lineColor, style = Stroke(width = 4f))
        values.forEachIndexed { index, value ->
            val x = index * stepX
            val normalized = ((value - min) / span).toFloat()
            val y = size.height - normalized * (size.height * 0.8f) - size.height * 0.1f
            drawCircle(color = dotColor, radius = 5f, center = androidx.compose.ui.geometry.Offset(x, y))
        }
    }
}
