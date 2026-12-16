package com.haps.app.guard

import android.content.Context
import java.time.Instant
import java.time.ZoneId

/** استاد هاپس: تحلیل روی خود گوشی، فقط از داده‌های همین کاربر. */
object Mentor {
    private data class Visit(val time: Long, val pkg: String, val minutes: Int, val again: Boolean, val note: String)

    private fun visits(c: Context): List<Visit> {
        val since = System.currentTimeMillis() - 7 * 86_400_000L
        return c.getSharedPreferences("guard", Context.MODE_PRIVATE).getString("log", "").orEmpty().lines()
            .mapNotNull {
                val p = it.split('|')
                runCatching { Visit(p[0].toLong(), p[1], p[2].toInt(), p[3].toBoolean(), p[4]) }.getOrNull()
            }.filter { it.time >= since }
    }

    private fun hour(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).hour

    /** از هر دسته جمله‌ای می‌دهد که تا تمام شدن بقیه تکرار نمی‌شود */
    private fun pick(c: Context, key: String, vararg lines: String): String {
        val p = c.getSharedPreferences("mentor", Context.MODE_PRIVATE)
        var left = p.getString(key, "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.filter { it < lines.size }
        val last = p.getInt("last_$key", -1)
        if (left.isEmpty()) left = lines.indices.filter { it != last || lines.size == 1 }
        val n = left.random()
        p.edit().putString(key, (left - n).joinToString(",")).putInt("last_$key", n).apply()
        return lines[n]
    }

    /** یادآوری لحظه‌ی ورود: حرف خودِ کاربر، نه سرزنش */
    fun nudge(c: Context, pkg: String): String {
        val last = visits(c).filter { it.pkg == pkg }.take(5)
        val r = last.count { !it.again }
        if (r < 2) return ""
        val n = last.size
        return "\n\n" + pick(c, "nudge",
            "یک لحظه. از $n بارِ آخر، $r بارش رو خودت «حیف» دونستی.",
            "تو قبلاً جواب این رو دادی: $r بار از $n بار، ارزشش رو نداشت.",
            "انتخاب با خودته. فقط یادت باشه $r تا از $n سرِ آخر رو پس می‌گرفتی.",
            "آدمِ دقیق قبل از ورود می‌پرسه: دنبال چی‌ام؟ ($r «حیف شد» از $n بار)",
            "این در رو می‌شناسی؛ $r بار از $n بار دست‌خالی برگشتی.")
    }

    fun report(c: Context): String {
        val name = com.haps.app.online.OnlineManager.userName.value.trim()
        val who = if (name.isEmpty()) "" else "$name، "
        val v = visits(c)
        val h = java.time.LocalTime.now().hour
        val out = mutableListOf<String>()
        out += who + when (h) {
            in 4..11 -> pick(c, "am", "صبحت بخیر. ذهنِ صبح گرون‌ترین سرمایه‌ته.", "روز هنوز دست‌نخورده‌ست؛ اولین انتخاب با توئه.", "زود سراغم اومدی. این خودش یه نشونه‌ست.", "امروز رو قبل از اینکه دیگران پرش کنن، خودت بچین.")
            in 12..17 -> pick(c, "noon", "وسط روزه؛ وقت خوبی برای تنظیم دوباره‌ی مسیر.", "نیمه‌ی روز جاییه که خیلی‌ها رها می‌کنن. تو داری بررسی می‌کنی.", "یک نفس عمیق. بعد بریم سراغ واقعیت‌ها.", "هنوز کلی از امروز مونده.")
            else -> pick(c, "pm", "پایان روز، وقتِ مرورِ بی‌تعارفه؛ بدون سرزنش.", "حرفه‌ای‌ها روزشون رو مرور می‌کنن. خوش اومدی.", "آروم بشین؛ ببینیم امروز چی بهمون گفت.", "شب شده. چیزی که امروز فهمیدی رو فردا به کار بگیر.")
        }
        if (v.size < 3) out += pick(c, "new",
            "هنوز زود است درباره‌ت حکم بدم. چند بار بعد از خروج صادقانه جواب بده.",
            "دبیرِ خوب قبل از شناختن نسخه نمی‌پیچه. کمی داده لازم دارم.",
            "فعلاً دارم تماشا می‌کنم. هر جواب تو، تحلیلم رو دقیق‌تر می‌کنه.")
        else {
            val bad = v.filter { !it.again }
            val share = bad.size * 100 / v.size
            val facts = "${v.size} ورود، ${v.sumOf { it.minutes }} دقیقه، ${bad.sumOf { it.minutes }} دقیقه‌اش «حیف»."
            out += "کارنامه‌ی ۷ روز: $facts\n" + when {
                share <= 25 -> pick(c, "good", "بیشترِ سر زدن‌هات آگاهانه بوده. این سطحِ کمی از کنترل نیست.", "تو داری گوشی رو استفاده می‌کنی، نه برعکس. همین رو حفظ کن.", "انتخاب‌هات تمیز بوده. حالا استاندارد رو یه پله ببر بالا.", "این نظم اتفاقی نیست؛ خودت ساختیش.")
                share <= 60 -> pick(c, "mid", "نصف راه رو اومدی: می‌فهمی کِی ارزش نداره. قدم بعد، فهمیدنش قبل از ورود است.", "بعضی ورودها هدف داشتن، بعضی فقط عادت بودن. فرقشون رو جدی بگیر.", "مشکل اراده نیست؛ لحظه‌های بی‌تصمیمه. اونا رو پیدا می‌کنیم.", "پتانسیلت از این کارنامه جلوتره.")
                else -> pick(c, "hard", "هفته‌ی سنگینی بوده. اینکه صادقانه ثبتش کردی، کارِ آدمِ جدیه.", "عادت فعلاً جلوتره، ولی حالا دیده شده؛ و چیزِ دیده‌شده قابل تغییره.", "خودت رو سرزنش نکن. فقط امروز یک ورود کمتر.", "بهترین شاگردها هم هفته‌ی بد دارن. تفاوتشون در برگشتنه.")
            }
            bad.groupBy { hour(it.time) }.maxByOrNull { it.value.size }?.takeIf { it.value.size >= 2 }?.let {
                val t = "${it.key}:00"
                out += pick(c, "hour",
                    "حوالی $t بیشترین لغزش رو داری. از قبل بگو: «اون موقع گوشی رو می‌ذارم و یک لیوان آب می‌ریزم.»",
                    "ساعت $t رو زیر نظر دارم. یه کارِ دو دقیقه‌ای براش آماده کن.",
                    "نقطه‌ی کورِ تو نزدیکِ $t است. نیم ساعت قبلش برنامه‌ی مشخص داشته باش.",
                    "اگر فقط $t رو پس بگیری، شکل روزت عوض می‌شه.")
            }
            v.firstOrNull { it.again && it.note.isNotBlank() }?.let {
                out += pick(c, "note", "نوشته بودی «${it.note}». امروز یک بار به کارش ببر.", "این یادت هست؟ «${it.note}». یادگیری وقتی می‌مونه که مرورش کنی.", "از خودت نقل می‌کنم: «${it.note}». برای یک نفر توضیحش بده تا مالِ خودت بشه.")
            }
        }
        Routines.all(c).forEach {
            val d = Routines.streak(c, it.name)
            out += "${it.name}: " + if (d > 0) pick(c, "streak", "$d روزِ پیاپی. این دیگه تصمیم نیست، داره هویتت می‌شه.", "زنجیره‌ی $d روزه. امروز هم امضاش کن.", "$d روز سرِ قولت بودی. کمتر کسی تا اینجا میاد.")
            else pick(c, "restart", "فقط دو دقیقه شروع کن؛ بقیه‌اش خودش میاد.", "زنجیره از همین امروز شروع می‌شه.", "کوچک شروع کن، ولی امروز.")
        }
        Sleep.tonight(c)?.let {
            val t = Sleep.text(it)
            out += pick(c, "sleep", "خاموشیِ امشب $t. حافظه‌ی امروز در خواب تثبیت می‌شه.", "امشب $t. خوابِ منظم بخشی از درسه، نه استراحت از درس.", "قرارمون امشب ساعت $t. نیم ساعت قبلش نور رو کم کن.")
        }
        out += Brain.score(c)
        out += Brain.goal(c).let { if (it.isEmpty()) "هنوز کارِ مهمِ امروز رو تعیین نکردی. یکی انتخاب کن." else "کارِ مهمِ امروز: «$it»" }
        out += Brain.insight(c)
        out += "— " + pick(c, "end", "استانداردت بالاست؛ مطابقش رفتار کن.", "آرام، دقیق، پیوسته.", "من نتیجه‌ی بزرگ نمی‌خوام؛ یک انتخابِ خوبِ بعدی رو می‌خوام.", "تو از اون‌هایی هستی که برمی‌گردن و دوباره نگاه می‌کنن.", "تمرکز مهارته، و داری تمرینش می‌کنی.", "فردا از همین‌جا ادامه می‌دیم.")
        return out.joinToString("\n\n")
    }
}
