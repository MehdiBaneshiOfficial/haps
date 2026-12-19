package com.haps.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import com.haps.app.ui.theme.Clay
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.domain.TimelineLayout
import com.haps.app.domain.RecordedStudy
import com.haps.app.domain.StudyTimeline
import com.haps.app.util.formatDuration
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Default and allowed zoom range of one hour row, in dp. */
const val DEFAULT_HOUR_DP = 64f
const val MIN_HOUR_DP = 40f
const val MAX_HOUR_DP = 160f

private val LABEL_WIDTH = 46.dp
private val TOP_PAD = 12.dp

/** A block being dragged: the live (not yet saved) times. */
private data class DragInfo(val id: Long, val start: Int, val end: Int)

/**
 * Full 00:00–24:00 timeline.
 * - long-press + drag on empty space selects a range (new activity),
 * - long-press + drag on a block moves it, dragging its bottom grip resizes it (both snap to [snap] minutes),
 * - two-finger pinch zooms the hour height,
 * - overlapping activities are laid out side by side,
 * - recorded intervals appear inside their plan, with completed blocks for standalone study.
 */
@Composable
fun DayTimeline(
    activities: List<ActivityEntity>,
    entries: List<TimeEntryEntity>,
    nowMinute: Int?,
    scrollState: ScrollState,
    hourHeightDp: Float,
    snap: Int,
    onHourHeightChange: (Float) -> Unit,
    onActivityClick: (ActivityEntity) -> Unit,
    onToggleDone: (ActivityEntity) -> Unit,
    onActivityTimeChange: (ActivityEntity, Int, Int) -> Unit,
    onCreateRange: (startMinute: Int, endMinute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lineColor = Clay.c.ac.copy(alpha = 0.18f)
    val density = LocalDensity.current
    val hourH = hourHeightDp.dp
    val hourPx = with(density) { hourH.toPx() }
    val topPx = with(density) { TOP_PAD.toPx() }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val onCreate by rememberUpdatedState(onCreateRange)
    val onTimeChange by rememberUpdatedState(onActivityTimeChange)
    val currentHour by rememberUpdatedState(hourHeightDp)
    val onZoom by rememberUpdatedState(onHourHeightChange)
    var anchor by remember { mutableIntStateOf(-1) }
    var current by remember { mutableIntStateOf(-1) }
    var viewportPx by remember { mutableIntStateOf(0) }
    var drag by remember { mutableStateOf<DragInfo?>(null) }

    val study = remember(activities, entries) { StudyTimeline.build(activities, entries) }

    fun minuteAt(y: Float): Int = (((y - topPx) / hourPx * 60f) / snap).toInt().times(snap).coerceIn(0, 1440 - snap)
    fun selStart() = minOf(anchor, current)
    fun selEnd() = minOf(maxOf(anchor, current) + snap, 1440)

    Column(
        modifier.fillMaxSize()
            .onSizeChanged { viewportPx = it.height }
            // Placed before verticalScroll so a two-finger pinch is seen (and consumed) before scrolling.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.size > 1) {
                            val z = event.calculateZoom()
                            if (z != 1f) {
                                onZoom((currentHour * z).coerceIn(MIN_HOUR_DP, MAX_HOUR_DP))
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .verticalScroll(scrollState),
    ) {
        Box(Modifier.fillMaxWidth().height(hourH * 24 + TOP_PAD * 2)) {
            // The part of today that has already passed fades back.
            if (nowMinute != null) {
                Box(
                    Modifier.offset(y = TOP_PAD).fillMaxWidth().height(hourH * (nowMinute / 60f))
                        .background(Clay.c.bg.copy(alpha = 0.5f)),
                )
            }
            for (h in 0..24) {
                Row(Modifier.offset(y = hourH * h).fillMaxWidth().height(TOP_PAD * 2), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        h.fa(), modifier = Modifier.width(LABEL_WIDTH), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = Clay.c.sub,
                    )
                    HorizontalDivider(Modifier.weight(1f).padding(end = 8.dp), color = lineColor)
                }
            }

            // Non-study logs are shown beside the hour labels.
            entries.filter { it.category != ActivityCategory.STUDY }.forEach { e ->
                Box(
                    Modifier.padding(start = LABEL_WIDTH - 9.dp)
                        .offset(y = TOP_PAD + hourH * (e.startMinute / 60f))
                        .width(4.dp).height((hourH * ((e.endMinute - e.startMinute) / 60f)).coerceAtLeast(3.dp))
                        .background(e.category.color(), RoundedCornerShape(2.dp)),
                )
            }

            BoxWithConstraints(Modifier.fillMaxSize().padding(start = LABEL_WIDTH + 4.dp, end = 10.dp)) {
                val laneAreaWidth = maxWidth
                // Long-press + drag on empty space selects a time range (like Google Calendar).
                Box(
                    Modifier.fillMaxSize().pointerInput(hourPx, snap) {
                        detectTapGestures(onTap = { off ->
                            val s0 = minuteAt(off.y).coerceAtMost(1440 - 60)
                            onCreate(s0, minOf(s0 + 60, 1440))
                        })
                    }.pointerInput(hourPx, snap) {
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
                TimelineLayout.lanes(activities + study.standalone).forEach { p ->
                    val a = p.activity
                    val live = drag?.takeIf { it.id == a.id }
                    val s = live?.start ?: a.startMinute
                    val e = live?.end ?: a.endMinute
                    val laneW = laneAreaWidth / p.laneCount
                    val top = TOP_PAD + hourH * (s / 60f)
                    val durationHeight = hourH * ((e - s) / 60f)
                    val recorded = study.recorded[a.id]
                    if (a.id < 0 && recorded != null) {
                        RecordedStudyBlock(a, recorded, s, e, durationHeight,
                            Modifier.offset(x = laneW * p.lane, y = top).width((laneW - 3.dp).coerceAtLeast(0.dp)))
                        return@forEach
                    }
                    val h = if (durationHeight >= 16.dp) durationHeight - 2.dp else durationHeight
                    ActivityBlock(
                        a = a, recorded = recorded, startMinute = s, endMinute = e, height = h, dragging = live != null,
                        hourPx = hourPx, snap = snap,
                        onClick = { onActivityClick(a) },
                        onToggle = { onToggleDone(a) },
                        onDragStart = {
                            drag = DragInfo(a.id, a.startMinute, a.endMinute)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragChange = { ns, ne -> drag = DragInfo(a.id, ns, ne) },
                        onDragEnd = {
                            val d = drag
                            drag = null
                            if (d != null && (d.start != a.startMinute || d.end != a.endMinute)) onTimeChange(a, d.start, d.end)
                        },
                        onDragCancel = { drag = null },
                        modifier = Modifier.offset(x = laneW * p.lane, y = top).width((laneW - 3.dp).coerceAtLeast(0.dp)).height(h),
                    )
                }
                if (anchor >= 0) {
                    val s0 = selStart(); val e0 = selEnd()
                    Box(
                        modifier = Modifier.offset(y = TOP_PAD + hourH * (s0 / 60f)).fillMaxWidth().height(hourH * ((e0 - s0) / 60f))
                            .background(Clay.c.ac.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                    ) {
                        Text(
                            "${formatMinutes(s0)} – ${formatMinutes(e0)}", modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.labelLarge, color = Clay.c.tx,
                        )
                    }
                }
                if (nowMinute != null) {
                    val y = TOP_PAD + hourH * (nowMinute / 60f)
                    Box(Modifier.offset(y = y - 4.dp).fillMaxWidth().height(8.dp), Alignment.CenterStart) {
                        HorizontalDivider(thickness = 2.dp, color = Clay.c.danger)
                        Box(Modifier.size(8.dp).background(Clay.c.danger, CircleShape))
                        Text(
                            formatMinutes(nowMinute), Modifier.align(Alignment.CenterEnd).background(Clay.c.danger, RoundedCornerShape(8.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall, color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecordedStudyBlock(
    activity: ActivityEntity,
    recorded: RecordedStudy,
    startMinute: Int,
    endMinute: Int,
    height: Dp,
    modifier: Modifier,
) {
    val c = Clay.c
    val time = formatMinutes(activity.startMinute) + " – " + formatMinutes(activity.endMinute)
    val duration = recorded.label()
    Box(
        modifier.height(if (height >= 16.dp) height - 2.dp else height)
            .clip(RoundedCornerShape(10.dp)).background(c.tint2)
            .semantics { contentDescription = activity.title + "، " + time + "، " + duration + " ثبت شد" },
    ) {
        StudyIntervalMarks(recorded, startMinute, endMinute, Modifier.matchParentSize())
        if (height >= 24.dp) {
            Column(Modifier.padding(start = 9.dp, end = 5.dp, top = 2.dp)) {
                Text("✓ " + activity.title, color = c.tx, style = MaterialTheme.typography.labelLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (height >= 40.dp) Text(duration + " ثبت شد", color = c.sub,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

internal fun RecordedStudy.label(): String {
    val minutes = (millis / 60_000L).toInt()
    return if (minutes > 0) formatDuration(minutes) else "کمتر از یک دقیقه"
}

@Composable
internal fun StudyIntervalMarks(recorded: RecordedStudy, start: Int, end: Int, modifier: Modifier) {
    val color = Clay.c.ac
    Canvas(modifier) {
        if (end <= start) return@Canvas
        val scale = size.height / (end - start)
        val width = 4.dp.toPx().coerceAtMost(size.width)
        val x = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) size.width - width else 0f
        for (interval in recorded.intervals) {
            val top = maxOf(interval.start, start)
            val bottom = minOf(interval.end, end)
            if (bottom > top) {
                drawRect(color, topLeft = Offset(x, (top - start) * scale),
                    size = androidx.compose.ui.geometry.Size(width, (bottom - top) * scale))
            }
        }
        val edge = 3.dp.toPx().coerceAtMost(size.height)
        if (recorded.intervals.any { it.start < start }) {
            drawRect(color, topLeft = Offset(x, 0f), size = androidx.compose.ui.geometry.Size(width, edge))
        }
        if (recorded.intervals.any { it.end > end }) {
            drawRect(color, topLeft = Offset(x, size.height - edge), size = androidx.compose.ui.geometry.Size(width, edge))
        }
    }
}

/**
 * One activity block (soft pastel, no borders). Long-press + drag moves it; the grip at its bottom edge resizes it;
 * the small circle at its end marks it done. Times shown and reported while dragging are already snapped.
 */
@Composable
private fun ActivityBlock(
    a: ActivityEntity,
    recorded: RecordedStudy?,
    startMinute: Int,
    endMinute: Int,
    height: Dp,
    dragging: Boolean,
    hourPx: Float,
    snap: Int,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    onDragStart: () -> Unit,
    onDragChange: (start: Int, end: Int) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier,
) {
    val done = a.status == ActivityStatus.COMPLETED
    val skipped = a.status == ActivityStatus.SKIPPED
    val showTime = height >= 48.dp
    val length = a.endMinute - a.startMinute
    val changeCb by rememberUpdatedState(onDragChange)
    val shape = RoundedCornerShape(16.dp)

    fun deltaMinutes(accPx: Float): Int = (accPx / hourPx * 60f / snap).roundToInt() * snap

    Box(
        modifier
            .clay(16.dp, 3.dp, fill = a.category.pastel().copy(alpha = if (skipped) 0.45f else 1f), lip = a.category.color().copy(alpha = if (skipped) 0.4f else 1f))
            .clip(shape)
            .then(if (dragging) Modifier.background(Color.White.copy(alpha = 0.25f)) else Modifier)
            .pointerInput(a.id, a.startMinute, a.endMinute, hourPx, snap) {
                var acc = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = { acc = 0f; onDragStart() },
                    onDrag = { change, amount ->
                        change.consume()
                        acc += amount.y
                        val ns = (a.startMinute + deltaMinutes(acc)).coerceIn(0, 1440 - length)
                        changeCb(ns, ns + length)
                    },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragCancel,
                )
            }
            .semantics {
                if (recorded != null) contentDescription = a.title + "، " + recorded.label() + " ثبت شد"
                if (height < 38.dp) customActions = listOf(CustomAccessibilityAction(
                    if (done) "برگرداندن به در انتظار" else "علامت‌زدن به عنوان انجام‌شده",
                ) { onToggle(); true })
            }
            .clickable(onClick = onClick),
    ) {
        // Done = a soft white veil over the pastel.
        if (done) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.45f)))
        if (recorded != null && !dragging) {
            StudyIntervalMarks(recorded, startMinute, endMinute, Modifier.matchParentSize())
        }
        if (height >= 20.dp) Column(Modifier.padding(start = if (height >= 38.dp) 36.dp else 8.dp, end = 8.dp, top = 3.dp)) {
            Text(
                a.title, maxLines = if (showTime) 2 else 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge, color = OnPastel,
                textDecoration = if (skipped || done) TextDecoration.LineThrough else null,
            )
            if (recorded != null && height >= 36.dp) Text(
                "✓ " + recorded.label() + " ثبت شد",
                style = MaterialTheme.typography.labelSmall, color = OnPastel.copy(alpha = 0.8f), maxLines = 1,
            )
            if ((showTime && (recorded == null || height >= 68.dp)) || dragging) Text(
                "${formatMinutes(startMinute)} – ${formatMinutes(endMinute)}",
                style = MaterialTheme.typography.labelSmall, color = OnPastel.copy(alpha = 0.65f), maxLines = 1,
            )
        }
        // Tap target for "done" (the visible circle is smaller than the touch area).
        if (height >= 38.dp) Box(
            Modifier.align(Alignment.TopStart).size(38.dp).clip(CircleShape).clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(22.dp).background(if (done) com.haps.app.ui.theme.Clay.c.ac else Color.White.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (done) Text("✓", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
        // Resize grip.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(minOf(14.dp, height / 3))
                .pointerInput(a.id, a.startMinute, a.endMinute, hourPx, snap) {
                    var acc = 0f
                    detectVerticalDragGestures(
                        onDragStart = { acc = 0f; onDragStart() },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            acc += amount
                            val ne = (a.endMinute + deltaMinutes(acc)).coerceIn(a.startMinute + snap, 1440)
                            changeCb(a.startMinute, ne)
                        },
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragCancel,
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(22.dp).height(3.dp).background(OnPastel.copy(alpha = 0.3f), RoundedCornerShape(2.dp)))
        }
    }
}
