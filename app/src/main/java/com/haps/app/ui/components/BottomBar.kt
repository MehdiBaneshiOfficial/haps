package com.haps.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected as accessibilitySelected
import com.haps.app.ui.theme.Clay

private val destinations = listOf(
    Triple(0, HapsIconKind.HOME, "خانه"),
    Triple(1, HapsIconKind.PLAN, "برنامه"),
    Triple(2, HapsIconKind.STATS, "پیشرفت"),
)
private val progressPages = listOf(2 to "آمار", 3 to "لیگ‌ها", 4 to "رتبه‌بندی")

@Composable
fun HapsBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val c = Clay.c
    Column(Modifier.fillMaxWidth().background(c.bg).navigationBarsPadding()) {
        HorizontalDivider(thickness = 1.dp, color = c.line)
        if (selected in 2..4) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                progressPages.forEach { (page, label) ->
                    androidx.compose.material3.TextButton(onClick = { onSelect(page) },
                        modifier = Modifier.weight(1f).then(
                            if (selected == page) Modifier.background(c.tint2) else Modifier
                        ).semantics { accessibilitySelected = selected == page }) {
                        Text(label, color = if (selected == page) c.ac else c.sub)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            destinations.forEach { (i, icon, label) ->
                val on = i == selected || (i == 2 && selected in 2..4)
                Column(
                    Modifier.weight(1f).height(56.dp).clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                    ) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.height(32.dp).fillMaxWidth(0.4f).clip(RoundedCornerShape(16.dp)).background(if (on) c.tint2 else c.bg),
                        contentAlignment = Alignment.Center,
                    ) { HapsIcon(icon, if (on) c.ac else c.sub, iconSize = 24.dp) }
                    Text(label, style = MaterialTheme.typography.labelSmall, color = if (on) c.ac else c.sub)
                }
            }
        }
    }
}
