package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.AwayActivityLog
import com.haps.app.util.fa

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AwayActivityDialog(log: AwayActivityLog) {
    val prompt by log.prompt.collectAsStateWithLifecycle()
    val pending = prompt ?: return
    val labels by log.labels.collectAsStateWithLifecycle()
    var editing by rememberSaveable(pending.gap.start) { mutableStateOf(false) }
    var name by rememberSaveable(pending.gap.start) { mutableStateOf("") }

    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("ویرایش برچسب‌ها") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true,
                        label = { Text("نام برچسب") }, modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        enabled = name.isNotBlank() && labels.none { it.title == name.trim() },
                        onClick = { log.addLabel(name); name = "" },
                    ) { Text("افزودن") }
                    labels.forEach { label ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(label.title, Modifier.weight(1f))
                            TextButton(onClick = { log.removeLabel(label) }) { Text("حذف") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editing = false }) { Text("تمام") } },
        )
        return
    }

    val minutes = ((pending.gap.end - pending.gap.start) / 60_000L).toInt()
    val duration = listOfNotNull(
        (minutes / 60).takeIf { it > 0 }?.let { "${it.fa()} ساعت" },
        (minutes % 60).takeIf { it > 0 }?.let { "${it.fa()} دقیقه" },
    ).joinToString(" و ")
    AlertDialog(
        onDismissRequest = log::dismiss,
        title = { Text("خوش برگشتی! توی این مدت چیکار می‌کردی؟") },
        text = {
            Column(
                Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("حدود $duration ثبت نشده.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    labels.forEach { label ->
                        OutlinedButton(onClick = { log.save(label) }, enabled = !pending.saving) {
                            Text(label.title)
                        }
                    }
                }
                TextButton(onClick = { editing = true }, enabled = !pending.saving) {
                    Text("ویرایش برچسب‌ها")
                }
                if (pending.saving) Text("در حال ثبت…")
                if (pending.saveFailed) {
                    Text("ثبت نشد. دوباره روی برچسب بزن.", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = log::dismiss, enabled = !pending.saving) { Text("رد کردن") }
        },
    )
}
