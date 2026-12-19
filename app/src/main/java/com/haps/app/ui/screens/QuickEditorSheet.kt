package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.RecurrenceRuleEntity
import com.haps.app.data.SubjectEntity
import com.haps.app.domain.Subjects
import com.haps.app.domain.CurriculumBank
import com.haps.app.domain.CurriculumSelection
import com.haps.app.ui.components.CurriculumScopePicker
import com.haps.app.ui.components.CurriculumTopics
import com.haps.app.ui.components.curriculumSubjects
import com.haps.app.domain.TaskTitle
import com.haps.app.util.LocalSettings
import com.haps.app.util.fa
import com.haps.app.ui.components.HapsInput
import com.haps.app.domain.ActivityValidator
import com.haps.app.domain.MINUTES_PER_DAY
import com.haps.app.domain.Weekdays
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.Swatch
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.components.inset
import com.haps.app.ui.components.pastel
import com.haps.app.ui.theme.Clay
import com.haps.app.util.formatMinutes
import com.haps.app.util.persianDayInitial
import kotlinx.coroutines.delay
import java.time.LocalDate

/** What the editor opens: [id] 0 = new activity. [start]/[end] are -1 when not preselected. */
data class EditorRequest(val id: Long, val date: LocalDate, val start: Int = -1, val end: Int = -1, val suggestedSubject: String? = null, val suggestedType: String? = null)

private const val SERIES_HORIZON_DAYS = 60L

