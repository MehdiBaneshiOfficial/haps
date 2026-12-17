package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.RangeData
import com.haps.app.data.SubjectEntity
import com.haps.app.domain.SubjectStats
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.StatsWindow
import com.haps.app.ui.components.Columns
import com.haps.app.ui.components.HBar
import com.haps.app.ui.components.HapsButton
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import java.time.LocalDate

private fun hmS(min: Int): String = when {
    min <= 0 -> "۰"
    min < 60 -> "${min.fa()} دقیقه"
    min % 60 == 0 -> "${(min / 60).fa()} ساعت"
    else -> "${(min / 60).fa()}:${(min % 60).toString().padStart(2, '0').let { s -> s.map { '۰' + (it - '0') }.joinToString("") }}"
}

private fun signed(n: Int) = (if (n < 0) "−" else "") + kotlin.math.abs(n).fa()

/** Name + colour of a subject key, including keys no longer in the table. */
internal fun subjectLook(id: String, subjects: List<SubjectEntity>, fallback: Color): Pair<String, Color> {
    val s = subjects.firstOrNull { it.id == id }
    return if (s != null) s.name to Color(s.color) else (com.haps.app.domain.Subjects.legacyName(id) ?: "درس حذف‌شده") to fallback
}

/** Stage 4: per-subject hours, tests, neglected subjects, plan vs reality, and mock exams. Sits on top of the Stats screen. */
@Composable
fun SubjectStatsSection(vm: MainViewModel, w: StatsWindow, data: RangeData) {
    val c = Clay.c
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val exams by vm.exams.collectAsStateWithLifecycle()
    var examSheet by remember { mutableStateOf(false) }
    val rows = remember(data, w) { SubjectStats.rows(data.activities, data.entries, w.from.toEpochDay(), w.to.toEpochDay(), includeUntrackedCompletion = false) }
    val neglected = remember(rows, subjects) { SubjectStats.neglected(rows, subjects.map { it.id }) }

    // ── hours & tests per subject, with the planned time as a marker ──
    SCard("درس‌ها", "نوار، زمان ثبت‌شده است. خط کوچک، زمان برنامه‌ریزی‌شده را نشان می‌دهد.") {
        if (rows.isEmpty()) {
            Text("هنوز در این بازه درسی خوانده یا برنامه‌ریزی نشده.", style = MaterialTheme.typography.bodyMedium, color = c.sub)
        } else {
            val max = rows.maxOf { maxOf(it.actualMinutes, it.plannedMinutes) }.coerceAtLeast(1).toFloat()
            rows.forEach { r ->
                val (name, col) = subjectLook(r.subjectId, subjects, c.ac)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(col))
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = c.tx, maxLines = 1)
                        if (r.tests > 0) Text("${r.tests.fa()} تست", style = MaterialTheme.typography.labelSmall, color = c.sub)
                        Text(hmS(r.actualMinutes), style = MaterialTheme.typography.labelLarge, color = c.tx)
                    }
                    HBar(r.actualMinutes / max, col, marker = if (r.plannedMinutes > 0) r.plannedMinutes / max else null)
                    r.ratio?.let { ratio ->
                        Text(
                            "${(ratio * 100).toInt().coerceAtMost(999).fa()}٪ از برنامه (${hmS(r.plannedMinutes)})",
                            style = MaterialTheme.typography.labelSmall, color = if (ratio >= 0.8f) c.sub else c.danger,
                        )
                    }
                }
            }
        }
    }

    // ── neglected subjects ──
    if (neglected.isNotEmpty()) {
        SCard("کدوم درس‌ها جا موندن؟", "کمتر از نصفِ سهمِ مساوی در این بازه") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                neglected.forEach { id ->
                    val (name, col) = subjectLook(id, subjects, c.ac)
                    val min = rows.firstOrNull { it.subjectId == id }?.actualMinutes ?: 0
                    Column(
                        Modifier.clay(14.dp, 3.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(name, style = MaterialTheme.typography.labelLarge, color = col)
                        Text(if (min == 0) "اصلاً" else hmS(min), style = MaterialTheme.typography.labelSmall, color = c.sub)
                    }
                }
            }
        }
    }

    // ── mock exams ──
    SCard("آزمون‌ها", if (exams.isEmpty()) "درصد هر درس رو ثبت کن تا روندش رو ببینی" else "روند درصد هر درس (همهٔ آزمون‌ها)") {
        val trended = subjects.map { it.id to SubjectStats.trend(exams, it.id) }.filter { it.second.isNotEmpty() }
        trended.forEach { (id, pts) ->
            val (name, col) = subjectLook(id, subjects, c.ac)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, Modifier.width(84.dp), style = MaterialTheme.typography.labelLarge, color = c.tx, maxLines = 1)
                Columns(pts.takeLast(8).map { (it.percent + 34).coerceAtLeast(0) }.toIntArray(), col, Modifier.weight(1f).height(34.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text("${signed(pts.last().percent)}٪", style = MaterialTheme.typography.labelLarge, color = c.tx)
                    SubjectStats.change(pts)?.let { d ->
                        Text(
                            (if (d >= 0) "▲ " else "▼ ") + "${kotlin.math.abs(d).fa()}",
                            style = MaterialTheme.typography.labelSmall, color = if (d >= 0) c.ac else c.danger,
                        )
                    }
                }
            }
        }
        exams.take(5).forEach { r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.tint).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.exam.title, style = MaterialTheme.typography.labelLarge, color = c.tx, maxLines = 1)
                    Text(
                        PersianDate.dayMonth(LocalDate.ofEpochDay(r.exam.dateEpochDay)) +
                            (r.exam.taraz?.let { " · تراز ${it.fa()}" } ?: "") + " · ${r.scores.size.fa()} درس",
                        style = MaterialTheme.typography.labelSmall, color = c.sub,
                    )
                    r.scores.filter { it.note.isNotBlank() }.forEach {
                        Text("${subjectLook(it.subjectId, subjects, c.ac).first}: ${it.note}", style = MaterialTheme.typography.labelSmall, color = c.sub)
                    }
                }
                Text(
                    "حذف", style = MaterialTheme.typography.labelMedium, color = c.danger,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.deleteExam(r.exam.id) }.padding(6.dp),
                )
            }
        }
        HapsButton("+ ثبت آزمون") { examSheet = true }
    }

    if (examSheet) ExamSheet(vm, subjects) { examSheet = false }
}

@Composable
private fun SCard(title: String, hint: String?, content: @Composable () -> Unit) {
    val c = Clay.c
    Column(Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx)
            if (hint != null) Text(hint, style = MaterialTheme.typography.labelSmall, color = c.sub)
        }
        content()
    }
}
