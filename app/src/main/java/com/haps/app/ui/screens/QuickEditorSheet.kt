package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.RecurrenceRuleEntity
import com.haps.app.domain.ActivityError
import com.haps.app.domain.ActivityValidator
import com.haps.app.domain.MINUTES_PER_DAY
import com.haps.app.domain.Weekdays
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.color
import com.haps.app.ui.components.label
import com.haps.app.util.PersianDate
import com.haps.app.util.formatMinutes
import com.haps.app.util.persianDayInitial
import kotlinx.coroutines.launch
import java.time.LocalDate

/** What the quick editor opens: [id] 0 = new activity. [start]/[end] are -1 when not preselected. */
data class EditorRequest(val id: Long, val date: LocalDate, val start: Int = -1, val end: Int = -1)

private const val SERIES_HORIZON_DAYS = 60L

private fun errorText(e: ActivityError) = when (e) {
    ActivityError.EMPTY_TITLE -> "عنوان فعالیت را وارد کن."
    ActivityError.TIME_OUT_OF_RANGE -> "زمان باید بین ۰۰:۰۰ و ۲۴:۰۰ باشد."
    ActivityError.END_NOT_AFTER_START -> "زمان پایان باید بعد از زمان شروع باشد."
}

/**
 * Quick editor as a bottom sheet: title, category colour, start / end, weekly repeat days.
 * For an occurrence of a weekly series it asks whether the edit is for this day only or for all days.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickEditorSheet(vm: MainViewModel, req: EditorRequest, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val now by vm.now.collectAsStateWithLifecycle()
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
    var category by remember { mutableStateOf(ActivityCategory.OTHER) }
    var status by remember { mutableStateOf(ActivityStatus.PENDING) }
    var mask by remember { mutableIntStateOf(0) }
    var applyAll by remember { mutableStateOf(false) }

    var error by remember { mutableStateOf<String?>(null) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    var conflicts by remember { mutableStateOf<List<ActivityEntity>>(emptyList()) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(req.id) {
        if (!isNew) {
            val a = vm.getActivity(req.id)
            if (a == null) { onClose(); return@LaunchedEffect }
            original = a; title = a.title; description = a.description; date = a.date
            start = a.startMinute; end = a.endMinute; category = a.category; status = a.status
            val ruleId = a.ruleId
            if (ruleId != null) vm.getRule(ruleId)?.let { rule = it; mask = it.weekdayMask }
            loaded = true
        }
    }

    val inSeries = original?.ruleId != null && rule != null

    fun build() = ActivityEntity(
        id = original?.id ?: 0L, title = title.trim(), description = description.trim(),
        dateEpochDay = date.toEpochDay(), startMinute = start, endMinute = end,
        category = category, status = status,
        ruleId = original?.ruleId, ruleOverride = original?.ruleId != null && !(inSeries && applyAll),
    )

    fun commit() {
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

    fun save() {
        val err = ActivityValidator.validate(title, start, end)
        if (err != null) { error = errorText(err); return }
        if (inSeries && applyAll && mask == 0) { error = "حداقل یک روز هفته را برای تکرار انتخاب کن."; return }
        error = null
        scope.launch {
            val found = vm.findOverlaps(date, start, end, original?.id ?: 0L)
            if (found.isEmpty()) commit() else conflicts = found
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        if (!loaded) return@ModalBottomSheet
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding()) {
            Text(
                if (isNew) "فعالیت جدید" else "ویرایش فعالیت", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (inSeries) {
                    Text("این فعالیت بخشی از یک برنامهٔ هفتگی است. تغییر برای:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !applyAll, onClick = { applyAll = false }, label = { Text("فقط همین روز") })
                        FilterChip(selected = applyAll, onClick = { applyAll = true }, label = { Text("همهٔ روزها") })
                    }
                }

                OutlinedTextField(
                    title, { title = it; error = null }, label = { Text("عنوان") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), isError = error != null && title.isBlank(),
                )

                Text("رنگ / دسته", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActivityCategory.entries.forEach { c -> CategoryDot(c, selected = category == c) { category = c } }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { pickStart = true }, modifier = Modifier.weight(1f)) { Text("شروع  ${formatMinutes(start)}") }
                    OutlinedButton(onClick = { pickEnd = true }, modifier = Modifier.weight(1f)) { Text("پایان  ${formatMinutes(end)}") }
                }
                if (end != MINUTES_PER_DAY) TextButton(onClick = { end = MINUTES_PER_DAY; error = null }) { Text("پایان در ۲۴:۰۰") }

                if (!(inSeries && applyAll)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { date = date.minusDays(1) }) { @Suppress("DEPRECATION") Icon(Icons.Filled.ArrowForward, contentDescription = "روز قبل") }
                        Text(
                            "${PersianDate.format(date, "EEEE")}، ${PersianDate.format(date, "d MMMM yyyy")}",
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        )
                        IconButton(onClick = { date = date.plusDays(1) }) { @Suppress("DEPRECATION") Icon(Icons.Filled.ArrowBack, contentDescription = "روز بعد") }
                    }
                }

                if (isNew || (inSeries && applyAll)) {
                    Text(
                        if (isNew) "تکرار هفتگی (اختیاری)" else "روزهای تکرار",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Weekdays.persianOrder.forEach { d ->
                            FilterChip(
                                selected = Weekdays.contains(mask, d),
                                onClick = { mask = Weekdays.toggle(mask, d); error = null },
                                label = { Text(persianDayInitial(d)) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    description, { description = it }, label = { Text("توضیحات (اختیاری)") },
                    minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth(),
                )

                if (!isNew) {
                    Text("وضعیت", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActivityStatus.entries.forEach { s ->
                            FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s.label()) })
                        }
                    }
                }

                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
            Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = ::save, modifier = Modifier.weight(1f)) { Text("ذخیره") }
                if (!isNew) OutlinedButton(onClick = { confirmDelete = true }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (pickStart) TimeDialog("زمان شروع", start, onDismiss = { pickStart = false }) { start = it; error = null; pickStart = false }
    if (pickEnd) TimeDialog("زمان پایان", end, onDismiss = { pickEnd = false }) { end = it; error = null; pickEnd = false }

    if (conflicts.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { conflicts = emptyList() },
            title = { Text("همپوشانی زمانی") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("این بازه با فعالیت‌های زیر هم‌زمان است. هیچ‌کدام تغییر یا حذف نمی‌شوند:")
                    conflicts.forEach { Text("• ${it.title} (${formatMinutes(it.startMinute)}–${formatMinutes(it.endMinute)})", style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { conflicts = emptyList(); commit() }) { Text("ذخیره با همپوشانی") } },
            dismissButton = { TextButton(onClick = { conflicts = emptyList() }) { Text("تغییر زمان") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف فعالیت؟") },
            text = {
                Text(
                    if (inSeries) "«${title}» بخشی از یک برنامهٔ هفتگی است. فقط همین روز حذف شود یا از همین روز به بعد؟"
                    else "«${title}» برای همیشه حذف می‌شود.",
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { confirmDelete = false; vm.deleteActivity(req.id, onClose) }) {
                        Text(if (inSeries) "فقط همین روز" else "حذف", color = MaterialTheme.colorScheme.error)
                    }
                    if (inSeries) TextButton(onClick = { confirmDelete = false; vm.deleteSeriesFrom(req.id, onClose) }) {
                        Text("این روز و روزهای بعد", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("انصراف") } },
        )
    }
}

/** A colour swatch standing for a category (the colour palette of the editor). */
@Composable
private fun CategoryDot(category: ActivityCategory, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(category.color()),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White)
        }
        Text(
            category.label(), style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, initialMinute: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val state = rememberTimePickerState(
        initialHour = (initialMinute / 60).coerceAtMost(23), initialMinute = initialMinute % 60, is24Hour = true,
    )
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp, color = MaterialTheme.colorScheme.surface, modifier = Modifier.width(IntrinsicSize.Min)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp))
                TimePicker(state = state)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("انصراف") }
                    TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("تأیید") }
                }
            }
        }
    }
}
