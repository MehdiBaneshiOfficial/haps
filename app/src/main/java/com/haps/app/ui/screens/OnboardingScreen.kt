package com.haps.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import com.haps.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.data.ActivityCategory
import com.haps.app.online.OnlineManager
import com.haps.app.ui.components.HapsButton
import com.haps.app.ui.components.HapsIcon
import com.haps.app.ui.components.HapsIconKind
import com.haps.app.ui.components.HapsInput
import com.haps.app.ui.components.OnPastel
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.SpeechBubble
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.components.color
import com.haps.app.ui.components.pastel
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa
import com.haps.app.util.toPersianDigits
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val PAGES = 8
private const val AUTH_PAGE = 6
private const val THEME_PAGE = 7
private const val LAST = THEME_PAGE

private class Slide(val title: String, val body: String)

private val SLIDES = listOf(
    Slide("روزت رو با هاپس بچین", "با تقویم شمسی برای مطالعه، کار، ورزش و استراحت برنامه بریز. برنامه‌ریزی و ثبت زمان آفلاین هم کار می‌کنن."),
    Slide("برای هر کار وقت مشخص کن", "توی جدول روزت بلوک بساز، با کشیدن جابه‌جاش کن و برای کارهای ثابت تکرار هفتگی بذار."),
    Slide("زمان واقعی مطالعه‌ات رو ثبت کن", "تایمر رو از صفحهٔ اصلی یا از داخل یک فعالیت شروع کن. زمان ثبت‌شده توی آمار و پیشرفت لیگ حساب می‌شه."),
    Slide("ببین برنامه‌ات چطور پیش رفت", "زمان برنامه‌ریزی‌شده رو با زمانی که واقعاً برای مطالعه و بقیهٔ فعالیت‌ها گذاشتی مقایسه کن."),
    Slide("لیگ بعدی چقدر فاصله داره؟", "نشان لیگت از میانگین مطالعهٔ هفت روز اخیر میاد. روی نقشهٔ صعود، حدنصاب هر لیگ و فاصله تا مرحلهٔ بعد رو ببین."),
    Slide("با بقیه درس بخون", "در چالش‌های گروهی مثل مطالعه و سحرخیزی شرکت کن. برای حضور در چالش‌ها و دیدن جدول آنلاین، وارد حسابت شو."),
    Slide("ورود به حساب هاپس", "حسابت رو از ربات تلگرام بساز و با شماره و رمز وارد شو. می‌تونی بدون حساب هم برنامه‌ریزی رو شروع کنی."),
)

