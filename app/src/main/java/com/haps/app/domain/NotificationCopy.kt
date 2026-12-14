package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.util.toPersianDigits
import java.util.Locale

/** What a start-of-block notification is about. [leadMinutes] 0 = "it is time now". */
data class StartInfo(
    val name: String,
    val category: ActivityCategory,
    val startMinute: Int,
    val lengthMinutes: Int,
    val leadMinutes: Int,
    val snoozed: Boolean = false,
)

/**
 * Facts a notification sentence can mention. Unused placeholders are still safe to leave in a template
 * only if that template is never rendered for this fact set — [NotificationCopy.fill] always replaces every key.
 */
data class NoticeFacts(
    val name: String = "",
    val category: ActivityCategory = ActivityCategory.STUDY,
    val leadMinutes: Int = 0,
    val lengthMinutes: Int = 0,
    val startMinute: Int = 0,
    val doneMinutes: Int = 0,
    val goalMinutes: Int = 0,
    val leftMinutes: Int = 0,
    val overMinutes: Int = 0,
    val streak: Int = 0,
    val days: Int = 0,
    val subject: String = "",
    val first: String = "",
    val firstMinute: Int = 0,
    val snoozed: Boolean = false,
)

/** A finished notification text. [poolKey] + [index] tell the caller which variant was used, so it is not repeated next time. */
data class NoticeText(val poolKey: String, val index: Int, val title: String, val body: String, val mood: CoachMood)

/**
 * The Phoenix's voice. Short, first person, warm, never pushy. Every kind of notification has a pool of variants;
 * [pickIndex] avoids the ones used most recently. Placeholders: {name} {lead} {mins} {time} {done} {goal} {left}
 * {over} {streak} {days} {subject} {first} {firstTime}. Pure Kotlin, unit-tested.
 *
 * Block-start pools are what the phone already posts. The other pools are the step-1 design: copy is ready,
 * nothing schedules them yet (see [NoticeCatalog]).
 */
object NotificationCopy {

