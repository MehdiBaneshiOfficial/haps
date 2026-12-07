package com.haps.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.haps.app.AppIntents
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.haps.app.ui.screens.Day24Screen
import com.haps.app.ui.screens.EditorRequest
import com.haps.app.ui.screens.QuickEditorSheet
import com.haps.app.ui.screens.TimerScreen
import com.haps.app.ui.screens.GoalsScreen
import com.haps.app.ui.screens.HistoryScreen
import com.haps.app.ui.screens.HomeScreen
import com.haps.app.ui.screens.ScheduleScreen
import com.haps.app.ui.screens.SettingsScreen
import java.time.LocalDate

private data class Tab(val route: String, val label: String, val icon: ImageVector)

@Suppress("DEPRECATION")
private val tabs = listOf(
    Tab("home", "خانه", Icons.Filled.Home),
    Tab("schedule", "برنامه", Icons.Filled.DateRange),
    Tab("goals", "اهداف", Icons.Filled.CheckCircle),
    Tab("history", "تاریخچه", Icons.Filled.Refresh),
    Tab("settings", "تنظیمات", Icons.Filled.Settings),
)

private fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun HapsRoot(vm: MainViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }
    val now by vm.now.collectAsStateWithLifecycle()
    var editor by remember { mutableStateOf<EditorRequest?>(null) }
    fun openEditor(id: Long, date: LocalDate, start: Int = -1, end: Int = -1) { editor = EditorRequest(id, date, start, end) }

    val target by AppIntents.target.collectAsStateWithLifecycle()
    LaunchedEffect(target) {
        if (target == "timer") nav.navigate("timer") { launchSingleTop = true }
        if (target != null) AppIntents.target.value = null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = { nav.goTab(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                    )
                }
            }
        },
    ) { inner ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(inner)) {
            composable("home") {
                HomeScreen(
                    vm,
                    onOpenActivity = { id -> openEditor(id, now.toLocalDate()) },
                    onAddActivity = { openEditor(0, now.toLocalDate()) },
                    onOpenSchedule = { nav.goTab("schedule") },
                    onOpenGoals = { nav.goTab("goals") },
                    onOpenTimer = { nav.navigate("timer") { launchSingleTop = true } },
                    onOpenDay24 = { vm.day24Date.value = now.toLocalDate(); nav.navigate("day24") { launchSingleTop = true } },
                )
            }
            composable("schedule") {
                ScheduleScreen(vm, onOpenActivity = { a -> openEditor(a.id, a.date) }, onAdd = { d -> openEditor(0, d) }, onAddRange = { d, s, e -> openEditor(0, d, s, e) })
            }
            composable("goals") { GoalsScreen(vm) }
            composable("history") {
                HistoryScreen(vm, onOpenActivity = { a -> openEditor(a.id, a.date) }, onOpenDay24 = {
                    vm.day24Date.value = vm.historyDate.value
                    nav.navigate("day24") { launchSingleTop = true }
                })
            }
            composable("timer") { TimerScreen(vm, onClose = { nav.popBackStack() }) }
            composable("day24") { Day24Screen(vm, onClose = { nav.popBackStack() }) }
            composable("settings") { SettingsScreen(vm) }
        }
    }

    editor?.let { req -> QuickEditorSheet(vm, req, onClose = { editor = null }) }
}
