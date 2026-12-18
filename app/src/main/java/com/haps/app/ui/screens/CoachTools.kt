package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.mutableIntStateOf
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.CoachTone
import com.haps.app.domain.RecoveryPlan
import com.haps.app.domain.RecoveryReason
import com.haps.app.domain.RecoverySlot
import com.haps.app.domain.RecallGrade
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.components.Phoenix
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.RescueSuggestion
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import com.haps.app.util.formatMinutes
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
private fun ToolCard(title: String, what: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val c = Clay.c
    Column(Modifier.fillMaxWidth().clay(20.dp, 3.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = c.tx)
        Text(what, style = MaterialTheme.typography.labelMedium, color = c.sub)
        content()
    }
}

@Composable
private fun ToolButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Clay.c
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else c.sub,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (enabled) c.ac else c.tint)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CoachTools(vm: MainViewModel, onOpenTimer: () -> Unit, overdue: Int = 0) {
    val c = Clay.c
    var open by remember { mutableStateOf(false) }
    val recoveryRequested by vm.recoveryRequested.collectAsStateWithLifecycle()
    LaunchedEffect(recoveryRequested) { if (recoveryRequested) open = true }

    // ورودی روی صفحه‌ی اصلی: می‌گوید این ابزار چیست و اگر لازم بود چرا الان به کار می‌آید
    Row(
        Modifier.fillMaxWidth().clay(20.dp, 3.dp).clip(RoundedCornerShape(20.dp)).clickable { open = true }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("🧭", style = MaterialTheme.typography.titleLarge)
        Column(Modifier.weight(1f)) {
            Text("ابزارهای چیدن برنامه", style = MaterialTheme.typography.titleSmall, color = c.tx)
            Text(
                if (overdue > 0) "${overdue.fa()} پارت امروزت عقب افتاده. بزن تا مرتبش کنیم."
                else "مرتب‌کردن پارت‌های عقب‌افتاده، شروع سریع و گزارش هفته",
                style = MaterialTheme.typography.labelMedium, color = if (overdue > 0) c.ac else c.sub,
            )
        }
        Text("‹", style = MaterialTheme.typography.titleLarge, color = c.sub)
    }
    if (!open) return

    val scope = rememberCoroutineScope()
    val memory by vm.coachMemory.state.collectAsStateWithLifecycle()
    val weekly by vm.coachWeekly.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val day = now.toLocalDate().toEpochDay()
    var rescue by remember { mutableStateOf<RescueSuggestion?>(null) }
    var noRescue by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf<RecoveryPlan?>(null) }
    var selectedMoves by remember { mutableStateOf(setOf<Long>()) }
    var recoveryBusy by remember { mutableStateOf(false) }
    var recoveryMessage by remember { mutableStateOf<String?>(null) }
    val canUndo by vm.canUndoRecovery.collectAsStateWithLifecycle()
    var reviewMessage by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    fun loadRecovery() {
        if (recoveryBusy) return
        recoveryBusy = true
        recoveryMessage = null
        recovery = null
        scope.launch {
            try {
                val preview = vm.previewRecovery()
                recovery = preview
                selectedMoves = preview.moves.map { it.original.id }.toSet()
                if (preview.moves.isEmpty() && preview.unplaced.isEmpty()) {
                    recoveryMessage = "همه‌چیز سر جاشه؛ پارت عقب‌افتاده‌ای برای امروز ندارم."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                recoveryMessage = "بررسی انجام نشد. دوباره امتحان کن."
            } finally {
                recoveryBusy = false
            }
        }
    }

    LaunchedEffect(recoveryRequested) {
        if (recoveryRequested) {
            vm.recoveryRequested.value = false
            loadRecovery()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!recoveryBusy) open = false }, containerColor = c.bg,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 16.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Phoenix(PhoenixMood.REPLAN, Modifier.size(54.dp), animate = false)
                Column {
                    Text("ابزارهای چیدن برنامه", style = MaterialTheme.typography.titleLarge, color = c.tx)
                    Text("کارهایی که استاد می‌تونه برای برنامه‌ی تو انجام بده", style = MaterialTheme.typography.labelMedium, color = c.sub)
                }
            }

            ToolCard("۱. مرتب‌کردن برنامه‌ی امروز",
                "پارت‌هایی که ساعتشان گذشته و انجام نشده را در ساعت‌های خالی بعدی می‌چینم. قبل از اعمال، خودت می‌بینی و انتخاب می‌کنی.") {
                if (recovery == null) ToolButton("بررسی کن", enabled = !recoveryBusy, onClick = ::loadRecovery)
                recoveryMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.tx) }
                recovery?.let { preview ->
                    preview.moves.forEach { move ->
                        val id = move.original.id
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.tint)
                                .clickable(enabled = !recoveryBusy) { selectedMoves = if (id in selectedMoves) selectedMoves - id else selectedMoves + id }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = id in selectedMoves, enabled = !recoveryBusy, onCheckedChange = {
                                selectedMoves = if (it) selectedMoves + id else selectedMoves - id
                            })
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(move.original.title, style = MaterialTheme.typography.titleSmall, color = c.tx)
                                Text("${recoveryTime(RecoverySlot.of(move.original))}\n← ${recoveryTime(move.slot)}",
                                    style = MaterialTheme.typography.labelMedium, color = c.sub)
                                Text(
                                    when (move.reason) {
                                        RecoveryReason.REVIEW -> "مرور عقب‌افتاده اول بیاید."
                                        RecoveryReason.EXAM_PRACTICE -> "آزمون نزدیک است؛ تست عقب‌افتاده اول بیاید."
                                        RecoveryReason.STUDY -> "با همان مدت، به یک ساعت آزاد می‌رود."
                                    },
                                    style = MaterialTheme.typography.labelSmall, color = c.ac,
                                )
                            }
                        }
                    }
                    preview.unplaced.forEach {
                        Text("«${it.title}» وقت آزاد کافی پیدا نکرد و سر جایش می‌ماند.", style = MaterialTheme.typography.labelMedium, color = c.sub)
                    }
                    if (preview.moves.isNotEmpty()) ToolButton(
                        "اعمال ${selectedMoves.size.fa()} تغییر", enabled = selectedMoves.isNotEmpty() && !recoveryBusy,
                    ) {
                        recoveryBusy = true
                        vm.applyRecovery(preview.moves.filter { it.original.id in selectedMoves }) { saved ->
                            recoveryBusy = false
                            recovery = null
                            recoveryMessage = if (saved) "انجام شد. برنامه‌ات مرتب شد." else "ذخیره نشد. دوباره بررسی کن."
                        }
                    }
                }
                if (canUndo) Text(
                    "↩ برگرداندن آخرین مرتب‌سازی", style = MaterialTheme.typography.labelLarge, color = c.ac,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = !recoveryBusy) {
                        recoveryBusy = true
                        vm.undoRecovery { restored ->
                            recoveryBusy = false
                            recovery = null
                            recoveryMessage = if (restored) "برگردانده شد." else "برگرداندن ممکن نشد؛ شاید یکی از پارت‌ها بعدش تغییر کرده."
                        }
                    }.padding(vertical = 6.dp),
                )
            }

            ToolCard("۲. شروع سریع",
                "حوصله‌ی انتخاب نداری؟ نزدیک‌ترین بازه‌ی خالی را پیدا می‌کنم و تایمر یکی از پارت‌های عقب‌افتاده را راه می‌اندازم.") {
                ToolButton("پیدا کن", enabled = !recoveryBusy) {
                    scope.launch { rescue = vm.rescueSuggestion(); noRescue = rescue == null }
                }
                if (noRescue) Text("الان بازه‌ی خالی مناسبی برای پارت عقب‌افتاده پیدا نشد.", style = MaterialTheme.typography.bodyMedium, color = c.tx)
                rescue?.let { suggestion ->
                    Text("${suggestion.minutes.fa()} دقیقه برای «${suggestion.title}» (تا کار بعدی و قبل از ساعت ۲۲).",
                        style = MaterialTheme.typography.bodyMedium, color = c.tx)
                    ToolButton("شروع تایمر", enabled = !recoveryBusy) {
                        vm.startRescue(suggestion, onTimer = { open = false; onOpenTimer() },
                            onUnavailable = { rescue = null; noRescue = true })
                    }
                }
            }

            ToolCard("۳. گزارش مطالعه", "مقایسه‌ی ۷ روز اخیر با ۷ روز قبلش") {
                val w = weekly
                if (w == null || (w.recent == 0 && w.older == 0)) Text(
                    "هنوز مطالعه‌ای ثبت نشده. با تایمر مطالعه کن تا گزارش ساخته شود.",
                    style = MaterialTheme.typography.bodyMedium, color = c.tx,
                ) else {
                    Text("۷ روز اخیر: ${w.recent.fa()} دقیقه\n۷ روز قبلش: ${w.older.fa()} دقیقه",
                        style = MaterialTheme.typography.bodyMedium, color = c.tx)
                    Text(
                        if (w.slowing) "این هفته کمتر از هفته‌ی قبل خواندی. با یک پارت کوتاه به روال برگرد."
                        else "روالت خوب است؛ ادامه بده.",
                        style = MaterialTheme.typography.labelLarge, color = c.ac,
                    )
                }
            }

            val due = memory.topics.filter { it.recall?.due?.let { d -> d <= day } == true }
            ToolCard("۴. مباحث آماده‌ی مرور",
                "مباحثی که بعد از مطالعه ارزیابی کرده‌ای و الان وقت مرورشان رسیده.") {
                if (due.isEmpty()) Text(
                    "فعلاً مبحثی برای مرور نیست. بعد از ثبت مطالعه، فصل را انتخاب کن و بگو چطور بود تا برایش مرور بچینم.",
                    style = MaterialTheme.typography.bodyMedium, color = c.tx,
                ) else due.take(8).forEach { topic ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(topic.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.tx)
                        ToolButton("بچین توی برنامه") {
                            scope.launch {
                                reviewMessage = try {
                                    vm.scheduleCoachReview(topic)?.let { "«${topic.name}» در برنامه‌ی ${PersianDate.full(it)} گذاشته شد." }
                                        ?: "برای مرور بازه‌ی خالی پیدا نشد."
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    "مرور ذخیره نشد."
                                }
                            }
                        }
                    }
                }
                reviewMessage?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = c.ac) }
            }

            ToolCard("تنظیم لحن استاد", "پیشنهادهای استاد با کدام لحن نوشته شوند؟") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CoachTone.entries.forEach { tone ->
                        val on = memory.tone == tone
                        Text(tone.label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else c.tx,
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.ac else c.tint)
                                .clickable { vm.coachMemory.setTone(tone) }.padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                }
                Text("پاک کردن همه‌ی چیزهایی که استاد یاد گرفته", style = MaterialTheme.typography.labelMedium, color = c.danger,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { confirmClear = true }.padding(vertical = 6.dp))
            }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("حافظه‌ی استاد پاک بشه؟") },
        text = { Text("بازخوردها، لحن انتخابی و سابقه‌ی مرور مباحث پاک می‌شود.") },
        confirmButton = { TextButton(onClick = { vm.coachMemory.clear(); confirmClear = false }) { Text("پاک کن") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("انصراف") } },
    )
}

private fun selectedTopicKey(name: String) = name.trim().replace(Regex("\\s+"), " ")

private fun recoveryTime(slot: RecoverySlot): String =
    "${PersianDate.full(LocalDate.ofEpochDay(slot.day))}، ${formatMinutes(slot.start)} تا ${formatMinutes(slot.end)}"
