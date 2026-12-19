package com.haps.app.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.SubjectEntity
import com.haps.app.domain.CurriculumBank
import com.haps.app.domain.CurriculumBook
import com.haps.app.domain.CurriculumScope
import com.haps.app.domain.CurriculumSelection
import com.haps.app.domain.Subjects
import com.haps.app.ui.theme.Clay
import com.haps.app.util.LocalSettings

internal fun curriculumSubjects(bank: CurriculumBank, scope: CurriculumScope?, personal: List<SubjectEntity>): List<SubjectEntity> {
    val books = bank.books(scope)
    if (!bank.isPublished && books.isEmpty()) return personal
    val known = books.mapIndexed { index, book ->
        val def = book.subject(index)
        val saved = personal.firstOrNull { it.id == def.id }
        SubjectEntity(def.id, def.name, saved?.color ?: def.color, index)
    }
    val custom = personal.filter {
        it.id !in bank.subjectIds && !it.id.startsWith("book_") &&
            (!bank.isPublished || Subjects.legacyName(it.id) == null)
    }
    return if (scope == null) personal.filter { it in custom || it.id in bank.subjectIds } else known + custom
}

@Composable
internal fun rememberCurriculumBank(): CurriculumBank {
    val context = LocalContext.current.applicationContext
    val fallback = remember(context) { CurriculumBank.load(context) }
    val published by CurriculumBank.updates.collectAsStateWithLifecycle()
    LaunchedEffect(context) { CurriculumBank.refresh(context) }
    return published ?: fallback
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CurriculumScopePicker(bank: CurriculumBank, scope: CurriculumScope?, onPick: (CurriculumScope) -> Unit) {
    val c = Clay.c
    var expanded by rememberSaveable { mutableStateOf(false) }
    var grade by rememberSaveable(scope?.key) { mutableIntStateOf(scope?.grade ?: 0) }
    Column {
        TextButton(onClick = { expanded = !expanded }) {
            Text(scope?.let { bank.scopeName(it) + " · تغییر پایه و رشته" } ?: "انتخاب پایه و رشته", color = c.ac)
        }
        if (expanded) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bank.grades.forEach { (number, label) ->
                    val tracks = bank.tracks(number)
                    FilterChip(selected = grade == number, enabled = tracks.isNotEmpty(), onClick = {
                        grade = number
                        val single = tracks.singleOrNull()
                        if (single != null) {
                            onPick(CurriculumScope(number, single.id))
                            expanded = false
                        }
                    }, label = { Text(label) })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bank.tracks(grade).forEach { track ->
                    FilterChip(selected = scope?.let { it.grade == grade && it.trackId == track.id } == true, onClick = {
                        onPick(CurriculumScope(grade, track.id))
                        expanded = false
                    }, label = { Text(track.name) })
                }
            }
            if (scope != null && LocalSettings.curriculum.value != scope) {
                TextButton(onClick = {
                    LocalSettings.setCurriculum(scope)
                    expanded = false
                }) { Text("ذخیره به‌عنوان پایه و رشتهٔ پیش‌فرض", color = c.ac) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CurriculumTopics(
    book: CurriculumBook?,
    subjectName: String,
    selection: CurriculumSelection,
    onChange: (CurriculumSelection) -> Unit,
) {
    val context = LocalContext.current
    val c = Clay.c
    val chapters = book?.chapters.orEmpty()
    val legacyPrefix = selection.scope?.let { CurriculumScope.defaultGrades[it.grade] }.orEmpty() + "|"
    val key = selection.scope?.let { "curriculum:" + it.key + "|" + (book?.id ?: subjectName) }
        ?: (legacyPrefix + subjectName)
    val prefs = remember(context) { context.getSharedPreferences("study_chapters", Context.MODE_PRIVATE) }
    var personal by remember(key, subjectName) {
        val legacyName = book?.id?.let(Subjects::legacyName)
        val previousKeys = listOfNotNull(key, legacyPrefix + subjectName, legacyName?.let { legacyPrefix + it }).distinct()
        mutableStateOf(previousKeys.flatMap { prefs.getStringSet(it, emptySet()).orEmpty() }.toSet())
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var customChapter by rememberSaveable(key) { mutableStateOf(false) }
    var customTopic by rememberSaveable(key, selection.chapter) { mutableStateOf(false) }
    var draftChapter by rememberSaveable(key) { mutableStateOf("") }
    var draftTopic by rememberSaveable(key, selection.chapter) { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val headline = listOf(selection.chapter, selection.topic).filter { it.isNotBlank() }.joinToString(" · ")
        TextButton(onClick = { expanded = !expanded }) {
            Text(headline.ifBlank { "فصل و زیرفصل (اختیاری)" }, color = c.ac)
        }
        if (expanded) {
            val names = (chapters.map { it.name } + personal.sorted()).distinct()
            if (book != null && chapters.isEmpty()) Text("برای این کتاب هنوز فصلی در بانک ثبت نشده است.",
                color = c.sub, style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                names.forEach { name ->
                    FilterChip(selected = selection.chapter == name, onClick = {
                        onChange(selection.copy(chapter = if (selection.chapter == name) "" else name, topic = ""))
                    }, label = { Text(name) })
                }
                FilterChip(selected = customChapter, onClick = { customChapter = !customChapter },
                    label = { Text("＋ فصل دلخواه") })
            }
            if (customChapter) {
                TopicInput("نام فصل یا مبحث", draftChapter, { draftChapter = it }) {
                    personal = personal + it
                    prefs.edit().putStringSet(key, personal).apply()
                    onChange(selection.copy(chapter = it, topic = ""))
                    draftChapter = ""
                    customChapter = false
                }
            }
            if (selection.chapter.isNotBlank()) {
                val topics = chapters.firstOrNull { it.name == selection.chapter }?.topics.orEmpty()
                Text("زیرفصل", color = c.tx, style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    topics.forEach { topic ->
                        FilterChip(selected = selection.topic == topic, onClick = {
                            onChange(selection.copy(topic = if (selection.topic == topic) "" else topic))
                        }, label = { Text(topic) })
                    }
                    FilterChip(selected = customTopic, onClick = { customTopic = !customTopic },
                        label = { Text("＋ زیرفصل دلخواه") })
                }
                if (customTopic) TopicInput("نام زیرفصل", draftTopic, { draftTopic = it }) {
                    onChange(selection.copy(topic = it))
                    draftTopic = ""
                    customTopic = false
                }
            }
        }
    }
}

@Composable
private fun TopicInput(label: String, draft: String, onDraft: (String) -> Unit, onSave: (String) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        OutlinedTextField(draft, { onDraft(it.take(120)) }, Modifier.weight(1f), singleLine = true,
            label = { Text(label) })
        TextButton(onClick = { onSave(draft.trim()) }, enabled = draft.isNotBlank()) { Text("افزودن") }
    }
}