package com.haps.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.CoachFeedback
import com.haps.app.domain.CoachTone
import com.haps.app.domain.CoachMessage
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.phoenix
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa
import kotlinx.coroutines.delay



/**
 * The coach on Home. It re-analyses every minute; when what it wants to say changes it "thinks" for a moment and
 * types the new message. "چرا؟" shows the evidence; "بعدی" walks through the other observations; "الان نه" hides one for today.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachCard(vm: MainViewModel, onOpenTimer: () -> Unit, onOpenStats: () -> Unit) {
    val c = Clay.c
    val all by vm.coach.collectAsStateWithLifecycle()
    if (all.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    val msg: CoachMessage = all[index.coerceIn(0, all.lastIndex)]
    val memory by vm.coachMemory.state.collectAsStateWithLifecycle()
    val messageText = if (msg.priority >= 70 || msg.actions.isEmpty()) msg.text else when (memory.tone) {
        CoachTone.DEFAULT -> msg.text
        CoachTone.SUPPORTIVE -> "اگه برات شدنیه، این پیشنهاد رو در نظر بگیر. " + msg.text
        CoachTone.DIRECT -> "پیشنهاد من برای الان اینه. " + msg.text
    }
    var why by remember(msg.key) { mutableStateOf(false) }

    // "thinking…" then typing, only when the message itself changes (not every minute).
    var thinking by remember { mutableStateOf(true) }
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(msg.key, messageText) {
        thinking = true; shown = 0
        delay(700)
        thinking = false
        while (shown < messageText.length) { shown = (shown + 2).coerceAtMost(messageText.length); delay(16) }
    }

    LaunchedEffect(msg.key, thinking) {
        if (!thinking) vm.recordCoach(msg.key)
    }

    Column(
        Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(14.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val pose = when (msg.key) {
                "long_session" -> PhoenixMood.BREAK
                "goal_done", "streak" -> PhoenixMood.ACHIEVEMENT
                "goal_pace", "empty_day" -> PhoenixMood.REPLAN
                else -> if (msg.key.startsWith("soon_")) PhoenixMood.REMINDER else msg.mood.phoenix()
            }
            Phoenix(pose, Modifier.size(54.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(c.ac))
                    Text("پیشنهاد استاد برای الان", style = MaterialTheme.typography.labelMedium, color = c.sub, modifier = Modifier.weight(1f))
                    if (all.size > 1) Text(
                        "بعدی · ${(index + 1).fa()}/${all.size.fa()}", style = MaterialTheme.typography.labelMedium, color = c.ac,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { index = (index + 1) % all.size }.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (thinking) Text("دارم برنامه‌ات رو نگاه می‌کنم…", style = MaterialTheme.typography.bodyMedium, color = c.sub)
                else Text(messageText.take(shown), style = MaterialTheme.typography.bodyLarge, color = c.tx)
            }
        }

        AnimatedVisibility(why && !thinking) {
            Text(
                "🔍 " + msg.why, style = MaterialTheme.typography.labelMedium, color = c.sub,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.tint).padding(10.dp),
            )
        }

        if (!thinking && shown >= messageText.length) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                msg.actions.forEachIndexed { i, a ->
                    Text(
                        a.label, style = MaterialTheme.typography.labelLarge, color = if (i == 0) Color.White else c.tx, maxLines = 1,
                        modifier = Modifier.then(if (i == 0) Modifier.clayAccent(12.dp, 3.dp) else Modifier.clay(12.dp, 3.dp))
                            .clip(RoundedCornerShape(12.dp)).clickable {
                                if (a is com.haps.app.domain.CoachAction.OpenStats) {
                                    onOpenStats()
                                    vm.recordCoach(msg.key, CoachFeedback.APPLIED)
                                } else vm.runCoach(msg.key, a, onOpenTimer)
                                vm.dismissCoach(msg.key); index = 0
                            }.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                Chip2(if (why) "بستن" else "چرا؟") { why = !why }
                Chip2("مفید بود") {
                    vm.recordCoach(msg.key, CoachFeedback.HELPFUL)
                    vm.dismissCoach(msg.key)
                    index = 0
                }
                Chip2("مفید نبود") {
                    vm.recordCoach(msg.key, CoachFeedback.UNHELPFUL)
                    vm.dismissCoach(msg.key)
                    index = 0
                }
                if (msg.priority > 1) Chip2("الان نه") {
                    vm.recordCoach(msg.key, CoachFeedback.LATER)
                    vm.dismissCoach(msg.key)
                    index = 0
                }
            }
        }
    }
}

@Composable
private fun Chip2(text: String, onClick: () -> Unit) {
    val c = Clay.c
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = c.sub,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
    )
}
