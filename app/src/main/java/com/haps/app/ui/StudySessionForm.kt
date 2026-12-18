package com.haps.app.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import com.haps.app.ui.components.HapsInput
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.clay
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
import java.time.LocalDate

internal fun sharingPreferences(context: Context) =
    context.getSharedPreferences("group_sharing_" + OnlineStore.userId, Context.MODE_PRIVATE)

private val GRADES = listOf("دهم", "یازدهم", "دوازدهم")

@Composable
private fun Pick(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Clay.c
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else c.tx, maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) c.ac else c.tint).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
    )
}

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, color = Clay.c.tx)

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
        var addingSubject by remember { mutableStateOf(false) }
        var addingChapter by remember { mutableStateOf(false) }
        var draft by remember { mutableStateOf("") }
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
                    .padding(horizontal = 20.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Phoenix(PhoenixMood.ACHIEVEMENT, Modifier.size(60.dp))
                    Column {
                        Text("آفرین! زمانت ثبت شد", style = MaterialTheme.typography.titleLarge, color = c.tx)
                        Text("چی خوندی؟ فقط گزینه‌ها رو لمس کن", style = MaterialTheme.typography.labelMedium, color = c.sub)
                    }
                }

                Label("پایه")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GRADES.forEach { g -> Pick(g, grade == g, Modifier.weight(1f)) { grade = if (grade == g) "" else g } }
                }

                Label("درس")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    subjects.forEach { sub ->
                        Pick(sub.name, subject == sub.name) {
                            if (subject != sub.name) { subject = sub.name; chapter = "" } else subject = ""
                        }
                    }
                    Pick("＋ درس", false) { addingSubject = !addingSubject; addingChapter = false; draft = "" }
                }
                AnimatedVisibility(addingSubject) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HapsInput(draft, { draft = it.take(40) }, "اسم درس", modifier = Modifier.weight(1f))
                        Pick("افزودن", true) {
                            val name = draft.trim()
                            if (name.isNotEmpty()) {
                                if (subjects.none { it.name == name }) vm.addSubject(name)
                                subject = name; chapter = ""; draft = ""; addingSubject = false
                            }
                        }
                    }
                }

                AnimatedVisibility(subject.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Label("فصل یا مبحث")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            (1..9).map { "فصل " + it.fa() }.plus(myChapters).forEach { name ->
                                Pick(name, chapter == name) { chapter = if (chapter == name) "" else name }
                            }
                            Pick("＋ فصل", false) { addingChapter = !addingChapter; addingSubject = false; draft = "" }
                        }
                        AnimatedVisibility(addingChapter) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HapsInput(draft, { draft = it.take(60) }, "اسم فصل یا مبحث", modifier = Modifier.weight(1f))
                                Pick("افزودن", true) {
                                    val name = draft.trim()
                                    if (name.isNotEmpty()) {
                                        prefs.edit().putStringSet(chapterKey, prefs.getStringSet(chapterKey, emptySet())!!.toSet() + name).apply()
                                        chaptersVersion++; chapter = name; draft = ""; addingChapter = false
                                    }
                                }
                            }
                        }
                    }
                }

                Label("تعداد سؤال حل‌شده")
                // همیشه چپ به راست: منفی سمت چپ، مثبت سمت راست
                androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StepButton("−", enabled = count > 0) { count = (count - 1).coerceAtLeast(0) }
                        BasicTextField(
                            value = count.toString(),
                            onValueChange = { t -> count = t.filter(Char::isDigit).take(4).toIntOrNull() ?: 0 },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineMedium.copy(color = c.tx, textAlign = TextAlign.Center),
                            cursorBrush = SolidColor(c.ac), visualTransformation = PersianDigits,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        StepButton("+", enabled = count < 9999) { count = (count + 1).coerceAtMost(9999) }
                    }
                }
                AnimatedVisibility(count > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Label("این ${count.fa()} تا چی بودن؟")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pick("تست", kind == "test", Modifier.weight(1f)) { kind = "test" }
                            Pick("سؤال تشریحی", kind == "written", Modifier.weight(1f)) { kind = "written" }
                        }
                    }
                }

                AnimatedVisibility(chapter.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Label("این مبحث چطور بود؟ بر اساس‌اش مرور می‌چینم")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            RecallGrade.entries.forEach { option ->
                                Pick(option.label, recall == option.name) { recall = if (recall == option.name) null else option.name }
                            }
                        }
                    }
                }

                Box(Modifier.fillMaxWidth().height(62.dp)) {
                    Box(Modifier.matchParentSize().clip(RoundedCornerShape(20.dp)).background(c.acEdge))
                    Box(
                        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(20.dp)).background(c.ac).clickable {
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
                        contentAlignment = Alignment.Center,
                    ) { Text("ثبت", style = MaterialTheme.typography.titleMedium, color = Color.White) }
                }
                TextButton(onClick = close, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("رد کردن", color = c.sub) }
            }
        }
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Clay.c
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(if (enabled) c.ac else c.tint)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.headlineMedium, color = if (enabled) Color.White else c.sub) }
}
