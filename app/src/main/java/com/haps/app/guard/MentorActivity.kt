package com.haps.app.guard

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.HapsApp
import com.haps.app.domain.UserProfile
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.SpeechBubble
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.ui.theme.HapsTheme
import com.haps.app.ui.theme.isDark
import com.haps.app.util.toPersianDigits

/** صفحه‌ی مستقل استاد هاپس: ققنوس، کارنامه، امتیاز و مهم‌ترین کار امروز */
class MentorActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode by vm.themeMode.collectAsStateWithLifecycle()
            val palette by vm.palette.collectAsStateWithLifecycle()
            HapsTheme(darkTheme = isDark(mode), theme = palette) { MentorScreen(onBack = { finish() }) }
        }
    }
}

@Composable
private fun MentorScreen(onBack: () -> Unit) {
    val c = Clay.c
    val ctx: Context = LocalContext.current
    var goal by remember { mutableStateOf(Brain.goal(ctx)) }
    var draft by remember { mutableStateOf(goal) }
    var editing by remember { mutableStateOf(goal.isBlank()) }
    val report = remember { Mentor.report(ctx) }
    val scoreText = remember(goal) { Brain.score(ctx) }
    val total = remember(scoreText) { Regex("(\\d+) از").find(scoreText)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
    val parts = remember(scoreText) { scoreText.lines().getOrNull(1).orEmpty() }
    val level = remember(scoreText) { Regex("\\((.+)\\)").find(scoreText)?.groupValues?.get(1).orEmpty() }
    val paragraphs = remember(report) { report.split("\n").filter { it.isNotBlank() } }
    val mood = when { total >= 85 -> PhoenixMood.HAPPY; total >= 65 -> PhoenixMood.FOCUSED; else -> PhoenixMood.THINKING }

    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState())) {
        // هدر: ققنوس و جمله‌ی اول استاد
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
                .background(c.ac)
                .drawBehind {
                    drawCircle(Color.White.copy(alpha = 0.10f), 120.dp.toPx(), Offset(size.width * 0.05f, 0f))
                    drawCircle(Color.White.copy(alpha = 0.07f), 90.dp.toPx(), Offset(size.width * 0.95f, size.height))
                }
                .statusBarsPadding().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.22f)).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) { Text("›", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(12.dp))
                Text("استاد هاپس", style = MaterialTheme.typography.titleLarge, color = Color.White)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Phoenix(mood, Modifier.size(128.dp))
                Spacer(Modifier.width(8.dp))
                SpeechBubble(paragraphs.firstOrNull() ?: "سلام!", Modifier.weight(1f))
            }
        }

        Column(Modifier.padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // امتیاز
            Row(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                    Ring(total / 100f, Modifier.size(96.dp), stroke = 10.dp, color = c.ac, track = c.tint)
                    Text(total.toString().toPersianDigits(), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.tx)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("امتیاز تمرکز امروز", style = MaterialTheme.typography.titleMedium, color = c.tx)
                    if (level.isNotEmpty()) Text(level, style = MaterialTheme.typography.titleSmall, color = c.ac)
                    Text(parts.toPersianDigits(), style = MaterialTheme.typography.labelMedium, color = c.sub)
                }
            }

            // مهم‌ترین کار امروز
            Column(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("🎯 مهم‌ترین کار امروز", style = MaterialTheme.typography.titleMedium, color = c.tx)
                if (editing) {
                    OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth(), placeholder = { Text("اگر امروز فقط یک کار بکنی، آن چیست؟") }, singleLine = true)
                    Box(
                        Modifier.fillMaxWidth().height(50.dp).clayAccent(16.dp, 4.dp).clip(RoundedCornerShape(16.dp)).clickable {
                            Brain.setGoal(ctx, draft); goal = Brain.goal(ctx); draft = goal; editing = goal.isBlank()
                        },
                        contentAlignment = Alignment.Center,
                    ) { Text("قبول", style = MaterialTheme.typography.titleSmall, color = Color.White) }
                } else {
                    Text(goal, style = MaterialTheme.typography.titleLarge, color = c.tx)
                    Text(
                        "تغییر", style = MaterialTheme.typography.labelLarge, color = c.ac,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.tint2).clickable { editing = true }.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }

            // شناختِ استاد از کاربر (فقط روی خود گوشی)
            val profile by produceState<UserProfile?>(null) {
                val app = ctx.applicationContext as HapsApp
                val today = LocalDate.now()
                val data = app.repository.observeRange(today.minusDays(UserProfile.WINDOW.toLong()), today).first()
                value = UserProfile.build(data.activities, data.entries, today.toEpochDay())
            }
            profile?.let { p ->
                Column(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("🧠 شناختِ من از تو: ${p.knowledge}٪".toPersianDigits(), style = MaterialTheme.typography.titleMedium, color = c.tx)
                    p.facts().ifEmpty { listOf("هنوز دارم می‌شناسمت. چند روز برنامه بچین و مطالعه و خوابت رو ثبت کن.") }.forEach {
                        Text(it.toPersianDigits(), style = MaterialTheme.typography.bodyLarge, color = c.tx)
                    }
                }
            }

            StudyGoalCard()

            RoutineSuggestionCards()

            // کارنامه
            Column(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("📋 کارنامه", style = MaterialTheme.typography.titleMedium, color = c.tx)
                paragraphs.drop(1).ifEmpty { paragraphs }.forEach {
                    Text(it.toPersianDigits(), style = MaterialTheme.typography.bodyLarge, color = c.tx)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
