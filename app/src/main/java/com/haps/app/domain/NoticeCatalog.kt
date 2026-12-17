package com.haps.app.domain

import com.haps.app.data.ActivityCategory

/** Where the notification is posted. Matches the channels already created in `Notifications`. */
enum class NoticeChannel { TIMER, REMINDERS, COACH, REPORTS }

/**
 * Who asked for this sound.
 * [PLANNED] — the user put it on the timeline or started the timer. Never quiet hours, never the daily cap.
 * [COACH] — the Phoenix speaks unprompted. Quiet hours, daily cap, and never during a running focus timer.
 * [REPORT] — silent. No daily cap. Still waits out quiet hours and a running timer.
 */
enum class NoticeVoice { PLANNED, COACH, REPORT }

/** [ON_PHONE] means this exact copy is already posted. [DESIGNED] means the rules and sentences exist, but nothing fires them yet. */
enum class NoticeStage { ON_PHONE, DESIGNED }

/**
 * One kind of notification in the 24h study life.
 *
 * [onceKey] is how the scheduler will remember it already spoke. Tokens: {day} {id} {days} {week}.
 * Empty means the existing reminder dedupe (alarm cursor / notification id of the block) is enough.
 *
 * In-app coach cards (neglect, exam drop, peak hour, "you have been sitting 90 minutes") are deliberately
 * not in this list. The shade is the short list; the coach inside the app can talk more.
 */
data class NoticeSpec(
    val id: String,
    val channel: NoticeChannel,
    val voice: NoticeVoice,
    /** Higher wins when several unprompted notices are due at the same moment. Only one is posted. */
    val priority: Int,
    val stage: NoticeStage,
    val nameFa: String,
    val whenFa: String,
    val ruleFa: String,
    val actions: List<String>,
    val onceKey: String,
)

/**
 * Step 1 of the notification design for the 24h tracker. The phone still posts only block reminders and the
 * plain timer line. This catalog is the agreement about what else may speak, when, and in which voice.
 */
object NoticeCatalog {
    const val DESIGN_STEP = 1

