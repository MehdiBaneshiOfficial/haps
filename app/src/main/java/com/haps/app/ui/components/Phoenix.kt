package com.haps.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.haps.app.R
import com.haps.app.domain.CoachMood
import com.haps.app.ui.theme.Clay

/**
 * The Haps mascot: a cartoon phoenix (قفنوس). One sticker per mood; screens pick the mood that matches
 * what is happening (goal reached, reading, sleeping, empty screen...). Duolingo-owl style: it appears at
 * emotional moments only, never as a popup.
 */
enum class PhoenixMood(@DrawableRes val res: Int) {
    HAPPY(R.drawable.phoenix_happy),         // wings open: goal reached, session finished
    FOCUSED(R.drawable.phoenix_focused),     // determined: timer running, "let's go"
    THINKING(R.drawable.phoenix_thinking),   // empty states, "what now?"
    SLEEPING(R.drawable.phoenix_sleeping),   // night, sleep stats
    READING(R.drawable.phoenix_reading),     // studying
    SURPRISED(R.drawable.phoenix_surprised),
    REMINDER(R.drawable.phoenix_reminder),
    REPLAN(R.drawable.phoenix_replan),
    BREAK(R.drawable.phoenix_break),
    ACHIEVEMENT(R.drawable.phoenix_achievement),
}

fun CoachMood.phoenix() = when (this) {
    CoachMood.HAPPY -> PhoenixMood.HAPPY
    CoachMood.FOCUSED -> PhoenixMood.FOCUSED
    CoachMood.THINKING -> PhoenixMood.THINKING
    CoachMood.SLEEPING -> PhoenixMood.SLEEPING
    CoachMood.READING -> PhoenixMood.READING
    CoachMood.SURPRISED -> PhoenixMood.SURPRISED
}

/** The phoenix sticker. Size it with [modifier] (it scales to fit). Idles with a soft bob (or "breathes" while asleep). */
@Composable
fun Phoenix(mood: PhoenixMood, modifier: Modifier = Modifier, animate: Boolean = true) {
    val t = rememberInfiniteTransition(label = "phoenix")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (mood == PhoenixMood.SLEEPING) 2600 else 1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    Crossfade(
        targetState = mood, label = "mood",
        modifier = modifier.graphicsLayer {
            if (animate) {
                transformOrigin = TransformOrigin(0.5f, 1f)
                if (mood == PhoenixMood.SLEEPING) {
                    val s = 1f + p * 0.03f
                    scaleX = s; scaleY = s
                } else {
                    translationY = -p * 5.dp.toPx()
                }
            }
        },
    ) { m ->
        Image(painterResource(m.res), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

/** A white speech bubble whose tail points at the phoenix sitting at the start side of the row. */
@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier, fill: Color = Clay.c.tint, ink: Color = Clay.c.tx) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = ink,
        modifier = modifier
            .drawBehind {
                val tail = 8.dp.toPx()
                drawRoundRect(fill, cornerRadius = CornerRadius(18.dp.toPx()))
                val rtl = layoutDirection == LayoutDirection.Rtl
                val x = if (rtl) size.width else 0f
                val dir = if (rtl) 1f else -1f
                val mid = size.height / 2f
                val path = Path().apply {
                    moveTo(x - dir * 2.dp.toPx(), mid - tail)
                    lineTo(x + dir * tail * 1.2f, mid)
                    lineTo(x - dir * 2.dp.toPx(), mid + tail)
                    close()
                }
                drawPath(path, fill)
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** A small chunky card: phoenix on one side, a title and an optional line on the other. Used for empty and "all done" states. */
@Composable
fun PhoenixNote(mood: PhoenixMood, title: String, body: String? = null, modifier: Modifier = Modifier) {
    val c = Clay.c
    Row(
        modifier.fillMaxWidth().clay(20.dp, 4.dp).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Phoenix(mood, Modifier.size(68.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx)
            if (body != null) Text(body, style = MaterialTheme.typography.labelMedium, color = c.sub)
        }
    }
}
