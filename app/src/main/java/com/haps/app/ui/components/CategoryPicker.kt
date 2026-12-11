package com.haps.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.haps.app.data.ActivityCategory
import com.haps.app.ui.theme.Clay

/** Labelled category chooser (emoji + name) — every block must say exactly what it is. */
@Composable
fun CategoryPicker(selected: ActivityCategory, exclude: Set<ActivityCategory> = emptySet(), onSelect: (ActivityCategory) -> Unit) {
    val c = Clay.c
    val all = ActivityCategory.entries.filter { it !in exclude }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        all.chunked(4).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { cat ->
                    val on = cat == selected
                    Box(
                        Modifier.weight(1f).height(48.dp)
                            .clay(14.dp, 3.dp, fill = if (on) cat.pastel() else c.bg, lip = if (on) cat.color() else c.line)
                            .clip(RoundedCornerShape(14.dp)).clickable { onSelect(cat) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            HapsIcon(cat.iconKind(), if (on) cat.color() else c.sub, iconSize = 20.dp)
                            Text(
                                cat.label(), style = MaterialTheme.typography.labelSmall,
                                color = if (on) OnPastel else c.tx, maxLines = 1,
                            )
                        }
                    }
                }
                repeat(4 - rowItems.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}
