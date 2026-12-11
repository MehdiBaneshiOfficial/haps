package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import com.haps.app.util.toPersianDigits
import java.time.LocalDateTime

/** Everything the coach looks at. Plain data, so the engine is pure and unit-testable. */
data class CoachInput(
    val now: LocalDateTime,
    /** Activities from 13 days ago through tomorrow. */
    val acts: List<ActivityEntity>,
    /** Timer entries over the same days. */
    val entries: List<TimeEntryEntity>,
    /** id -> name, in the user's order. */
    val subjects: List<Pair<String, String>>,
    val exams: List<ExamRecord>,
    val goalMinutes: Int,
    val examDay: Long?,
    val timer: RunningTimer?,
    /** Last night's sleep in minutes, if known. */
    val lastSleepMinutes: Int? = null,
)

data class RunningTimer(val activityId: Long?, val title: String, val category: ActivityCategory, val startMs: Long, val plannedMinutes: Int, val nowMs: Long) {
    val elapsed: Int get() = ((nowMs - startMs) / 60_000).toInt()
}

enum class CoachMood { HAPPY, FOCUSED, THINKING, SLEEPING, READING, SURPRISED }

sealed interface CoachAction {
    val label: String
    data class StartBlock(val activityId: Long, val title: String, val minutes: Int, override val label: String = "▶ شروع کن") : CoachAction
    /** Make a study block today at [start] and start it right away when [startNow]. */
    data class Plan(val subjectId: String, val subjectName: String, val taskType: String?, val start: Int, val minutes: Int, val startNow: Boolean, override val label: String) : CoachAction
    data class StopTimer(override val label: String = "تمومش کن") : CoachAction
    data class OpenStats(override val label: String = "آمار رو ببین") : CoachAction
}

/**
 * One thing the coach wants to say. [key] identifies the observation (dismissing hides it for the day);
 * [why] is the evidence, shown when the user asks "چرا؟".
 */
data class CoachMessage(val key: String, val priority: Int, val mood: CoachMood, val text: String, val why: String, val actions: List<CoachAction> = emptyList())

/**
 * The study coach. Every minute it rereads the plan, the timer, the study log and the exams, and says the most
 * useful thing, in the first person, with the evidence behind it. No network: it is a set of observations ranked
 * by urgency, phrased like a person who has been watching.
 */
object Coach {
    private fun Int.fa() = toString().toPersianDigits()
    private fun clock(m: Int) = "%02d:%02d".format((m / 60) % 24, m % 60).toPersianDigits()
    private fun dur(m: Int) = when {
        m < 60 -> "${m.fa()} دقیقه"
        m % 60 == 0 -> "${(m / 60).fa()} ساعت"
        else -> "${(m / 60).fa()} ساعت و ${(m % 60).fa()} دقیقه"
    }