/**
 * First-run intro: illustrated feature tour followed by account and theme setup.
 * [onFinish] gets true when the person just signed in (the app then opens the Challenges tab).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(vm: com.haps.app.ui.MainViewModel, startPage: Int = 0, firstRun: Boolean = true, onFinish: (openChallenges: Boolean) -> Unit) {
    val c = Clay.c
    val pager = rememberPagerState(initialPage = startPage.coerceIn(0, AUTH_PAGE)) { PAGES }
    val scope = rememberCoroutineScope()
    val loggedIn by OnlineManager.loggedIn.collectAsStateWithLifecycle()
    var signedIn by rememberSaveable { mutableStateOf(false) }
    // After sign-in: first run continues to the theme step; reopened from Challenges it just closes.
    LaunchedEffect(loggedIn, pager.settledPage) {
        if (loggedIn && pager.settledPage == AUTH_PAGE) {
            signedIn = true
            if (firstRun) pager.animateScrollToPage(THEME_PAGE) else onFinish(true)
        }
    }
    val toTheme: () -> Unit = { if (firstRun) scope.launch { pager.animateScrollToPage(THEME_PAGE) } else onFinish(false) }
    LaunchedEffect(Unit) { OnlineManager.loadBotUrl() }
    BackHandler(enabled = firstRun && pager.currentPage in 1 until THEME_PAGE) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }

    val tints = listOf(c.ac, ActivityCategory.STUDY.color(), ActivityCategory.WORK.color(), ActivityCategory.PERSONAL.color(), c.gold, ActivityCategory.REST.color(), c.ac, c.gold)
    val blob by animateColorAsState(tints[pager.currentPage].copy(alpha = if (c.dark) 0.20f else 0.16f), tween(500), label = "blob")

    Box(Modifier.fillMaxSize().background(c.bg)) {
        // soft colour wash behind the art; it changes with the slide
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            drawCircle(blob, radius = size.width * 0.9f, center = Offset(size.width / 2f, size.height * 0.2f))
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("هاپس", style = MaterialTheme.typography.titleMedium, color = c.ac, modifier = Modifier.weight(1f))
                if (pager.currentPage < AUTH_PAGE) {
                    Text(
                        "رد کردن", style = MaterialTheme.typography.labelLarge, color = c.sub,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { scope.launch { pager.animateScrollToPage(AUTH_PAGE) } }.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            // The theme step is reached only by signing in or skipping, never by swiping.
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = firstRun && pager.currentPage < AUTH_PAGE) { page ->
                var entered by remember { mutableStateOf(false) }
                LaunchedEffect(pager.currentPage == page) { entered = pager.currentPage == page }
                val reveal by animateFloatAsState(
                    if (entered) 1f else 0f,
                    tween(1200, easing = FastOutSlowInEasing), label = "reveal",
                )
                val fade = Modifier.graphicsLayer {
                    val off = abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                    alpha = 1f - off * 0.85f
                    scaleX = 1f - off * 0.12f; scaleY = 1f - off * 0.12f
                }
                when {
                    page == THEME_PAGE -> ThemePickPage(vm, reveal, fade)
                    page == AUTH_PAGE -> AuthPage(reveal, fade, onSkip = toTheme)
                    else -> SlidePage(page, reveal, fade)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (firstRun && pager.currentPage < THEME_PAGE) Dots(pager.currentPage, Modifier.weight(1f)) else Box(Modifier.weight(1f))
                if (pager.currentPage == THEME_PAGE) {
                    HapsButton("همین قشنگه", Modifier.width(150.dp)) { onFinish(signedIn) }
                } else if (pager.currentPage < AUTH_PAGE) {
                    HapsButton(
                        if (pager.currentPage == AUTH_PAGE - 1) "شروع" else "بعدی", Modifier.width(140.dp),
                    ) { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
                }
            }
        }
    }
}

@Composable
private fun Dots(current: Int, modifier: Modifier = Modifier) {
    val c = Clay.c
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(AUTH_PAGE + 1) { i ->
            val w by animateDpAsState(if (i == current) 24.dp else 8.dp, label = "dot")
            Box(Modifier.size(width = w, height = 8.dp).clip(CircleShape).background(if (i == current) c.ac else c.line))
        }
    }
}

// ───────────────────────── Slides ─────────────────────────

@Composable
private fun SlidePage(page: Int, reveal: Float, fade: Modifier) {
    val c = Clay.c
    Column(
        Modifier.fillMaxSize().then(fade).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(308.dp).clip(RoundedCornerShape(32.dp))
            .background(Brush.verticalGradient(listOf(c.tint, c.bg)))
            .graphicsLayer {
                translationY = 18.dp.toPx() * (1f - reveal)
                alpha = reveal
                scaleX = .94f + .06f * reveal
                scaleY = scaleX
            }, contentAlignment = Alignment.Center) {
            when (page) {
                0 -> DayRingArt(reveal)
                1 -> PlannerArt(reveal)
                2 -> TimerArt(reveal)
                3 -> StatsArt(reveal)
                4 -> LeaguePreviewArt(reveal)
                else -> ChallengeArt(reveal)
            }
        }
        Text(SLIDES[page].title, Modifier.padding(top = 20.dp), style = MaterialTheme.typography.headlineSmall, color = c.tx, textAlign = TextAlign.Center)
        Text(
            SLIDES[page].body, style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp, bottom = 12.dp),
        )
    }
}

@Composable
private fun LeaguePreviewArt(reveal: Float) {
    val ink = Color(0xFF121D34)
    val gold = Color(0xFFFFCF85)
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF354D76), ink))),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            for (step in 0..22) {
                val t = step / 22f
                val point = Offset(size.width * (.2f + .6f * t),
                    size.height * (.76f - .51f * t + .075f * kotlin.math.sin(t * 6.28f)))
                if (t <= reveal) drawCircle(gold.copy(alpha = .2f), 8.dp.toPx(), point)
                drawCircle(if (t <= reveal) gold else Color(0xFF657693), 2.dp.toPx(), point)
            }
        }
        Image(painterResource(R.drawable.league_badge_ember), null,
            Modifier.align(Alignment.BottomStart).padding(24.dp).size(66.dp))
        Image(painterResource(R.drawable.league_badge_flame), null,
            Modifier.size(138.dp).graphicsLayer {
                scaleX = .65f + .35f * reveal
                scaleY = scaleX
                translationY = 26.dp.toPx() * (1f - reveal)
            })
        Image(painterResource(R.drawable.league_badge_wing), null,
            Modifier.align(Alignment.TopEnd).padding(24.dp).size(66.dp))
    }
}

@Composable
private fun bob(periodMs: Int = 1700): Float {
    val t = rememberInfiniteTransition(label = "bob")
    val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(periodMs, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    return v
}

@Composable
private fun FloatChip(kind: HapsIconKind, bg: Color, reveal: Float, phase: Int, modifier: Modifier = Modifier) {
    val b = bob(1500 + phase * 250)
    Box(
        modifier.size(54.dp).graphicsLayer { alpha = reveal; translationY = (b - 0.5f) * 14.dp.toPx(); scaleX = 0.6f + 0.4f * reveal; scaleY = 0.6f + 0.4f * reveal }
            .clay(18.dp, 4.dp, fill = bg, lip = Color.Black.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) { HapsIcon(kind, OnPastel, iconSize = 28.dp) }
}

/** Slide 1: a 24 h ring that fills with a typical day while the phoenix waves. */
@Composable
private fun DayRingArt(reveal: Float) {
    val c = Clay.c
    val segs = remember {
        listOf(
            7 to ActivityCategory.SLEEP, 3 to ActivityCategory.STUDY, 4 to ActivityCategory.WORK, 1 to ActivityCategory.REST,
            1 to ActivityCategory.EXERCISE, 2 to ActivityCategory.PERSONAL, 2 to ActivityCategory.STUDY, 1 to ActivityCategory.REST,
            3 to ActivityCategory.OTHER,
        )
    }
    Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(246.dp)) {
            val sw = 28.dp.toPx()
            val rect = Size(size.width - sw, size.height - sw)
            drawArc(c.tint, 0f, 360f, false, Offset(sw / 2, sw / 2), rect, style = Stroke(sw))
            var start = -90f
            var budget = 360f * reveal
            for ((hours, cat) in segs) {
                val full = hours * 15f
                val shown = minOf(full, budget)
                if (shown > 2.5f) drawArc(cat.color(), start + 1.2f, shown - 2.4f, false, Offset(sw / 2, sw / 2), rect, style = Stroke(sw, cap = StrokeCap.Butt))
                budget -= full; start += full
            }
        }
        Phoenix(PhoenixMood.HAPPY, Modifier.size(132.dp))
        FloatChip(HapsIconKind.STUDY, ActivityCategory.STUDY.pastel(), reveal, 0, Modifier.align(Alignment.TopStart).offset(x = 6.dp, y = 14.dp))
        FloatChip(HapsIconKind.EXERCISE, ActivityCategory.EXERCISE.pastel(), reveal, 1, Modifier.align(Alignment.CenterEnd).offset(x = (-2).dp, y = (-40).dp))
        FloatChip(HapsIconKind.SLEEP, ActivityCategory.SLEEP.pastel(), reveal, 2, Modifier.align(Alignment.BottomStart).offset(x = 10.dp, y = (-18).dp))
    }
}

