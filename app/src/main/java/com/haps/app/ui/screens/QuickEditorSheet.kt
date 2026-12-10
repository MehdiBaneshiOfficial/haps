package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
data class EditorRequest(val id: Long, val date: LocalDate, val start: Int = -1, val end: Int = -1)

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
    val isNew = req.id == 0L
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
    var category by remember { mutableStateOf(ActivityCategory.WORK) }
    var subject by remember { mutableStateOf<String?>(null) }
    var taskType by remember { mutableStateOf<String?>(null) }
    var quantity by remember { mutableStateOf<Int?>(null) }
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
        suggestion = if (isNew) vm.recommend(
            com.haps.app.domain.TaskSpec(category, subject, taskType, quantity, baseMinutes, deadlineEpochDay = date.toEpochDay()),
        ) else null
    }

    LaunchedEffect(loaded) {
        if (loaded && isNew) {
            delay(300)
            runCatching { focus.requestFocus() }
        }
    }

    val inSeries = original?.ruleId != null && rule != null

    fun build() = ActivityEntity(
        id = original?.id ?: 0L, title = title.trim(), description = description,
        dateEpochDay = date.toEpochDay(), startMinute = start, endMinute = end,
        category = category, status = status,
        subject = if (category == ActivityCategory.STUDY) subject else null,
        taskType = if (category == ActivityCategory.STUDY) taskType else null,
        quantity = if (category == ActivityCategory.STUDY) quantity else null,
        ruleId = original?.ruleId, ruleOverride = original?.ruleId != null && !(inSeries && applyAll),
    )

    fun save() {
        if (isNew && !endEdited) suggestion?.let { end = minOf(start + it.minutes, MINUTES_PER_DAY) }
        if (ActivityValidator.validate(title, start, end) != null || (inSeries && applyAll && mask == 0)) { shake = true; return }
        val a = build()
        val horizon = date.plusDays(SERIES_HORIZON_DAYS)
        val r = rule
        when {
            isNew && mask != 0 -> vm.createSeries(
                RecurrenceRuleEntity(
                    title = a.title, description = a.description, startMinute = start, endMinute = end,
                    category = category, weekdayMask = mask, fromEpochDay = date.toEpochDay(),
                ),
                horizon, onClose,
            )
            inSeries && applyAll && r != null -> vm.saveSeriesEdit(
                a,
                r.copy(
                    title = a.title, description = a.description, startMinute = start, endMinute = end,
                    category = category, weekdayMask = mask,
                ),
                horizon, onClose,
            )
            else -> vm.saveActivity(a, onClose)
        }
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Title
            BasicTextField(
                value = title, onValueChange = { title = it; shake = false },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.tx),
                cursorBrush = SolidColor(c.ac),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                decorationBox = { inner ->
                    Box(
                        Modifier.fillMaxWidth().inset(16.dp).padding(horizontal = 16.dp, vertical = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (title.isEmpty()) Text(
                            "اسم برنامه (مثلاً زبان)", style = MaterialTheme.typography.bodyLarge,
                            color = if (shake) c.danger else c.sub,
                        )
                        inner()
                    }
                },
            )

            // What is this block? (study / sleep / exercise …)
            com.haps.app.ui.components.CategoryPicker(category) { category = it }

            // Structured study data: feeds the learning planner.
            if (category == ActivityCategory.STUDY) {
                ChipRow(SUBJECTS, subject) { subject = if (subject == it) null else it }
                ChipRow(TASK_TYPES, taskType) { taskType = if (taskType == it) null else it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill("−", false, Modifier.width(48.dp)) { quantity = quantity?.minus(5)?.takeIf { it > 0 } }
                    Text(quantity?.let { "تعداد: $it" } ?: "تعداد: —", style = MaterialTheme.typography.labelLarge, color = c.tx, modifier = Modifier.weight(1f))
                    Pill("+", false, Modifier.width(48.dp)) { quantity = (quantity ?: 0) + 5 }
                }
            }
            // Learned length: applied automatically to a new block unless the user set the end themselves.
            // Structured blocks always show the estimate; plain blocks only once there is something learned.
            suggestion?.takeIf { est -> quantity != null && subject != null && taskType != null || est.personal }?.let { est ->
                val mins = est.minutes
                val structured = quantity != null && subject != null && taskType != null
                val why = if (!est.personal) "تخمین اولیه؛ با استفاده دقیق‌تر می‌شه"
                else if (structured) "بر اساس سرعت خودت" else "بر اساس سوابق خودت"
                val applied = end - start == mins
                Pill(
                    if (applied) "✓ $mins دقیقه ($why)" else "پیشنهاد: $mins دقیقه ($why)",
                    applied, Modifier.fillMaxWidth(),
                ) { end = minOf(start + mins, MINUTES_PER_DAY); endEdited = true }
            }

            // From / to
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TimeBox("از", start, end <= start, Modifier.weight(1f)) { pickStart = true }
                TimeBox("تا", end, end <= start, Modifier.weight(1f)) { pickEnd = true }
            }

            // Series scope (only for an occurrence of a weekly series)
            if (inSeries) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("فقط همین روز", !applyAll, Modifier.weight(1f)) { applyAll = false }
                    Pill("همهٔ روزها", applyAll, Modifier.weight(1f)) { applyAll = true }
                }
            }

            // Weekly repeat
            if (isNew || (inSeries && applyAll)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "تکرار هفتگی", style = MaterialTheme.typography.labelMedium,
                        color = if (shake && mask == 0 && inSeries) c.danger else c.sub,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Weekdays.persianOrder.forEach { d ->
                            Pill(persianDayInitial(d), Weekdays.contains(mask, d), Modifier.weight(1f)) { mask = Weekdays.toggle(mask, d) }
                        }
                        Pill("هر روز", mask == Weekdays.ALL, Modifier.weight(1.9f)) { mask = if (mask == Weekdays.ALL) 0 else Weekdays.ALL }
                    }
                }
            }

            // Done / timer (existing activities only)
            if (!isNew) {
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
                        Pill("▶ شروع تایمر", false, Modifier.weight(1f)) {
                            vm.startTimer(req.id, title.trim().ifBlank { "برنامه" }, category, (end - start).coerceAtLeast(1))
                            onClose()
                        }
                    }
                }
            }

            // Actions
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isNew) {
                    Box(
                        Modifier.weight(1f).height(48.dp).clay(16.dp, 4.dp).clip(RoundedCornerShape(16.dp))
                            .clickable { if (inSeries) confirmDelete = true else vm.deleteActivity(req.id, onClose) },
                        contentAlignment = Alignment.Center,
                    ) { Text("حذف", style = MaterialTheme.typography.titleSmall, color = c.danger) }
                }
                Box(
                    Modifier.weight(if (isNew) 1f else 2f).height(48.dp).clip(RoundedCornerShape(16.dp))
                        .background(c.ac).clickable(onClick = ::save),
                    contentAlignment = Alignment.Center,
                ) { Text("ذخیره", style = MaterialTheme.typography.titleSmall, color = Color.White) }
            }
        }
    }

    if (pickStart) TimeDialog("شروع", start, onDismiss = { pickStart = false }) { start = it; shake = false; pickStart = false }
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

/** Small toggle button: raised when off, accent when on. */
@Composable
private fun Pill(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Clay.c
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.height(40.dp).then(if (on) Modifier.clayAccent(14.dp, 3.dp) else Modifier.clay(14.dp, 3.dp)).clip(shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.tx, maxLines = 1)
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

private val SUBJECTS = listOf(
    "math" to "ریاضی", "physics" to "فیزیک", "chemistry" to "شیمی", "biology" to "زیست",
    "literature" to "ادبیات", "arabic" to "عربی", "religion" to "دینی", "english" to "زبان", "other" to "سایر",
)
private val TASK_TYPES = listOf("test" to "تست", "lesson" to "درس‌نامه", "review" to "مرور", "exercise" to "تمرین")

/** Single-select chip row; tapping the selected chip clears it. */
@Composable
private fun ChipRow(items: List<Pair<String, String>>, selected: String?, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (key, label) -> Pill(label, selected == key, Modifier.widthIn(min = 64.dp)) { onPick(key) } }
    }
}