/**
 * The one and only editor: title, colour, from / to, weekly repeat. Nothing else.
 * For an occurrence of a weekly series it asks (inline) whether the edit is for this day only or for all days.
 * Overlaps are allowed (the timeline shows them side by side), so there is no blocking warning.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickEditorSheet(vm: MainViewModel, req: EditorRequest, onClose: () -> Unit) {
    val c = Clay.c
    val now by vm.now.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val bank = remember(context) { CurriculumBank.load(context) }
    var curriculum by remember(req.id) { mutableStateOf(CurriculumSelection(LocalSettings.curriculum.value)) }
    val available = remember(bank, curriculum.scope, subjects) { curriculumSubjects(bank, curriculum.scope, subjects) }
    val isNew = req.id == 0L
    val tracked by remember(req.id) { vm.observeMinutesForActivity(req.id) }.collectAsStateWithLifecycle(initialValue = 0)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var loaded by remember { mutableStateOf(isNew) }
    var original by remember { mutableStateOf<ActivityEntity?>(null) }
    var rule by remember { mutableStateOf<RecurrenceRuleEntity?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(req.date) }
    var start by remember {
        mutableIntStateOf(
            if (req.start >= 0) req.start
            else if (req.date == now.toLocalDate()) minOf((now.hour + 1) * 60, 23 * 60) else 8 * 60,
        )
    }
    var end by remember { mutableIntStateOf(if (req.end > req.start && req.start >= 0) req.end else minOf(start + 60, MINUTES_PER_DAY)) }
    var category by remember { mutableStateOf(ActivityCategory.STUDY) }
    var nonStudy by remember { mutableStateOf(false) }
    var subject by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(req, available, subjects) {
        if (isNew && req.suggestedSubject != null && subject == null) {
            subject = (available + subjects).firstOrNull {
                it.name == req.suggestedSubject || Subjects.legacyName(it.id) == req.suggestedSubject
            }?.id
        }
    }
    var taskType by remember { mutableStateOf<String?>(req.suggestedType) }
    var quantity by remember { mutableStateOf<Int?>(if (req.suggestedSubject != null) 10 else null) }
    var status by remember { mutableStateOf(ActivityStatus.PENDING) }
    var mask by remember { mutableIntStateOf(0) }
    var applyAll by remember { mutableStateOf(false) }

    var shake by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(req.id) {
        if (!isNew) {
            val a = vm.getActivity(req.id)
            if (a == null) { onClose(); return@LaunchedEffect }
            original = a; title = a.title; description = a.description; date = a.date
            curriculum = a.curriculum?.let { CurriculumSelection.decode(it) } ?: curriculum
            nonStudy = a.category != ActivityCategory.STUDY
            if (!nonStudy) {
                // A title that is just the auto one is not a custom title.
                val nm = a.subject?.let { i -> bank.book(curriculum.scope, i)?.name ?: subjects.firstOrNull { it.id == i }?.name ?: Subjects.legacyName(i) }
                if (a.title == TaskTitle.auto(nm, a.taskType, a.quantity) { it.fa() }) title = ""
            }
            start = a.startMinute; end = a.endMinute; category = a.category; status = a.status
            subject = a.subject; taskType = a.taskType; quantity = a.quantity
            val ruleId = a.ruleId
            if (ruleId != null) vm.getRule(ruleId)?.let { rule = it; mask = it.weekdayMask }
            loaded = true
        }
    }
    // Learned suggestion: recomputed whenever anything it depends on changes.
    var suggestion by remember { mutableStateOf<com.haps.app.domain.Recommendation?>(null) }
    // False while the end is still the default, so a new block can take the learned length on save.
    var endEdited by remember { mutableStateOf(req.end > 0) }
    // Length the suggestion is relative to; kept while the suggestion itself changes the end, so taps never compound.
    var baseMinutes by remember { mutableIntStateOf(0) }
    LaunchedEffect(category, subject, taskType, quantity, start, end, isNew) {
        if (baseMinutes == 0) baseMinutes = (end - start).coerceAtLeast(0)
        // never let the estimator break the editor
        suggestion = if (isNew) runCatching {
            vm.recommend(com.haps.app.domain.TaskSpec(category, subject, taskType, quantity, baseMinutes, deadlineEpochDay = date.toEpochDay()))
        }.getOrNull()?.takeIf { it.minutes >= 5 } else null
    }

    // Study blocks need no typing; the keyboard only opens for a non-study block.
    LaunchedEffect(loaded, nonStudy) {
        if (loaded && isNew && nonStudy) {
            delay(300)
            runCatching { focus.requestFocus() }
        }
    }

    val inSeries = original?.ruleId != null && rule != null

    val subjectName = subject?.let { i -> bank.book(curriculum.scope, i)?.name ?: subjects.firstOrNull { it.id == i }?.name ?: Subjects.legacyName(i) }
    val autoTitle = TaskTitle.auto(subjectName, taskType, quantity) { it.fa() }
    /** Study blocks are named after their subject unless the user typed a title. */
    val effectiveTitle = if (category == ActivityCategory.STUDY) title.trim().ifBlank { autoTitle } else title.trim()

    fun build() = ActivityEntity(
        id = original?.id ?: 0L, title = effectiveTitle, description = description,
        dateEpochDay = date.toEpochDay(), startMinute = start, endMinute = end,
        category = category, status = status,
        subject = if (category == ActivityCategory.STUDY) subject else null,
        curriculum = curriculum.encode().takeIf { category == ActivityCategory.STUDY },
        taskType = if (category == ActivityCategory.STUDY) taskType else null,
        quantity = if (category == ActivityCategory.STUDY) quantity else null,
        studyTargetMinutes = original?.takeIf {
            category == ActivityCategory.STUDY && it.endMinute - it.startMinute == end - start
        }?.studyTargetMinutes,
        ruleId = original?.ruleId, ruleOverride = original?.ruleId != null && !(inSeries && applyAll),
    )

    /** Why the part can't be saved yet, in words; null = ready. Shown above the button, never a silent no-op. */
    fun problem(): String? = when {
        nonStudy && title.isBlank() -> "یک اسم برای برنامه بنویس"
        !nonStudy && effectiveTitle.isBlank() -> "یک درس انتخاب کن"
        end <= start -> "ساعت پایان باید بعد از شروع باشه"
        inSeries && applyAll && mask == 0 -> "حداقل یک روز برای تکرار انتخاب کن"
        ActivityValidator.validate(effectiveTitle, start, end) != null -> "ساعت‌ها رو بررسی کن"
        else -> null
    }

    fun save() {
        if (isNew && !endEdited) suggestion?.let {
            val learned = minOf(start + it.minutes, MINUTES_PER_DAY)
            if (learned > start) end = learned   // near midnight there may be no room: keep the user's own end
        }
        if (problem() != null) { shake = true; return }
        val a = build()
        val horizon = date.plusDays(SERIES_HORIZON_DAYS)
        val r = rule
        when {
            isNew && mask != 0 -> vm.createSeries(
                RecurrenceRuleEntity(
                    title = a.title, description = a.description, startMinute = start, endMinute = end,
                    category = category, weekdayMask = mask, fromEpochDay = date.toEpochDay(),
                    subject = a.subject, taskType = a.taskType, quantity = a.quantity, curriculum = a.curriculum,
                ),
                horizon, onClose,
            )
            inSeries && applyAll && r != null -> vm.saveSeriesEdit(
                a,
                r.copy(
                    title = a.title, description = a.description, startMinute = start, endMinute = end,
                    category = category, weekdayMask = mask,
                    subject = a.subject, taskType = a.taskType, quantity = a.quantity, curriculum = a.curriculum,
                ),
                horizon, onClose,
            )
            else -> vm.saveActivity(a, onClose)
        }
    }

    var more by remember { mutableStateOf(false) }
    LaunchedEffect(loaded) { if (loaded && (mask != 0 || title.isNotBlank() || description.isNotBlank())) more = true }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = c.bg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        if (!loaded) return@ModalBottomSheet
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header: what is being made, and a quiet switch to non-study.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when { !isNew -> "ویرایش"; nonStudy -> "برنامهٔ غیرِ درسی"; else -> "پارت مطالعه" },
                    style = MaterialTheme.typography.titleLarge, color = c.tx, modifier = Modifier.weight(1f),
                )
                Text(
                    if (nonStudy) "📚 درسی" else "غیرِ درسی",
                    style = MaterialTheme.typography.labelLarge, color = c.sub,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                        shake = false
                        if (nonStudy) { nonStudy = false; category = ActivityCategory.STUDY }
                        else { nonStudy = true; category = ActivityCategory.REST; subject = null; taskType = null; quantity = null }
                    }.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            if (!nonStudy) {
                // Step 1 — subject: wrapping colour chips, all visible at once.
                CurriculumScopePicker(curriculum.scope) { scope ->
                    if (curriculum.scope != scope) {
                        curriculum = CurriculumSelection(scope)
                        if (subject?.let { it in bank.subjectIds } == true && bank.book(scope, subject) == null) subject = null
                    }
                }
                val current = subject
                val shown = if (current != null && available.none { it.id == current })
                    available + SubjectEntity(current, Subjects.legacyName(current) ?: current, Subjects.PALETTE.last(), Int.MAX_VALUE)
                else available
                StepLabel("۱", "کدوم درس؟", shake && subject == null)
                SubjectGrid(
                    shown, subject,
                    onPick = {
                        subject = if (subject == it) null else it
                        curriculum = curriculum.copy(chapter = "", topic = "")
                        shake = false
                    },
                    onAdd = { vm.addSubject(it) },
                    canDelete = { id -> bank.book(curriculum.scope, id) == null },
                    onDelete = { id ->
                        vm.deleteSubject(id)
                        if (subject == id) {
                            subject = null
                            curriculum = curriculum.copy(chapter = "", topic = "")
                        }
                    },
                )

                if (subject != null) {
                    CurriculumTopics(bank.book(curriculum.scope, subject), subjectName.orEmpty(), curriculum) { curriculum = it }
                }

                // Step 2 — only after a subject: what kind of work, and how many (for tests / exercises).
                androidx.compose.animation.AnimatedVisibility(subject != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StepLabel("۲", "چه کاری؟", false)
                        Segmented(TASK_TYPES, taskType) {
                            taskType = if (taskType == it) null else it
                            if (taskType != "test" && taskType != "exercise") quantity = null
                        }
                        androidx.compose.animation.AnimatedVisibility(taskType == "test" || taskType == "exercise") {
                            QuantityRow(quantity, if (taskType == "test") "تست" else "تمرین") { quantity = it }
                        }
                    }
                }
            } else {
                TitleBox(title, { title = it; shake = false }, "اسم برنامه (مثلاً ورزش)", shake && title.isBlank(), Modifier.focusRequester(focus))
                com.haps.app.ui.components.CategoryPicker(category, exclude = setOf(ActivityCategory.STUDY)) { category = it }
            }

            // Step 3 — when. The learned length is one tap, right under the times.
            StepLabel(if (nonStudy) "" else "۳", "چه ساعتی؟", shake && end <= start)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TimeBox("از", start, end <= start, Modifier.weight(1f)) { pickStart = true }
                TimeBox("تا", end, end <= start, Modifier.weight(1f)) { pickEnd = true }
            }
            suggestion?.takeIf { est -> !nonStudy && (subject != null && taskType != null || est.personal) }?.let { est ->
                val applied = end - start == est.minutes
                Text(
                    if (applied) "✓ ${est.minutes.fa()} دقیقه، ${if (est.personal) "بر اساس سرعت خودت" else "تخمین اولیه"}"
                    else "پیشنهاد: ${est.minutes.fa()} دقیقه — بزن تا اعمال بشه",
                    style = MaterialTheme.typography.labelMedium, color = if (applied) c.sub else c.ac,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = !applied) {
                        end = minOf(start + est.minutes, MINUTES_PER_DAY); endEdited = true
                    }.padding(vertical = 4.dp, horizontal = 2.dp),
                )
            }

            // Series scope (an occurrence of a weekly series)
            if (inSeries) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("فقط همین روز", !applyAll, Modifier.weight(1f)) { applyAll = false }
                    Pill("همهٔ روزها", applyAll, Modifier.weight(1f)) { applyAll = true }
                }
            }

            // Everything optional sits behind one fold.
            val canRepeat = isNew || (inSeries && applyAll)
            if (!nonStudy || canRepeat) {
                Text(
                    (if (more) "▴ " else "▾ ") + "بیشتر" + (if (!more && mask != 0) " · تکرار هفتگی" else ""),
                    style = MaterialTheme.typography.labelLarge, color = c.sub,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { more = !more }.padding(vertical = 4.dp, horizontal = 2.dp),
                )
            }
            androidx.compose.animation.AnimatedVisibility(more) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!nonStudy) TitleBox(title, { title = it }, autoTitle.ifBlank { "عنوان دلخواه (اختیاری)" }, false)
                    if (canRepeat) {
                        Text("تکرار هفتگی", style = MaterialTheme.typography.labelMedium, color = if (shake && mask == 0 && inSeries) c.danger else c.sub)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Weekdays.persianOrder.forEach { d ->
                                Pill(persianDayInitial(d), Weekdays.contains(mask, d), Modifier.weight(1f)) { mask = Weekdays.toggle(mask, d) }
                            }
                        }
                        Pill(if (mask == Weekdays.ALL) "هر روز ✓" else "هر روز", mask == Weekdays.ALL, Modifier.fillMaxWidth()) {
                            mask = if (mask == Weekdays.ALL) 0 else Weekdays.ALL
                        }
                    }
                }
            }

            // Done / timer (existing parts only)
            if (!isNew) {
                if (tracked > 0 && category == ActivityCategory.STUDY) {
                    Text("${tracked.fa()} دقیقه مطالعه ثبت شده", color = c.sub)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val done = status == ActivityStatus.COMPLETED
                    Pill(if (done) "انجام شد ✓" else "انجام شد", done, Modifier.weight(1f)) {
                        status = if (done) ActivityStatus.PENDING else ActivityStatus.COMPLETED
                    }
                    val running = timer?.activityId == req.id
                    val canStart = date == now.toLocalDate() && !done
                    if (running) {
                        Pill("توقف تایمر", false, Modifier.weight(1f)) { vm.stopTimer(); onClose() }
                    } else if (canStart) {
                        Pill(if (tracked > 0) "▶ ادامهٔ پارت" else "▶ شروع تایمر", false, Modifier.weight(1f)) {
                            vm.startBlock(req.id, onClose)
                        }
                    }
                }
            }

            // Why it can't save yet — in words, right above the button.
            val why = if (shake) problem() else null
            if (why != null) Text("⚠ $why", style = MaterialTheme.typography.labelLarge, color = c.danger)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isNew) {
                    Box(
                        Modifier.weight(1f).height(52.dp).clay(16.dp, 4.dp).clip(RoundedCornerShape(16.dp))
                            .clickable { if (inSeries) confirmDelete = true else vm.deleteActivity(req.id, onClose) },
                        contentAlignment = Alignment.Center,
                    ) { Text("حذف", style = MaterialTheme.typography.titleSmall, color = c.danger) }
                }
                val ready = problem() == null
                Box(
                    Modifier.weight(if (isNew) 1f else 2f).height(52.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (ready) c.ac else c.ac.copy(alpha = 0.45f)).clickable { save() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (ready && !nonStudy && isNew) "افزودن · $effectiveTitle" else if (isNew) "افزودن" else "ذخیره",
                        style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }
    }

    if (pickStart) TimeDialog("شروع", start, onDismiss = { pickStart = false }) { newStart ->
        val duration = (end - start).coerceAtLeast(1)
        start = newStart
        end = minOf(newStart + duration, MINUTES_PER_DAY)
        shake = false
        pickStart = false
    }
    if (pickEnd) TimeDialog("پایان", end, allow24 = true, onDismiss = { pickEnd = false }) { end = it; endEdited = true; baseMinutes = 0; shake = false; pickEnd = false }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = c.bg,
            title = { Text("این برنامه تکرارشونده است", color = c.tx) },
            text = null,
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { confirmDelete = false; vm.deleteActivity(req.id, onClose) }) {
                        Text("فقط همین روز", color = c.danger)
                    }
                    TextButton(onClick = { confirmDelete = false; vm.deleteSeriesFrom(req.id, onClose) }) {
                        Text("این روز و روزهای بعد", color = c.danger)
                    }
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("انصراف", color = c.sub) } },
        )
    }
}

