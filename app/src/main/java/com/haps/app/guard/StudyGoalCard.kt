package com.haps.app.guard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.util.LocalSettings
import com.haps.app.util.toPersianDigits
import kotlinx.coroutines.launch

@Composable
fun StudyGoalCard() {
    val ctx = LocalContext.current
    val c = Clay.c
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var on by remember { mutableStateOf(StudyGoal.enabled(ctx)) }
    LaunchedEffect(Unit) { StudyGoal.refresh(ctx); version++ }
    val target = remember(version) { StudyGoal.target(ctx) }
    Column(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("📈 هدف مطالعه‌ی تدریجی", style = MaterialTheme.typography.titleMedium, color = c.tx)
        val line = when {
            !on -> "خاموشه. اگر روشنش کنی، هدف روزانه رو آروم‌آروم بالا می‌برم تا به هدف نهایی‌ات برسی."
            target == null -> "بعد از یک هفته ثبت مطالعه، هدف هفتگی‌ات رو می‌سازم."
            else -> "هدف امروز: ${DailyGoal.current(ctx)} دقیقه. پایه‌ی این هفته: $target دقیقه (هدف نهایی: ${LocalSettings.studyGoal.value}). ${StudyGoal.why(ctx)}"
        }
        Text(line.toPersianDigits(), style = MaterialTheme.typography.bodyLarge, color = c.tx)
        TextButton({
            on = !on
            StudyGoal.setEnabled(ctx, on)
            scope.launch { StudyGoal.refresh(ctx); version++ }
            version++
        }) { Text(if (on) "خاموش کردن" else "روشن کردن", color = c.ac) }
    }
}
