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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.Upcoming
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.UiState
import com.haps.app.ui.components.HapsIcon
import com.haps.app.ui.components.HapsIconKind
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
                .drawBehind {
                    drawCircle(Color.White.copy(alpha = 0.10f), 70.dp.toPx(), Offset(size.width * 0.10f, -8f))
                    drawCircle(Color.White.copy(alpha = 0.07f), 52.dp.toPx(), Offset(size.width * 0.38f, size.height + 12f))
                }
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
            WideCard(HapsIconKind.TIMER, "تایمر در حال اجراست", s.title, "باز کن") { onOpenTimer() }
        } else if (next != null) {
            WideCard(
                HapsIconKind.TIMER, "کار بعدی",
                "${next.title} · ${formatMinutes(next.startMinute)}", "شروع",
            ) {
                vm.startTimer(next.id, next.title, next.category, (next.endMinute - next.startMinute).coerceAtLeast(1))
                onOpenTimer()
            }
        }

        Text("خدمات هاپس", style = MaterialTheme.typography.titleLarge, color = c.tx)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ServiceTile(Modifier.weight(1f), HapsIconKind.PLAN, "برنامه‌ریز روزانه", "خط زمان ۲۴ ساعته", true, Color(0xFF1E8E47)) { onOpenPlanner(0) }
            ServiceTile(Modifier.weight(1f), HapsIconKind.PLAN, "تقویم ماه و سال", "نمای کلی پیشرفت", true, Color(0xFF1CB0F6)) { onOpenPlanner(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ServiceTile(Modifier.weight(1f), HapsIconKind.TIMER, "تایمر تمرکز", "از روی هر کار شروع کن", true, Color(0xFFE8A400)) { onOpenPlanner(0) }
            ServiceTile(Modifier.weight(1f), HapsIconKind.COACH, "مربی هوشمند", "آفلاین و شخصی · به‌زودی", false, Color(0xFF8B5CF6)) {}
        }
        ServiceTile(Modifier.fillMaxWidth(), HapsIconKind.STATS, "آمار و بینش", "ببین وقتت کجا می‌رود", true, Color(0xFFFF6B4A)) { onOpenStats() }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun WideCard(icon: HapsIconKind, label: String, title: String, action: String, onClick: () -> Unit) {
    val c = Clay.c
    Row(
        Modifier.fillMaxWidth().clay(20.dp, 5.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBubble(icon, true, c.ac)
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
private fun ServiceTile(modifier: Modifier, icon: HapsIconKind, title: String, sub: String, enabled: Boolean, accent: Color, onClick: () -> Unit) {
    val c = Clay.c
    Column(
        modifier.alpha(if (enabled) 1f else 0.6f).clay(20.dp, 5.dp).clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBubble(icon, enabled, accent)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = c.sub)
        }
    }
}

@Composable
private fun IconBubble(icon: HapsIconKind, on: Boolean, accent: Color) {
    val c = Clay.c
    Box(Modifier.size(44.dp).background(accent.copy(alpha = if (on) 0.16f else 0.10f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        HapsIcon(icon, accent, iconSize = 24.dp)
    }
}
