package com.haps.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.TimelineLayout
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes

private val HOUR_HEIGHT = 64.dp
private val LABEL_WIDTH = 46.dp
private val TOP_PAD = 12.dp
private const val SNAP = 15

/** Full 00:00–24:00 timeline. Overlapping activities are laid out side by side. */
@Composable
fun DayTimeline(
    activities: List<ActivityEntity>,
    nowMinute: Int?,
    scrollState: ScrollState,
    onActivityClick: (ActivityEntity) -> Unit,
    onCreateRange: (startMinute: Int, endMinute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val density = LocalDensity.current
    val hourPx = with(density) { HOUR_HEIGHT.toPx() }
    val topPx = with(density) { TOP_PAD.toPx() }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val onCreate by rememberUpdatedState(onCreateRange)
    var anchor by remember { mutableIntStateOf(-1) }
    var current by remember { mutableIntStateOf(-1) }
    var viewportPx by remember { mutableIntStateOf(0) }

    fun minuteAt(y: Float): Int = (((y - topPx) / hourPx * 60f) / SNAP).toInt().times(SNAP).coerceIn(0, 1440 - SNAP)
    fun selStart() = minOf(anchor, current)
    fun selEnd() = minOf(maxOf(anchor, current) + SNAP, 1440)

    Column(modifier.fillMaxSize().onSizeChanged { viewportPx = it.height }.verticalScroll(scrollState)) {
        Box(Modifier.fillMaxWidth().height(HOUR_HEIGHT * 24 + TOP_PAD * 2)) {
            for (h in 0..24) {
                Row(Modifier.offset(y = HOUR_HEIGHT * h).fillMaxWidth().height(TOP_PAD * 2), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        h.fa(), modifier = Modifier.width(LABEL_WIDTH), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(Modifier.weight(1f).padding(end = 8.dp), color = lineColor)
                }
            }

            BoxWithConstraints(Modifier.fillMaxSize().padding(start = LABEL_WIDTH + 4.dp, end = 10.dp)) {
                val laneAreaWidth = maxWidth
                // Long-press + drag on empty space selects a time range (like Google Calendar).
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        val edge = 72.dp.toPx()
                        detectDragGesturesAfterLongPress(
                            onDragStart = { off ->
                                anchor = minuteAt(off.y); current = anchor
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                current = minuteAt(change.position.y)
                                val vy = change.position.y - scrollState.value
                                if (vy < edge) scope.launch { scrollState.scrollBy(-24f) }
                                else if (vy > viewportPx - edge) scope.launch { scrollState.scrollBy(24f) }
                            },
                            onDragEnd = {
                                if (anchor >= 0) onCreate(selStart(), selEnd())
                                anchor = -1; current = -1
                            },
                            onDragCancel = { anchor = -1; current = -1 },
                        )
                    },
                )
                TimelineLayout.lanes(activities).forEach { p ->
                    val a = p.activity
                    val laneW = laneAreaWidth / p.laneCount
                    val top = TOP_PAD + HOUR_HEIGHT * (a.startMinute / 60f)
                    val h = (HOUR_HEIGHT * ((a.endMinute - a.startMinute) / 60f)).coerceAtLeast(26.dp)
                    ActivityBlock(a, showTime = h >= 48.dp, onClick = { onActivityClick(a) },
                        modifier = Modifier.offset(x = laneW * p.lane, y = top).width(laneW - 3.dp).height(h - 2.dp))
                }
                if (anchor >= 0) {
                    val s0 = selStart(); val e0 = selEnd()
                    Surface(
                        modifier = Modifier.offset(y = TOP_PAD + HOUR_HEIGHT * (s0 / 60f)).fillMaxWidth().height(HOUR_HEIGHT * ((e0 - s0) / 60f)),
                        shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                    ) {
                        Text(
                            "${formatMinutes(s0)} – ${formatMinutes(e0)}", modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (nowMinute != null) {
                    val y = TOP_PAD + HOUR_HEIGHT * (nowMinute / 60f)
                    Box(Modifier.offset(y = y - 4.dp).fillMaxWidth().height(8.dp), Alignment.CenterStart) {
                        HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.error)
                        Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.error, CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityBlock(a: ActivityEntity, showTime: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = a.category.color()
    val done = a.status == ActivityStatus.COMPLETED
    val skipped = a.status == ActivityStatus.SKIPPED
    Surface(
        onClick = onClick, modifier = modifier, shape = RoundedCornerShape(10.dp),
        color = c.copy(alpha = if (skipped) 0.08f else if (done) 0.26f else 0.16f),
        border = BorderStroke(if (a.status == ActivityStatus.PENDING) 1.5.dp else 1.dp, c.copy(alpha = if (skipped) 0.35f else 0.9f)),
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(
                (if (done) "✓ " else "") + a.title, maxLines = if (showTime) 2 else 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface,
                textDecoration = if (skipped) TextDecoration.LineThrough else null,
            )
            if (showTime) Text(
                "${formatMinutes(a.startMinute)} – ${formatMinutes(a.endMinute)} · ${a.category.label()}",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
    }
}
