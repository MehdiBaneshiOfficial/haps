package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.ActivityError
import com.haps.app.domain.ActivityValidator
import com.haps.app.domain.MINUTES_PER_DAY
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.label
import com.haps.app.util.PersianDate
import com.haps.app.util.formatMinutes
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun errorText(e: ActivityError) = when (e) {
    ActivityError.EMPTY_TITLE -> "عنوان فعالیت را وارد کن."
    ActivityError.TIME_OUT_OF_RANGE -> "زمان باید بین ۰۰:۰۰ و ۲۴:۰۰ باشد."
    ActivityError.END_NOT_AFTER_START -> "زمان پایان باید بعد از زمان شروع باشد."
}

@Composable
fun ActivityEditorScreen(vm: MainViewModel, id: Long, initialDate: LocalDate, onClose: () -> Unit, initialStart: Int = -1, initialEnd: Int = -1) {
    val scope = rememberCoroutineScope()
    val now by vm.now.collectAsStateWithLifecycle()
    val isNew = id == 0L

    var loaded by remember { mutableStateOf(isNew) }
    var original by remember { mutableStateOf<ActivityEntity?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(initialDate) }
    var start by remember {
        mutableStateOf(if (initialStart >= 0) initialStart else if (initialDate == now.toLocalDate()) minOf((now.hour + 1) * 60, 23 * 60) else 8 * 60)
    }
    var end by remember { mutableStateOf(if (initialEnd > initialStart && initialStart >= 0) initialEnd else minOf(start + 60, MINUTES_PER_DAY)) }
    var category by remember { mutableStateOf(ActivityCategory.OTHER) }
    var status by remember { mutableStateOf(ActivityStatus.PENDING) }

    var error by remember { mutableStateOf<ActivityError?>(null) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    var conflicts by remember { mutableStateOf<List<ActivityEntity>>(emptyList()) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (!isNew) {
            val a = vm.getActivity(id)
            if (a == null) { onClose(); return@LaunchedEffect }
            original = a; title = a.title; description = a.description; date = a.date
            start = a.startMinute; end = a.endMinute; category = a.category; status = a.status
            loaded = true
        }
    }
    if (!loaded) return

    fun build() = ActivityEntity(
        id = original?.id ?: 0L, title = title.trim(), description = description.trim(),
        dateEpochDay = date.toEpochDay(), startMinute = start, endMinute = end,
        category = category, status = status,
        ruleId = original?.ruleId, ruleOverride = original?.ruleId != null,
    )

    fun commit() = vm.saveActivity(build(), onClose)

    fun save() {
        val err = ActivityValidator.validate(title, start, end)
        error = err
        if (err != null) return
        scope.launch {
            val found = vm.findOverlaps(date, start, end, original?.id ?: 0L)
            if (found.isEmpty()) commit() else conflicts = found
        }
    }

    Column(Modifier.fillMaxWidth().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "بستن") }
            Text(if (isNew) "فعالیت جدید" else "ویرایش فعالیت", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedTextField(title, { title = it; error = null }, label = { Text("عنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth(), isError = error == ActivityError.EMPTY_TITLE)
            OutlinedTextField(description, { description = it }, label = { Text("توضیحات (اختیاری)") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { date = date.minusDays(1) }) { @Suppress("DEPRECATION") Icon(Icons.Filled.ArrowForward, contentDescription = "روز قبل") }
                Text("${PersianDate.format(date, "EEEE")}، ${PersianDate.format(date, "d MMMM yyyy")}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { date = date.plusDays(1) }) { @Suppress("DEPRECATION") Icon(Icons.Filled.ArrowBack, contentDescription = "روز بعد") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { pickStart = true }, modifier = Modifier.weight(1f)) { Text("شروع  ${formatMinutes(start)}") }
                OutlinedButton(onClick = { pickEnd = true }, modifier = Modifier.weight(1f)) { Text("پایان  ${formatMinutes(end)}") }
            }
            if (end != MINUTES_PER_DAY) TextButton(onClick = { end = MINUTES_PER_DAY; error = null }) { Text("پایان در ۲۴:۰۰") }

            Text("دسته‌بندی", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActivityCategory.entries.forEach { c ->
                    FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.label()) })
                }
            }

            if (!isNew) {
                Text("وضعیت", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActivityStatus.entries.forEach { s ->
                        FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s.label()) })
                    }
                }
            }

            error?.let { Text(errorText(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = ::save, modifier = Modifier.weight(1f)) { Text("ذخیره") }
            if (!isNew) OutlinedButton(onClick = { confirmDelete = true }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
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
            text = { Text("«${title}» برای همیشه حذف می‌شود.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteActivity(id, onClose) }) { Text("حذف", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("انصراف") } },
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