@Composable
private fun CheckDot(size: androidx.compose.ui.unit.Dp = 24.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(Clay.c.ac), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 0.5f)) {
            val w = this.size.width
            val st = 2.4.dp.toPx()
            drawLine(Color.White, Offset(w * 0.08f, w * 0.55f), Offset(w * 0.38f, w * 0.85f), st, StrokeCap.Round)
            drawLine(Color.White, Offset(w * 0.38f, w * 0.85f), Offset(w * 0.95f, w * 0.18f), st, StrokeCap.Round)
        }
    }
}

private class Slot(val time: String, val title: String, val cat: ActivityCategory, val done: Boolean)

/** Slide 2: a mini timeline whose blocks slide in one after another. */
@Composable
private fun PlannerArt(reveal: Float) {
    val c = Clay.c
    val slots = remember {
        listOf(
            Slot("۰۶:۰۰", "ورزش صبحگاهی", ActivityCategory.EXERCISE, true),
            Slot("۰۸:۰۰", "مطالعه‌ی ریاضی", ActivityCategory.STUDY, true),
            Slot("۱۱:۰۰", "کار پروژه", ActivityCategory.WORK, false),
            Slot("۱۴:۰۰", "استراحت", ActivityCategory.REST, false),
        )
    }
    Box(Modifier.size(width = 310.dp, height = 320.dp), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.padding(top = 6.dp).width(292.dp).clay(26.dp, 5.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            slots.forEachIndexed { i, s ->
                val p = (reveal * (slots.size + 1) - i).coerceIn(0f, 1f)
                Row(
                    Modifier.graphicsLayer { alpha = p; translationY = (1f - p) * 26.dp.toPx() },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(s.time, style = MaterialTheme.typography.labelMedium, color = c.sub, modifier = Modifier.width(42.dp))
                    Row(
                        Modifier.weight(1f).height(54.dp).clay(15.dp, 4.dp, fill = s.cat.pastel(), lip = s.cat.color()).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HapsIcon(s.cat.iconKindForArt(), OnPastel, iconSize = 20.dp)
                        Text(s.title, style = MaterialTheme.typography.titleSmall, color = OnPastel, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1)
                        if (s.done) CheckDot()
                    }
                }
            }
        }
        Phoenix(PhoenixMood.FOCUSED, Modifier.align(Alignment.BottomEnd).size(104.dp).offset(x = (-6).dp, y = 4.dp))
    }
}

