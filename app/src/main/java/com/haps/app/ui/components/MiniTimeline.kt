package com.haps.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.StudyTimeline
import com.haps.app.domain.TimelineLayout
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes

private val LABEL_W = 40.dp
private val PAD = 10.dp
private val HOUR_H = 56.dp

/**
 * A short, non-scrolling slice of the day: [windowStart, windowStart + [windowLen]) in minutes counted from today's 00:00
 * (values ≥ 1440 are tomorrow). [activities] must already use that same scale (tomorrow's shifted by +1440).
 * Tap empty space = new 1-hour activity there; long-press + drag = pick a range; tap a block = edit it.
 */
@Composable
fun MiniTimeline(
    activities: List<ActivityEntity>,
    entries: List<TimeEntryEntity>,
    windowStart: Int,
    windowLen: Int,
    nowMinute: Int,
    snap: Int,
    onActivityClick: (ActivityEntity) -> Unit,
    onToggleDone: (ActivityEntity) -> Unit,
    onCreateRange: (startMinute: Int, endMinute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Clay.c
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val hourPx = with(density) { HOUR_H.toPx() }
    val padPx = with(density) { PAD.toPx() }
    val windowEnd = windowStart + windowLen
    val onCreate by rememberUpdatedState(onCreateRange)
    var anchor by remember { mutableIntStateOf(-1) }
    var current by remember { mutableIntStateOf(-1) }

    fun minuteAt(y: Float): Int {
        val raw = windowStart + ((y - padPx) / hourPx * 60f).toInt()
        return (raw / snap * snap).coerceIn(windowStart, windowEnd - snap)
    }
    fun selStart() = minOf(anchor, current)
    fun selEnd() = maxOf(anchor, current) + snap
    fun yOf(minute: Int) = PAD + HOUR_H * ((minute - windowStart) / 60f)

    val study = remember(activities, entries) { StudyTimeline.build(activities, entries) }
    val visible = (activities + study.standalone).filter { it.endMinute > windowStart && it.startMinute < windowEnd }

    Box(modifier.fillMaxWidth().height(HOUR_H * (windowLen / 60f) + PAD * 2)) {
        // Hour lines + labels (24 → 0 wraps past midnight).
        var h = (windowStart + 59) / 60
        while (h * 60 <= windowEnd) {
            Row(Modifier.offset(y = yOf(h * 60) - PAD).fillMaxWidth().height(PAD * 2), verticalAlignment = Alignment.CenterVertically) {
                Text((h % 24).fa(), Modifier.width(LABEL_W), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = c.sub)
                HorizontalDivider(Modifier.weight(1f).padding(end = 4.dp), color = c.ac.copy(alpha = 0.18f))
            }
            h++
        }

        BoxWithConstraints(Modifier.fillMaxSize().padding(start = LABEL_W + 4.dp, end = 2.dp)) {
            val laneArea = maxWidth
            // Empty space: tap = quick add, long-press + drag = choose a range.
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(hourPx, snap, windowStart) {
                        detectTapGestures(onTap = { off ->
                            val s = minuteAt(off.y)
                            onCreate(s, s + 60)
                        })
                    }
                    .pointerInput(hourPx, snap, windowStart) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { off -> anchor = minuteAt(off.y); current = anchor; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                            onDrag = { change, _ -> change.consume(); current = minuteAt(change.position.y) },
                            onDragEnd = { if (anchor >= 0) onCreate(selStart(), selEnd()); anchor = -1; current = -1 },
                            onDragCancel = { anchor = -1; current = -1 },
                        )
                    },
            )

            TimelineLayout.lanes(visible).forEach { p ->
                val a = p.activity
                val s = maxOf(a.startMinute, windowStart)
                val e = minOf(a.endMinute, windowEnd)
                val laneW = laneArea / p.laneCount
                val done = a.status == ActivityStatus.COMPLETED
                val skipped = a.status == ActivityStatus.SKIPPED
                val durationHeight = HOUR_H * ((e - s) / 60f)
                val width = (laneW - 3.dp).coerceAtLeast(0.dp)
                val recorded = study.recorded[a.id]
                val position = Modifier.offset(x = laneW * p.lane, y = yOf(s)).width(width)
                if (a.id < 0 && recorded != null) {
                    RecordedStudyBlock(a, recorded, s, e, durationHeight, position)
                    return@forEach
                }
                val blockH = if (durationHeight >= 16.dp) durationHeight - 2.dp else durationHeight
                Box(
                    position.height(blockH)
                        .clay(16.dp, 3.dp, fill = a.category.pastel().copy(alpha = if (skipped) 0.45f else 1f), lip = a.category.color().copy(alpha = if (skipped) 0.4f else 1f))
                        .clip(RoundedCornerShape(16.dp))
                        .semantics {
                            if (recorded != null) contentDescription = a.title + "، " + recorded.label() + " ثبت شد"
                            if (blockH < 38.dp) customActions = listOf(CustomAccessibilityAction(
                                if (done) "برگرداندن به در انتظار" else "علامت‌زدن به عنوان انجام‌شده",
                            ) { onToggleDone(a); true })
                        }
                        .clickable { onActivityClick(a) },
                ) {
                    if (done) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.45f)))
                    if (recorded != null) StudyIntervalMarks(recorded, s, e, Modifier.matchParentSize())
                    if (blockH >= 20.dp) Column(Modifier.padding(start = if (blockH >= 38.dp) 38.dp else 8.dp, end = 8.dp, top = 3.dp)) {
                        Text(
                            a.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge, color = OnPastel,
                            textDecoration = if (skipped || done) TextDecoration.LineThrough else null,
                        )
                        if (recorded != null && blockH >= 36.dp) Text(
                            "✓ " + recorded.label() + " ثبت شد", style = MaterialTheme.typography.labelSmall,
                            color = OnPastel.copy(alpha = 0.8f), maxLines = 1,
                        )
                        if (blockH >= 48.dp && (recorded == null || blockH >= 68.dp)) Text(
                            "${formatMinutes(a.startMinute % 1440)} – ${formatMinutes(if (a.endMinute % 1440 == 0) 1440 else a.endMinute % 1440)}",
                            style = MaterialTheme.typography.labelSmall, color = OnPastel.copy(alpha = 0.65f), maxLines = 1,
                        )
                    }
                    if (blockH >= 38.dp) Box(Modifier.align(Alignment.TopStart).size(38.dp).clip(CircleShape).clickable { onToggleDone(a) }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(22.dp).background(if (done) com.haps.app.ui.theme.Clay.c.ac else Color.White.copy(alpha = 0.85f), CircleShape), contentAlignment = Alignment.Center) {
                            if (done) Text("✓", color = Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (anchor >= 0) {
                val s0 = selStart(); val e0 = selEnd()
                Box(
                    Modifier.offset(y = yOf(s0)).fillMaxWidth().height(HOUR_H * ((e0 - s0) / 60f)).background(c.ac.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                ) {
                    Text(
                        "${formatMinutes(s0 % 1440)} – ${formatMinutes(e0 % 1440)}", Modifier.padding(10.dp),
                        style = MaterialTheme.typography.labelLarge, color = c.tx,
                    )
                }
            }

            // "Now" marker.
            if (nowMinute in windowStart..windowEnd) {
                Box(Modifier.offset(y = yOf(nowMinute) - 4.dp).fillMaxWidth().height(8.dp), Alignment.CenterStart) {
                    HorizontalDivider(thickness = 2.dp, color = c.danger)
                    Box(Modifier.size(8.dp).background(c.danger, CircleShape))
                }
            }

            if (visible.isEmpty() && anchor < 0) {
                Text(
                    "روی خط زمان بزن تا کار اضافه کنی", Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.labelMedium, color = c.sub,
                )
            }
        }
    }
}