    private val pools: Map<String, List<Pair<String, String>>> = mapOf(
        "start_study_lead" to listOf(
            "{lead} دقیقه تا {name} 🔥" to "{mins} دقیقه تمرکز، ساعت {time}. یه لیوان آب بردار و بیا.",
            "{name} داره می‌رسه ⏰" to "ساعت {time} شروع می‌کنیم. گوشی رو بذار کنار.",
            "آماده‌ای؟ {lead} دقیقه دیگه {name}" to "{mins} دقیقه کار کن، بعدش استراحتت حلاله.",
            "یه قدم تا {name} ✨" to "تا {lead} دقیقه دیگه شروع می‌شه. میزت رو مرتب کن.",
            "کتاب رو باز کن 📖" to "{name} ساعت {time}. جاش رو همین الان آماده کن.",
            "{lead} دقیقه‌ی دیگه نوبت توئه ⚡" to "{name}؛ {mins} دقیقه، همین.",
        ),
        "start_study_now" to listOf(
            "الان وقت {name} است ▶" to "فقط دکمهٔ شروع رو بزن؛ بقیه‌اش راحت‌تره.",
            "ساعت {time} شد 🔥" to "{name} منتظرته. {mins} دقیقه، شروع کن.",
            "نوبت توئه ⚡" to "{name} — بزن بریم.",
            "بذار ۵ دقیقهٔ اول رو با هم رد کنیم 💪" to "{name}. بعد از اون خودش راه می‌افته.",
            "وقتشه!" to "{name}، {mins} دقیقه. تایمر رو بزن.",
            "شروع کن، فکر نکن 🚀" to "{name}؛ ساعت {time} است.",
        ),
        "start_sleep_lead" to listOf(
            "وقت خواب نزدیکه 😴" to "{name} ساعت {time}. گوشی رو بذار کنار تا فردا سرحال باشی.",
            "داریم به خواب نزدیک می‌شیم 🌙" to "{lead} دقیقه دیگه. نور رو کم کن.",
            "خواب هم بخشی از درس خوندنه" to "{name} ساعت {time}؛ از الان آروم شو.",
        ),
        "start_sleep_now" to listOf(
            "شب بخیر 😴" to "الان وقت {name} است. خواب هم بخشی از درس خوندنه.",
            "وقت خوابه 🌙" to "گوشی رو بذار کنار. فردا ادامه می‌دیم.",
            "امروز کافیه" to "{name}. استراحت کن تا مغزت چیزهایی که خوندی رو جا بندازه.",
        ),
        "start_exercise_lead" to listOf(
            "{lead} دقیقه تا {name} 💪" to "لباس ورزشی رو بپوش؛ ساعت {time}.",
            "بدنت منتظره 🏃" to "{name} تا {lead} دقیقه دیگه شروع می‌شه.",
            "یه حرکت کوچیک، یه سر بهتر" to "{name} ساعت {time}.",
        ),
        "start_exercise_now" to listOf(
            "وقت حرکته! 💪" to "{name}. حتی ۱۰ دقیقه‌اش هم حساب می‌شه.",
            "بزن بریم 🏃" to "{name} شروع شد؛ ساعت {time}.",
            "نوبت بدنته" to "{name}. یه شروع کوچیک کافیه.",
        ),
        "start_rest_lead" to listOf(
            "{lead} دقیقه تا {name} ☕" to "استراحت هم برنامه است؛ ساعت {time}.",
            "یه نفس تازه در راهه 🍃" to "{name} تا {lead} دقیقه دیگه.",
            "کم‌کم وقت استراحته" to "{name}، ساعت {time}.",
        ),
        "start_rest_now" to listOf(
            "وقت استراحته ☕" to "{name}. بی‌عذاب وجدان استراحت کن.",
            "یه وقفه‌ی خوب 🍃" to "{name}؛ ساعت {time} است.",
            "نفس بکش" to "{name}. حقته.",
        ),
        "start_other_lead" to listOf(
            "{lead} دقیقه تا {name}" to "ساعت {time}، {mins} دقیقه.",
            "{name} نزدیکه ⏰" to "ساعت {time} شروع می‌شه.",
            "یادآوری کوچیک ✨" to "{name} ساعت {time}.",
        ),
        "start_other_now" to listOf(
            "الان: {name}" to "ساعت {time} شد.",
            "وقتشه ⏰" to "{name}؛ {mins} دقیقه.",
            "نوبت {name}" to "ساعت {time}. شروع کنیم؟",
        ),
        "start_snoozed" to listOf(
            "چند دقیقه گذشت ⏳" to "{name} هنوز منتظرته. همین حالا شروع کنیم؟",
            "برگشتم! 👋" to "وقت {name} است. اگه سخته، فقط ۵ دقیقه.",
            "{name} هنوز اینجاست 😉" to "چند دقیقه‌اش هم کافیه.",
        ),
        "morning_exam" to listOf(
            "صبح بخیر ☀️" to "اولین پارت «{first}» ساعت {firstTime}. {days} روز تا کنکور.",
            "روزت با {first} شروع می‌شه" to "ساعت {firstTime}. {days} روز مونده؛ عجله نه، پیوستگی.",
            "یه روز دیگه، یه قدم دیگه" to "{first} ساعت {firstTime}. تا کنکور {days} روز.",
        ),
        "morning_plain" to listOf(
            "صبح بخیر ☀️" to "اولین پارت امروز «{first}» ساعت {firstTime}.",
            "برنامهٔ امروز آماده‌ست" to "{first} ساعت {firstTime}. بقیه‌اش رو همین‌طور پیش ببر.",
            "شروع آروم" to "تا {firstTime} برای «{first}» وقت داری. میز رو از الان خلوت کن.",
        ),
        "morning_empty" to listOf(
            "صبح بخیر ☀️" to "امروز هنوز پارتی نچیدی. یه بلوک کوتاه هم روز رو راه می‌ندازه.",
            "برنامهٔ امروز خالیه" to "اگه بخوای، با {subject} شروع کنیم. حتی ۴۵ دقیقه.",
            "یه صفحهٔ سفید" to "قبل از ظهر یه پارت بچین تا عصر عجله نکنی.",
        ),
        "focus_run" to listOf(
            "{name}" to "{left} دقیقه مونده. من حواسم به وقت هست.",
            "تمرکز" to "روی {name} بمون. {left} دقیقه دیگه.",
            "{name} در جریانه" to "گوشی رو همین‌جا بذار. {left} دقیقه.",
        ),
        "focus_over" to listOf(
            "از وقت {name} گذشت" to "{over} دقیقه بیشتر موندی. اگه خوبه ادامه بده؛ وگرنه تمومش کن.",
            "اضافه شد ✨" to "{name} تموم شده بود. ثبتش کنم؟",
        ),
        "almost" to listOf(
            "{left} دقیقه تا آخر {name}" to "یه دور جمع‌بندی کن، بعد استراحت.",
            "داری می‌رسی 🔥" to "{name} تقریباً تموم شد. {left} دقیقهٔ آخر رو با کیفیت.",
            "کم‌کم جمع کن" to "{left} دقیقه از {name} مونده.",
        ),
        "session_done" to listOf(
            "وقت {name} تموم شد" to "ثبتش کنم و یه استراحت کوتاه؟",
            "رسیدی ✨" to "{mins} دقیقهٔ {name} کامل شد.",
            "این پارت بسته شد" to "{name}. اگه هنوز انرژی داری، پارت بعدی منتظرته.",
        ),
        "missed" to listOf(
            "{name} عقب افتاد" to "ساعت {time} بود. هنوز {left} دقیقه ازش مونده.",
            "شروع نشد ⏳" to "{name}. دیر نیست؛ {left} دقیقه وقت داری.",
            "همین الان هم می‌شه" to "قرار بود {time} «{name}» رو شروع کنی.",
        ),
        "goal" to listOf(
            "هدف امروز رو زدی" to "{done} از {goal} دقیقه. از اینجا به بعد اختیاریه.",
            "سهم امروز پر شد" to "{done} دقیقه مطالعه. لازم نیست بیشتر از این به خودت فشار بیاری.",
            "تمومش کردی" to "هدف {goal} دقیقه‌ای امروز انجام شد.",
        ),
        "streak" to listOf(
            "زنجیره هنوز بازه" to "{streak} روزه جدی خوندی. امروز هنوز به حدش نرسیدی.",
            "{streak} روز پشت سر هم" to "یه پارت کوتاه هم امروز رو جزو زنجیره نگه می‌داره.",
            "یه کم مونده" to "{streak} روز ساختی. حتی ۳۰ دقیقه کافی است.",
        ),
        "evening_next" to listOf(
            "جمع‌بندی امروز" to "{done} از {goal} دقیقه. فردا {first} ساعت {firstTime}.",
            "شب آروم" to "امروز {done} دقیقه. اولین پارت فردا: {first}.",
            "امروز بسته شد" to "{done} دقیقه مطالعه. فردا ساعت {firstTime} با {first} برمی‌گردیم.",
        ),
        "evening_open" to listOf(
            "جمع‌بندی امروز" to "{done} از {goal} دقیقه. برای فردا هنوز چیزی نچیدی.",
            "امشب آروم باش" to "امروز {done} دقیقه خوندی. فردا رو صبح می‌چینیم.",
            "روز تموم شد" to "{done} دقیقه. فردا صفحهٔ برنامه‌ات خالیه.",
        ),
        "milestone_far" to listOf(
            "{days} روز تا کنکور" to "هنوز وقت ساختن عادت هست، نه فقط جمع کردن مطلب.",
            "شمارش معکوس" to "{days} روز مونده. پیوستگی از حجم مهم‌تره.",
            "یه نشانهٔ راه" to "تا کنکور {days} روز. برنامهٔ این هفته رو سبک عوض نکن.",
        ),
        "milestone_near" to listOf(
            "{days} روز تا کنکور" to "مطلب جدید نه. مرور و تست زمان‌دار.",
            "نزدیک شدیم" to "{days} روز. خواب و مرور، هر دو جزو آمادگی‌ان.",
            "روزهای آخر" to "تا کنکور {days} روز. همون چیزهایی که بلدی رو محکم کن.",
        ),
        "weekly" to listOf(
            "گزارش این هفته" to "{done} دقیقه مطالعه. بیشترین وقت برای {subject}.",
            "هفته جمع شد" to "{done} دقیقه روی هم. {subject} بیشتر از بقیه وقت گرفت.",
            "یه نگاه به ۷ روز" to "{done} دقیقه. قوی‌ترین درس این هفته: {subject}.",
        ),
    )