/** A sunken box showing a label and a time; tap to change. */
@Composable
private fun TimeBox(label: String, minute: Int, bad: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Clay.c
    Row(
        modifier.height(50.dp).inset(16.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.sub)
        Text(
            formatMinutes(minute), modifier = Modifier.weight(1f), textAlign = TextAlign.End,
            style = MaterialTheme.typography.titleMedium, color = if (bad) c.danger else c.tx,
        )
    }
}

/** Single-line title field in the editor's inset style. */
@Composable
private fun TitleBox(value: String, onChange: (String) -> Unit, placeholder: String, error: Boolean, modifier: Modifier = Modifier) {
    val c = Clay.c
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.tx),
        cursorBrush = SolidColor(c.ac),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().inset(16.dp).padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = if (error) c.danger else c.sub)
                inner()
            }
        },
    )
}

/** Small toggle button: raised when off, accent when on. A [dot] shows a subject colour; [onLongClick] is optional. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pill(
    text: String, on: Boolean, modifier: Modifier = Modifier, dot: Color? = null,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val c = Clay.c
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.height(40.dp).then(if (on) Modifier.clayAccent(14.dp, 3.dp) else Modifier.clay(14.dp, 3.dp)).clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (dot != null) Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.tx, maxLines = 1)
        }
    }
}

/** Step heading: a small numbered dot and a question; turns red when that step is what blocks saving. */
@Composable
private fun StepLabel(n: String, text: String, error: Boolean) {
    val c = Clay.c
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (n.isNotEmpty()) Box(
            Modifier.size(22.dp).clip(CircleShape).background(if (error) c.danger else c.tint), contentAlignment = Alignment.Center,
        ) { Text(n, style = MaterialTheme.typography.labelSmall, color = if (error) Color.White else c.sub) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (error) c.danger else c.sub)
    }
}

