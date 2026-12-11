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

/** A finished notification text. [poolKey] + [index] tell the caller which variant was used, so it is not repeated next time. */
data class NoticeText(val poolKey: String, val index: Int, val title: String, val body: String, val mood: CoachMood)

/**
 * The Phoenix's voice. Short, first person, warm, never pushy. Every kind of notification has a pool of variants;
 * [pickIndex] avoids the ones used most recently. Placeholders: {name} {lead} {mins} {time}. Pure Kotlin, unit-tested.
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
        return NoticeText(key, idx, fill(title, i), fill(body, i), mood(i))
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

    private fun num(n: Int) = n.toString().toPersianDigits()
    private fun clock(m: Int) = String.format(Locale.US, "%02d:%02d", (m / 60) % 24, m % 60).toPersianDigits()

    private fun fill(t: String, i: StartInfo): String = t
        .replace("{name}", i.name)
        .replace("{lead}", num(i.leadMinutes))
        .replace("{mins}", num(i.lengthMinutes))
        .replace("{time}", clock(i.startMinute))
}