private fun ActivityCategory.iconKindForArt(): HapsIconKind = when (this) {
    ActivityCategory.EXERCISE -> HapsIconKind.EXERCISE
    ActivityCategory.STUDY -> HapsIconKind.STUDY
    ActivityCategory.WORK -> HapsIconKind.WORK
    ActivityCategory.REST -> HapsIconKind.REST
    ActivityCategory.SLEEP -> HapsIconKind.SLEEP
    ActivityCategory.PERSONAL -> HapsIconKind.PERSONAL
    ActivityCategory.OTHER -> HapsIconKind.OTHER
}

/** Slide 3: a ring timer that counts down while the phoenix reads next to it. */
@Composable
private fun TimerArt(reveal: Float) {
    val c = Clay.c
    val secs = (1500 - 1080 * reveal).toInt()
    Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(228.dp), contentAlignment = Alignment.Center) {
            Ring(0.72f * reveal, Modifier.fillMaxSize(), stroke = 18.dp, color = ActivityCategory.STUDY.color(), track = c.tint)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%02d:%02d".format(secs / 60, secs % 60).toPersianDigits(), style = MaterialTheme.typography.displaySmall, color = c.tx)
                Row(
                    Modifier.padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(ActivityCategory.STUDY.pastel()).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HapsIcon(HapsIconKind.STUDY, OnPastel, iconSize = 16.dp)
                    Text("مطالعه‌ی ریاضی", style = MaterialTheme.typography.labelMedium, color = OnPastel)
                }
            }
        }
        Phoenix(PhoenixMood.READING, Modifier.align(Alignment.BottomEnd).size(110.dp).offset(x = 4.dp, y = 8.dp))
        FloatChip(HapsIconKind.TIMER, ActivityCategory.PERSONAL.pastel(), reveal, 1, Modifier.align(Alignment.TopStart).offset(x = 8.dp, y = 10.dp))
    }
}

