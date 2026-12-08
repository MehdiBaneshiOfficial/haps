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

    Column(
        Modifier.fillMaxSize().background(c.bg)
            .drawBehind {
                // A soft gold glow behind the number.
                drawCircle(
                    Brush.radialGradient(listOf(c.ac.copy(alpha = 0.20f), Color.Transparent), Offset(size.width / 2, size.height * 0.42f), size.width * 0.9f),
                    size.width * 0.9f, Offset(size.width / 2, size.height * 0.42f),
                )
            }
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(c.tint).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, contentDescription = "کوچک کن", tint = c.tx) }
            Text(
                s.title, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1,
                style = MaterialTheme.typography.titleLarge, color = c.tx,
            )
            Spacer(Modifier.size(44.dp))
        }

        Spacer(Modifier.weight(1f))

        Text(
            if (over) "از برنامه گذشته" else "باقی‌مانده",
            style = MaterialTheme.typography.titleMedium, color = if (over) c.brand else c.sub,
        )
        Text(
            TimerMath.formatClock(remaining), fontSize = 96.sp, fontWeight = FontWeight.Bold, color = c.ac,
            lineHeight = 104.sp, textAlign = TextAlign.Center,
        )
        Text("${TimerMath.formatClock(elapsed)} گذشته", style = MaterialTheme.typography.titleSmall, color = c.sub)

        Spacer(Modifier.height(28.dp))

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("برنامه: ${formatDuration(s.plannedMinutes)}", style = MaterialTheme.typography.labelLarge, color = c.tx)
                Text("${(progress * 100).roundToInt().fa()}٪", style = MaterialTheme.typography.labelLarge, color = c.tx)
            }
            Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(c.tint2)) {
                Box(Modifier.fillMaxWidth(progress).height(12.dp).clip(CircleShape).background(if (over) c.brand else c.ac))
            }
        }

        Spacer(Modifier.weight(1f))

        if (s.activityId != null) {
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(c.tint2).clickable(onClick = onDone),
                contentAlignment = Alignment.Center,
            ) { Text("پایان و علامت «انجام شد»", style = MaterialTheme.typography.titleSmall, color = c.ac) }
            Spacer(Modifier.height(10.dp))
        }
        // Finishing is the one place the brand red signs the screen.
        Box(
            Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(22.dp)).background(c.brand).clickable(onClick = onStop),
            contentAlignment = Alignment.Center,
        ) { Text("پایان و ثبت", style = MaterialTheme.typography.titleMedium, color = Color.White) }
    }
}