/** The user's subjects as wrapping chips (no sideways scrolling). "+ درس" adds one; a long press removes one. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SubjectGrid(
    items: List<SubjectEntity>, selected: String?,
    onPick: (String) -> Unit, onAdd: (String) -> Unit, onDelete: (String) -> Unit,
    canDelete: (String) -> Boolean,
) {
    val c = Clay.c
    var adding by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<SubjectEntity?>(null) }
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { s ->
            val on = selected == s.id
            val col = Color(s.color)
            Box(
                Modifier.height(40.dp).clip(RoundedCornerShape(20.dp))
                    .background(if (on) col else col.copy(alpha = 0.14f))
                    .then(if (canDelete(s.id)) Modifier.combinedClickableCompat(
                        onClick = { onPick(s.id) }, onLongClick = { deleting = s },
                    ) else Modifier.clickable { onPick(s.id) })
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(s.name, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.tx, maxLines = 1) }
        }
        Box(
            Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(c.tint)
                .clickable { draft = ""; adding = true }.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text("+ درس", style = MaterialTheme.typography.labelLarge, color = c.sub) }
    }
    if (items.isEmpty()) Text("هنوز درسی نساختی؛ با «+ درس» اضافه کن.", style = MaterialTheme.typography.labelMedium, color = c.sub)
    if (adding) {
        val ok = { if (draft.isNotBlank()) onAdd(draft); adding = false }
        AlertDialog(
            onDismissRequest = { adding = false },
            containerColor = c.bg,
            title = { Text("درس جدید", color = c.tx) },
            text = { HapsInput(draft, { draft = it }, "اسم درس", imeAction = ImeAction.Done, onDone = ok) },
            confirmButton = { TextButton(onClick = ok, enabled = draft.isNotBlank()) { Text("افزودن", color = c.ac) } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("انصراف", color = c.sub) } },
        )
    }
    deleting?.let { s ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = c.bg,
            title = { Text("«${s.name}» از لیست برداشته بشه؟", color = c.tx) },
            text = { Text("پارت‌هایی که قبلاً با این درس ساخته‌ای سر جاشون می‌مونن.", color = c.sub) },
            confirmButton = { TextButton(onClick = { onDelete(s.id); deleting = null }) { Text("حذف", color = c.danger) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("انصراف", color = c.sub) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit, onLongClick: () -> Unit) =
    this.then(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick))

/** One segmented control (like the Stats period tabs); tapping the selected one clears it. */
@Composable
private fun Segmented(items: List<Pair<String, String>>, selected: String?, onPick: (String) -> Unit) {
    val c = Clay.c
    Row(Modifier.fillMaxWidth().clay(16.dp, 3.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (key, label) ->
            val on = selected == key
            Box(
                Modifier.weight(1f).height(38.dp).then(if (on) Modifier.clayAccent(12.dp, 2.dp) else Modifier)
                    .clip(RoundedCornerShape(12.dp)).clickable { onPick(key) },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.sub, maxLines = 1) }
        }
    }
}

