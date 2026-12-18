package com.haps.app.guard

import androidx.compose.foundation.layout.padding
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haps.app.HapsApp
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.DailyPlanAdvisor
import com.haps.app.domain.DayPlanLearner
import com.haps.app.domain.StatsEngine
import com.haps.app.domain.SubjectStats
import com.haps.app.domain.TaskSpec
import com.haps.app.domain.UserProfile
import com.haps.app.ui.theme.Clay
import com.haps.app.util.toPersianDigits
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * مرحله‌ی ۶: پیشنهاد برنامه‌ی روزانه. چیزی بدون تأیید کاربر اضافه یا جابه‌جا نمی‌شود؛
 * کاربر پیشنهاد را می‌بیند، حذف و تغییر می‌دهد و بعد تأیید می‌کند. همه‌ی داده‌ها و تصمیم‌ها روی خود گوشی.
 */
object DayPlanOffers {
    private fun prefs(c: Context) = c.getSharedPreferences("day_plan", Context.MODE_PRIVATE)

    /** امروزِ استاد (تا ۴ صبح هنوز دیروز است) */
    fun currentDay(c: Context): Long = DailyGoal.day().toEpochDay()

    /** آیا امروز تصمیم گرفته شده؟ */
    fun decided(c: Context): Boolean {
        val day = currentDay(c)
        return prefs(c).getLong("decided_day", -1) == day && prefs(c).getLong("replan_day", -1) != day
    }

    /**
     * پنجره فقط وقتی باز می‌شود که پنجره‌ی صبحِ هدف (MorningGoalDialog) کارش تمام شده باشد:
     * اول هدف، بعد برنامه؛ دو پنجره‌ی مزاحم پشت هم نمی‌افتند.
     */
    fun shouldAsk(c: Context): Boolean =
        StudyGoal.enabled(c) && !DailyGoal.shouldAsk(c) &&
            (!decided(c) || prefs(c).getLong("replan_day", -1) == currentDay(c))

    fun dismiss(c: Context) {
        val day = currentDay(c)
        prefs(c).edit().putLong("decided_day", day).putLong("replan_day", -1).apply()
    }

    /** عصرِ روزی که کاربر عقب افتاد، تیک بعدی این را صدا می‌زند تا بقیه‌ی روز دوباره چیده شود */
    fun requestReplan(c: Context) = prefs(c).edit().putLong("replan_day", currentDay(c)).apply()

    /** پیشنهاد امروز را از داده‌های واقعی کاربر می‌سازد؛ چیزی ذخیره نمی‌کند. */
    suspend fun load(c: Context): DailyPlanAdvisor.Proposal {
        val app = c.applicationContext as HapsApp
        val repo = app.repository
        // قبل از ساعت ۴ صبح «امروز» تمام نشده؛ پیشنهادِ تازه‌ای ساخته نمی‌شود
        val nowMinute = LocalTime.now().let { it.hour * 60 + it.minute }
        if (nowMinute < 4 * 60 || nowMinute >= 23 * 60) return DailyPlanAdvisor.Proposal(emptyList(), emptyList(), 0, 0)

        val today = DailyGoal.day()
        val day = today.toEpochDay()
        repo.materialize(today, today.plusDays(7))
        val data = repo.observeRange(today.minusDays(UserProfile.WINDOW.toLong()), today).first()
        val profile = UserProfile.build(data.activities, data.entries, day)
        val spans = StatsEngine.spans(data.activities, data.entries)

        val todays = data.activities.filter { it.dateEpochDay == day }
        val plannedStudy = todays.filter { it.category == ActivityCategory.STUDY && it.status != ActivityStatus.SKIPPED }
            .sumOf { it.endMinute - it.startMinute }
        val busy = todays.filter { it.status != ActivityStatus.SKIPPED }.map { it.startMinute to it.endMinute }
        val goal = DailyGoal.current(c)

        // عقب‌افتاده‌ها: پارت‌های درسیِ PENDING یا SKIPPED روزهای قبل (روتین‌ها و سری‌ها را جابه‌جا نمی‌کنیم)
        val backlog = data.activities
            .filter {
                it.dateEpochDay < day && it.category == ActivityCategory.STUDY && it.status != ActivityStatus.COMPLETED &&
                    it.taskType != "routine" && it.ruleId == null
            }
            .sortedBy { it.dateEpochDay }
            .map {
                DailyPlanAdvisor.PartSpec(
                    title = it.title, subject = it.subject, minutes = (it.endMinute - it.startMinute).coerceIn(15, 120),
                    activityId = it.id, backlogDay = it.dateEpochDay, taskType = it.taskType,
                    why = if (day - it.dateEpochDay <= 1L) "عقب‌افتاده از دیروز" else "عقب‌افتاده از ${day - it.dateEpochDay} روز پیش",
                )
            }

        // پارت‌های جدید: درس‌های کم‌خوانده‌شده اول؛ طول از تاریخچه‌ی خود کاربر (RecommendationEngine)
        val subjects = repo.observeSubjects().first().filter { backlog.none { b -> b.subject == it.id } }
        val rows = SubjectStats.rows(
            data.activities.filter { it.dateEpochDay in (day - 14) until day }, data.entries, day - 14, day - 1,
        )
        val neglected = SubjectStats.neglected(rows, subjects.map { it.id }).toSet()
        val learned = DayPlanLearner.learn(records(c), DailyPlanAdvisor.MAX_NEW_PER_DAY)
        val newParts = subjects.map { s ->
            val est = repo.recommend(
                TaskSpec(category = ActivityCategory.STUDY, subject = s.id, taskType = "lesson", plannedMinutes = 45),
            )
            DailyPlanAdvisor.PartSpec(
                title = s.name, subject = s.id, minutes = est.minutes.coerceIn(25, 90) / 5 * 5,
                why = if (s.id in neglected) "این روزها کمتر می‌خونی‌ش" else "",
            )
        }

        return DailyPlanAdvisor.plan(
            nowMinute = nowMinute,
            goalMinutes = goal,
            plannedStudyToday = plannedStudy,
            wakeMinute = profile.wakeMinute,
            bedMinute = Sleep.tonight(c) ?: profile.bedMinute,
            bestPart = profile.bestPart,
            busy = busy,
            newParts = newParts,
            backlog = backlog,
            preferredStarts = learned.preferredStarts,
            maxNew = learned.maxNew,
        )
    }

