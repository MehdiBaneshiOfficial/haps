package com.haps.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.util.formatDuration

/** What a finished timer session looked like (shown once, on the celebration screen). */
data class Celebration(val title: String, val minutes: Int, val done: Boolean)

/**
 * Duolingo-style "lesson complete" screen: the phoenix pops in with open wings, one line of praise,
 * two stat tiles and a single big green button. Appears only after the person ends a timer themselves.
 */
@Composable
fun CelebrationScreen(cel: Celebration, onContinue: () -> Unit) {
    val c = Clay.c
    BackHandler(onBack = onContinue)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop by animateFloatAsState(
        if (shown) 1f else 0.2f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow), label = "pop",
    )
    val headline = when {
        cel.done -> "کارت انجام شد!"
        cel.minutes >= 45 -> "عالی بود!"
        cel.minutes >= 20 -> "آفرین!"
        else -> "شروع خوبی بود!"
    }
    val sub = when {
        cel.minutes >= 45 -> "یه جلسه‌ی کامل و جدی پشت سر گذاشتی."
        cel.minutes >= 20 -> "هر جلسه، یه قدم نزدیک‌تر به هدفت."
        else -> "کوتاه هم حساب میشه؛ مهم اینه که شروع کردی."
    }
    Column(
        Modifier.fillMaxSize().background(c.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Phoenix(
            PhoenixMood.ACHIEVEMENT,
            Modifier.size(230.dp).graphicsLayer { scaleX = pop; scaleY = pop; alpha = pop.coerceIn(0f, 1f) },
        )
        Spacer(Modifier.height(18.dp))
        Text(headline, style = MaterialTheme.typography.headlineMedium, color = c.ac, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(Modifier.weight(1f), "زمان ثبت‌شده", if (cel.minutes <= 0) "—" else formatDuration(cel.minutes))
            StatTile(Modifier.weight(1f), "فعالیت", cel.title)
        }
        Spacer(Modifier.weight(1.2f))
        Text(
            "ادامه", style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clayAccent(18.dp, 4.dp).clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onContinue).padding(vertical = 16.dp),
        )
    }
}

@Composable
private fun StatTile(modifier: Modifier, label: String, value: String) {
    val c = Clay.c
    Column(modifier.clay(16.dp, 4.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.sub)
        Text(value, style = MaterialTheme.typography.titleSmall, color = c.tx, maxLines = 1)
    }
}