/** Count with quick presets and a small −/+ for fine-tuning. */
@Composable
private fun QuantityRow(value: Int?, unit: String, onChange: (Int?) -> Unit) {
    val c = Clay.c
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(10, 20, 30, 40).forEach { n -> Pill(n.fa(), value == n, Modifier.weight(1f)) { onChange(if (value == n) null else n) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("−", false, Modifier.width(44.dp)) { onChange(value?.minus(1)?.takeIf { it > 0 }) }
            Text(
                value?.let { "${it.fa()} $unit" } ?: "تعداد (اختیاری)", Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge, color = if (value == null) c.sub else c.tx, textAlign = TextAlign.Center,
            )
            Pill("+", false, Modifier.width(44.dp)) { onChange(((value ?: 0) + 1).coerceAtMost(300)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, initialMinute: Int, allow24: Boolean = false, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val c = Clay.c
    val state = rememberTimePickerState(
        initialHour = (initialMinute / 60).coerceAtMost(23), initialMinute = initialMinute % 60, is24Hour = true,
    )
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = RoundedCornerShape(28.dp), color = c.bg, modifier = Modifier.width(IntrinsicSize.Min)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = c.tx, modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp))
                TimePicker(state = state)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                    if (allow24) TextButton(onClick = { onConfirm(MINUTES_PER_DAY) }) { Text("۲۴:۰۰", color = c.sub) }
                    TextButton(onClick = onDismiss) { Text("انصراف", color = c.sub) }
                    TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("تأیید", color = c.ac) }
                }
            }
        }
    }
}

private val TASK_TYPES = listOf("test" to "تست", "lesson" to "درس‌نامه", "review" to "مرور", "exercise" to "تمرین")