    /**
     * تأیید کاربر: پارت‌های نگه‌داشته‌شده به امروز اضافه یا منتقل می‌شوند و برای یادگیریِ آخرِ شب ثبت می‌شوند.
     * [shown] همه‌ی پارت‌هایی که پیشنهاد شد، [kept] آنهایی که کاربر نگه داشت (با ساعتِ احتمالاً تغییرکرده).
     */
    suspend fun accept(c: Context, shown: List<DailyPlanAdvisor.Placed>, kept: List<DailyPlanAdvisor.Placed>) {
        val app = c.applicationContext as HapsApp
        val repo = app.repository
        val day = currentDay(c)
        val lines = mutableListOf<String>()
        for (p in shown) {
            val final = kept.firstOrNull { it.spec.activityId == p.spec.activityId && it.spec.subject == p.spec.subject }
            if (final == null) {
                // کاربر این پارت را از پیشنهاد حذف کرد
                lines += line(day, p.spec.subject, p.start, 0L)
                continue
            }
            val id = if (final.spec.activityId != 0L) {
                val a = repo.getActivity(final.spec.activityId) ?: continue
                repo.saveActivity(
                    a.copy(dateEpochDay = day, startMinute = final.start, endMinute = final.end, status = ActivityStatus.PENDING),
                )
                a.id
            } else {
                repo.addActivity(
                    ActivityEntity(
                        title = final.spec.title, dateEpochDay = day, startMinute = final.start, endMinute = final.end,
                        category = ActivityCategory.STUDY, status = ActivityStatus.PENDING,
                        subject = final.spec.subject, taskType = final.spec.taskType,
                    ),
                )
            }
            lines += line(day, final.spec.subject, final.start, id)
        }
        prefs(c).edit()
            .putString("log", (prefs(c).getString("log", "").orEmpty().lines().filter { it.isNotBlank() } + lines)
                .takeLast(100).joinToString("\n"))
            .putLong("decided_day", day).putLong("replan_day", -1)
            .apply()
    }

    /**
     * آخر شب (بعد از ۴ صبح): سرنوشت پارت‌های پذیرفته‌شده‌ی روزهای تمام‌شده از دیتابیس خوانده
     * و به سوابق یادگیری اضافه می‌شود. هیچ API خارجی‌ای در کار نیست.
     */
    suspend fun settle(app: HapsApp) {
        val today = DailyGoal.day().toEpochDay()
        val p = prefs(app)
        val last = p.getLong("settled", -1)
        val until = today - 1
        if (last >= until) return

        val repo = app.repository
        val logs = p.getString("log", "").orEmpty().lines().filter { it.isNotBlank() }
        val out = p.getString("records", "").orEmpty().lines().filter { it.isNotBlank() }.toMutableList()
        val keptLogs = mutableListOf<String>()
        for (line in logs) {
            val f = line.split('|')
            if (f.size < 4) continue
            val day = f[0].toLongOrNull() ?: continue
            if (day > until) { keptLogs += line; continue }
            val subject = f[1]
            val start = f[2].toIntOrNull() ?: continue
            val id = f[3].toLongOrNull() ?: continue
            if (id == 0L) {
                out += "$day|$subject|$start|0|0|${DayPlanLearner.REJECTED}"
                continue
            }
            val a = repo.getActivity(id)
            val outcome = when {
                a == null -> DayPlanLearner.DELETED
                a.status == ActivityStatus.COMPLETED -> DayPlanLearner.DONE
                else -> DayPlanLearner.LEFT
            }
            // جابه‌جایی بعد از پذیرش: فاصله‌ی ساعت فعلی از ساعتی که تأیید شد (دو طرف نیمه‌شب درست بماند)
            val delta = a?.let { ((it.startMinute - start + 720) % 1440) - 720 } ?: 0
            out += "$day|$subject|$start|1|$delta|$outcome"
        }
        p.edit()
            .putString("log", keptLogs.joinToString("\n"))
            .putString("records", out.takeLast(200).joinToString("\n"))
            .putLong("settled", until)
            .apply()
    }

