package com.haps.app.guard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.Ring
import com.haps.app.ui.components.clay
import com.haps.app.ui.components.clayAccent
import com.haps.app.ui.theme.Clay
import com.haps.app.ui.theme.HapsTheme
import com.haps.app.util.toPersianDigits
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin

/** حالت مطالعه: گوشی فقط ساعت، زمان باقی‌مانده، ماشین‌حساب و تلفن است. */
class StudyActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val prefs by lazy { getSharedPreferences("guard", MODE_PRIVATE) }
    private val until = mutableLongStateOf(0L)
    private val finished = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        until.longValue = prefs.getLong("studyUntil", 0)
        setContent {
            val palette by vm.palette.collectAsStateWithLifecycle()
            HapsTheme(darkTheme = true, theme = palette) {
                StudyScreen(
                    prefs = prefs, until = until.longValue, finished = finished.value,
                    onStarted = { until.longValue = prefs.getLong("studyUntil", 0); finished.value = false },
                    onFinished = { Study.end(this); until.longValue = 0; finished.value = true },
                    onEndEarly = { Study.end(this); finish() },
                    onClose = { finish() },
                )
            }
        }
    }

    // صفحه ممکن است از قبل باز باشد و مطالعه‌ی تازه‌ای از بیرون شروع شده باشد
    override fun onResume() {
        super.onResume()
        val u = prefs.getLong("studyUntil", 0)
        if (u > System.currentTimeMillis() && u != until.longValue) { until.longValue = u; finished.value = false }
    }
}

private fun mmss(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60).toPersianDigits()
}

@Composable
private fun StudyScreen(
    prefs: android.content.SharedPreferences, until: Long, finished: Boolean,
    onStarted: () -> Unit, onFinished: () -> Unit, onEndEarly: () -> Unit, onClose: () -> Unit,
) {
    val c = Clay.c
    val ctx = LocalContext.current
    val now by produceState(System.currentTimeMillis(), until) {
        while (true) { value = System.currentTimeMillis(); delay(500) }
    }
    val studying = until > now
    var was by remember { mutableStateOf(false) }
    LaunchedEffect(studying) { if (studying) was = true else if (was) { was = false; onFinished() } }
    BackHandler(enabled = studying) { }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        when {
            studying -> StudyRunning(ctx, until, prefs.getLong("studyStart", until), now, onEndEarly)
            finished -> Celebration(onClose)
            else -> Choose(ctx, onStarted, onClose)
        }
    }
}

@Composable
private fun Choose(ctx: Context, onStarted: () -> Unit, onClose: () -> Unit) {
    val c = Clay.c
    var minutes by remember { mutableStateOf(FocusLock.lastMinutes(ctx).coerceIn(5, 180)) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Phoenix(PhoenixMood.READING, Modifier.size(130.dp))
        Spacer(Modifier.height(12.dp))
        Text("چقدر می‌خواهی مطالعه کنی؟", style = MaterialTheme.typography.headlineSmall, color = c.tx, textAlign = TextAlign.Center)
        Text("تا پایان زمان، فقط ساعت و ماشین‌حساب دم‌دستت است.", style = MaterialTheme.typography.bodyMedium, color = c.sub, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth().clay(24.dp, 4.dp).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(minutes.toString().toPersianDigits(), fontSize = 64.sp, fontWeight = FontWeight.Bold, color = c.ac)
                Spacer(Modifier.width(8.dp))
                Text("دقیقه", style = MaterialTheme.typography.titleMedium, color = c.sub)
            }
            if (minutes >= 60) Text(
                "${(minutes / 60).toString().toPersianDigits()} ساعت" + if (minutes % 60 > 0) " و ${(minutes % 60).toString().toPersianDigits()} دقیقه" else "",
                style = MaterialTheme.typography.labelMedium, color = c.sub,
            )
            androidx.compose.material3.Slider(
                value = minutes.toFloat(), onValueChange = { minutes = ((it / 5).toInt() * 5).coerceIn(5, 180) },
                valueRange = 5f..180f, steps = 34,
                colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = c.ac, activeTrackColor = c.ac, inactiveTrackColor = c.tint2),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 25, 45, 60, 90).forEach { m ->
                    val sel = m == minutes
                    Text(
                        m.toString().toPersianDigits(), style = MaterialTheme.typography.labelLarge, color = if (sel) Color.White else c.tx,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) c.ac else c.tint).clickable { minutes = m }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier.fillMaxWidth().height(58.dp).clayAccent(20.dp, 4.dp).clip(RoundedCornerShape(20.dp)).clickable {
                if (!FocusLock.enable(ctx, minutes, byTimer = false)) {
                    Toast.makeText(ctx, "اول مجوزهای نگهبان را بده", Toast.LENGTH_LONG).show()
                    ctx.startActivity(Intent(ctx, GuardActivity::class.java).putExtra("section", "permissions"))
                } else onStarted()
            },
            contentAlignment = Alignment.Center,
        ) { Text("شروع مطالعه", style = MaterialTheme.typography.titleMedium, color = Color.White) }
        TextButton(onClick = onClose) { Text("بعداً", color = c.sub) }
    }
}

