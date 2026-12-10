package com.haps.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.ThemeMode
import com.haps.app.ui.theme.Clay
import com.haps.app.ui.theme.ClayPalette
import com.haps.app.ui.theme.HapsPalette
import com.haps.app.ui.components.clay

/** Theme picker: curated palettes only (each tuned for light and dark) plus light / dark / system mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSheet(vm: MainViewModel, onClose: () -> Unit) {
    val c = Clay.c
    val current by vm.palette.collectAsStateWithLifecycle()
    val mode by vm.themeMode.collectAsStateWithLifecycle()
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.bg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("تم برنامه", style = MaterialTheme.typography.titleLarge, color = c.tx)

            // light · dark · system
            Row(Modifier.fillMaxWidth().clay(16.dp, 4.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(ThemeMode.LIGHT to "روشن", ThemeMode.DARK to "تیره", ThemeMode.SYSTEM to "مثل گوشی").forEach { (m, label) ->
                    val on = mode == m
                    Text(
                        label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                        color = if (on) Color.White else c.sub,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (on) c.ac else Color.Transparent)
                            .clickable { vm.setTheme(m) }.padding(vertical = 8.dp),
                    )
                }
            }

            HapsPalette.entries.sortedBy { it != HapsPalette.ROYAL }.forEach { p ->
                PaletteCard(p, p.of(c.dark), selected = p == current, onClick = { vm.setPalette(p) })
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** A card that previews the palette with its own colours, so the user sees it before choosing. */
@Composable
private fun PaletteCard(p: HapsPalette, pal: ClayPalette, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth()
            .clay(20.dp, 4.dp, fill = pal.bg, lip = if (selected) pal.ac else pal.line)
            .clip(shape).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // mini preview: accent pill + gold dot on the theme's soft fill
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(pal.tint2),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(width = 34.dp, height = 12.dp).clip(RoundedCornerShape(6.dp)).background(pal.ac))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(pal.gold))
                    Box(Modifier.size(10.dp).clip(CircleShape).background(pal.tx))
                    Box(Modifier.size(10.dp).clip(CircleShape).background(pal.bg).border(1.dp, pal.line, CircleShape))
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(p.title, style = MaterialTheme.typography.titleMedium, color = pal.tx)
            Text(p.subtitle, style = MaterialTheme.typography.bodySmall, color = pal.sub)
        }
        Box(
            Modifier.size(24.dp).clip(CircleShape)
                .background(if (selected) pal.ac else Color.Transparent)
                .border(2.dp, if (selected) pal.ac else pal.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Canvas(Modifier.size(12.dp)) {
                val w = size.width
                val sw = 2.dp.toPx()
                drawLine(Color.White, Offset(w * 0.1f, w * 0.55f), Offset(w * 0.4f, w * 0.85f), sw, StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.4f, w * 0.85f), Offset(w * 0.92f, w * 0.18f), sw, StrokeCap.Round)
            }
        }
    }
}
