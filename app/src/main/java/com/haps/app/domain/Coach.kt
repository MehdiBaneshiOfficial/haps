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

        val recorded = StudyProgress.recordedByDay(i.entries)
        fun studyMin(day: Long): Int = recorded[day] ?: 0
        val running = i.timer
        val live = if (running?.category == ActivityCategory.STUDY) {
            val zone = java.time.ZoneId.systemDefault()
            val midnight = java.time.Instant.ofEpochMilli(running.nowMs).atZone(zone).toLocalDate()
                .atStartOfDay(zone).toInstant().toEpochMilli()
            ((running.nowMs - maxOf(midnight, running.startMs)).coerceAtLeast(0) / 60_000L).toInt()
        } else 0
        val todayMin = studyMin(today) + live
        val pastDays = (1..13).map { today - it }
        val activeDays = pastDays.filter { studyMin(it) > 0 }
        val avgDay = if (activeDays.isEmpty()) 0 else activeDays.sumOf { studyMin(it) } / activeDays.size

        // the user's strongest study hours over the last two weeks
        val hours = DoubleArray(24)
        i.entries.filter { it.category == ActivityCategory.STUDY }.forEach { e ->
            var m = e.startMinute
            val scale = e.durationMillis / 60_000.0 / (e.endMinute - e.startMinute).coerceAtLeast(1)
            while (m < e.endMinute) {
                val h = (m / 60).coerceIn(0, 23)
                val nx = minOf(e.endMinute, (h + 1) * 60)
                if (nx <= m) break
                hours[h] += (nx - m) * scale
                m = nx
            }
        }
        val peak = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] >= 120 }

        // subject minutes over the last 7 days (for "neglected")
        val rows = SubjectStats.rows(i.acts, i.entries, today - 6, today, includeUntrackedCompletion = false)
        val neglected = SubjectStats.neglected(rows, i.subjects.map { it.first })
        val weekMin = rows.associate { it.subjectId to it.actualMinutes }
        val nightEnd = 23 * 60
        val imminent = todayActs.any {
            study(it) && it.status == ActivityStatus.PENDING && it.endMinute > nowMin &&
                it.startMinute in (nowMin - 90)..(nowMin + 15)
        }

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
            if (soon != null && late == null) {
                val wait = soon.startMinute - nowMin
                out += CoachMessage(
                    "soon_${soon.id}", 70, CoachMood.FOCUSED,
                    if (wait <= 0) "الان وقت «${soon.title}» است. وسایلت رو آماده کن، گوشی رو بذار کنار."
                    else "${dur(wait)} دیگه «${soon.title}» شروع می‌شه. وسایلت رو آماده کن، گوشی رو بذار کنار.",
                    "پارت بعدی برنامهٔ امروزت ساعت ${clock(soon.startMinute)} شروع می‌شه.",
                    listOf(CoachAction.StartBlock(soon.id, soon.title, soon.endMinute - soon.startMinute, "▶ زودتر شروع کن")),
                )
            }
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
        // "تا آخر شب" is 23:00. Free time is the gaps, not the clock: a full evening cannot
        // still "make" a goal that is longer than those gaps, and a suggested part must fit in the next gap.
        if (daytime && i.goalMinutes > 0 && !imminent) {
            val left = i.goalMinutes - todayMin
            if (left <= 0) out += CoachMessage(
                "goal_done", 50, CoachMood.HAPPY,
                "هدف امروزت (${dur(i.goalMinutes)}) رو زدی! " + if (todayMin > avgDay + 30 && avgDay > 0) "از میانگین دو هفتهٔ اخیرت هم بیشتر خوندی." else "هر چی از الان بخونی اضافه‌ست.",
                "مطالعهٔ امروز: ${dur(todayMin)} · میانگین روزهای اخیر: ${dur(avgDay)}.",
            ) else if (nowMin >= 12 * 60) {
                val free = freeUntil(todayActs, nowMin, nightEnd)
                val impossible = free < left
                val tight = !impossible && free > 0 && left.toFloat() / free > 0.45f
                if (impossible || tight) {
                    val room = openAt(todayActs, nowMin, nightEnd)
                    val part = minOf(left, 60, room)
                    val pick = neglected.firstOrNull() ?: i.subjects.firstOrNull()?.first
                    val canStart = running == null && part >= MIN_PART && pick != null
                    out += CoachMessage(
                        "goal_pace", 75, CoachMood.THINKING,
                        if (impossible)
                            "برای هدف امروز هنوز ${dur(left)} مونده، ولی تا آخر شب فقط ${dur(free)} وقت آزاد داری. هدف کامل امروز جا نمی‌شه."
                        else
                            "برای رسیدن به هدف امروز هنوز ${dur(left)} مونده و تا آخر شب ${dur(free)} وقت آزاد داری. اگه از همین الان شروع کنی می‌رسی؛ دیرتر سخت می‌شه.",
                        "خوانده‌شده: ${dur(todayMin)} از ${dur(i.goalMinutes)}. وقت آزاد تا آخر شب: ${dur(free)}.",
                        listOfNotNull(pick?.takeIf { canStart }?.let {
                            CoachAction.Plan(it, name[it] ?: it, null, nowMin, part, true, "▶ ${name[it] ?: it} · ${dur(part)}")
                        }),
                    )
                }
            }
        }

        // ── 5. idle at the user's best hour ──
        if (running == null && daytime && !imminent && peak != null && i.now.hour in peak..(peak + 1)) {
            val room = openAt(todayActs, nowMin, MINUTES_PER_DAY)
            val part = minOf(45, room)
            val pick = neglected.firstOrNull() ?: i.subjects.firstOrNull()?.first
            if (pick != null && part >= MIN_PART) out += CoachMessage(
                "peak_${peak}", 72, CoachMood.FOCUSED,
                "این ساعت‌ها (${clock(peak * 60)} تا ${clock((peak + 2) * 60)}) معمولاً بهترین زمان مطالعه‌ته و الان این بازه خالیه. ${dur(part)} «${name[pick]}» بزنیم؟",
                "در دو هفتهٔ اخیر بیشترین مطالعه‌ت حدود ساعت ${clock(peak * 60)} بوده (${dur(hours[peak].toInt())}).",
                listOf(CoachAction.Plan(pick, name[pick] ?: pick, null, nowMin, part, true, "▶ ${name[pick]} · ${dur(part)}")),
            )
        }

        // ── 6. neglected subject ──
        neglected.firstOrNull()?.let { id ->
            val m = weekMin[id] ?: 0
            val top = rows.filter { it.subjectId != id }.maxByOrNull { it.actualMinutes }
            val slot = freeSlot(todayActs, nowMin, 45)
            val text = if (m == 0) {
                "این هفته اصلاً سراغ «${name[id]}» نرفتی. نذار عقب بمونه" +
                    if (slot != null) " — یه پارت ۴۵ دقیقه‌ای براش بذارم؟" else "."
            } else {
                "«${name[id]}» این هفته فقط ${dur(m)} وقت گرفته" +
                    (top?.let { "، در حالی که «${name[it.subjectId] ?: it.subjectId}» ${dur(it.actualMinutes)}" } ?: "") +
                    ". یه کم تعادل لازمه."
            }
            out += CoachMessage(
                "neglect_$id", 55, CoachMood.THINKING,
                text,
                "سهم هر درس از ۷ روز اخیر رو حساب کردم؛ «${name[id]}» کمتر از نصف سهم مساوی رو داره.",
                listOfNotNull(slot?.let { start ->
                    CoachAction.Plan(id, name[id] ?: id, null, start, 45, false, "+ پارت ${name[id]} ساعت ${clock(start)}")
                }),
            )
        }

        // ── 7. a subject the user keeps skipping ──
        val skipped = i.acts.filter { study(it) && it.subject != null && it.dateEpochDay < today && it.status == ActivityStatus.SKIPPED }
            .groupBy { it.subject!! }.filterValues { it.size >= 3 }.maxByOrNull { it.value.size }
        skipped?.let { (id, l) ->
            val avgLen = l.map { it.endMinute - it.startMinute }.average().toInt()
            val shorter = (avgLen * 0.6).toInt().coerceIn(20, 45) / 5 * 5
            val slot = freeSlot(todayActs, nowMin, shorter)
            out += CoachMessage(
                "skip_$id", 58, CoachMood.THINKING,
                "${l.size.fa()} بار پارت‌های «${name[id] ?: id}» رو رد کردی. شاید زیادی طولانی‌ان (${dur(avgLen)})." +
                    (if (slot != null) " این بار یه پارت کوتاه ${dur(shorter)}ی امتحان کنیم؟" else ""),
                "در ۱۴ روز اخیر ${l.size.fa()} پارت این درس «انجام نشد» خورده.",
                listOfNotNull(slot?.let { start ->
                    CoachAction.Plan(id, name[id] ?: id, null, start, shorter, false, "+ پارت کوتاه ${dur(shorter)}")
                }),
            )
        }

        // ── 8. exams ──
        i.subjects.forEach { (id, nm) ->
            val pts = SubjectStats.trend(i.exams, id)
            val ch = SubjectStats.change(pts)
            if (ch != null && ch <= -10) {
                val slot = freeSlot(todayActs, nowMin, 40)
                out += CoachMessage(
                    "exam_drop_$id", 65, CoachMood.SURPRISED,
                    "درصد «$nm» توی آخرین آزمون ${(-ch).fa()} درصد افت کرد (${pts.last().percent.fa()}٪). یه پارت تحلیل و مرور غلط‌ها لازمه، قبل از اینکه تکرار بشه.",
                    "دو آزمون آخر: ${pts[pts.size - 2].percent.fa()}٪ ← ${pts.last().percent.fa()}٪.",
                    listOfNotNull(slot?.let { start ->
                        CoachAction.Plan(id, nm, "review", start, 40, false, "+ مرور $nm")
                    }),
                )
            }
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
            val slot = pick?.let { freeSlot(todayActs, nowMin, 60) }
            out += CoachMessage(
                "empty_day", 62, CoachMood.THINKING,
                "امروز هنوز هیچ پارت درسی نچیدی." + (if (avgDay > 0) " روزهای اخیر معمولاً ${dur(avgDay)} خوندی." else "") +
                    (if (pick != null && slot != null) " با «${name[pick]}» شروع کنیم؟" else ""),
                "برنامهٔ امروزت خالیه.",
                listOfNotNull(pick?.let { id ->
                    slot?.let { start -> CoachAction.Plan(id, name[id] ?: id, null, start, 60, false, "+ ${name[id]} ساعت ${clock(start)}") }
                }),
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

    private const val MIN_PART = 15

    private fun busy(acts: List<ActivityEntity>) =
        acts.filter { it.status != ActivityStatus.SKIPPED }.sortedBy { it.startMinute }

    /** Clear minutes from [start] until the next block or [until]. Zero when [start] sits inside a block. */
    private fun openAt(acts: List<ActivityEntity>, start: Int, until: Int): Int {
        if (start >= until) return 0
        val blocks = busy(acts)
        if (blocks.any { it.startMinute <= start && it.endMinute > start }) return 0
        val next = blocks.map { it.startMinute }.filter { it in (start + 1) until until }.minOrNull() ?: until
        return (minOf(next, until) - start).coerceAtLeast(0)
    }

    /** Free minutes in [from, until), skipping blocks that are not skipped. */
    private fun freeUntil(acts: List<ActivityEntity>, from: Int, until: Int): Int {
        if (from >= until) return 0
        var t = from
        var free = 0
        for (b in busy(acts)) {
            if (b.endMinute <= t || b.startMinute >= until) continue
            val s = maxOf(b.startMinute, from)
            val e = minOf(b.endMinute, until)
            if (s > t) free += s - t
            t = maxOf(t, e)
        }
        if (t < until) free += until - t
        return free
    }

    /** First quarter-hour at or after [from] where [need] minutes fit before [until] without covering a block. */
    private fun freeSlot(acts: List<ActivityEntity>, from: Int, need: Int, until: Int = MINUTES_PER_DAY): Int? {
        if (need < MIN_PART || from >= until) return null
        var t = ((from + 14) / 15) * 15
        if (t < from) t += 15
        var guard = 0
        while (t + need <= until && guard++ < 100) {
            if (openAt(acts, t, until) >= need) return t
            val coverEnd = busy(acts).filter { it.startMinute <= t && it.endMinute > t }.maxOfOrNull { it.endMinute }
            val next = if (coverEnd != null && coverEnd > t) coverEnd else t + 15
            if (next <= t) return null
            t = next
        }
        return null
    }
}
