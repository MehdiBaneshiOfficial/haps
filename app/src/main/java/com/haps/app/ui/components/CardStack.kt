package com.haps.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.haps.app.ui.theme.Clay
import kotlinx.coroutines.launch

private class StackInfo { var count = 0; var frontBottom = 0 }

/**
 * پشته‌ی کارت: هر اسلات یا کارتی نشان می‌دهد یا چیزی نمی‌کشد (ارتفاع صفر).
 * فقط کارت رو نمایش داده می‌شود و بقیه پشت آن دیده می‌شوند؛ با لمس، ورق می‌خورد.
 */
@Composable
fun CardStack(modifier: Modifier = Modifier, slots: List<@Composable () -> Unit>, header: @Composable () -> Unit) {
    val c = Clay.c
    val info = remember { StackInfo() }
    var front by rememberSaveable { mutableIntStateOf(0) }
    val flip = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val peekPx = with(androidx.compose.ui.platform.LocalDensity.current) { 9.dp.toPx() }
    val corner = with(androidx.compose.ui.platform.LocalDensity.current) { 22.dp.toPx() }

    Layout(
        content = {
            Box(Modifier.fillMaxWidth()) { header() }
            slots.forEach { slot -> Box(Modifier.fillMaxWidth()) { slot() } }
        },
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures {
                    if (info.count > 1) {
                        front += 1
                        scope.launch { flip.snapTo(0f); flip.animateTo(1f, tween(240)) }
                    }
                }
            }
            .drawWithContent {
                val behind = (info.count - 1).coerceIn(0, 2)
                for (k in behind downTo 1) {
                    val inset = k * 12.dp.toPx()
                    val top = info.frontBottom - corner
                    drawRoundRect(
                        color = c.tint2.copy(alpha = 1f - 0.25f * (k - 1)),
                        topLeft = Offset(inset, top),
                        size = Size(size.width - 2 * inset, corner + k * peekPx),
                        cornerRadius = CornerRadius(corner, corner),
                    )
                    drawRoundRect(
                        color = c.line,
                        topLeft = Offset(inset, top),
                        size = Size(size.width - 2 * inset, corner + k * peekPx),
                        cornerRadius = CornerRadius(corner, corner),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
                    )
                }
                drawContent()
            },
    ) { measurables, constraints ->
        val loose = Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)
        val placeables = measurables.drop(1).map { it.measure(loose) }
        val live = placeables.filter { it.height > 0 }
        info.count = live.size
        if (live.isEmpty()) {
            info.frontBottom = 0
            return@Layout layout(constraints.maxWidth, 0) {}
        }
        val shown = live[front.mod(live.size)]
        val heading = measurables.first().measure(loose)
        val cardTop = heading.height + 10.dp.roundToPx()
        info.frontBottom = cardTop + shown.height
        val behind = (live.size - 1).coerceIn(0, 2)
        layout(constraints.maxWidth, info.frontBottom + (behind * peekPx).toInt()) {
            // کارت‌های غایب جای‌گذاری نمی‌شوند: نه دیده می‌شوند و نه لمس می‌گیرند
            heading.place(0, 0)
            shown.placeWithLayer(0, cardTop) {
                val t = flip.value
                alpha = 0.35f + 0.65f * t
                translationY = (1f - t) * 18.dp.toPx()
                scaleX = 0.96f + 0.04f * t
                scaleY = 0.96f + 0.04f * t
            }
        }
    }
}
