package com.haps.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haps.app.ui.theme.Clay

private val TABS = listOf(HapsIconKind.HOME to "خانه", HapsIconKind.PLAN to "برنامه", HapsIconKind.STATS to "آمار")

/** Duolingo-style bottom bar: big colourful icon + small label; the active tab sits in a blue-outlined pale-blue box. */
@Composable
fun HapsBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val c = Clay.c
    val bar = RoundedCornerShape(26.dp)
    Column(Modifier.fillMaxWidth().background(c.bg).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().shadow(10.dp, bar, ambientColor = c.ac, spotColor = c.ac)
                .background(c.bg, bar).border(2.dp, c.line, bar).padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TABS.forEachIndexed { i, (icon, label) ->
                val on = i == selected
                Column(
                    Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(20.dp))
                        .then(if (on) Modifier.background(c.tint2).border(2.dp, c.ac, RoundedCornerShape(20.dp)) else Modifier)
                        .clickable { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    HapsIcon(icon, if (on) c.ac else c.sub, iconSize = 26.dp)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = if (on) c.ac else c.sub)
                }
            }
        }
    }
}
