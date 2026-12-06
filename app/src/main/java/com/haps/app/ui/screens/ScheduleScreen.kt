package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityEntity
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.DateStrip
import com.haps.app.ui.components.DayTimeline
import com.haps.app.ui.components.StateContainer
import com.haps.app.util.fa
import java.time.LocalDate

@Composable
fun ScheduleScreen(vm: MainViewModel, onOpenActivity: (ActivityEntity) -> Unit, onAdd: (LocalDate) -> Unit, onAddRange: (LocalDate, Int, Int) -> Unit) {
    val date by vm.selectedDate.collectAsStateWithLifecycle()
    val state by vm.selectedState.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val today = now.toLocalDate()
    val isToday = date == today
    val scroll = rememberScrollState()
    val density = LocalDensity.current

    val loaded = state is UiState.Success
    LaunchedEffect(date, isToday, loaded) {
        if (!loaded) return@LaunchedEffect
        withFrameNanos { }
        val hour = if (isToday) (now.hour - 1).coerceAtLeast(0) else 7
        scroll.scrollTo(with(density) { (64.dp * hour).roundToPx() })
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            DateStrip(date, today, onSelect = { vm.selectedDate.value = it }, modifier = Modifier.padding(top = 4.dp))
            StateContainer(state) { day ->
                Column(Modifier.fillMaxSize()) {
                    Text(
                        if (day.activities.isEmpty()) "فعالیتی ثبت نشده؛ روی خط زمانی نگه دار و بکش تا بازه را انتخاب کنی."
                        else "${day.activities.size.fa()} فعالیت · ${day.progress.percent.fa()}٪ انجام‌شده",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                    DayTimeline(
                        activities = day.activities,
                        nowMinute = if (isToday) now.hour * 60 + now.minute else null,
                        scrollState = scroll,
                        onActivityClick = onOpenActivity,
                        onCreateRange = { s, e -> onAddRange(date, s, e) },
                    )
                }
            }
        }
        FloatingActionButton(
            onClick = { onAdd(date) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
        ) { Icon(Icons.Filled.Add, contentDescription = "افزودن فعالیت") }
    }
}
