package com.haps.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.haps.app.domain.CalendarGrid
import com.haps.app.domain.Weekdays
import com.haps.app.util.PersianDate
import com.haps.app.util.persianDayInitial
import java.time.LocalDate

/**
 * Jalali calendar header: a Saturday-first week strip or a full month grid, with previous / next, "today"
 * and a week/month switch. Days that have activities get a dot.
 */
@Composable
fun CalendarHeader(
    selected: LocalDate,
    today: LocalDate,
    marks: Set<Long>,
    monthMode: Boolean,
    onToggleMode: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onSelect(if (monthMode) PersianDate.addMonths(selected, -1) else selected.minusDays(7)) }) {
                // RTL: the "previous" arrow sits at the start (right) and points right.
                @Suppress("DEPRECATION") Icon(Icons.Filled.ArrowForward, contentDescription = if (monthMode) "ماه قبل" else "هفته قبل")
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(PersianDate.monthYear(selected), style = MaterialTheme.typography.titleMedium)
                Text(
                    PersianDate.full(selected), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected != today) TextButton(onClick = { onSelect(today) }) { Text("امروز") }
            TextButton(onClick = onToggleMode) { Text(if (monthMode) "هفته" else "ماه") }
            IconButton(onClick = { onSelect(if (monthMode) PersianDate.addMonths(selected, 1) else selected.plusDays(7)) }) {
                @Suppress("DEPRECATION") Icon(Icons.Filled.ArrowBack, contentDescription = if (monthMode) "ماه بعد" else "هفته بعد")
            }
        }

        if (monthMode) {
            Row(Modifier.fillMaxWidth()) {
                Weekdays.persianOrder.forEach { d ->
                    Text(
                        persianDayInitial(d), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            val cells = remember(selected) { CalendarGrid.monthCells(PersianDate.monthStart(selected), PersianDate.daysInMonth(selected)) }
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { d ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (d != null) DayCell(d, d == selected, d == today, d.toEpochDay() in marks) {
                                onSelect(d)
                                onToggleMode()
                            }
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                CalendarGrid.week(selected).forEach { d ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        DayCell(d, d == selected, d == today, d.toEpochDay() in marks) { onSelect(d) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, isSelected: Boolean, isToday: Boolean, hasMark: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.padding(vertical = 2.dp).size(width = 42.dp, height = 48.dp).clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) primary else Color.Transparent)
            .then(if (isToday && !isSelected) Modifier.border(1.5.dp, primary, RoundedCornerShape(14.dp)) else Modifier)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(PersianDate.dayNumber(date), style = MaterialTheme.typography.titleSmall, color = fg)
        Box(
            Modifier.padding(top = 3.dp).size(5.dp).clip(CircleShape).background(
                when {
                    !hasMark -> Color.Transparent
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    else -> primary
                },
            ),
        )
    }
}
