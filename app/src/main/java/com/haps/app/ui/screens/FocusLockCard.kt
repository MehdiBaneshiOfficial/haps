package com.haps.app.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haps.app.data.ActivityCategory
import com.haps.app.guard.FocusLock
import com.haps.app.guard.GuardActivity
import com.haps.app.timer.TimerSession
import com.haps.app.util.fa

/**
 * «قفل تمرکز» روی صفحه‌ی تایمر: مدت دلخواه (پیش‌فرض = باقی‌مانده‌ی تایمر)، روشن/خاموش با یک لمس،
 * و گزینه‌ی خودکار برای هر تایمر مطالعه. قفل تایمر با پایان تایمر برداشته می‌شود.
 */
@Composable
fun FocusLockCard(s: TimerSession, remainingSec: Long, nowMs: Long) {
    val ctx = LocalContext.current
    val white = Color.White
    var lockMin by remember(s.startMillis) {
        mutableIntStateOf(if (remainingSec > 60) ((remainingSec + 59) / 60).toInt().coerceIn(5, 600) else FocusLock.lastMinutes(ctx))
    }
    var auto by remember { mutableStateOf(FocusLock.auto(ctx)) }
    var confirmOff by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val until = remember(tick, nowMs / 1000) { FocusLock.until(ctx) }
    val locked = until > nowMs

    fun turnOn() {
        if (!FocusLock.enable(ctx, lockMin, byTimer = true)) {
            Toast.makeText(ctx, "اول مجوزهای نگهبان را بده", Toast.LENGTH_LONG).show()
            ctx.startActivity(Intent(ctx, GuardActivity::class.java).putExtra("section", "permissions"))
        } else tick++
    }
    // تایمر مطالعه شروع شد و حالت خودکار روشن است
    LaunchedEffect(s.startMillis) {
        if (auto && s.category == ActivityCategory.STUDY && !FocusLock.active(ctx) && FocusLock.ready(ctx)) {
            FocusLock.enable(ctx, lockMin, byTimer = true); tick++
        }
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(white.copy(alpha = 0.18f)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (locked) "🔒" else "🔓", fontSize = 22.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("قفل تمرکز", style = MaterialTheme.typography.titleSmall, color = white)
                val left = ((until - nowMs) / 60_000).coerceAtLeast(0)
                Text(
                    if (locked) "فعال · ${left.toInt().fa()} دقیقه‌ی دیگر؛ بقیه‌ی اپ‌ها بسته‌اند"
                    else "بقیه‌ی اپ‌ها تا پایان مدت بسته می‌شوند",
                    style = MaterialTheme.typography.labelMedium, color = white.copy(alpha = 0.85f),
                )
            }
            // کلید روشن/خاموش
            Box(
                Modifier.width(54.dp).height(32.dp).clip(CircleShape).background(if (locked) white else white.copy(alpha = 0.28f))
                    .clickable { if (locked) confirmOff = true else turnOn() }.padding(4.dp),
                contentAlignment = if (locked) Alignment.CenterStart else Alignment.CenterEnd,
            ) { Box(Modifier.size(24.dp).clip(CircleShape).background(if (locked) com.haps.app.ui.theme.Clay.c.ac else white)) }
        }
        if (!locked) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stepper("−") { lockMin = (lockMin - 5).coerceAtLeast(5) }
                Text(
                    "${lockMin.fa()} دقیقه", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = white,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Stepper("+") { lockMin = (lockMin + 5).coerceAtMost(600) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (remainingSec > 60) Chip("تا پایان تایمر") { lockMin = ((remainingSec + 59) / 60).toInt().coerceIn(5, 600) }
                listOf(15, 30, 60).forEach { m -> Chip(m.fa()) { lockMin = m } }
            }
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable { auto = !auto; FocusLock.setAuto(ctx, auto) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(if (auto) white else white.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center,
                ) { if (auto) Text("✓", color = com.haps.app.ui.theme.Clay.c.ac, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                Spacer(Modifier.width(8.dp))
                Text("با هر تایمر مطالعه خودکار روشن شود", style = MaterialTheme.typography.labelMedium, color = white)
            }
        }
    }
    if (confirmOff) AlertDialog(
        onDismissRequest = { confirmOff = false },
        text = { Text("قفل را برداری و بقیه‌ی اپ‌ها باز شوند؟") },
        confirmButton = { TextButton(onClick = { FocusLock.disable(ctx); confirmOff = false; tick++ }) { Text("بله، بردار") } },
        dismissButton = { TextButton(onClick = { confirmOff = false }) { Text("نه، ادامه می‌دهم") } },
    )
}

@Composable
private fun Stepper(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.25f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    Text(
        label, style = MaterialTheme.typography.labelLarge, color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.22f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
