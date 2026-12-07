package com.haps.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haps.app.domain.TimerMath
import com.haps.app.timer.TimerSession
import com.haps.app.ui.components.ClayIconButton
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa
import com.haps.app.util.formatDuration
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Full-screen timer: one big ring with the remaining time, one big stop button. Screen stays on. */
@Composable
fun FocusScreen(s: TimerSession, onClose: () -> Unit, onStop: () -> Unit, onDone: () -> Unit) {
    val c = Clay.c
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(onBack = onClose)

    val nowMs by produceState(System.currentTimeMillis(), s.startMillis) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }
    val elapsed = ((nowMs - s.startMillis) / 1000).coerceAtLeast(0)
    val remaining = TimerMath.remainingSeconds(s.plannedMinutes, elapsed)
    val over = remaining < 0
    val progress = TimerMath.progress(s.plannedMinutes, elapsed)

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ClayIconButton(Icons.Filled.Close, "کوچک کن", onClose)
            Text(
                s.title, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1,
                style = MaterialTheme.typography.titleMedium, color = c.tx,
            )
            Spacer(Modifier.size(42.dp))
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().clay(150.dp, 12.dp))
            Ring(progress, Modifier.size(262.dp), stroke = 12.dp, color = if (over) c.danger else c.ac)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (over) "از برنامه گذشته" else "باقی‌مانده", style = MaterialTheme.typography.labelMedium, color = c.sub)
                Text(TimerMath.formatClock(remaining), style = MaterialTheme.typography.displaySmall, color = c.tx)
                Text("${TimerMath.formatClock(elapsed)} گذشته", style = MaterialTheme.typography.labelMedium, color = c.sub)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip(formatDuration(s.plannedMinutes))
            Chip("${(progress * 100).roundToInt().fa()}٪")
        }
        Spacer(Modifier.weight(1f))
        StopButton(84.dp, onStop)
        Spacer(Modifier.height(8.dp))
        Text("پایان و ثبت", style = MaterialTheme.typography.labelMedium, color = c.sub)
        if (s.activityId != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                "پایان و علامت «انجام شد»", style = MaterialTheme.typography.labelLarge, color = c.ac,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onDone).padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Chip(text: String) {
    val c = Clay.c
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = c.tx,
        modifier = Modifier.background(c.tint.copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}
