package com.haps.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.FilterChip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haps.app.domain.SubjectDef
import com.haps.app.domain.CurriculumBank
import com.haps.app.domain.CurriculumScope
import com.haps.app.util.LocalSettings
import com.haps.app.domain.Subjects
import com.haps.app.domain.Track
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.HapsButton
import com.haps.app.ui.components.HapsInput
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay

/**
 * First-run (and first launch after the update) setup: pick the konkoor track, then confirm the subject list.
 * Two quiet steps on a white screen; the starting subjects can be trimmed or extended here and later in the editor.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SubjectSetupScreen(vm: MainViewModel, onDone: () -> Unit) {
    val c = Clay.c
    val context = LocalContext.current
    val bank = remember(context) { CurriculumBank.load(context) }
    var grade by rememberSaveable { mutableStateOf(0) }
    var trackName by rememberSaveable { mutableStateOf<String?>(null) }
    val track = Track.entries.firstOrNull { it.name == trackName }
    val scope = when {
        grade == 9 -> CurriculumScope(9, null)
        grade in 10..12 && track != null -> CurriculumScope(grade, track)
        else -> null
    }
    val chosen = remember(scope) {
        mutableStateListOf<SubjectDef>().also { list ->
            val books = bank.books(scope)
            if (books.isNotEmpty()) list.addAll(books.mapIndexed { i, book -> book.subject(i) })
            else if (scope != null && track != null) list.addAll(Subjects.defaults(track))
        }
    }
    var draft by remember { mutableStateOf("") }

    fun back() {
        if (grade == 9 || track == null) grade = 0 else trackName = null
    }
    BackHandler(enabled = grade != 0) { back() }
    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 20.dp),
    ) {
        if (scope == null) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Phoenix(PhoenixMood.READING, Modifier.size(120.dp))
                Spacer(Modifier.height(8.dp))
                Text(if (grade == 0) "کدام پایه‌ای؟" else "رشتهٔ تو چیه؟", style = MaterialTheme.typography.headlineSmall, color = c.tx, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(
                    "درس‌هات را بر اساس پایه و رشته آماده می‌کنیم.",
                    style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                if (grade == 0) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CurriculumScope.grades.forEach { (number, label) ->
                        FilterChip(selected = false, onClick = { grade = number }, label = { Text(label) })
                    }
                } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Track.entries.forEach { t ->
                        Column(
                            Modifier.fillMaxWidth().clay(20.dp, 4.dp).clip(RoundedCornerShape(20.dp))
                                .clickable { trackName = t.name }.padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(t.label, style = MaterialTheme.typography.titleMedium, color = c.tx)
                            Text(t.hint, style = MaterialTheme.typography.labelMedium, color = c.sub)
                        }
                    }
                }
            }
        } else {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 28.dp)) {
                Text(listOfNotNull(scope.gradeLabel, scope.track?.label).joinToString(" · "), style = MaterialTheme.typography.headlineSmall, color = c.tx)
                Spacer(Modifier.height(4.dp))
                Text(
                    "روی درسی که نمی‌خوای بزن تا برداشته بشه. درس دیگه‌ای داری؟ پایین اضافه‌اش کن.",
                    style = MaterialTheme.typography.bodyMedium, color = c.sub,
                )
                Spacer(Modifier.height(18.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chosen.toList().forEach { d -> SubjectChip(d) { chosen.remove(d) } }
                }
                Spacer(Modifier.height(18.dp))
                fun addDraft() {
                    val name = draft.trim()
                    if (name.isNotEmpty() && chosen.none { it.name == name }) {
                        chosen.add(
                            SubjectDef(
                                Subjects.newId(System.currentTimeMillis(), chosen.map { it.id }.toSet()),
                                name, Subjects.nextColor(chosen.map { it.color }),
                            ),
                        )
                    }
                    draft = ""
                }
                HapsInput(draft, { draft = it }, "اسم درس دیگه", imeAction = ImeAction.Done, onDone = { addDraft() })
                Spacer(Modifier.height(8.dp))
                Text(
                    "تغییر پایه یا رشته", style = MaterialTheme.typography.labelLarge, color = c.ac,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { grade = 0; trackName = null }.padding(8.dp),
                )
            }
            HapsButton("شروع", Modifier.padding(vertical = 16.dp), enabled = chosen.isNotEmpty()) {
                vm.setupSubjects(chosen.toList()) {
                    LocalSettings.setCurriculum(scope)
                    onDone()
                }
            }
        }
    }
}

/** A subject with its colour dot; tapping removes it. */
@Composable
private fun SubjectChip(def: SubjectDef, onRemove: () -> Unit) {
    val c = Clay.c
    Row(
        Modifier.clay(14.dp, 3.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onRemove)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(def.color)))
        Text(def.name, style = MaterialTheme.typography.labelLarge, color = c.tx)
        Text("✕", style = MaterialTheme.typography.labelMedium, color = c.sub)
    }
}
