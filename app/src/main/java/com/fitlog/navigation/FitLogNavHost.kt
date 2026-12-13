package com.fitlog.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fitlog.AppContainer
import com.fitlog.FitLogApp
import com.fitlog.presentation.cardio.CardioScreen
import com.fitlog.presentation.exercise.ExerciseLibraryScreen
import com.fitlog.presentation.history.HistoryDetailScreen
import com.fitlog.presentation.history.HistoryScreen
import com.fitlog.presentation.home.HomeScreen
import com.fitlog.presentation.plan.PlanEditScreen
import com.fitlog.presentation.plan.PlanScreen
import com.fitlog.presentation.settings.SettingsScreen
import com.fitlog.presentation.statistics.StatsScreen
import com.fitlog.presentation.workout.WorkoutScreen
import com.fitlog.util.Dates

object Routes {
    const val HOME = "home"
    const val PLAN = "plan"
    const val HISTORY = "history"
    const val STATS = "stats"
    const val EXERCISES = "exercises"
    const val SETTINGS = "settings"
    const val PLAN_EDIT = "plan_edit/{planId}"
    const val SESSION_DETAIL = "session/{sessionId}"
    const val WORKOUT = "workout?date={date}&planId={planId}&sessionId={sessionId}"
    const val CARDIO = "cardio?date={date}&cardioId={cardioId}&type={type}"

    fun planEdit(planId: Long) = "plan_edit/$planId"
    fun sessionDetail(sessionId: Long) = "session/$sessionId"
    fun workout(date: String, planId: Long? = null, sessionId: Long? = null) =
        "workout?date=$date&planId=${planId ?: -1}&sessionId=${sessionId ?: -1}"

    fun cardio(date: String, cardioId: Long? = null, type: String? = null) =
        "cardio?date=$date&cardioId=${cardioId ?: -1}&type=${type ?: ""}"
}

/** 轻量 ViewModel 工厂：仓库通过 AppContainer 手动注入，不引入 DI 框架。 */
class VmFactory<T : ViewModel>(private val build: () -> T) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = build() as VM
}

@Composable
fun appContainer(): AppContainer =
    (LocalContext.current.applicationContext as FitLogApp).container

@Composable
fun FitLogNavHost() {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val tabs = listOf(
        Triple(Routes.HOME, "首页", Icons.Default.Home),
        Triple(Routes.PLAN, "计划", Icons.Default.List),
        Triple(Routes.HISTORY, "记录", Icons.Default.DateRange),
        Triple(Routes.STATS, "统计", Icons.Default.Star)
    )
    val showBottomBar = currentRoute in tabs.map { it.first }

    val container = appContainer()
    val rest by container.restTimer.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var restRemaining by remember { mutableIntStateOf(0) }

    LaunchedEffect(rest.endAt) {
        if (rest.endAt <= 0L) return@LaunchedEffect
        while (true) {
            val left = rest.remainingSeconds()
            restRemaining = left
            if (left <= 0) {
                container.restTimer.stop()
                vibrateRest(context)
                break
            }
            delay(300)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { (route, label, icon) ->
                        NavigationBarItem(
                            selected = currentRoute == route,
                            onClick = {
                                nav.navigate(route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(icon as ImageVector, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .statusBarsPadding()
        ) {
            if (rest.endAt > 0L) {
                RestBar(
                    remaining = restRemaining,
                    onExtend = { container.restTimer.extend(15) },
                    onSkip = { container.restTimer.stop() }
                )
            }
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                modifier = Modifier.weight(1f)
            ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onStartWorkout = { planId -> nav.navigate(Routes.workout(Dates.format(Dates.today()), planId)) },
                    onStartCardio = { type -> nav.navigate(Routes.cardio(Dates.format(Dates.today()), type = type)) },
                    onOpenExercises = { nav.navigate(Routes.EXERCISES) },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onOpenHistory = { nav.navigate(Routes.HISTORY) { launchSingleTop = true } },
                    onOpenStats = { nav.navigate(Routes.STATS) { launchSingleTop = true } }
                )
            }
            composable(Routes.PLAN) {
                PlanScreen(
                    onEditPlan = { planId -> nav.navigate(Routes.planEdit(planId)) },
                    onOpenExercises = { nav.navigate(Routes.EXERCISES) }
                )
            }
            composable(Routes.HISTORY) {
                HistoryScreen(
                    onOpenSession = { id -> nav.navigate(Routes.sessionDetail(id)) },
                    onOpenCardio = { id, date -> nav.navigate(Routes.cardio(date, id)) },
                    onAddCardio = { date -> nav.navigate(Routes.cardio(date)) }
                )
            }
            composable(Routes.STATS) {
                StatsScreen()
            }
            composable(Routes.EXERCISES) {
                ExerciseLibraryScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onBack = { nav.popBackStack() })
            }
            composable(
                route = Routes.PLAN_EDIT,
                arguments = listOf(navArgument("planId") { type = NavType.LongType })
            ) { entry ->
                PlanEditScreen(
                    planId = entry.arguments?.getLong("planId") ?: -1L,
                    onBack = { nav.popBackStack() }
                )
            }
            composable(
                route = Routes.SESSION_DETAIL,
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
            ) { entry ->
                HistoryDetailScreen(
                    sessionId = entry.arguments?.getLong("sessionId") ?: -1L,
                    onEdit = { id, date -> nav.navigate(Routes.workout(date, sessionId = id)) },
                    onBack = { nav.popBackStack() }
                )
            }
            composable(
                route = Routes.WORKOUT,
                arguments = listOf(
                    navArgument("date") {
                        type = NavType.StringType
                        defaultValue = Dates.format(Dates.today())
                    },
                    navArgument("planId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("sessionId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    }
                )
            ) { entry ->
                val planId = entry.arguments?.getLong("planId")?.takeIf { it > 0 }
                val sessionId = entry.arguments?.getLong("sessionId")?.takeIf { it > 0 }
                WorkoutScreen(
                    date = entry.arguments?.getString("date") ?: Dates.format(Dates.today()),
                    planId = planId,
                    sessionId = sessionId,
                    onBack = { nav.popBackStack() }
                )
            }
            composable(
                route = Routes.CARDIO,
                arguments = listOf(
                    navArgument("date") {
                        type = NavType.StringType
                        defaultValue = Dates.format(Dates.today())
                    },
                    navArgument("cardioId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("type") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                CardioScreen(
                    date = entry.arguments?.getString("date") ?: Dates.format(Dates.today()),
                    cardioId = entry.arguments?.getLong("cardioId")?.takeIf { it > 0 },
                    initialType = entry.arguments?.getString("type")?.takeIf { it.isNotBlank() },
                    onBack = { nav.popBackStack() }
                )
            }
            }
        }
    }
}

/** 组间休息条：任何页面都能看到剩余时间、加时或跳过。 */
@Composable
private fun RestBar(remaining: Int, onExtend: () -> Unit, onSkip: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "休息 ${"%d:%02d".format(remaining / 60, remaining % 60)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onExtend) { Text("+15s") }
            TextButton(onClick = onSkip) { Text("跳过") }
        }
    }
}

/** 休息结束提醒：短震动。 */
private fun vibrateRest(context: android.content.Context) {
    val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        (context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE)
            as android.os.VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as android.os.Vibrator
    }
    @Suppress("DEPRECATION")
    vibrator.vibrate(android.os.VibrationEffect.createOneShot(400, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
}
