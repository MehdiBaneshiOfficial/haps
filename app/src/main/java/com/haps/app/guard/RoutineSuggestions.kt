package com.haps.app.guard

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haps.app.HapsApp
import com.haps.app.data.RecurrenceRuleEntity
import com.haps.app.domain.RoutineAdvisor
import com.haps.app.domain.UserProfile
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.util.toPersianDigits
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object RoutineSuggestions {
    private fun prefs(c: Context) = c.getSharedPreferences("routine_ideas", Context.MODE_PRIVATE)

    fun dismiss(c: Context, id: String) = prefs(c).edit().putBoolean(id, true).apply()

    suspend fun load(c: Context): List<RoutineAdvisor.Suggestion> {
        val repo = (c.applicationContext as HapsApp).repository
        val today = LocalDate.now()
        val day = today.toEpochDay()
        repo.materialize(today, today.plusDays(7))
        val data = repo.observeRange(today.minusDays(UserProfile.WINDOW.toLong()), today.plusDays(7)).first()
        val profile = UserProfile.build(data.activities, data.entries, day)
        val titles = repo.observeRules().first().filter { it.untilEpochDay?.let { u -> u >= day } != false }.map { it.title }
        val busy = data.activities.filter { it.dateEpochDay >= day }.map { it.startMinute to it.endMinute }
        return RoutineAdvisor.suggest(titles, busy, profile.wakeMinute, Sleep.tonight(c) ?: profile.bedMinute)
            .filter { !prefs(c).getBoolean(it.idea.id, false) }
    }

    /** هر روزِ هفته، به‌صورت برنامه‌ی تکرارشونده؛ پس یادآوری و آمار خودش را دارد. */
    suspend fun accept(c: Context, idea: RoutineAdvisor.Idea, start: Int, minutes: Int) {
        val today = LocalDate.now()
        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        val from = if (start > now) today else today.plusDays(1)
        (c.applicationContext as HapsApp).repository.createRule(
            RecurrenceRuleEntity(
                title = idea.title, startMinute = start, endMinute = start + minutes, category = idea.category,
                weekdayMask = 127, fromEpochDay = from.toEpochDay(), taskType = "routine",
            ),
            today.plusDays(30),
        )
    }
}

@Composable
fun RoutineSuggestionCards() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(emptyList<RoutineAdvisor.Suggestion>()) }
    LaunchedEffect(Unit) { list = RoutineSuggestions.load(ctx) }
    list.forEach { s ->
        key(s.idea.id) {
            val c = Clay.c
            var start by remember { mutableIntStateOf(s.start) }
            var minutes by remember { mutableIntStateOf(s.idea.minutes) }
            Column(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("💡 پیشنهاد: ${s.idea.title}", style = MaterialTheme.typography.titleMedium, color = c.tx)
                Text(s.idea.why, style = MaterialTheme.typography.bodyMedium, color = c.sub)
                Row {
                    TextButton({ start = (start - 30).coerceAtLeast(0) }) { Text("زودتر", color = c.ac) }
                    TextButton({}, enabled = false) { Text("ساعت ${Sleep.text(start)}".toPersianDigits(), color = c.tx) }
                    TextButton({ start = (start + 30).coerceAtMost(1440 - minutes) }) { Text("دیرتر", color = c.ac) }
                }
                Row {
                    TextButton({ minutes = (minutes - 5).coerceAtLeast(10) }) { Text("کمتر", color = c.ac) }
                    TextButton({}, enabled = false) { Text("$minutes دقیقه".toPersianDigits(), color = c.tx) }
                    TextButton({ minutes = (minutes + 5).coerceAtMost(1440 - start) }) { Text("بیشتر", color = c.ac) }
                }
                Row {
                    TextButton({
                        list = list - s
                        scope.launch { RoutineSuggestions.accept(ctx, s.idea, start, minutes) }
                    }) { Text("✓ هر روز بچین", color = c.ac) }
                    TextButton({ RoutineSuggestions.dismiss(ctx, s.idea.id); list = list - s }) { Text("نمی‌خوام", color = c.sub) }
                }
            }
        }
    }
}
