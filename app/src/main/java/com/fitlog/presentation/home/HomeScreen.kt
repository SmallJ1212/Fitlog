package com.fitlog.presentation.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.fitlog.data.local.entity.CardioRecordEntity
import com.fitlog.data.local.entity.WorkoutSessionEntity
import com.fitlog.domain.model.CardioType
import com.fitlog.domain.model.TodayPlan
import com.fitlog.domain.model.WeekStats
import com.fitlog.domain.usecase.StatsCalc
import com.fitlog.navigation.VmFactory
import com.fitlog.navigation.appContainer
import com.fitlog.util.Dates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class HomeUiState(
    val dateLabel: String = "",
    val todayPlan: TodayPlan? = null,
    val strengthDone: Int = 0,
    val cardioDone: Int = 0,
    val todayCardioSeconds: Long = 0,
    val lastSession: WorkoutSessionEntity? = null,
    val lastCardio: CardioRecordEntity? = null,
    val week: WeekStats = WeekStats()
)

class HomeViewModel(container: AppContainer) : androidx.lifecycle.ViewModel() {

    private val today: LocalDate = Dates.today()
    private val todayIso = Dates.format(today)
    private val dayIndex = Dates.dayIndex(today)
    private val weekFrom = Dates.weekRange(today).first
    private val weekTo = Dates.weekRange(today).second

    private val todayPlanFlow: Flow<TodayPlan> = combine(
        container.plans.observeDays(),
        container.plans.observePlans()
    ) { days, plans ->
        val day = days.firstOrNull { it.dayOfWeek == dayIndex }
        val planId = day?.planId
        Triple(
            planId,
            plans.firstOrNull { it.id == planId }?.name ?: "",
            day?.cardioType to (day?.cardioNote ?: "")
        )
    }.flatMapLatest { (planId, name, cardio) ->
        val cardioType = cardio.first
        if (planId != null) {
            flow {
                emit(
                    TodayPlan(
                        dayOfWeek = dayIndex,
                        planId = planId,
                        planName = name,
                        exerciseCount = container.plans.planExercises(planId).size
                    )
                )
            }
        } else {
            flowOf(
                TodayPlan(
                    dayOfWeek = dayIndex,
                    cardioType = cardioType,
                    cardioNote = cardio.second,
                    cardioTargetMinutes = parseTargetMinutes(cardio.second)
                )
            )
        }
    }

    /** 从"爬坡 30 分钟"这类说明里取目标分钟数。 */
    private fun parseTargetMinutes(note: String): Int? =
        Regex("(\\d+)\\s*分钟").find(note)?.groupValues?.get(1)?.toIntOrNull()

    private val todayCountFlow = combine(
        container.workouts.observeCountOn(todayIso),
        container.cardio.observeCountOn(todayIso)
    ) { strength, cardio -> strength to cardio }

    private val weekFlow: Flow<WeekStats> = combine(
        container.workouts.observeSessions(),
        container.cardio.observeAll()
    ) { _, _ -> container.stats.week(weekFrom, weekTo) }

    val state: StateFlow<HomeUiState> = combine(
        todayPlanFlow,
        todayCountFlow,
        container.workouts.observeLastSession(),
        combine(
            container.cardio.observeLast(),
            weekFlow,
            container.cardio.observeDurationOn(todayIso)
        ) { cardio, week, duration -> Triple(cardio, week, duration) }
    ) { plan, counts, last, triple ->
        HomeUiState(
            dateLabel = Dates.humanDate(todayIso),
            todayPlan = plan,
            strengthDone = counts.first,
            cardioDone = counts.second,
            todayCardioSeconds = triple.third,
            lastSession = last,
            lastCardio = triple.first,
            week = triple.second
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState(dateLabel = Dates.humanDate(todayIso)))
}

@Composable
fun HomeScreen(
    onStartWorkout: (Long?) -> Unit,
    onStartCardio: (String) -> Unit,
    onOpenExercises: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenStats: () -> Unit
) {
    val container = appContainer()
    val vm: HomeViewModel = viewModel(factory = VmFactory { HomeViewModel(container) })
    val state by vm.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)) {
            Text("FitLog", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                state.dateLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 今日训练
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("今日训练", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        val plan = state.todayPlan
                        when {
                            plan == null -> Text("加载中…", style = MaterialTheme.typography.titleLarge)
                            plan.isRest -> {
                                Text("今天休息", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "休息日也可以自由记录一次训练",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            plan.isCardio -> {
                                Text(
                                    CardioType.of(plan.cardioType!!).label,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    plan.cardioNote.ifBlank { "今天安排有氧，完成后记一条" },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            else -> {
                                Text(plan.planName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                Text("${plan.exerciseCount} 个动作", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.todayPlan?.isCardio == true) {
                        Button(onClick = { onStartCardio(state.todayPlan!!.cardioType!!) }) {
                            Text("记录有氧")
                        }
                    } else {
                        Button(onClick = { onStartWorkout(state.todayPlan?.planId) }) {
                            Text(if (state.todayPlan?.planId != null) "开始今日训练" else "自由训练")
                        }
                    }

                }
            }
        }

        // 今日完成情况
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("今日完成", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${state.strengthDone}", style = MaterialTheme.typography.headlineSmall)
                        Text("力量训练（次）", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${state.cardioDone}", style = MaterialTheme.typography.headlineSmall)
                        Text("有氧训练（次）", style = MaterialTheme.typography.bodySmall)
                    }
                }
                // 有氧日也想加练力量时，直接开一次自由训练
                TextButton(onClick = { onStartWorkout(null) }) { Text("自由训练（不按计划）") }
            }
        }

        // 最近一次训练
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "最近一次训练",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenHistory) { Text("全部记录") }
                }
                val last = state.lastSession
                val lastCardio = state.lastCardio
                if (last == null && lastCardio == null) {
                    Text("还没有训练记录", style = MaterialTheme.typography.bodyMedium)
                } else {
                    if (last != null) {
                        Text(
                            "${Dates.humanDate(last.date)} · ${last.sourcePlanName.ifBlank { "自由训练" }}",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text("已保存的力量训练", style = MaterialTheme.typography.bodySmall)
                    }
                    if (lastCardio != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${Dates.humanDate(lastCardio.date)} · ${CardioType.of(lastCardio.type).label} " +
                                Dates.humanDuration(lastCardio.durationSec.toLong()),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        // 本周概览：只留一行摘要，详细数据在统计页
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "本周 ${state.week.totalCount} 次 · ${StatsCalc.formatVolume(state.week.volume)} kg" +
                        " · 有氧 ${Dates.humanDuration(state.week.cardioSeconds)}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenStats) { Text("统计") }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onOpenExercises, modifier = Modifier.weight(1f)) { Text("动作库") }
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.weight(1f)) { Text("设置") }
        }
    }
}
