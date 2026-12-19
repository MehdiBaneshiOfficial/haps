package com.haps.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.haps.app.R
import com.haps.app.guard.Brain
import com.haps.app.ui.components.ToolIcon
import com.haps.app.guard.FocusLock
import com.haps.app.guard.GuardActivity
import com.haps.app.guard.GuardStatus
import com.haps.app.guard.MentorActivity
import com.haps.app.guard.PhoneControlActivity
import com.haps.app.guard.Routines
import com.haps.app.guard.Sleep
import com.haps.app.guard.BlockedSites
import com.haps.app.guard.StudyActivity
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa

private fun Context.open(cls: Class<*>, section: String? = null) =
    startActivity(Intent(this, cls).apply { if (section != null) putExtra("section", section) })

/** دکمه‌ی همبرگری روی هدر سبز؛ با لمس، برگه‌ی «ابزارهای تمرکز» از پایین باز می‌شود. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeMenu() {
    val c = Clay.c
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Box(
        Modifier.size(48.dp).padding(4.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.18f))
            .semantics { contentDescription = "منوی ابزارهای تمرکز" }
            .clickable(role = Role.Button) { open = true },
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.End) {
            Box(Modifier.width(20.dp).height(2.5.dp).clip(CircleShape).background(Color.White))
            Box(Modifier.width(14.dp).height(2.5.dp).clip(CircleShape).background(Color.White))
            Box(Modifier.width(20.dp).height(2.5.dp).clip(CircleShape).background(Color.White))
        }
    }
    if (!open) return

    // وضعیت هر ابزار، هنگام باز شدن خوانده می‌شود
    val on = GuardStatus.on(ctx)
    val perms = GuardStatus.granted(ctx)
    val locked = FocusLock.active(ctx)
    val score = Regex("(\\d+) از").find(Brain.score(ctx))?.groupValues?.get(1)?.toIntOrNull()
    val routines = Routines.all(ctx)
    val sleep = Sleep.tonight(ctx)
    val sites = BlockedSites.custom(ctx).size
    fun go(cls: Class<*>, section: String? = null) { open = false; ctx.open(cls, section) }

    ModalBottomSheet(onDismissRequest = { open = false }, containerColor = c.bg) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Phoenix(PhoenixMood.FOCUSED, Modifier.size(54.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("ابزارهای تمرکز", style = MaterialTheme.typography.titleLarge, color = c.tx)
                    Text("همه‌شان همین‌جا، با وضعیت زنده", style = MaterialTheme.typography.labelMedium, color = c.sub)
                }
            }
            // کارت اصلی: نگهبان
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (on) c.ac else c.tint2).clickable { go(GuardActivity::class.java, "guard") }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolIcon(R.drawable.ic_tool_shield, if (on) Color.White else c.ac, Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("نگهبان تمرکز", style = MaterialTheme.typography.titleMedium, color = if (on) Color.White else c.tx)
                    Text(
                        if (on) "روشن و مراقب است" else if (FocusLock.ready(ctx)) "خاموش · یک لمس تا روشن شدن" else "برای شروع، مجوزها را بده",
                        style = MaterialTheme.typography.labelMedium, color = if (on) Color.White.copy(alpha = 0.9f) else c.sub,
                    )
                }
                Text(
                    if (on) "روشن" else "خاموش", style = MaterialTheme.typography.labelLarge, color = if (on) c.ac else c.sub,
                    modifier = Modifier.clip(CircleShape).background(if (on) Color.White else c.bg).padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().clay(20.dp, 4.dp).clip(RoundedCornerShape(20.dp))
                    .clickable { go(PhoneControlActivity::class.java) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ToolIcon(R.drawable.ic_tool_phone, c.ac, Modifier.size(25.dp))
                Column(Modifier.weight(1f)) {
                    Text("مدیریت گوشی", color = c.tx, style = MaterialTheme.typography.titleMedium)
                    Text("نمودار مصرف، محدودیت‌ها و ورود درسی", color = c.sub, style = MaterialTheme.typography.labelMedium)
                }
                Text("←", color = c.ac)
            }

            @Composable
            fun Tile(icon: Int, title: String, sub: String, hot: Boolean = false, modifier: Modifier, onClick: () -> Unit) {
                Column(
                    modifier.clay(20.dp, 4.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(if (hot) c.ac else c.tint2), contentAlignment = Alignment.Center) {
                        ToolIcon(icon, c.ac, Modifier.size(23.dp))
                    }
                    Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx, maxLines = 1)
                    Text(sub, style = MaterialTheme.typography.labelMedium, color = if (hot) c.ac else c.sub, maxLines = 2)
                }
            }
            val tiles = listOf(
                listOf(
                    Triple(R.drawable.ic_tool_mentor, "استاد هاپس", score?.let { "امتیاز تمرکز امروز ${it.fa()}" } ?: "کارنامه و کار مهم امروز") to { go(MentorActivity::class.java) },
                    Triple(R.drawable.ic_tool_study, "حالت مطالعه", if (locked) "قفل فعال است" else "با مدت دلخواه") to { go(StudyActivity::class.java) },
                ),
                listOf(
                    Triple(R.drawable.ic_tool_routines, "روتین‌ها", if (routines.isEmpty()) "هنوز نساخته‌ای" else "${routines.size.fa()} روتین فعال") to { go(GuardActivity::class.java, "routines") },
                    Triple(R.drawable.ic_tool_sleep, "خواب", sleep?.let { "خاموشی ${Sleep.text(it).let(String::trim)}".replace(Regex("\\d")) { m -> ('۰' + m.value.toInt()).toString() } } ?: "برنامه خاموش است") to { go(GuardActivity::class.java, "sleep") },
                ),
                listOf(
                    Triple(R.drawable.ic_tool_sites, "سایت‌های ممنوعه", if (sites == 0) "فهرست خودت خالی است" else "${sites.fa()} سایت بسته") to { go(GuardActivity::class.java, "sites") },
                    Triple(R.drawable.ic_tool_permissions, "مجوزها", "${perms.fa()} از ${3.fa()} داده شده") to { go(GuardActivity::class.java, "permissions") },
                ),
            )
            tiles.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEachIndexed { i, (t, action) ->
                        val hot = (r == 0 && i == 1 && locked) || (r == 2 && i == 1 && !FocusLock.ready(ctx))
                        Tile(t.first, t.second, t.third, hot, Modifier.weight(1f), action)
                    }
                }
            }
        }
    }
}

/**
 * نوار میان‌بر زیر هدر: وضعیت زنده‌ی ابزارها، بدون انتظار برای رفتن به منو.
 * نگهبانِ خاموش با یک لمس روشن می‌شود؛ روتین بعدی و قفل مطالعه هم همین‌جا دیده می‌شوند.
 */