/** Slide 4: planned (wide, pale) vs real (narrow, solid) bars for a week. */
@Composable
private fun StatsArt(reveal: Float) {
    val c = Clay.c
    val days = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")
    val plan = listOf(0.70f, 0.80f, 0.60f, 0.90f, 0.70f, 0.50f, 0.80f)
    val real = listOf(0.55f, 0.85f, 0.40f, 0.95f, 0.65f, 0.30f, 0.75f)
    val study = ActivityCategory.STUDY.color()
    Box(Modifier.size(width = 310.dp, height = 320.dp), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.padding(top = 10.dp).width(292.dp).clay(26.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Legend(c.tint2, "برنامه"); Legend(study, "واقعی")
            }
            Row(Modifier.fillMaxWidth().height(170.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                days.forEachIndexed { i, d ->
                    val p = (reveal * (days.size + 2) - i).coerceIn(0f, 1f)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(width = 28.dp, height = 140.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.size(width = 28.dp, height = (140 * plan[i]).dp).clip(RoundedCornerShape(10.dp)).background(c.tint2))
                            Box(Modifier.size(width = 16.dp, height = (140 * real[i] * p).dp).clip(RoundedCornerShape(8.dp)).background(if (i == 3) c.ac else study))
                        }
                        Text(d, style = MaterialTheme.typography.labelMedium, color = c.sub)
                    }
                }
            }
        }
        Phoenix(PhoenixMood.THINKING, Modifier.align(Alignment.BottomStart).size(92.dp).offset(x = 6.dp, y = 6.dp))
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Clay.c.sub)
    }
}

