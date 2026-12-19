package com.haps.app.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import com.haps.app.ui.components.HapsInput
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.RecallGrade
import com.haps.app.online.OnlineStore
import org.json.JSONObject

internal fun sharingPreferences(context: Context) =
    context.getSharedPreferences("group_sharing_" + OnlineStore.userId, Context.MODE_PRIVATE)

private val GRADES = listOf("دهم", "یازدهم", "دوازدهم")

@Composable
private fun Pick(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Clay.c
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else c.tx, maxLines = 1,
        textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) c.ac else c.tint).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

private enum class StudyField { GRADE, SUBJECT, CHAPTER, QUESTIONS, RECALL }

@Composable
private fun StudyFieldRow(
    label: String,
    value: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Clay.c
    Column {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.tint)
                .clickable(onClick = onToggle).heightIn(min = 44.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = c.tx)
            Text(value, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                color = c.sub, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (expanded) "⌃" else "⌄", color = c.ac)
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

private object PersianDigits : VisualTransformation {
    override fun filter(text: AnnotatedString) =
        TransformedText(AnnotatedString(text.text.map { if (it in '0'..'9') '\u06F0' + (it - '0') else it }.joinToString("")), OffsetMapping.Identity)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun StudySessionForm(vm: MainViewModel) {
    val session by vm.finishedStudy.collectAsStateWithLifecycle()
    val part = session ?: return
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val c = Clay.c
    key(part.startMillis) {
        var grade by rememberSaveable { mutableStateOf("") }
        var subject by rememberSaveable { mutableStateOf(subjects.find { it.id == part.subject }?.name.orEmpty()) }
        var chapter by rememberSaveable { mutableStateOf("") }
        var count by rememberSaveable { mutableIntStateOf(0) }
        var kind by rememberSaveable { mutableStateOf("test") }
        var recall by rememberSaveable { mutableStateOf<String?>(null) }
        var field by rememberSaveable { mutableStateOf<StudyField?>(null) }
        var adding by rememberSaveable { mutableStateOf(false) }
        var draft by rememberSaveable { mutableStateOf("") }
        fun open(next: StudyField?) {
            field = next
            adding = false
            draft = ""
        }
        fun toggle(target: StudyField) = open(if (field == target) null else target)
        fun selectChapter(name: String) {
            if (chapter != name) recall = null
            chapter = name
        }
        var chaptersVersion by remember { mutableIntStateOf(0) }
        val prefs = remember { ctx.getSharedPreferences("study_chapters", Context.MODE_PRIVATE) }
        val chapterKey = "$grade|$subject"
        val myChapters = remember(chapterKey, chaptersVersion) { prefs.getStringSet(chapterKey, emptySet())!!.toList().sorted() }
        val close = { vm.finishedStudy.value = null }

        ModalBottomSheet(
            onDismissRequest = close, containerColor = c.bg,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                    .padding(horizontal = 16.dp).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("جزئیات مطالعه", style = MaterialTheme.typography.titleMedium, color = c.tx)
                StudyFieldRow("پایه", grade, field == StudyField.GRADE, { toggle(StudyField.GRADE) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GRADES.forEach { option ->
                            Pick(option, grade == option, Modifier.weight(1f)) {
                                grade = if (grade == option) "" else option
                                selectChapter("")
                                open(null)
                            }
                        }
                    }
                }
                StudyFieldRow("درس", subject, field == StudyField.SUBJECT, { toggle(StudyField.SUBJECT) }) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        subjects.forEach { option ->
                            Pick(option.name, subject == option.name) {
                                subject = if (subject == option.name) "" else option.name
                                selectChapter("")
                                open(null)
                            }
                        }
                        Pick("＋ درس", false) { adding = !adding; draft = "" }
                    }
                    if (adding) {
                        NameInput(draft, { draft = it.take(40) }, "اسم درس") { name ->
                            if (subjects.none { it.name == name }) vm.addSubject(name)
                            if (subject != name) selectChapter("")
                            subject = name
                            open(null)
                        }
                    }
                }
                if (subject.isNotBlank()) {
                    StudyFieldRow("فصل یا مبحث", chapter, field == StudyField.CHAPTER, { toggle(StudyField.CHAPTER) }) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            myChapters.forEach { name ->
                                Pick(name, chapter == name) {
                                    selectChapter(if (chapter == name) "" else name)
                                    open(null)
                                }
                            }
                            Pick("＋ فصل یا مبحث", false) { adding = !adding; draft = "" }
                        }
                        if (adding) {
                            NameInput(draft, { draft = it.take(60) }, "اسم فصل یا مبحث") { name ->
                                prefs.edit().putStringSet(chapterKey, myChapters.toSet() + name).apply()
                                chaptersVersion++
                                selectChapter(name)
                                open(null)
                            }
                        }
                    }
                }

                val questionKind = if (kind == "test") "تست" else "سؤال تشریحی"
                StudyFieldRow(
                    "سؤال حل‌شده", if (count > 0) "${count.fa()} $questionKind" else "",
                    field == StudyField.QUESTIONS, { toggle(StudyField.QUESTIONS) },
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { count-- }, enabled = count > 0) { Text("−") }
                            BasicTextField(
                                value = if (count > 0) count.toString() else "",
                                onValueChange = { count = it.filter(Char::isDigit).take(4).toIntOrNull() ?: 0 },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleLarge.copy(color = c.tx, textAlign = TextAlign.Center),
                                cursorBrush = SolidColor(c.ac), visualTransformation = PersianDigits,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(c.tint).padding(10.dp),
                                decorationBox = { input ->
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        if (count == 0) Text("۰", color = c.sub)
                                        input()
                                    }
                                },
                            )
                            TextButton(onClick = { count++ }, enabled = count < 9999) { Text("+") }
                        }
                    }
                    if (count > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Pick("تست", kind == "test", Modifier.weight(1f)) { kind = "test" }
                            Pick("سؤال تشریحی", kind == "written", Modifier.weight(1f)) { kind = "written" }
                        }
                    }
                }

                if (chapter.isNotBlank()) {
                    val recallLabel = RecallGrade.entries.firstOrNull { it.name == recall }?.label.orEmpty()
                    StudyFieldRow("این مبحث چطور بود؟", recallLabel, field == StudyField.RECALL, { toggle(StudyField.RECALL) }) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RecallGrade.entries.forEach { option ->
                                Pick(option.label, recall == option.name) {
                                    recall = if (recall == option.name) null else option.name
                                    open(null)
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = close) { Text("رد کردن", color = c.sub) }
                    Button(
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = c.ac, contentColor = Color.White),
                        onClick = {
                            val result = JSONObject().put("grade", grade).put("subject", subject.trim())
                                .put("chapter", chapter.trim())
                                .put("tests", if (count > 0 && kind == "test") count else null)
                                .put("written", if (count > 0 && kind == "written") count else null)
                                .put("start", part.startMillis).put("end", vm.finishedAt)
                                .put("activity", part.activityId).put("recall", recall)
                            vm.saveStudyResult(part.startMillis, result)
                            if (chapter.isNotBlank() && recall != null) {
                                val topic = listOf(grade, subject, chapter).filter { it.isNotBlank() }.joinToString(" · ").take(80)
                                vm.scheduleSessionReview(topic, RecallGrade.valueOf(recall!!))
                            }
                            close()
                        },
                    ) { Text("ثبت جزئیات") }
                }
            }
        }
    }
}

@Composable
private fun NameInput(draft: String, onChange: (String) -> Unit, hint: String, onAdd: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        HapsInput(draft, onChange, hint, modifier = Modifier.weight(1f))
        TextButton(onClick = { onAdd(draft.trim()) }, enabled = draft.isNotBlank()) { Text("افزودن") }
    }
}
