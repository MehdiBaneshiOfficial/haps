package com.haps.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.CoachTone
import com.haps.app.domain.RecallGrade
import com.haps.app.ui.MainViewModel
import com.haps.app.ui.RescueSuggestion
import com.haps.app.util.PersianDate
import com.haps.app.util.fa
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachTools(vm: MainViewModel, onOpenTimer: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("جلسه با استاد هاپس") }
    if (!open) return

    val scope = rememberCoroutineScope()
    val memory by vm.coachMemory.state.collectAsStateWithLifecycle()
    val weekly by vm.coachWeekly.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val day = now.toLocalDate().toEpochDay()
    var name by remember { mutableStateOf("") }
    var rescue by remember { mutableStateOf<RescueSuggestion?>(null) }
    var noRescue by remember { mutableStateOf(false) }
    var extra by remember { mutableStateOf(30) }
    var scheduling by remember { mutableStateOf(false) }
    var scheduleResult by remember(selectedTopicKey(name)) { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val selectedName = selectedTopicKey(name)
    val topic = memory.topics.firstOrNull { it.name == selectedName }
    val canRecord = selectedName.isNotBlank() && (topic != null || memory.topics.size < 100)

    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("استاد هاپس") },
        text = {
            Column(Modifier.heightIn(max = 490.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("گزارش دو هفتهٔ اخیر")
                weekly?.let {
                    Text("۷ روز گذشته: ${it.recent.fa()} دقیقه مطالعه · ۷ روز قبلش: ${it.older.fa()} دقیقه")
                    it.completion?.let { rate ->
                        Text("تخمین تکمیل پارت‌های تعیین‌تکلیف‌شده: ${(rate * 100).roundToInt().fa()}٪")
                    }
                    it.tomorrow?.let { (title, prediction) ->
                        Text("تخمین تکمیل نخستین پارت فردا، «$title»: ${(prediction * 100).roundToInt().fa()}٪. بر اساس ساعت، مدت و سابقهٔ پارت‌های هفتهٔ اخیر.")
                    }
                    if (it.slowing) Text("زمان مطالعه‌ات این هفته پایین‌تر از روال هفتهٔ قبل بود. برای برگشت به روال می‌تونی با یک پارت کوتاه شروع کنی.")
                    if (it.recent > 0) {
                        Text("سناریوی هفتهٔ بعد با ۵ روز مطالعهٔ اضافه")
                        FlowRow {
                            listOf(15, 30, 45).forEach { minutes ->
                                TextButton(onClick = { extra = minutes }) {
                                    Text((if (extra == minutes) "✓ " else "") + "${minutes.fa()} دقیقه")
                                }
                            }
                        }
                        val estimate = it.recent + extra * 5
                        val low = minOf(it.older, it.recent) + extra * 5
                        val high = maxOf(it.older, it.recent) + extra * 5
                        Text("با تکرار روال هفتهٔ اخیر: ${estimate.fa()} دقیقه. با روال دو هفتهٔ گذشته: ${low.fa()} تا ${high.fa()} دقیقه.")
                    }
                }
                TextButton(onClick = {
                    scope.launch {
                        rescue = vm.rescueSuggestion()
                        noRescue = rescue == null
                    }
                }) { Text("امروزمو نجات بده") }
                if (noRescue) Text("الان برای یک پارت عقب‌افتاده، بازهٔ آزاد قابل‌استفاده پیدا نشد.")
                rescue?.let { suggestion ->
                    Text("پیشنهاد شروع: ${suggestion.minutes.fa()} دقیقه برای «${suggestion.title}». این زمان تا کار بعدی و قبل از ساعت ۲۲ جا می‌شه.")
                    TextButton(onClick = {
                        vm.startRescue(suggestion, onTimer = { open = false; onOpenTimer() },
                            onUnavailable = { rescue = null; noRescue = true })
                    }) { Text("شروع تایمر") }
                }
                Text("لحن پیشنهادها")
                FlowRow {
                    CoachTone.entries.forEach { tone ->
                        TextButton(onClick = { vm.coachMemory.setTone(tone) }) {
                            Text(if (memory.tone == tone) "✓ ${tone.label}" else tone.label)
                        }
                    }
                }
                Text("تسلط و مرور مبحث")
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(80) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), label = { Text("درس و مبحث") },
                )
                val due = memory.topics.filter { it.recall?.due?.let { d -> d <= day } == true }
                if (due.isNotEmpty()) {
                    Text("${due.size.fa()} مبحث آمادهٔ مرور")
                    FlowRow {
                        due.take(8).forEach { item ->
                            TextButton(onClick = { name = item.name }) { Text(item.name) }
                        }
                    }
                }
                val mastery = topic?.mastery
                if (mastery != null && topic.answers >= 3) {
                    Text("تسلط تخمینی: ${(mastery * 100).roundToInt().fa()}٪ از ${topic.answers.fa()} پاسخ ثبت‌شده")
                    if (mastery < 0.55) Text("پیشنهاد استاد: از همین مبحث چند تمرین کوتاه دیگه حل کن.")
                } else Text("برای نمایش تخمین تسلط، دست‌کم ۳ پاسخ از همین مبحث ثبت کن.")
                FlowRow {
                    TextButton(enabled = canRecord, onClick = { vm.coachMemory.answer(name, true) }) { Text("پاسخ درست") }
                    TextButton(enabled = canRecord, onClick = { vm.coachMemory.answer(name, false) }) { Text("پاسخ غلط") }
                }
                if (topic != null && topic.recall != null) {
                    Text("مرور بعدی: ${PersianDate.full(LocalDate.ofEpochDay(topic.recall.due))}")
                    TextButton(enabled = !scheduling, onClick = {
                        scheduling = true
                        scope.launch {
                            try {
                                val scheduled = vm.scheduleCoachReview(topic)
                                scheduleResult = scheduled?.let { "در برنامه: ${PersianDate.full(it)}" }
                                    ?: "برای مرور در بازهٔ پیشنهادی وقت خالی پیدا نشد."
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                scheduleResult = "مرور در برنامه ذخیره نشد."
                            } finally {
                                scheduling = false
                            }
                        }
                    }) { Text("افزودن مرور به برنامه") }
                    scheduleResult?.let { Text(it) }
                }
                Text("یادآوری مبحث در خودآزمایی امروز چطور بود؟")
                FlowRow {
                    RecallGrade.entries.forEach { grade ->
                        TextButton(enabled = canRecord && (topic?.recall?.day ?: Long.MIN_VALUE) < day,
                            onClick = { vm.coachMemory.rate(name, grade, day) }) { Text(grade.label) }
                    }
                }
                Text("تعداد بازخوردهای ثبت‌شده برای مربی: ${memory.experiences.count { it.feedback != null }.fa()}")
                TextButton(onClick = { confirmClear = true }) { Text("پاک کردن حافظهٔ استاد") }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("بستن") } },
    )
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("حافظهٔ استاد پاک بشه؟") },
        text = { Text("بازخوردها، ترجیح لحن و سابقهٔ تسلط و مرور پاک می‌شن.") },
        confirmButton = { TextButton(onClick = { vm.coachMemory.clear(); confirmClear = false }) { Text("پاک کن") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("انصراف") } },
    )
}

private fun selectedTopicKey(name: String) = name.trim().replace(Regex("\\s+"), " ")