@Composable
fun FocusDock() {
    val c = Clay.c
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val on = remember(tick) { GuardStatus.on(ctx) }
    val locked = remember(tick) { FocusLock.active(ctx) }
    val routine = remember(tick) {
        val nowMin = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        Routines.all(ctx).sortedBy { it.start }.let { l -> l.firstOrNull { it.start >= nowMin } ?: l.firstOrNull() }
    }
    // سرویسی که قبلاً روشن بوده (بعد از ریستارت گوشی یا بسته شدن برنامه) دوباره بالا می‌آید
    LaunchedEffect(tick) { GuardStatus.sync(ctx) }

    @Composable
    fun Pill(text: String, active: Boolean, onClick: () -> Unit) {
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = if (active) Color.White else c.tx, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (active) c.ac else c.tint).clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (on) Pill("🛡️ نگهبان روشن", true) { ctx.open(GuardActivity::class.java, "guard") }
        else Pill("🛡️ نگهبان خاموش · روشن کن", false) {
            if (GuardStatus.turnOn(ctx)) tick++ else ctx.open(GuardActivity::class.java, "permissions")
        }
        Pill(if (locked) "🔒 قفل مطالعه فعال" else "📚 قفل مطالعه", locked) { ctx.open(StudyActivity::class.java) }
        Pill(if (routine == null) "تنظیم روتین‌ها" else "🗓️ ${routine.name} · ${Sleep.text(routine.start).replace(Regex("\\d")) { ('۰' + it.value.toInt()).toString() }}", false) {
            ctx.open(GuardActivity::class.java, "routines")
        }
    }
}