    fun analyze(i: CoachInput): List<CoachMessage> {
        val out = ArrayList<CoachMessage>()
        val today = i.now.toLocalDate().toEpochDay()
        val nowMin = i.now.hour * 60 + i.now.minute
        val name = i.subjects.toMap()
        val byId = i.acts.associateBy { it.id }
        val todayActs = i.acts.filter { it.dateEpochDay == today }
        val study = { a: ActivityEntity -> a.category == ActivityCategory.STUDY }

        // study minutes per day (timer entries of study blocks, plus done blocks without a timer)
        val linked = i.entries.mapNotNull { it.activityId }.toSet()
        fun studyMin(day: Long): Int =
            i.entries.filter { it.dateEpochDay == day && it.category == ActivityCategory.STUDY }.sumOf { it.minutes } +
                i.acts.filter { it.dateEpochDay == day && study(it) && it.status == ActivityStatus.COMPLETED && it.id !in linked }
                    .sumOf { it.endMinute - it.startMinute }
        val running = i.timer
        val todayMin = studyMin(today) + if (running?.category == ActivityCategory.STUDY) running.elapsed else 0
        val pastDays = (1..13).map { today - it }
        val activeDays = pastDays.filter { studyMin(it) > 0 }
        val avgDay = if (activeDays.isEmpty()) 0 else activeDays.sumOf { studyMin(it) } / activeDays.size

        // the user's strongest study hours over the last two weeks
        val hours = IntArray(24)
        i.entries.filter { it.category == ActivityCategory.STUDY }.forEach { e ->
            var m = e.startMinute
            while (m < e.endMinute) { val h = (m / 60).coerceIn(0, 23); val nx = minOf(e.endMinute, (h + 1) * 60); hours[h] += nx - m; m = nx }
        }
        val peak = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] >= 120 }

        // subject minutes over the last 7 days (for "neglected")
        val rows = SubjectStats.rows(i.acts, i.entries, today - 6, today)
        val neglected = SubjectStats.neglected(rows, i.subjects.map { it.first })
        val weekMin = rows.associate { it.subjectId to it.actualMinutes }
        val nextQuarter = ((nowMin + 14) / 15 * 15).coerceAtMost(1425)
        val freeNow = todayActs.none { it.startMinute <= nowMin + 5 && it.endMinute > nowMin && it.status == ActivityStatus.PENDING }

        // ── 1. a timer is running ──
        if (running != null) {
            val over = running.elapsed - running.plannedMinutes
            when {
                running.elapsed >= 100 && running.category == ActivityCategory.STUDY -> out += CoachMessage(
                    "long_session", 95, CoachMood.SURPRISED,
                    "${dur(running.elapsed)} است که یک‌سره روی «${running.title}» هستی. از اینجا به بعد تمرکز معمولاً افت می‌کنه — ۱۰ دقیقه بلند شو، آب بخور، بعد ادامه بده.",
                    "جلسه‌های بالای ۹۰ دقیقه بدون استراحت بازده‌شون پایین میاد. تایمرت از ${dur(running.elapsed)} پیش روشنه.",
                    listOf(CoachAction.StopTimer("استراحت می‌کنم")),
                )
                over >= 10 -> out += CoachMessage(
                    "overtime", 80, CoachMood.SURPRISED,
                    "${dur(over)} از زمانی که برای «${running.title}» گذاشته بودی گذشته. اگه داری خوب پیش می‌ری ادامه بده؛ فقط حواسم هست که دفعهٔ بعد زمان بیشتری براش بذارم.",
                    "برنامه: ${dur(running.plannedMinutes)} · تا الان: ${dur(running.elapsed)}. این تفاوت روی پیشنهاد مدت پارت‌های بعدی اثر می‌ذاره.",
                    listOf(CoachAction.StopTimer()),
                )
                else -> out += CoachMessage(
                    "running", 30, CoachMood.READING,
                    "روی «${running.title}» تمرکز کن؛ ${dur((running.plannedMinutes - running.elapsed).coerceAtLeast(1))} مونده. من حواسم به وقت هست.",
                    "تایمر ${dur(running.elapsed)} پیش شروع شده.",
                )
            }
        }

        // ── 2. a planned study block was missed / is about to start ──
        if (running == null) {
            val late = todayActs.filter { study(it) && it.status == ActivityStatus.PENDING && it.startMinute in (nowMin - 90)..(nowMin - 10) && it.endMinute > nowMin }
                .minByOrNull { it.startMinute }
            if (late != null) {
                val left = late.endMinute - nowMin
                out += CoachMessage(
                    "late_${late.id}", 90, CoachMood.THINKING,
                    "قرار بود ساعت ${clock(late.startMinute)} «${late.title}» رو شروع کنی؛ ${dur(nowMin - late.startMinute)} گذشته. هنوز ${dur(left)} از وقتش مونده — همین الان شروع کنیم؟",
                    "این پارت در برنامهٔ امروزت هست و هنوز تایمری براش روشن نشده.",
                    listOf(CoachAction.StartBlock(late.id, late.title, left)),
                )
            }
            val soon = todayActs.filter { study(it) && it.status == ActivityStatus.PENDING && it.startMinute in nowMin..(nowMin + 10) }.minByOrNull { it.startMinute }
            if (soon != null && late == null) out += CoachMessage(
                "soon_${soon.id}", 70, CoachMood.FOCUSED,
                "${dur((soon.startMinute - nowMin).coerceAtLeast(1))} دیگه «${soon.title}» شروع می‌شه. وسایلت رو آماده کن، گوشی رو بذار کنار.",
                "پارت بعدی برنامهٔ امروزت ساعت ${clock(soon.startMinute)} شروع می‌شه.",
                listOf(CoachAction.StartBlock(soon.id, soon.title, soon.endMinute - soon.startMinute, "▶ زودتر شروع کن")),
            )
        }

        // ── 3. late night ──
        if (nowMin >= 23 * 60 + 30 || nowMin < 4 * 60) {
            val short = i.lastSleepMinutes?.takeIf { it < 6 * 60 }
            out += CoachMessage(
                "late_night", if (running != null) 85 else 60, CoachMood.SLEEPING,
                if (short != null) "دیشب فقط ${dur(short)} خوابیدی. امشب زودتر بخواب؛ مغزت چیزهای امروز رو توی خواب تثبیت می‌کنه."
                else "دیروقته. هر چی امروز خوندی توی خواب جا می‌افته — بقیه‌اش برای فردا.",
                "ساعت ${clock(nowMin)} است." + (short?.let { " خواب دیشب: ${dur(it)}." } ?: ""),
                if (running != null) listOf(CoachAction.StopTimer("باشه، می‌خوابم")) else emptyList(),
            )
        }

        val daytime = nowMin in (7 * 60)..(22 * 60 + 30)

        // ── 4. daily goal pace ──
        if (daytime && i.goalMinutes > 0) {
            val left = i.goalMinutes - todayMin
            val dayEnd = 23 * 60
            if (left <= 0) out += CoachMessage(
                "goal_done", 50, CoachMood.HAPPY,
                "هدف امروزت (${dur(i.goalMinutes)}) رو زدی! " + if (todayMin > avgDay + 30 && avgDay > 0) "از میانگین دو هفتهٔ اخیرت هم بیشتر خوندی." else "هر چی از الان بخونی اضافه‌ست.",
                "مطالعهٔ امروز: ${dur(todayMin)} · میانگین روزهای اخیر: ${dur(avgDay)}.",
            ) else {
                val remainingDay = (dayEnd - nowMin).coerceAtLeast(1)
                val ratio = left.toFloat() / remainingDay
                if (ratio > 0.45f && nowMin >= 12 * 60) {
                    val pick = neglected.firstOrNull() ?: i.subjects.firstOrNull()?.first
                    out += CoachMessage(
                        "goal_pace", 75, CoachMood.THINKING,
                        "برای رسیدن به هدف امروز هنوز ${dur(left)} مونده و تا آخر شب ${dur(remainingDay)} وقت داری. اگه از همین الان شروع کنی می‌رسی؛ دیرتر سخت می‌شه.",
                        "خوانده‌شده: ${dur(todayMin)} از ${dur(i.goalMinutes)}.",
                        listOfNotNull(pick?.takeIf { running == null && freeNow }?.let {
                            CoachAction.Plan(it, name[it] ?: it, null, nowMin, minOf(left, 60), true, "▶ ${name[it] ?: ""} · ${dur(minOf(left, 60))}")
                        }),
                    )
                }
            }
        }

        // ── 5. idle at the user's best hour ──
        if (running == null && daytime && peak != null && i.now.hour in peak..(peak + 1) && freeNow) {
            val pick = neglected.firstOrNull() ?: i.subjects.firstOrNull()?.first
            if (pick != null) out += CoachMessage(
                "peak_${peak}", 72, CoachMood.FOCUSED,
                "این ساعت‌ها (${clock(peak * 60)} تا ${clock((peak + 2) * 60)}) معمولاً بهترین زمان مطالعه‌ته و الان کاری توی برنامه‌ت نیست. ۴۵ دقیقه «${name[pick]}» بزنیم؟",
                "در دو هفتهٔ اخیر بیشترین مطالعه‌ت حدود ساعت ${clock(peak * 60)} بوده (${dur(hours[peak])}).",
                listOf(CoachAction.Plan(pick, name[pick] ?: pick, null, nowMin, 45, true, "▶ ${name[pick]} · ۴۵ دقیقه")),
            )
        }

        // ── 6. neglected subject ──
        neglected.firstOrNull()?.let { id ->
            val m = weekMin[id] ?: 0
            val top = rows.maxByOrNull { it.actualMinutes }
            out += CoachMessage(
                "neglect_$id", 55, CoachMood.THINKING,
                if (m == 0) "این هفته اصلاً سراغ «${name[id]}» نرفتی. نذار عقب بمونه — یه پارت ۴۵ دقیقه‌ای براش بذارم؟"
                else "«${name[id]}» این هفته فقط ${dur(m)} وقت گرفته" + (top?.let { "، در حالی که «${name[it.subjectId] ?: ""}» ${dur(it.actualMinutes)}" } ?: "") + ". یه کم تعادل لازمه.",
                "سهم هر درس از ۷ روز اخیر رو حساب کردم؛ «${name[id]}» کمتر از نصف سهم مساوی رو داره.",
                listOf(CoachAction.Plan(id, name[id] ?: id, null, nextQuarter, 45, false, "+ پارت ${name[id]} ساعت ${clock(nextQuarter)}")),
            )
        }

        // ── 7. a subject the user keeps skipping ──
        val skipped = i.acts.filter { study(it) && it.subject != null && it.dateEpochDay < today && it.status == ActivityStatus.SKIPPED }
            .groupBy { it.subject!! }.filterValues { it.size >= 3 }.maxByOrNull { it.value.size }
        skipped?.let { (id, l) ->
            val avgLen = l.map { it.endMinute - it.startMinute }.average().toInt()
            val shorter = (avgLen * 0.6).toInt().coerceIn(20, 45) / 5 * 5
            out += CoachMessage(
                "skip_$id", 58, CoachMood.THINKING,
                "${l.size.fa()} بار پارت‌های «${name[id] ?: id}» رو رد کردی. شاید زیادی طولانی‌ان (${dur(avgLen)}). این بار یه پارت کوتاه ${dur(shorter)}ی امتحان کنیم؟",
                "در ۱۴ روز اخیر ${l.size.fa()} پارت این درس «انجام نشد» خورده.",
                listOf(CoachAction.Plan(id, name[id] ?: id, null, nextQuarter, shorter, false, "+ پارت کوتاه ${dur(shorter)}")),
            )
        }

        // ── 8. exams ──
        i.subjects.forEach { (id, nm) ->
            val pts = SubjectStats.trend(i.exams, id)
            val ch = SubjectStats.change(pts)
            if (ch != null && ch <= -10) out += CoachMessage(
                "exam_drop_$id", 65, CoachMood.SURPRISED,
                "درصد «$nm» توی آخرین آزمون ${(-ch).fa()} درصد افت کرد (${pts.last().percent.fa()}٪). یه پارت تحلیل و مرور غلط‌ها لازمه، قبل از اینکه تکرار بشه.",
                "دو آزمون آخر: ${pts[pts.size - 2].percent.fa()}٪ ← ${pts.last().percent.fa()}٪.",
                listOf(CoachAction.Plan(id, nm, "review", nextQuarter, 40, false, "+ مرور $nm")),
            )
        }
        i.examDay?.let { ed ->
            val d = (ed - today).toInt()
            if (d in 1..3) out += CoachMessage(
                "exam_close", 68, CoachMood.FOCUSED,
                "فقط ${d.fa()} روز تا کنکور مونده. الان وقت مطلب جدید نیست — فقط مرور و تست‌های زمان‌دار.",
                "تاریخ کنکوری که ثبت کردی ${d.fa()} روز دیگه‌ست.",
            )
        }

        // ── 9. nothing planned for today ──
        if (daytime && nowMin < 14 * 60 && todayActs.none(study) && running == null) {
            val pick = neglected.firstOrNull() ?: i.subjects.firstOrNull()?.first
            out += CoachMessage(
                "empty_day", 62, CoachMood.THINKING,
                "امروز هنوز هیچ پارت درسی نچیدی." + (if (avgDay > 0) " روزهای اخیر معمولاً ${dur(avgDay)} خوندی." else "") +
                    (pick?.let { " با «${name[it]}» شروع کنیم؟" } ?: ""),
                "برنامهٔ امروزت خالیه.",
                listOfNotNull(pick?.let { CoachAction.Plan(it, name[it] ?: it, null, nextQuarter, 60, false, "+ ${name[it]} ساعت ${clock(nextQuarter)}") }),
            )
        }

        // ── 10. streak ──
        var streak = 0
        var d = today - 1
        while (studyMin(d) >= maxOf(30, i.goalMinutes / 2)) { streak++; d-- }
        if (streak >= 3) out += CoachMessage(
            "streak", 35, CoachMood.HAPPY,
            "${streak.fa()} روزه که پشت سر هم جدی خوندی. این زنجیره رو امروز هم ادامه بده.",
            "روزهایی با حداقل ${dur(maxOf(30, i.goalMinutes / 2))} مطالعه، پشت سر هم تا دیروز.",
        )

        if (out.isEmpty()) out += CoachMessage(
            "calm", 1, CoachMood.HAPPY,
            if (todayMin > 0) "امروز ${dur(todayMin)} خوندی. همه‌چیز طبق برنامه‌ست؛ من حواسم هست." else "همه‌چیز آرومه. هر وقت آماده بودی، یه پارت بچین تا کنارت باشم.",
            "چیز غیرعادی‌ای توی برنامه و سابقه‌ت ندیدم.",
        )
        return out.sortedByDescending { it.priority }
    }
}