    private fun kind(c: ActivityCategory) = when (c) {
        ActivityCategory.STUDY -> "study"
        ActivityCategory.SLEEP -> "sleep"
        ActivityCategory.EXERCISE -> "exercise"
        ActivityCategory.REST -> "rest"
        else -> "other"
    }

    fun startPoolKey(i: StartInfo): String =
        if (i.snoozed) "start_snoozed" else "start_${kind(i.category)}_${if (i.leadMinutes > 0) "lead" else "now"}"

    fun startReminder(i: StartInfo, recent: List<Int>, seed: Long): NoticeText {
        val key = startPoolKey(i)
        val pool = pools.getValue(key)
        val idx = pickIndex(pool.size, recent, seed)
        val (title, body) = pool[idx]
        return NoticeText(key, idx, fill(title, i.toFacts()), fill(body, i.toFacts()), mood(i))
    }

    /** Which sentence pool [id] uses for these facts. Public so the catalog and the tests can see the branch. */
    fun poolKey(id: String, f: NoticeFacts): String = when (id) {
        "block_lead", "block_now", "snooze" -> startPoolKey(f.toStart(id == "snooze" || f.snoozed))
        "morning" -> when {
            f.first.isBlank() -> "morning_empty"
            f.days > 0 -> "morning_exam"
            else -> "morning_plain"
        }
        "focus" -> if (f.overMinutes > 0) "focus_over" else "focus_run"
        "evening" -> if (f.first.isBlank()) "evening_open" else "evening_next"
        "milestone" -> if (f.days in 1..7) "milestone_near" else "milestone_far"
        else -> id
    }