@Composable
private fun StudyRunning(ctx: Context, until: Long, start: Long, now: Long, onEndEarly: () -> Unit) {
    val c = Clay.c
    val total = (until - start).coerceAtLeast(1)
    val left = until - now
    val clock = remember(now / 1000 / 20) { LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute).toPersianDigits() } }
    var calc by remember { mutableStateOf(false) }
    var confirmEnd by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(clock, fontSize = 76.sp, fontWeight = FontWeight.Bold, color = c.tx)
        Text("زمان مطالعه", style = MaterialTheme.typography.labelLarge, color = c.sub)
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth(0.78f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Ring((left.toFloat() / total).coerceIn(0f, 1f), Modifier.fillMaxSize(), stroke = 14.dp, color = c.ac, track = c.tint)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(mmss(left), fontSize = 54.sp, fontWeight = FontWeight.Bold, color = c.tx)
                Text("باقی مانده", style = MaterialTheme.typography.labelLarge, color = c.sub)
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StudyButton("🧮 ماشین‌حساب", Modifier.weight(1f)) { calc = true }
            StudyButton("📞 تماس", Modifier.weight(1f)) { ctx.startActivity(Intent(Intent.ACTION_DIAL)) }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "پایان زودتر", style = MaterialTheme.typography.labelLarge, color = c.sub,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { confirmEnd = true }.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
    if (calc) Dialog(onDismissRequest = { calc = false }) { Calculator() }
    if (confirmEnd) AlertDialog(
        onDismissRequest = { confirmEnd = false }, containerColor = c.bg,
        text = { Text("واقعاً می‌خواهی نصفه رهایش کنی؟", color = c.tx, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton(onClick = { confirmEnd = false }) { Text("ادامه می‌دهم", color = c.ac) } },
        dismissButton = { TextButton(onClick = onEndEarly) { Text("تمامش کن", color = c.sub) } },
    )
}

@Composable
private fun StudyButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    val c = Clay.c
    Box(
        modifier.height(54.dp).clay(18.dp, 4.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleSmall, color = c.tx) }
}

@Composable
private fun Calculator() {
    val c = Clay.c
    var screen by remember { mutableStateOf("0") }
    var total by remember { mutableStateOf(0.0) }
    var op by remember { mutableStateOf('+') }
    var num by remember { mutableStateOf("") }
    fun press(k: Char) {
        if (k.isDigit() || k == '.') { num += k; screen = num; return }
        if (k == 'C') { total = 0.0; op = '+'; num = ""; screen = "0"; return }
        num.toDoubleOrNull()?.let {
            total = when (op) { '+' -> total + it; '−' -> total - it; '×' -> total * it; '÷' -> total / it; else -> it }
        }
        num = ""; op = k
        screen = total.toString().removeSuffix(".0")
    }
    Column(Modifier.fillMaxWidth().clay(24.dp, 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tint).padding(16.dp), contentAlignment = Alignment.CenterEnd) {
            Text(screen, fontSize = 36.sp, fontWeight = FontWeight.Bold, color = c.tx, maxLines = 1)
        }
        listOf("789÷", "456×", "123−", "C0.+", "=").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { k ->
                    val isOp = !k.isDigit() && k != '.'
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (isOp) c.ac else c.tint2).clickable { press(k) },
                        contentAlignment = Alignment.Center,
                    ) { Text(k.toString(), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (isOp) Color.White else c.tx) }
                }
            }
        }
    }
}

@Composable
private fun Celebration(onClose: () -> Unit) {
    val c = Clay.c
    val view = LocalView.current
    val pop = remember { Animatable(0.3f) }
    LaunchedEffect(Unit) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    val t = rememberInfiniteTransition(label = "confetti")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val colors = listOf(c.ac, c.gold, Color.White, c.tint2)
    Canvas(Modifier.fillMaxSize()) {
        for (i in 0 until 36) {
            val seed = i * 12.9898f
            val x = (sin(seed) * 0.5f + 0.5f) * size.width
            val speed = 0.6f + (cos(seed * 1.7f) * 0.5f + 0.5f) * 0.8f
            val y = (((p * speed) + i / 36f) % 1f) * (size.height + 40.dp.toPx()) - 20.dp.toPx()
            val sway = sin((p * 6.28f * 2) + i) * 14.dp.toPx()
            drawCircle(colors[i % colors.size].copy(alpha = 0.85f), (3 + i % 4).dp.toPx(), Offset(x + sway, y))
        }
    }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Phoenix(PhoenixMood.HAPPY, Modifier.size(220.dp).scale(pop.value))
        Spacer(Modifier.height(20.dp))
        Text("آفرین! تمامش کردی 🌱", style = MaterialTheme.typography.headlineSmall, color = c.tx, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text("این حس خوب را خودت ساختی.", style = MaterialTheme.typography.bodyLarge, color = c.sub, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier.fillMaxWidth().height(54.dp).clayAccent(18.dp, 4.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { Text("ادامه", style = MaterialTheme.typography.titleSmall, color = Color.White) }
    }
}
