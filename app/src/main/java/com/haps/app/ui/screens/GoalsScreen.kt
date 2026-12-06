package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.DailyGoalEntity
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.DateStrip
import com.haps.app.ui.components.EmptyState
import com.haps.app.ui.components.HapsCard
import com.haps.app.ui.components.StateContainer
import com.haps.app.util.fa

@Composable
fun GoalsScreen(vm: MainViewModel) {
    val date by vm.selectedDate.collectAsStateWithLifecycle()
    val state by vm.selectedState.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    var dialogGoal by remember { mutableStateOf<DailyGoalEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    fun openNew() { dialogGoal = null; showDialog = true }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            DateStrip(date, now.toLocalDate(), onSelect = { vm.selectedDate.value = it }, modifier = Modifier.padding(top = 4.dp))
            StateContainer(state) { day ->
                LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        HapsCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("پیشرفت اهداف", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (day.goalProgress.total == 0) "هنوز هدفی برای این روز نیست"
                                    else "${day.goalProgress.completed.fa()} از ${day.goalProgress.total.fa()} هدف · ${day.goalProgress.percent.fa()}٪",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LinearProgressIndicator(progress = { day.goalProgress.fraction }, modifier = Modifier.fillMaxWidth().height(8.dp), strokeCap = StrokeCap.Round)
                            }
                        }
                    }
                    if (day.goals.isEmpty()) {
                        item { EmptyState("هدفی ثبت نشده", "برای این روز یک هدف مشخص کن تا پیشرفتت را دنبال کنی.", "افزودن هدف", ::openNew) }
                    } else items(day.goals, key = { it.id }) { g ->
                        HapsCard(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = g.isCompleted, onCheckedChange = { vm.setGoalCompleted(g.id, it) })
                                Text(
                                    g.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                                    textDecoration = if (g.isCompleted) TextDecoration.LineThrough else null,
                                    color = if (g.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                )
                                IconButton(onClick = { dialogGoal = g; showDialog = true }) { Icon(Icons.Filled.Edit, contentDescription = "ویرایش") }
                                IconButton(onClick = { vm.deleteGoal(g.id) }) { Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = ::openNew, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
        ) { Icon(Icons.Filled.Add, contentDescription = "افزودن هدف") }
    }

    if (showDialog) {
        GoalDialog(
            initial = dialogGoal?.title.orEmpty(), isEdit = dialogGoal != null,
            onDismiss = { showDialog = false },
            onConfirm = { title ->
                val g = dialogGoal
                if (g == null) vm.saveGoal(DailyGoalEntity(title = title, dateEpochDay = date.toEpochDay()))
                else vm.saveGoal(g.copy(title = title))
                showDialog = false
            },
        )
    }
}

@Composable
private fun GoalDialog(initial: String, isEdit: Boolean, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "ویرایش هدف" else "هدف جدید") },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("عنوان هدف") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text("ذخیره") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}
