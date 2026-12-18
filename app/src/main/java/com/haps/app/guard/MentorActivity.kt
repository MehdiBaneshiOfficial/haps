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
private fun SectionCard(title: String, subtitle: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val c = Clay.c
    Column(Modifier.fillMaxWidth().clay(22.dp, 4.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.tx)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = c.sub)
        }
        content()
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
    val score = remember(goal) { Brain.scoreData(ctx) }
    val paragraphs = remember(report) { report.split("\n").filter { it.isNotBlank() } }
    val mood = when { score == null -> PhoenixMood.THINKING; score.total >= 85 -> PhoenixMood.HAPPY; score.total >= 65 -> PhoenixMood.FOCUSED; else -> PhoenixMood.THINKING }

    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState())) {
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
                Column {
                    Text("استاد هاپس", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text("دستیار شخصی مطالعه‌ات", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Phoenix(mood, Modifier.size(112.dp))
                Spacer(Modifier.width(8.dp))
                SpeechBubble(paragraphs.firstOrNull() ?: "سلام!", Modifier.weight(1f))
            }
        }

        Column(Modifier.padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                "من از برنامه، مطالعه و استفاده‌ات از گوشی یاد می‌گیرم و بهت می‌گم امروز چی‌کار کنی. همه‌چیز فقط روی همین گوشی می‌مونه.",
                style = MaterialTheme.typography.bodyMedium, color = c.sub,
            )

            SectionCard("🎯 کار مهم امروز", "اگر امروز فقط یک کار بکنی، چی باشه؟") {
                if (editing) {
                    com.haps.app.ui.components.HapsInput(draft, { draft = it.take(80) }, "مثلاً: حل ۳۰ تست شیمی", imeAction = androidx.compose.ui.text.input.ImeAction.Done)
                    Box(
                        Modifier.fillMaxWidth().height(50.dp).clayAccent(16.dp, 4.dp).clip(RoundedCornerShape(16.dp)).clickable {
                            Brain.setGoal(ctx, draft); goal = Brain.goal(ctx); draft = goal; editing = goal.isBlank()
                        },
                        contentAlignment = Alignment.Center,
                    ) { Text("ثبت", style = MaterialTheme.typography.titleSmall, color = Color.White) }
                } else {
                    Text(goal, style = MaterialTheme.typography.titleLarge, color = c.tx)
                    Text(
                        "تغییر", style = MaterialTheme.typography.labelLarge, color = c.ac,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.tint2).clickable { editing = true }.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }

            SectionCard("🛡️ امتیاز تمرکز امروز", "از روی رفتارت با اپ‌های حواس‌پرتی که نگهبان زیر نظر دارد") {
                if (score == null) {
                    Text(
                        "هنوز امروز داده‌ای ندارم. وقتی نگهبان روشن باشد و وارد یک اپ زیر نظر شوی، امتیازت اینجا ساخته می‌شود.",
                        style = MaterialTheme.typography.bodyMedium, color = c.tx,
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                            Ring(score.total / 100f, Modifier.size(88.dp), stroke = 10.dp, color = c.ac, track = c.tint)
                            Text(score.total.toString().toPersianDigits(), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = c.tx)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(score.level, style = MaterialTheme.typography.titleSmall, color = c.ac)
                            Text("زمان استفاده: ${score.time} از ۶۰".toPersianDigits(), style = MaterialTheme.typography.labelMedium, color = c.sub)
                            Text("ورودهای ارزشمند: ${score.worth} از ۴۰".toPersianDigits(), style = MaterialTheme.typography.labelMedium, color = c.sub)
                        }
                    }
                    Text("زمان یعنی در سقف روزانه ماندن؛ ورود ارزشمند یعنی بعد از خروج گفته‌ای «ارزشش را داشت».",
                        style = MaterialTheme.typography.labelSmall, color = c.sub)
                }
            }

            val profile by produceState<UserProfile?>(null) {
                val app = ctx.applicationContext as HapsApp
                val today = LocalDate.now()
                val data = app.repository.observeRange(today.minusDays(UserProfile.WINDOW.toLong()), today).first()
                value = UserProfile.build(data.activities, data.entries, today.toEpochDay())
            }
            profile?.let { p ->
                SectionCard("🧠 چی از تو فهمیدم", "از خواب، مطالعه و برنامه‌های چند روز اخیرت") {
                    val facts = p.facts()
                    if (facts.isEmpty()) Text(
                        "هنوز کم می‌شناسمت. چند روز برنامه بچین، با تایمر مطالعه کن و خوابت رو ثبت کن تا بتونم شناختم رو بسازم.",
                        style = MaterialTheme.typography.bodyMedium, color = c.tx,
                    ) else facts.forEach {
                        Text(it.toPersianDigits(), style = MaterialTheme.typography.bodyMedium, color = c.tx)
                    }
                }
            }

            StudyGoalCard()

            RoutineSuggestionCards()

            SectionCard("📋 کارنامه‌ی ۷ روز گذشته", "ورودهای تو به اپ‌های زیر نظر نگهبان") {
                paragraphs.drop(1).ifEmpty { listOf("هنوز ورودی ثبت نشده. نگهبان را از منوی ☰ روشن کن.") }.forEach {
                    Text(it.toPersianDigits(), style = MaterialTheme.typography.bodyMedium, color = c.tx)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
