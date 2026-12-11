package com.haps.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.util.LocalSettings
import com.haps.app.util.SleepDetector
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes
import java.time.Instant
import java.time.ZoneId

private fun clock(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime().let { formatMinutes(it.hour * 60 + it.minute) }

private fun dur(min: Int) = if (min % 60 == 0) "${(min / 60).fa()} ساعت" else "${(min / 60).fa()} ساعت و ${(min % 60).fa()} دقیقه"

/**
 * Home card for the automatic sleep guess. Re-checks every time Home comes back (also after the user grants access).
 * Without access it offers to turn it on once; with a fresh guess it asks "is this right?".
 */
@Composable
fun SleepCard(vm: MainViewModel) {
    val c = Clay.c
    val ctx = LocalContext.current
    LifecycleResumeEffect(Unit) { vm.checkSleep(); onPauseOrDispose { } }
    val p by vm.sleepProposal.collectAsStateWithLifecycle()
    val access by vm.sleepAccess.collectAsStateWithLifecycle()
    var askHidden by remember { mutableStateOf(LocalSettings.sleepAskDismissed) }
    var editing by remember { mutableStateOf(false) }

    val proposal = p
    if (proposal != null) {
        Column(Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🌙 خوابِ دیشبت رو این‌طوری ثبت کردم", style = MaterialTheme.typography.titleSmall, color = c.tx)
            Text(
                "از ${clock(proposal.sleepMs)} تا ${clock(proposal.wakeMs)} · ${dur(((proposal.wakeMs - proposal.sleepMs) / 60_000).toInt())}",
                style = MaterialTheme.typography.titleMedium, color = c.ac,
            )
            Text(
                "آخرین باری که با گوشی کار کردی + ۱۵ دقیقه، تا اولین باری که صبح برش داشتی.",
                style = MaterialTheme.typography.labelSmall, color = c.sub,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("درسته ✓", c.ac) { vm.confirmSleep() }
                Chip("تغییر ساعت", c.tx) { editing = true }
                Chip("خواب نبود", c.danger) { vm.rejectSleep() }
            }
        }
        if (editing) SleepEditDialog(proposal.sleepMs, proposal.wakeMs, onDismiss = { editing = false }) { s, w ->
            vm.editSleep(s, w); editing = false
        }
    } else if (!access && !askHidden) {
        Column(Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🌙 خوابت رو خودم ثبت کنم؟", style = MaterialTheme.typography.titleSmall, color = c.tx)
            Text(
                "از روی آخرین و اولین استفاده از گوشی، ساعت خواب و بیداریت رو حدس می‌زنم و صبح ازت می‌پرسم درسته یا نه. " +
                    "برای این کار در صفحهٔ بعد «هاپس» رو پیدا کن و «دسترسی به میزان استفاده» رو روشن کن. فقط زمان‌ها خونده می‌شن، نه محتوای برنامه‌ها.",
                style = MaterialTheme.typography.labelMedium, color = c.sub,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("روشن کن", c.ac) { runCatching { ctx.startActivity(SleepDetector.settingsIntent()) } }
                Chip("نه، ممنون", c.sub) { LocalSettings.sleepAskDismissed = true; askHidden = true }
            }
        }
    }
}

@Composable
private fun Chip(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = color,
        modifier = Modifier.clay(12.dp, 3.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun SleepEditDialog(sleep0: Long, wake0: Long, onDismiss: () -> Unit, onSave: (Long, Long) -> Unit) {
    val c = Clay.c
    var s by remember { mutableLongStateOf(sleep0) }
    var w by remember { mutableLongStateOf(wake0) }
    val step = 15 * 60_000L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساعت خواب و بیداری") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Stepper("خوابیدم", clock(s), { s -= step }, { if (s + step < w) s += step })
                Stepper("بیدار شدم", clock(w), { if (w - step > s) w -= step }, { if (w + step <= System.currentTimeMillis()) w += step })
                Text("مدت: ${dur(((w - s) / 60_000).toInt())}", style = MaterialTheme.typography.labelMedium, color = c.sub)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(s, w) }) { Text("ذخیره", color = c.ac) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف", color = c.sub) } },
    )
}

@Composable
private fun Stepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit) {
    val c = Clay.c
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = c.tx)
        Chip("−", c.tx, minus)
        Text(value, style = MaterialTheme.typography.titleMedium, color = c.tx)
        Chip("+", c.tx, plus)
    }
}
