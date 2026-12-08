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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haps.app.domain.TimerMath
import com.haps.app.timer.TimerSession
import com.haps.app.ui.theme.Clay
import com.haps.app.ui.theme.OnGold
import com.haps.app.util.fa
import com.haps.app.util.formatDuration
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Full-screen timer, same visual language as Home's hero: a full green screen, one huge remaining-time number,
 * a wide progress bar, and big buttons. Turns amber once the planned time is over. Screen stays on.
 */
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
    val progress = TimerMath.progress(s.plannedMinutes, elapsed).coerceIn(0f, 1f)
    val bg = if (over) Color(0xFFB8741A) else c.ac
    val bgTop = if (over) Color(0xFF7A4A10) else c.acEdge
    val onBg = Color.White

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bgTop, bg)))
            .drawBehind {
                drawCircle(Color.White.copy(alpha = 0.09f), 170.dp.toPx(), Offset(size.width * 0.05f, size.height * 0.08f))
                drawCircle(Color.White.copy(alpha = 0.07f), 130.dp.toPx(), Offset(size.width * 0.95f, size.height * 0.92f))
            }
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top: minimize + what you're working on.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, contentDescription = "کوچک کن", tint = onBg) }
            Text(
                s.title, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1,
                style = MaterialTheme.typography.titleLarge, color = onBg,
            )
            Spacer(Modifier.size(44.dp))
        }

        Spacer(Modifier.weight(1f))

        // Centre: the time, nothing else competes with it.
        Text(
            if (over) "از برنامه گذشته" else "باقی‌مانده",
            style = MaterialTheme.typography.titleMedium, color = onBg.copy(alpha = 0.9f),
        )
        Text(
            TimerMath.formatClock(remaining), fontSize = 96.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFF1CF),
            lineHeight = 104.sp, textAlign = TextAlign.Center,
        )
        Text("${TimerMath.formatClock(elapsed)} گذشته", style = MaterialTheme.typography.titleSmall, color = onBg.copy(alpha = 0.85f))

        Spacer(Modifier.height(28.dp))

        // Wide progress bar with the planned length and percent at its ends.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("برنامه: ${formatDuration(s.plannedMinutes)}", style = MaterialTheme.typography.labelLarge, color = onBg)
                Text("${(progress * 100).roundToInt().fa()}٪", style = MaterialTheme.typography.labelLarge, color = onBg)
            }
            Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(progress).height(14.dp).clip(CircleShape).background(c.gold))
            }
        }

        Spacer(Modifier.weight(1f))

        // Bottom: big, thumb-reachable actions.
        if (s.activityId != null) {
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.22f)).clickable(onClick = onDone),
                contentAlignment = Alignment.Center,
            ) { Text("پایان و علامت «انجام شد»", style = MaterialTheme.typography.titleSmall, color = onBg) }
            Spacer(Modifier.height(10.dp))
        }
        Box(
            Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(24.dp)).background(c.gold).clickable(onClick = onStop),
            contentAlignment = Alignment.Center,
        ) { Text("پایان و ثبت", style = MaterialTheme.typography.titleMedium, color = OnGold) }
    }
}
