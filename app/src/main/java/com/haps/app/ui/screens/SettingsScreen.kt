package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.ThemeMode
import com.haps.app.ui.components.HapsCard
import com.haps.app.util.LocalSettings
import com.haps.app.util.fa

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val mode by vm.themeMode.collectAsStateWithLifecycle()
    val snap by LocalSettings.snap.collectAsStateWithLifecycle()
    val remind by LocalSettings.reminderEnabled.collectAsStateWithLifecycle()
    val lead by LocalSettings.reminderLead.collectAsStateWithLifecycle()
    val sound by LocalSettings.timerSound.collectAsStateWithLifecycle()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("تنظیمات", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))
        HapsCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp).selectableGroup()) {
                Text("پوسته", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                listOf(ThemeMode.LIGHT to "روشن", ThemeMode.DARK to "تاریک", ThemeMode.SYSTEM to "پیش‌فرض سیستم").forEach { (m, label) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = mode == m, onClick = { vm.setTheme(m) }, role = Role.RadioButton).padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == m, onClick = null, modifier = Modifier.padding(end = 12.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 10.dp))
                    }
                }
            }
        }
        HapsCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("خط زمانی", style = MaterialTheme.typography.titleMedium)
                Text("گام جابه‌جایی و انتخاب بازه", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 15).forEach { m ->
                        FilterChip(selected = snap == m, onClick = { LocalSettings.setSnap(m) }, label = { Text("${m.fa()} دقیقه") })
                    }
                }
                Text("با دو انگشت روی خط زمانی زوم کن.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HapsCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("یادآور فعالیت‌ها", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Switch(checked = remind, onCheckedChange = { LocalSettings.setReminderEnabled(it) })
                }
                if (remind) {
                    Text("چند دقیقه قبل از شروع", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 5, 10, 15).forEach { m ->
                            FilterChip(selected = lead == m, onClick = { LocalSettings.setReminderLead(m) }, label = { Text(if (m == 0) "سر وقت" else m.fa()) })
                        }
                    }
                }
            }
        }
        HapsCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("صدای تایمر", style = MaterialTheme.typography.titleMedium)
                    Text("شروع، نزدیک شدن به پایان و پایان", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = sound, onCheckedChange = { LocalSettings.setTimerSound(it) })
            }
        }
        HapsCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("دربارهٔ هاپس", style = MaterialTheme.typography.titleMedium)
                Text("نسخهٔ ۰٫۲٫۰", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("همهٔ داده‌ها فقط روی همین دستگاه ذخیره می‌شوند و برنامه به اینترنت نیاز ندارد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
