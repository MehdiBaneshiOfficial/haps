package com.haps.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.MINUTES_PER_DAY
import com.haps.app.ui.UiState
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.persianDayInitial
import com.haps.app.util.strip
import java.time.LocalDate

// ---------- Category / status styling ----------

fun ActivityCategory.label() = when (this) {
    ActivityCategory.STUDY -> "مطالعه"
    ActivityCategory.WORK -> "کار"
    ActivityCategory.EXERCISE -> "ورزش"
    ActivityCategory.SLEEP -> "خواب"
    ActivityCategory.REST -> "استراحت"
    ActivityCategory.PERSONAL -> "شخصی"
    ActivityCategory.OTHER -> "سایر"
}

fun ActivityCategory.color(): Color = when (this) {
    ActivityCategory.STUDY -> Color(0xFF3B82F6)
    ActivityCategory.WORK -> Color(0xFF7C5CFF)
    ActivityCategory.EXERCISE -> Color(0xFF22A55B)
    ActivityCategory.SLEEP -> Color(0xFFC2457A)
    ActivityCategory.REST -> Color(0xFF0EA5C6)
    ActivityCategory.PERSONAL -> Color(0xFFF08A24)
    ActivityCategory.OTHER -> Color(0xFF8B94A8)
}

fun ActivityStatus.label() = when (this) {
    ActivityStatus.PENDING -> "در انتظار"
    ActivityStatus.COMPLETED -> "انجام شد"
    ActivityStatus.SKIPPED -> "رد شد"
}

// ---------- Surfaces ----------

@Composable
fun HapsCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick == null) {
        Surface(modifier, shape = shape, color = MaterialTheme.colorScheme.surface, border = border, content = content)
    } else {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = MaterialTheme.colorScheme.surface, border = border, content = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun <T> StateContainer(state: UiState<T>, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    when (state) {
        UiState.Loading -> Box(modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Text("مشکلی در بارگذاری داده‌ها پیش آمد.\n${state.message}", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
        }
        is UiState.Success -> content(state.data)
    }
}

@Composable
fun EmptyState(title: String, hint: String, actionLabel: String? = null, onAction: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(8.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun ProgressRing(fraction: Float, label: String, size: Dp = 96.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size), Alignment.Center) {
        CircularProgressIndicator(
            progress = { 1f }, modifier = Modifier.size(size), strokeWidth = 9.dp,
            color = MaterialTheme.colorScheme.surfaceVariant, trackColor = Color.Transparent, strokeCap = StrokeCap.Round,
        )
        CircularProgressIndicator(
            progress = { fraction }, modifier = Modifier.size(size), strokeWidth = 9.dp,
            color = MaterialTheme.colorScheme.primary, trackColor = Color.Transparent, strokeCap = StrokeCap.Round,
        )
        Text(label, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun StatPill(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.fa(), style = MaterialTheme.typography.titleLarge, color = color)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun StatusBadge(status: ActivityStatus) {
    val color = when (status) {
        ActivityStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
        ActivityStatus.COMPLETED -> Color(0xFF22A55B)
        ActivityStatus.SKIPPED -> Color(0xFFF08A24)
    }
    Text(
        status.label(), style = MaterialTheme.typography.labelSmall, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

// ---------- Date strip ----------

@Composable
fun DateStrip(selected: LocalDate, today: LocalDate, onSelect: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onSelect(selected.minusDays(1)) }) {
                // RTL: the "previous" arrow sits at the start (right) and points right.
                @Suppress("DEPRECATION") Icon(Icons.Filled.ArrowForward, contentDescription = "روز قبل")
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(PersianDate.format(selected, "EEEE"), style = MaterialTheme.typography.titleMedium)
                Text(PersianDate.format(selected, "d MMMM yyyy"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected != today) TextButton(onClick = { onSelect(today) }) { Text("امروز") }
            IconButton(onClick = { onSelect(selected.plusDays(1)) }) {
                @Suppress("DEPRECATION") Icon(Icons.Filled.ArrowBack, contentDescription = "روز بعد")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            strip(selected).forEach { d ->
                val isSel = d == selected
                Column(
                    Modifier.width(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { onSelect(d) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val fg = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    Text(persianDayInitial(d.dayOfWeek), style = MaterialTheme.typography.labelSmall, color = fg)
                    Text(PersianDate.dayNumber(d), style = MaterialTheme.typography.titleSmall, color = if (isSel) fg else MaterialTheme.colorScheme.onSurface)
                    Box(Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape).background(if (d == today && !isSel) MaterialTheme.colorScheme.primary else Color.Transparent))
                }
            }
        }
    }
}

// ---------- Compact day bar (dashboard) ----------

@Composable
fun DayBar(activities: List<ActivityEntity>, nowMinute: Int?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            val w = maxWidth
            activities.forEach { a ->
                val x = w * (a.startMinute.toFloat() / MINUTES_PER_DAY)
                val aw = w * ((a.endMinute - a.startMinute).toFloat() / MINUTES_PER_DAY)
                Box(
                    Modifier.offset(x = x).width(aw.coerceAtLeast(3.dp)).fillMaxSize()
                        .background(a.category.color().copy(alpha = if (a.status == ActivityStatus.SKIPPED) 0.3f else 0.85f)),
                )
            }
            if (nowMinute != null) {
                Box(Modifier.offset(x = w * (nowMinute.toFloat() / MINUTES_PER_DAY)).width(2.dp).fillMaxSize().background(MaterialTheme.colorScheme.onSurface))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(0, 6, 12, 18, 24).forEach {
                Text(it.fa(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