    /** سوابق یادگیری (قدیمی‌تر اول) */
    fun records(c: Context): List<DayPlanLearner.Record> =
        prefs(c).getString("records", "").orEmpty().lines().mapNotNull {
            val f = it.split('|')
            if (f.size < 6) return@mapNotNull null
            runCatching {
                DayPlanLearner.Record(f[0].toLong(), f[1], f[2].toInt(), f[3] == "1", f[4].toInt(), f[5].toInt())
            }.getOrNull()
        }

    private fun line(day: Long, subject: String?, start: Int, id: Long) =
        "$day|${subject ?: "-"}|$start|$id"
}

/** وضعیت یک پارت در پنجره‌ی تأیید: نگه‌داشته/حذف‌شده و ساعتِ قابل تغییر */
private data class Draft(val placed: DailyPlanAdvisor.Placed, val start: Int, val kept: Boolean)

/** پنجره‌ی پیشنهاد برنامه‌ی روزانه؛ فقط با تأیید کاربر چیزی چیده می‌شود. */
@Composable
fun DayPlanCard(goalHandled: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var proposal by remember { mutableStateOf<DailyPlanAdvisor.Proposal?>(null) }
    var drafts by remember { mutableStateOf(emptyList<Draft>()) }
    var resumes by remember { mutableIntStateOf(0) }
    // وقتی کاربر هدف صبح را انتخاب کرد، بلافاصله نوبت برنامه‌ی روزانه است
    val goalChange by DailyGoal.changed.collectAsState()
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
    LaunchedEffect(resumes, goalChange, goalHandled) {
        if (proposal == null && DayPlanOffers.shouldAsk(ctx)) {
            val p = DayPlanOffers.load(ctx)
            if (p.parts.isEmpty()) {
                // چیزی برای پیشنهاد نیست؛ کاربر نباید پنجره‌ی خالی ببیند
                DayPlanOffers.dismiss(ctx)
            } else {
                drafts = p.parts.map { Draft(it, it.start, true) }
                proposal = p
            }
        }
    }
    val p = proposal ?: return
    val c = Clay.c

    fun close() {
        DayPlanOffers.dismiss(ctx)
        proposal = null
    }

    var open by remember { mutableStateOf(false) }
    androidx.compose.material3.Surface(
        color = c.bg, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text("یه پیشنهاد برای برنامهٔ امروز دارم", color = c.tx)
            Row {
                TextButton(onClick = { open = true }) { Text("دیدن پیشنهاد") }
                TextButton(onClick = { close() }) { Text("بعداً") }
            }
        }
    }
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("برنامهٔ پیشنهادی امروز") },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "هدفت برای امروز ${p.goalMinutes} دقیقه‌ست. ${p.alreadyPlannedMinutes} دقیقه از قبل توی برنامه‌ست و این پیشنهاد ${p.placedMinutes} دقیقه اضافه می‌کنه.".toPersianDigits(),
                    style = MaterialTheme.typography.bodyMedium, color = c.sub,
                )
                drafts.forEachIndexed { i, d ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row {
                            Text(
                                (if (d.placed.spec.backlogDay != null) "⏮ " else "📘 ") + d.placed.spec.title,
                                style = MaterialTheme.typography.titleSmall, color = if (d.kept) c.tx else c.sub,
                            )
                        }
                        if (d.placed.spec.why.isNotEmpty())
                            Text(d.placed.spec.why.toPersianDigits(), style = MaterialTheme.typography.bodySmall, color = c.sub)
                        if (d.kept) Row {
                            TextButton({ drafts = drafts.toMutableList().also { it[i] = d.copy(start = (d.start - 30).coerceAtLeast(0)) } }) { Text("زودتر", color = c.ac) }
                            TextButton({}) { Text(Sleep.text(d.start).toPersianDigits(), color = c.tx) }
                            TextButton({ drafts = drafts.toMutableList().also { it[i] = d.copy(start = (d.start + 30).coerceAtMost(1440 - (d.placed.end - d.start))) } }) { Text("دیرتر", color = c.ac) }
                            TextButton({ drafts = drafts.toMutableList().also { it[i] = d.copy(kept = false) } }) { Text("حذف", color = c.sub) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                val kept = drafts.filter { it.kept }.map { it.placed.copy(start = it.start, end = it.start + (it.placed.end - it.placed.start)) }
                scope.launch {
                    DayPlanOffers.accept(ctx, p.parts, kept)
                    proposal = null
                }
            }) { Text("✓ بچین", color = c.ac) }
        },
        dismissButton = { TextButton({ close() }) { Text("بعداً", color = c.sub) } },
    )
}