/** Slide 5: a tilted challenge card whose check-in button flips to "done", with confetti. */
@Composable
private fun ChallengeArt(reveal: Float) {
    val c = Clay.c
    val done = reveal > 0.72f
    val gold = ActivityCategory.PERSONAL.color()
    val confetti = remember {
        listOf(
            Triple(0.10f, ActivityCategory.STUDY, 0.00f), Triple(0.22f, ActivityCategory.PERSONAL, 0.10f), Triple(0.34f, ActivityCategory.EXERCISE, 0.04f),
            Triple(0.47f, ActivityCategory.WORK, 0.14f), Triple(0.60f, ActivityCategory.REST, 0.02f), Triple(0.72f, ActivityCategory.PERSONAL, 0.12f),
            Triple(0.84f, ActivityCategory.STUDY, 0.06f), Triple(0.92f, ActivityCategory.EXERCISE, 0.16f),
        )
    }
    Box(Modifier.size(width = 310.dp, height = 330.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(250.dp).height(170.dp).offset(y = 26.dp).graphicsLayer { rotationZ = 5f }
                .clay(24.dp, 4.dp, fill = c.tint),
        )
        Column(
            Modifier.width(270.dp).offset(y = 6.dp).graphicsLayer { rotationZ = -3f }.clay(24.dp, 5.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(ActivityCategory.PERSONAL.pastel()), contentAlignment = Alignment.Center) {
                    HapsIcon(HapsIconKind.SUN, OnPastel, iconSize = 26.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text("سحرخیزی ۳۰ روزه", style = MaterialTheme.typography.titleSmall, color = c.tx)
                    Text("حاضری بین ۰۴:۳۰ تا ۰۷:۳۰", style = MaterialTheme.typography.labelMedium, color = c.sub)
                }
            }
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.tint)) {
                Box(Modifier.fillMaxWidth(0.12f + 0.38f * reveal).height(10.dp).clip(RoundedCornerShape(5.dp)).background(gold))
            }
            Box(
                Modifier.fillMaxWidth().height(46.dp).then(if (done) Modifier.clayAccent(14.dp, 3.dp) else Modifier.clay(14.dp, 3.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (done) "امروز ثبت شد ✓" else "ثبت حاضری", style = MaterialTheme.typography.labelLarge, color = if (done) Color.White else c.tx)
            }
        }
        // medal pops in
        Box(
            Modifier.align(Alignment.TopEnd).offset(x = (-14).dp, y = (-2).dp).size(60.dp)
                .graphicsLayer { val s = (reveal * 1.8f - 0.2f).coerceIn(0f, 1f); scaleX = s; scaleY = s; rotationZ = 10f }
                .clip(CircleShape).background(gold),
            contentAlignment = Alignment.Center,
        ) { HapsIcon(HapsIconKind.CHALLENGE, Color.White, iconSize = 32.dp) }
        Phoenix(PhoenixMood.HAPPY, Modifier.align(Alignment.BottomStart).size(96.dp).offset(x = 0.dp, y = 8.dp))
        // confetti
        Canvas(Modifier.fillMaxSize()) {
            confetti.forEachIndexed { i, (x, cat, delay) ->
                val t = ((reveal - 0.45f - delay) * 2.2f).coerceIn(0f, 1f)
                if (t > 0f && t < 1f) {
                    val cx = size.width * x + (if (i % 2 == 0) 1 else -1) * 14.dp.toPx() * t
                    val cy = size.height * 0.05f + size.height * 0.75f * t
                    drawRoundRect(cat.color().copy(alpha = 1f - t), Offset(cx, cy), Size(9.dp.toPx(), 14.dp.toPx()), CornerRadius(3.dp.toPx()))
                }
            }
        }
    }
}

// ───────────────────────── Last page: sign up / sign in ─────────────────────────