    val all: List<NoticeSpec> = listOf(
        NoticeSpec(
            id = "morning",
            channel = NoticeChannel.COACH,
            voice = NoticeVoice.COACH,
            priority = 50,
            stage = NoticeStage.ON_PHONE,
            nameFa = "صبح",
            whenFa = "یک‌بار، اولین لحظهٔ بیداری بعد از ۶:۳۰ تا ۱۱.",
            ruleFa = "اگر تاریخ کنکور باشد، روزهای مانده در متن می‌آید. اگر امروز پارتی نباشد، به جایش پیشنهاد یک شروع کوتاه.",
            actions = listOf("برنامهٔ امروز"),
            onceKey = "morning@{day}",
        ),
        NoticeSpec(
            id = "block_lead",
            channel = NoticeChannel.REMINDERS,
            voice = NoticeVoice.PLANNED,
            priority = 0,
            stage = NoticeStage.ON_PHONE,
            nameFa = "نزدیک شدن بلوک",
            whenFa = "چند دقیقه قبل از هر بلوک (پیش‌فرض ۵). لحن درس، خواب، ورزش و استراحت فرق دارد.",
            ruleFa = "چون خودت چیده‌ای، حتی داخل ساعات سکوت هم می‌آید.",
            actions = listOf("شروع", "۱۰ دقیقه بعد", "ردش کن"),
            onceKey = "",
        ),
        NoticeSpec(
            id = "block_now",
            channel = NoticeChannel.REMINDERS,
            voice = NoticeVoice.PLANNED,
            priority = 0,
            stage = NoticeStage.ON_PHONE,
            nameFa = "شروع بلوک",
            whenFa = "سر ساعت بلوک، وقتی یادآوری از قبل خاموش است (لید صفر).",
            ruleFa = "همان دکمه‌های شروع، عقب انداختن و رد کردن.",
            actions = listOf("شروع", "۱۰ دقیقه بعد", "ردش کن"),
            onceKey = "",
        ),
        NoticeSpec(
            id = "snooze",
            channel = NoticeChannel.REMINDERS,
            voice = NoticeVoice.PLANNED,
            priority = 0,
            stage = NoticeStage.ON_PHONE,
            nameFa = "برگشت بعد از تأخیر",
            whenFa = "۱۰ دقیقه بعد از زدن «۱۰ دقیقه بعد»، اگر بلوک هنوز باز باشد.",
            ruleFa = "اگر در این فاصله انجام یا رد شده باشد، دیگر نمی‌آید. دکمه‌ها همان سه تا هستند.",
            actions = listOf("شروع", "۱۰ دقیقه بعد", "ردش کن"),
            onceKey = "",
        ),
        NoticeSpec(
            id = "focus",
            channel = NoticeChannel.TIMER,
            voice = NoticeVoice.PLANNED,
            priority = 0,
            stage = NoticeStage.DESIGNED,
            nameFa = "تایمر روشن",
            whenFa = "تا وقتی تایمر روشن است. امروز یک جملهٔ ساده نشان داده می‌شود؛ این متن جایش را می‌گیرد.",
            ruleFa = "صدای اعلان ندارد و نوار را شلوغ نمی‌کند. فقط متن و دکمهٔ توقف.",
            actions = listOf("توقف و ثبت"),
            onceKey = "",
        ),
        NoticeSpec(
            id = "almost",
            channel = NoticeChannel.TIMER,
            voice = NoticeVoice.PLANNED,
            priority = 0,
            stage = NoticeStage.DESIGNED,
            nameFa = "نزدیک پایان جلسه",
            whenFa = "همان آلارمی که امروز فقط بوق کوتاه می‌زند، چند دقیقه مانده به آخر جلسه.",
            ruleFa = "چون خودت تایمر را زدی، سقف روزانه و ساعات سکوت رویش اثر ندارد.",
            actions = listOf("تمومش کن", "ادامه"),
            onceKey = "",
        ),
        NoticeSpec(
            id = "session_done",
            channel = NoticeChannel.TIMER,
            voice = NoticeVoice.PLANNED,
            priority = 0,
            stage = NoticeStage.DESIGNED,
            nameFa = "پایان جلسه",
            whenFa = "وقتی زمان برنامه‌ریزی‌شدهٔ تایمر تمام شود و خودت هنوز متوقفش نکرده باشی.",
            ruleFa = "ثبت یعنی جلسه بسته شود. ادامه یعنی همان اضافه‌کاری آرام.",
            actions = listOf("ثبت و استراحت", "ادامه می‌دم"),
            onceKey = "",
        ),
        NoticeSpec(
            id = "missed",
            channel = NoticeChannel.COACH,
            voice = NoticeVoice.COACH,
            priority = 90,
            stage = NoticeStage.ON_PHONE,
            nameFa = "پارت شروع‌نشده",
            whenFa = "۱۵ دقیقه بعد از شروع یک پارت درسی که هنوز باز است و هنوز از وقتش مانده.",
            ruleFa = "برای هر پارت فقط یک‌بار. اگر تایمر روشن باشد، تا پایان تمرکز صبر می‌کند.",
            actions = listOf("شروع", "ردش کن"),
            onceKey = "missed@{id}",
        ),
        NoticeSpec(
            id = "goal",
            channel = NoticeChannel.COACH,
            voice = NoticeVoice.COACH,
            priority = 60,
            stage = NoticeStage.ON_PHONE,
            nameFa = "هدف روزانه",
            whenFa = "همان لحظه که مطالعهٔ امروز به هدف می‌رسد. یک‌بار.",
            ruleFa = "تشویق است، نه فشار برای بیشتر خواندن.",
            actions = listOf("آمار امروز"),
            onceKey = "goal@{day}",
        ),
        NoticeSpec(
            id = "streak",
            channel = NoticeChannel.COACH,
            voice = NoticeVoice.COACH,
            priority = 70,
            stage = NoticeStage.ON_PHONE,
            nameFa = "زنجیره",
            whenFa = "ساعت ۲۰:۳۰، اگر حداقل ۳ روز جدی خوانده باشی و امروز هنوز به حد زنجیره نرسیده باشی.",
            ruleFa = "حد زنجیره همان تعریف مربی است: نصف هدف روزانه، حداقل ۳۰ دقیقه.",
            actions = listOf("یه پارت کوتاه"),
            onceKey = "streak@{day}",
        ),
        NoticeSpec(
            id = "evening",
            channel = NoticeChannel.COACH,
            voice = NoticeVoice.COACH,
            priority = 40,
            stage = NoticeStage.ON_PHONE,
            nameFa = "جمع‌بندی شب",
            whenFa = "ساعت ۲۱:۳۰، یک‌بار. اگر فردا پارتی باشد، اسم و ساعتش در متن است.",
            ruleFa = "بعد از ۲۳ دیگر نمی‌آید؛ اگر گوشی تا آن ساعت خاموش باشد، همان شب حذف می‌شود نه فردا صبح.",
            actions = listOf("بستن امروز"),
            onceKey = "evening@{day}",
        ),
        NoticeSpec(
            id = "milestone",
            channel = NoticeChannel.REPORTS,
            voice = NoticeVoice.REPORT,
            priority = 20,
            stage = NoticeStage.ON_PHONE,
            nameFa = "شمارش کنکور",
            whenFa = "روزهایی که ۱۰۰، ۶۰، ۳۰، ۱۴، ۷، ۳ یا ۱ روز مانده. ساعت ۱۰ صبح.",
            ruleFa = "بی‌صدا. از ۷ روز به آن طرف لحن عوض می‌شود: مرور، نه مطلب جدید.",
            actions = listOf("برنامهٔ امروز"),
            onceKey = "milestone@{days}",
        ),
        NoticeSpec(
            id = "weekly",
            channel = NoticeChannel.REPORTS,
            voice = NoticeVoice.REPORT,
            priority = 25,
            stage = NoticeStage.ON_PHONE,
            nameFa = "گزارش هفته",
            whenFa = "جمعه‌ها ساعت ۲۱.",
            ruleFa = "بی‌صدا و خارج از سقف ۴تایی ققنوس. اگر آن ساعت داخل تایمر باشی، تا توقف تایمر صبر می‌کند.",
            actions = listOf("آمار هفته"),
            onceKey = "weekly@{week}",
        ),
    )

