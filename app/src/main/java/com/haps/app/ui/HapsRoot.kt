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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.haps.app.ui.screens.ActivityEditorScreen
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

private const val EDITOR = "editor"
private const val EDITOR_ROUTE = "$EDITOR?id={id}&date={date}&start={start}&end={end}"

private fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private fun NavHostController.openEditor(id: Long, date: LocalDate, start: Int = -1, end: Int = -1) =
    navigate("$EDITOR?id=$id&date=${date.toEpochDay()}&start=$start&end=$end") { launchSingleTop = true }

@Composable
fun HapsRoot(vm: MainViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }
    val now by vm.now.collectAsStateWithLifecycle()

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
                    onOpenActivity = { id -> nav.openEditor(id, now.toLocalDate()) },
                    onAddActivity = { nav.openEditor(0, now.toLocalDate()) },
                    onOpenSchedule = { nav.goTab("schedule") },
                    onOpenGoals = { nav.goTab("goals") },
                )
            }
            composable("schedule") {
                ScheduleScreen(vm, onOpenActivity = { a -> nav.openEditor(a.id, a.date) }, onAdd = { d -> nav.openEditor(0, d) }, onAddRange = { d, s, e -> nav.openEditor(0, d, s, e) })
            }
            composable("goals") { GoalsScreen(vm) }
            composable("history") { HistoryScreen(vm, onOpenActivity = { a -> nav.openEditor(a.id, a.date) }) }
            composable("settings") { SettingsScreen(vm) }
            composable(
                EDITOR_ROUTE,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("date") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("start") { type = NavType.IntType; defaultValue = -1 },
                    navArgument("end") { type = NavType.IntType; defaultValue = -1 },
                ),
            ) { e ->
                val id = e.arguments?.getLong("id") ?: 0L
                val day = e.arguments?.getLong("date") ?: 0L
                ActivityEditorScreen(vm, id, if (day == 0L) now.toLocalDate() else LocalDate.ofEpochDay(day), onClose = { nav.popBackStack() },
                    initialStart = e.arguments?.getInt("start") ?: -1, initialEnd = e.arguments?.getInt("end") ?: -1)
            }
        }
    }
}