@Composable
private fun AuthPage(reveal: Float, fade: Modifier, onSkip: () -> Unit) {
    val c = Clay.c
    val botUrl by OnlineManager.botUrl.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var signIn by rememberSaveable { mutableStateOf(false) }
    var openedBot by remember { mutableStateOf(false) }
    var copyNote by remember { mutableStateOf<String?>(null) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var phone by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val handle = "@" + botUrl.substringAfterLast('/').ifBlank { "TheHapsbot" }

    // Back from Telegram → show the sign-in form
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, openedBot) {
        var wasStopped = false
        val obs = LifecycleEventObserver { _, e ->
            if (!openedBot) return@LifecycleEventObserver
            if (e == Lifecycle.Event.ON_STOP) wasStopped = true
            if (e == Lifecycle.Event.ON_RESUME && wasStopped) { signIn = true; openedBot = false }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    fun submit() {
        if (busy || phone.isBlank() || pass.isEmpty()) return
        busy = true
        scope.launch { error = OnlineManager.login(phone, pass); busy = false }
    }

    Column(
        Modifier.fillMaxSize().then(fade).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Phoenix(PhoenixMood.HAPPY, Modifier.size(120.dp).graphicsLayer { scaleX = 0.7f + 0.3f * reveal; scaleY = 0.7f + 0.3f * reveal })
            SpeechBubble("چالش‌ها منتظرتن!", Modifier.graphicsLayer { alpha = reveal })
        }
        Text(SLIDES.last().title, style = MaterialTheme.typography.headlineSmall, color = c.tx, textAlign = TextAlign.Center)
        Text(SLIDES.last().body, style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center)

        // two-way switch
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tint).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(false to "ثبت‌نام جدید", true to "وارد می‌شوم").forEach { (mode, label) ->
                val on = signIn == mode
                Box(
                    Modifier.weight(1f).height(42.dp)
                        .then(if (on) Modifier.clayAccent(13.dp, 3.dp) else Modifier)
                        .clip(RoundedCornerShape(13.dp)).clickable { signIn = mode; error = null },
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.sub) }
            }
        }

        if (!signIn) {
            Column(Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("ثبت‌نام فقط یک بار و داخل تلگرام انجام می‌شود:", style = MaterialTheme.typography.titleSmall, color = c.tx)
                Step(1, "دکمه‌ی پایین را بزن تا ربات هاپس در تلگرام باز شود.")
                Step(2, "در ربات دکمه‌ی Start (شروع) را بزن.")
                Step(3, "ربات اسم، شماره‌ی موبایل و یک رمز دلخواه از تو می‌پرسد؛ جواب بده تا حسابت ساخته شود.")
                Step(4, "به هاپس برگرد، «وارد می‌شوم» را بزن و همان شماره و رمز را وارد کن.")
                HapsButton("باز کردن ربات در تلگرام") {
                    val target = botUrl.ifBlank { "https://t.me/" + handle.removePrefix("@") }
                    val ok = runCatching { uri.openUri("tg://resolve?domain=" + handle.removePrefix("@")) }.isSuccess ||
                        runCatching { uri.openUri(target) }.isSuccess
                    if (ok) openedBot = true
                    else copyNote = "تلگرام باز نشد؛ آیدی را کپی کن و در جستجوی تلگرام بزن."
                }
                // Fallback when the button can't open Telegram: copy the bot's id and search it manually.
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tint)
                        .clickable {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(handle))
                            copyNote = "آیدی کپی شد. تلگرام را باز کن، در جستجو بچسبان و ربات را باز کن."
                        }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("دکمه کار نکرد؟ آیدی ربات را کپی کن", style = MaterialTheme.typography.labelMedium, color = c.sub)
                        Text(handle, style = MaterialTheme.typography.titleSmall, color = c.tx)
                    }
                    Text("کپی", style = MaterialTheme.typography.labelLarge, color = c.ac)
                }
                Text(
                    copyNote ?: "وقتی از تلگرام برگردی، خودم تو را به بخش ورود می‌برم.",
                    style = MaterialTheme.typography.bodySmall, color = if (copyNote != null) c.ac else c.sub,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Column(Modifier.fillMaxWidth().clay(22.dp, 5.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HapsInput(phone, { phone = it; error = null }, "شماره موبایل (۰۹…)", KeyboardType.Phone, ImeAction.Next)
                HapsInput(pass, { pass = it; error = null }, "رمز", KeyboardType.Password, ImeAction.Done, transform = PasswordVisualTransformation(), onDone = { submit() })
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.danger) }
                HapsButton(if (busy) "در حال ورود…" else "ورود", enabled = !busy && phone.isNotBlank() && pass.isNotEmpty()) { submit() }
                Text(
                    "هنوز حساب نداری؟ ثبت‌نام در تلگرام",
                    style = MaterialTheme.typography.labelLarge, color = c.ac, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { signIn = false }.padding(vertical = 6.dp),
                )
            }
        }

        Text(
            "فعلاً بدون حساب ادامه می‌دهم", style = MaterialTheme.typography.labelLarge, color = c.sub,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onSkip).padding(horizontal = 14.dp, vertical = 10.dp),
        )
        Text(
            "بقیه‌ی اپ بدون حساب هم کامل کار می‌کند؛ حساب فقط برای چالش‌هاست.",
            style = MaterialTheme.typography.bodySmall, color = c.sub, textAlign = TextAlign.Center,
        )
        Box(Modifier.height(8.dp))
    }
}

@Composable
private fun Step(n: Int, text: String) {
    val c = Clay.c
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(c.tint2), contentAlignment = Alignment.Center) {
            Text(n.fa(), style = MaterialTheme.typography.labelLarge, color = c.ac)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.tx, modifier = Modifier.weight(1f))
    }
}
