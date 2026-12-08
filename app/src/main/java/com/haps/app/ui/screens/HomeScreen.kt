package com.haps.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.Upcoming
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes

/** Home: greeting, today's progress, what's next, and the list of services so nobody gets lost. */
@Composable
fun HomeScreen(vm: MainViewModel, onOpenPlanner: (level: Int) -> Unit, onOpenTimer: () -> Unit, onOpenStats: () -> Unit) {
    val c = Clay.c
    val state by vm.todayState.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val day = (state as? UiState.Success)?.data
    val nowMin = now.hour * 60 + now.minute
    val greet = when (now.hour) { in 4..11 -> "صبح بخیر"; in 12..16 -> "ظهر بخیر"; in 17..20 -> "عصر بخیر"; else -> "شب بخیر" }

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(greet, style = MaterialTheme.typography.headlineMedium, color = c.tx)
            Text(PersianDate.full(now.toLocalDate()), style = MaterialTheme.typography.bodyMedium, color = c.sub)
        }

        // Today's progress — the one big blue card.
        val p = day?.progress
        Row(
            Modifier.fillMaxWidth().clayAccent(24.dp, 5.dp).clip(RoundedCornerShape(24.dp))
                .clickable { onOpenPlanner(0) }.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("پیشرفت امروز", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    if (p == null || p.total == 0) "هنوز برنامه‌ای برای امروز نچیدی" else "${p.completed.fa()} از ${p.total.fa()} کار انجام شد",
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (p == null || p.total == 0) "برنامه‌ریزی کن" else "ادامه بده",
                    style = MaterialTheme.typography.labelLarge, color = c.ac,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                Ring(p?.fraction ?: 0f, Modifier.size(84.dp), stroke = 10.dp, color = Color.White, track = Color.White.copy(alpha = 0.25f))
                Text("${(p?.percent ?: 0).fa()}٪", style = MaterialTheme.typography.titleSmall, color = Color.White)
            }
        }

        // Running timer or next activity.
        val s = timer
        val next = day?.let { Upcoming.pick(it.activities, nowMin, 1).firstOrNull() }
        if (s != null) {
            WideCard(Icons.Filled.PlayArrow, "تایمر در حال اجراست", s.title, "باز کن") { onOpenTimer() }
        } else if (next != null) {
            WideCard(
                Icons.Filled.PlayArrow, "کار بعدی",
                "${next.title} · ${formatMinutes(next.startMinute)}", "شروع",
            ) {
                vm.startTimer(next.id, next.title, next.category, (next.endMinute - next.startMinute).coerceAtLeast(1))
                onOpenTimer()
            }
        }

        Text("خدمات هاپس", style = MaterialTheme.typography.titleLarge, color = c.tx)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ServiceTile(Modifier.weight(1f), Icons.Filled.DateRange, "برنامه‌ریز روزانه", "خط زمان ۲۴ ساعته", true) { onOpenPlanner(0) }
            ServiceTile(Modifier.weight(1f), Icons.Filled.DateRange, "تقویم ماه و سال", "نمای کلی پیشرفت", true) { onOpenPlanner(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ServiceTile(Modifier.weight(1f), Icons.Filled.PlayArrow, "تایمر تمرکز", "از روی هر کار شروع کن", true) { onOpenPlanner(0) }
            ServiceTile(Modifier.weight(1f), Icons.Filled.Face, "مربی هوشمند", "آفلاین و شخصی · به‌زودی", false) {}
        }
        ServiceTile(Modifier.fillMaxWidth(), Icons.Filled.Star, "آمار و بینش", "ببین وقتت کجا می‌رود", true) { onOpenStats() }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun WideCard(icon: ImageVector, label: String, title: String, action: String, onClick: () -> Unit) {
    val c = Clay.c
    Row(
        Modifier.fillMaxWidth().clay(20.dp, 5.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBubble(icon, true)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = c.sub)
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx, maxLines = 1)
        }
        Text(
            action, style = MaterialTheme.typography.labelLarge, color = Color.White, textAlign = TextAlign.Center,
            modifier = Modifier.clayAccent(14.dp, 3.dp).padding(horizontal = 18.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun ServiceTile(modifier: Modifier, icon: ImageVector, title: String, sub: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Clay.c
    Column(
        modifier.alpha(if (enabled) 1f else 0.6f).clay(20.dp, 5.dp).clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBubble(icon, enabled)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = c.sub)
        }
    }
}

@Composable
private fun IconBubble(icon: ImageVector, on: Boolean) {
    val c = Clay.c
    Box(Modifier.size(42.dp).background(if (on) c.tint2 else c.tint, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (on) c.ac else c.sub, modifier = Modifier.size(22.dp))
    }
}
