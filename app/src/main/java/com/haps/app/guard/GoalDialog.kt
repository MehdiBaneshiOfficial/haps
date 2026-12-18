package com.haps.app.guard

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haps.app.domain.DailyGoalAdvisor
import com.haps.app.ui.theme.Clay
import com.haps.app.util.LocalSettings
import com.haps.app.util.toPersianDigits

private fun label(m: Int) = (if (m < 60) "$m دقیقه" else "${m / 60} ساعت" + if (m % 60 > 0) " و ${m % 60} دقیقه" else "").toPersianDigits()

@Composable
private fun Stepper(value: Int, onChange: (Int) -> Unit) {
    val c = Clay.c
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({ onChange((value - DailyGoalAdvisor.STEP).coerceAtLeast(DailyGoalAdvisor.MIN)) }) { Text("−", fontSize = 28.sp, color = c.ac) }
        Text(label(value), fontSize = 18.sp, color = c.tx)
        TextButton({ onChange((value + DailyGoalAdvisor.STEP).coerceAtMost(DailyGoalAdvisor.MAX)) }) { Text("+", fontSize = 28.sp, color = c.ac) }
    }
}

/** اولین ورود هر روز: پیشنهاد استاد و پرسیدن نظر کاربر */
@Composable
fun MorningGoalCard(onHandled: () -> Unit) {
    val ctx = LocalContext.current
    var suggestion by remember { mutableStateOf<DailyGoalAdvisor.Suggestion?>(null) }
    var value by remember { mutableIntStateOf(0) }
    var resumes by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
    LaunchedEffect(resumes) {
        if (suggestion == null && DailyGoal.shouldAsk(ctx)) DailyGoal.suggest(ctx).let { value = it.minutes; suggestion = it }
    }
    val s = suggestion ?: return
    val c = Clay.c
    fun close() { DailyGoal.markAsked(ctx); suggestion = null; onHandled() }
    androidx.compose.material3.Surface(
        color = c.bg, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("امروز چقدر درس بخونیم؟", color = c.tx)
            Text("پیشنهاد من برای امروز ${label(s.minutes)}ه. ${s.why.toPersianDigits()}", color = c.sub)
            Stepper(value) { value = it }
            Row {
                TextButton({ DailyGoal.choose(ctx, value); close() }) { Text("همین خوبه", color = c.ac) }
                TextButton({ close() }) { Text("بعداً", color = c.sub) }
            }
        }
    }
}

/** ویرایش هدف از صفحه‌ی اصلی */
@Composable
fun GoalEditorDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val c = Clay.c
    var today by remember { mutableIntStateOf(DailyGoal.current(ctx)) }
    var cap by remember { mutableIntStateOf(LocalSettings.studyGoal.value) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("هدف مطالعه") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("هدف امروز", color = c.sub)
                Stepper(today) { today = it }
                Text("هدف نهایی (استاد کم‌کم به آن می‌رساندت)", color = c.sub)
                Stepper(cap) { cap = it }
            }
        },
        confirmButton = {
            TextButton({ LocalSettings.setStudyGoal(cap); DailyGoal.choose(ctx, today); onClose() }) { Text("ذخیره", color = c.ac) }
        },
        dismissButton = { TextButton(onClose) { Text("انصراف", color = c.sub) } },
    )
}
