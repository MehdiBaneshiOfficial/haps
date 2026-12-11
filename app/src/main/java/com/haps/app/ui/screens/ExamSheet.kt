package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.haps.app.data.ExamEntity
import com.haps.app.data.ExamScoreEntity
import com.haps.app.data.SubjectEntity
import com.haps.app.domain.SubjectStats
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.HapsButton
import com.haps.app.ui.components.HapsInput
import com.haps.app.ui.theme.Clay
import java.time.LocalDate

/** Log one mock exam: name, optional tarāz, and a percent (+ "why wrong" note) for any subjects taken. Dated today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamSheet(vm: MainViewModel, subjects: List<SubjectEntity>, onClose: () -> Unit) {
    val c = Clay.c
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var taraz by remember { mutableStateOf("") }
    val percents = remember { mutableStateMapOf<String, String>() }
    val notes = remember { mutableStateMapOf<String, String>() }

    val parsed = subjects.mapNotNull { s -> SubjectStats.parsePercent(percents[s.id].orEmpty())?.let { s.id to it } }
    val tarazN = taraz.trim().takeIf { it.isNotEmpty() }
        ?.map { ch -> if (ch in '۰'..'۹') '0' + (ch - '۰') else ch }?.joinToString("")?.toIntOrNull()?.takeIf { it in 1000..15000 }
    val tarazOk = taraz.isBlank() || tarazN != null
    val canSave = parsed.isNotEmpty() && tarazOk

    ModalBottomSheet(onDismissRequest = onClose, sheetState = state, containerColor = c.bg) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding()
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("ثبت آزمون", style = MaterialTheme.typography.titleLarge, color = c.tx)
            HapsInput(title, { title = it }, "نام آزمون (مثلاً قلم‌چی ۱۲)")
            HapsInput(taraz, { taraz = it }, "تراز کل (اختیاری)", keyboardType = KeyboardType.Number)
            if (!tarazOk) Text("تراز باید عددی بین ۱۰۰۰ و ۱۵۰۰۰ باشه.", style = MaterialTheme.typography.labelSmall, color = c.danger)
            Text("درصد هر درسی که داشتی (خالی = نداشتم)", style = MaterialTheme.typography.labelLarge, color = c.sub)
            subjects.forEach { s ->
                val txt = percents[s.id].orEmpty()
                val bad = txt.isNotBlank() && SubjectStats.parsePercent(txt) == null
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = Color(s.color))
                    HapsInput(txt, { percents[s.id] = it }, "٪", keyboardType = KeyboardType.Number, modifier = Modifier.width(96.dp))
                }
                if (bad) Text("درصد بین −۳۳ و ۱۰۰", style = MaterialTheme.typography.labelSmall, color = c.danger)
                if (txt.isNotBlank() && !bad) HapsInput(notes[s.id].orEmpty(), { notes[s.id] = it }, "چرا غلط زدم؟ (اختیاری)")
            }
            HapsButton("ذخیره", enabled = canSave) {
                val exam = ExamEntity(
                    title = title.trim().ifEmpty { "آزمون" }, dateEpochDay = LocalDate.now().toEpochDay(), taraz = tarazN,
                )
                vm.saveExam(exam, parsed.map { (id, p) -> ExamScoreEntity(examId = 0, subjectId = id, percent = p, note = notes[id].orEmpty().trim()) }, onClose)
            }
        }
    }
}
