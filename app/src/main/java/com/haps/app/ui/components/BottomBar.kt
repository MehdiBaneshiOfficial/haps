package com.haps.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.haps.app.ui.theme.Clay

/** Tabs: Home · Planner · Stats. Add more entries here as services arrive. */
@Composable
fun HapsBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val c = Clay.c
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        HorizontalDivider(thickness = 2.dp, color = c.line)
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Tab(Icons.Filled.Home, "خانه", selected == 0, Modifier.weight(1f)) { onSelect(0) }
            Tab(Icons.Filled.DateRange, "برنامه", selected == 1, Modifier.weight(1f)) { onSelect(1) }
            Tab(Icons.Filled.Star, "آمار", selected == 2, Modifier.weight(1f)) { onSelect(2) }
        }
    }
}

@Composable
private fun Tab(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Clay.c
    Row(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(if (on) c.tint2 else c.bg).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, label, tint = if (on) c.ac else c.sub, modifier = Modifier.size(22.dp))
        Text("  $label", style = MaterialTheme.typography.labelLarge, color = if (on) c.ac else c.sub)
    }
}