    private val byId = all.associateBy { it.id }

    fun spec(id: String): NoticeSpec = byId.getValue(id)

    /** The one unprompted notice worth posting when several are due. Planned reminders are not in this contest. */
    fun chooseUnprompted(due: Collection<String>): NoticeSpec? =
        due.mapNotNull { byId[it] }
            .filter { it.voice != NoticeVoice.PLANNED }
            .maxWithOrNull(compareBy({ it.priority }, { it.id }))

    /** The facts the design review uses, so copy and tests talk about the same day. */
    fun sample(id: String): NoticeFacts = when (id) {
        "morning" -> NoticeFacts(subject = "شیمی", first = "زیست", firstMinute = 8 * 60 + 15, days = 87, goalMinutes = 240)
        "block_lead" -> NoticeFacts(name = "شیمی", category = ActivityCategory.STUDY, leadMinutes = 5, lengthMinutes = 45, startMinute = 9 * 60 + 30)
        "block_now" -> NoticeFacts(name = "شیمی", category = ActivityCategory.STUDY, lengthMinutes = 45, startMinute = 9 * 60 + 30)
        "snooze" -> NoticeFacts(name = "شیمی", category = ActivityCategory.STUDY, lengthMinutes = 45, startMinute = 9 * 60 + 30, snoozed = true)
        "focus" -> NoticeFacts(name = "شیمی · ۲۰ تست", leftMinutes = 18, lengthMinutes = 45)
        "almost" -> NoticeFacts(name = "شیمی · ۲۰ تست", leftMinutes = 5, lengthMinutes = 45)
        "session_done" -> NoticeFacts(name = "شیمی · ۲۰ تست", lengthMinutes = 45)
        "missed" -> NoticeFacts(name = "فیزیک", startMinute = 16 * 60, leftMinutes = 40)
        "goal" -> NoticeFacts(doneMinutes = 240, goalMinutes = 240)
        "streak" -> NoticeFacts(streak = 6)
        "evening" -> NoticeFacts(doneMinutes = 180, goalMinutes = 240, first = "ادبیات", firstMinute = 8 * 60)
        "milestone" -> NoticeFacts(days = 30)
        "weekly" -> NoticeFacts(doneMinutes = 1260, subject = "زیست")
        else -> NoticeFacts()
    }

    /** Clock times the later scheduler should use. Kept here so the design and the alarm code cannot drift. */
    object Windows {
        const val MORNING_FROM = 6 * 60 + 30
        const val MORNING_UNTIL = 11 * 60
        const val MISSED_AFTER_MINUTES = 15
        const val STREAK_AT = 20 * 60 + 30
        const val EVENING_AT = 21 * 60 + 30
        const val WEEKLY_AT = 21 * 60
        /** java.time.DayOfWeek.FRIDAY */
        const val WEEKLY_DOW = 5
        const val MILESTONE_AT = 10 * 60
        val MILESTONE_DAYS = listOf(100, 60, 30, 14, 7, 3, 1)
    }
}