    /** Render one variant of a [NoticeCatalog] id. Block ids go through [startReminder], so the live path stays one. */
    fun render(id: String, facts: NoticeFacts, recent: List<Int>, seed: Long): NoticeText {
        if (id == "block_lead" || id == "block_now" || id == "snooze") {
            return startReminder(facts.toStart(id == "snooze" || facts.snoozed), recent, seed)
        }
        val key = poolKey(id, facts)
        val pool = pools.getValue(key)
        val idx = pickIndex(pool.size, recent, seed)
        val (title, body) = pool[idx]
        return NoticeText(key, idx, fill(title, facts), fill(body, facts), moodFor(id, facts))
    }

    /** Every filled variant, in pool order. Used by tests and by anyone previewing the design. */
    fun variants(id: String, facts: NoticeFacts): List<Pair<String, String>> {
        val key = poolKey(id, facts)
        return pools.getValue(key).map { (title, body) -> fill(title, facts) to fill(body, facts) }
    }

    /** A variant that is not among the last [size]-1 used ones (capped at 5), chosen by [seed]. */
    fun pickIndex(size: Int, recent: List<Int>, seed: Long): Int {
        if (size <= 1) return 0
        val avoid = recent.takeLast(minOf(size - 1, 5)).toSet()
        val candidates = (0 until size).filter { it !in avoid }.ifEmpty { (0 until size).toList() }
        return candidates[Math.floorMod(seed, candidates.size.toLong()).toInt()]
    }

    private fun mood(i: StartInfo): CoachMood = when {
        i.snoozed -> CoachMood.SURPRISED
        i.category == ActivityCategory.STUDY || i.category == ActivityCategory.WORK -> CoachMood.FOCUSED
        i.category == ActivityCategory.SLEEP -> CoachMood.SLEEPING
        i.category == ActivityCategory.EXERCISE || i.category == ActivityCategory.REST -> CoachMood.HAPPY
        else -> CoachMood.THINKING
    }

    private fun moodFor(id: String, f: NoticeFacts): CoachMood = when (id) {
        "morning" -> CoachMood.HAPPY
        "focus" -> if (f.overMinutes > 0) CoachMood.SURPRISED else CoachMood.FOCUSED
        "almost" -> CoachMood.FOCUSED
        "session_done", "goal" -> CoachMood.HAPPY
        "missed", "streak" -> CoachMood.THINKING
        "evening" -> if (f.doneMinutes >= f.goalMinutes && f.goalMinutes > 0) CoachMood.HAPPY else CoachMood.SLEEPING
        "milestone" -> if (f.days in 1..7) CoachMood.FOCUSED else CoachMood.THINKING
        "weekly" -> CoachMood.READING
        else -> CoachMood.THINKING
    }

    private fun num(n: Int) = n.toString().toPersianDigits()
    private fun clock(m: Int) = String.format(Locale.US, "%02d:%02d", (m / 60) % 24, m % 60).toPersianDigits()

    private fun fill(t: String, f: NoticeFacts): String = t
        .replace("{name}", f.name)
        .replace("{lead}", num(f.leadMinutes))
        .replace("{mins}", num(f.lengthMinutes))
        .replace("{time}", clock(f.startMinute))
        .replace("{done}", num(f.doneMinutes))
        .replace("{goal}", num(f.goalMinutes))
        .replace("{left}", num(f.leftMinutes))
        .replace("{over}", num(f.overMinutes))
        .replace("{streak}", num(f.streak))
        .replace("{days}", num(f.days))
        .replace("{subject}", f.subject.ifBlank { "یه درس" })
        .replace("{first}", f.first.ifBlank { "پارت بعدی" })
        .replace("{firstTime}", clock(f.firstMinute))

    private fun StartInfo.toFacts() = NoticeFacts(
        name = name,
        category = category,
        leadMinutes = leadMinutes,
        lengthMinutes = lengthMinutes,
        startMinute = startMinute,
        snoozed = snoozed,
    )

    private fun NoticeFacts.toStart(snoozed: Boolean) = StartInfo(
        name, category, startMinute, lengthMinutes, leadMinutes, snoozed,
    )
}
