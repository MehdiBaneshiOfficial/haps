package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val mode by vm.themeMode.collectAsStateWithLifecycle()
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("دربارهٔ هاپس", style = MaterialTheme.typography.titleMedium)
                Text("نسخهٔ ۰٫۱٫۰", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("همهٔ داده‌ها فقط روی همین دستگاه ذخیره می‌شوند و برنامه به اینترنت نیاز ندارد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
