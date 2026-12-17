package com.haps.app.reminders

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.haps.app.HapsApp
import com.haps.app.MainActivity
import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityStatus
import com.haps.app.domain.*
import com.haps.app.guard.MentorActivity
import com.haps.app.guard.Routines
import com.haps.app.guard.RoutineSuggestions
import com.haps.app.guard.Sleep
import com.haps.app.guard.StudyGoal
import com.haps.app.guard.DailyGoal
import com.haps.app.guard.DayPlanOffers
import com.haps.app.timer.TimerController
import com.haps.app.ui.components.PhoenixMood
import com.haps.app.ui.components.phoenix
import com.haps.app.util.Alarms
import com.haps.app.util.LocalSettings
import com.haps.app.util.NotifyLog
import com.haps.app.util.Notifications
import com.haps.app.util.toPersianDigits
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first

/** صدای استاد هاپس بیرون از برنامه: هر ۱۵ دقیقه نگاه می‌کند چه چیزی را باید به کاربر بگوید. */
object CoachNotices {
    const val ACTION_TICK = "com.haps.app.reminders.COACH_TICK"
    private const val EVERY = 15 * 60_000L

    fun arm(c: Context, delay: Long = 60_000L) {
        val pi = PendingIntent.getBroadcast(
            c, 101, Intent(c, ReminderReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        Alarms.schedule(c, System.currentTimeMillis() + delay, pi)
    }

    suspend fun tick(app: HapsApp) {
        arm(app, EVERY)
        Sleep.refresh(app)
        StudyGoal.refresh(app)
        // یادگیریِ آخر شب: سرنوشت پارت‌های پیشنهادیِ روزهای تمام‌شده
        DayPlanOffers.settle(app)
        if (!LocalSettings.reminderEnabled.value) return
        val today = LocalDate.now()
        val day = today.toEpochDay()
        val minute = LocalTime.now().let { it.hour * 60 + it.minute }
        app.repository.materialize(today, today.plusDays(7))
        val data = app.repository.observeRange(today.minusDays(30), today.plusDays(1)).first()
        val study = StatsEngine.spans(data.activities, data.entries).filter { it.cat == ActivityCategory.STUDY }
        val perDay = study.groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.minutes } }
        val goal = DailyGoal.current(app)
        val done = perDay[day] ?: 0
        var streak = 0
        while ((perDay[day - 1 - streak] ?: 0) >= CoachSchedule.streakMinimum(goal)) streak++

        val todays = data.activities.filter { it.dateEpochDay == day && it.category != ActivityCategory.SLEEP }
            .sortedBy { it.startMinute }
        val open = todays.filter { it.status == ActivityStatus.PENDING }
        val missed = open.firstOrNull {
            it.category == ActivityCategory.STUDY && minute >= it.startMinute + 15 && minute < it.endMinute &&
                !sent(app, "missed@${it.id}")
        }
        val examDays = LocalSettings.examDay.value?.let { (it - day).toInt() }?.takeIf { it > 0 } ?: 0
        val routines = Routines.all(app)
        val bed = Sleep.tonight(app)

        // ۱) قرارهای شخصی خودِ کاربر: ساعت سکوت و سقف روزانه ندارند
        Routines.due(app)?.let {
            once(app, "routine@${it.name}@$day") {
                post(app, 2001, "وقتِ ${it.name} 🗓️", "${it.length} دقیقه، همین الان. زنجیره‌ات منتظر امروزه.", pose = NotificationAppearance.coach("routine", PhoenixMood.FOCUSED))
            }
        }
        if (bed != null) {
            if (CoachSchedule.within(minute, bed - 30, 45)) {
                val night = if (minute < 720) day - 1 else day
                once(app, "bedtime@$night") {
                    post(app, 2002, "کم‌کم وقت خوابه 🌙", "خاموشی امشب ${Sleep.text(bed)}. گوشی رو بذار کنار و نور رو کم کن.", mentor = true, pose = PhoenixMood.SLEEPING)
                }
            }
            if (minute in 540 until 1320) once(app, "bedplan@$bed") {
                post(app, 2003, "برنامه‌ی خوابت تنظیم شد 🌙", "خاموشی جدید: ${Sleep.text(bed)}. ${Sleep.why(app)}", mentor = true, pose = PhoenixMood.SLEEPING)
            }
        }

        // پیشنهاد روتین: حداکثر هفته‌ای یک‌بار، عصرها
        if (minute in 1020 until 1200 && study.isNotEmpty()) once(app, "idea@${day / 7}") {
            RoutineSuggestions.load(app).firstOrNull()?.let {
                post(app, 2004, "یه پیشنهاد برات دارم 💡", "${it.idea.title}، هر روز ${it.idea.minutes} دقیقه. ببین و اگه خواستی تأیید کن.", mentor = true)
            } ?: false
        }

        // ۳) برنامه‌ی روزانه (مرحله‌ی ۶): صبح بعد از هدف مطالعه، کاربر با اعلان خبردار می‌شود
        if (minute in 300 until 720 && !DailyGoal.shouldAsk(app) && !DayPlanOffers.decided(app)) {
            once(app, "dayplan@$day") {
                val prop = DayPlanOffers.load(app)
                if (prop.parts.isEmpty()) false else post(
                    app, 2005, "برنامه‌ی امروز آماده‌ست ✨",
                    "برای امروز ${prop.parts.size} پارت (${prop.placedMinutes} دقیقه) در ساعات خالی‌ات پیدا کردم. یه نگاه بنداز و تأیید کن.", pose = PhoenixMood.REPLAN,
                )
            }
        }

        // عقب افتاده؟ بقیه‌ی روز دوباره چیده می‌شود؛ حداکثر یک‌بار در روز
        if (minute in 900 until 1230) once(app, "replan@$day") {
            val skippedToday = todays.count { it.category == ActivityCategory.STUDY && it.status == ActivityStatus.SKIPPED }
            val behind = goal - done
            if (skippedToday > 0 && behind >= 60) {
                val prop = DayPlanOffers.load(app)
                if (prop.parts.isEmpty()) false else {
                    DayPlanOffers.requestReplan(app)
                    post(app, 2006, "عقب افتادی؛ اشکال نداره 🌱", "بقیه‌ی امروز رو دوباره می‌چینم: ${prop.parts.size} پارت در ساعات خالی جا می‌شه. تأییدش کن.", pose = PhoenixMood.REPLAN)
                }
            } else false
        }

        // ۲) حرف‌های ققنوس: در هر نوبت حداکثر یکی
        val state = CoachSchedule.State(
            minute, today.dayOfWeek == DayOfWeek.FRIDAY, done, goal, streak, examDays, missed != null,
        )
        fun key(id: String) = NoticeCatalog.spec(id).onceKey
            .replace("{day}", "$day").replace("{week}", "${(day + 2) / 7}")
            .replace("{days}", "$examDays").replace("{id}", "${missed?.id}")
        val spec = NoticeCatalog.chooseUnprompted(CoachSchedule.due(state).filter { !sent(app, key(it)) }) ?: return
        val gate = NotifyPolicy.allowsPush(spec.voice, minute, NotifyLog.coachSentToday(app, day), TimerController.session.value != null)
        if (gate != PushGate.ALLOW) return

        val tomorrow = data.activities
            .filter { it.dateEpochDay == day + 1 && it.category == ActivityCategory.STUDY }.minByOrNull { it.startMinute }
        val first = if (spec.id == "evening") tomorrow else open.firstOrNull { it.endMinute > minute }
        val facts = NoticeFacts(
            name = missed?.title.orEmpty(), startMinute = missed?.startMinute ?: 0,
            leftMinutes = missed?.let { it.endMinute - minute } ?: 0,
            doneMinutes = done, goalMinutes = goal, streak = streak, days = examDays,
            first = first?.title.orEmpty(), firstMinute = first?.startMinute ?: 0,
        )
        val poolKey = NotificationCopy.poolKey(spec.id, facts)
        val text = NotificationCopy.render(spec.id, facts, NotifyLog.recent(app, poolKey), System.currentTimeMillis())
        // صبح: کاربر ببیند امروز چه چیزی برایش در نظر گرفته شده
        val body = if (spec.id != "morning") text.body else buildString {
            append(text.body)
            append("\n\nبرنامه‌ای که امروز برات دارم:")
            if (todays.isEmpty()) append("\n• هنوز پارتی نچیدی.")
            todays.take(5).forEach { append("\n• ${Sleep.text(it.startMinute)} ${it.title}") }
            if (todays.size > 5) append("\n• و ${todays.size - 5} مورد دیگه")
            routines.forEach { append("\n🗓️ ${Sleep.text(it.start)} ${it.name}") }
            append("\n📈 هدف مطالعه‌ی امروز: $goal دقیقه")
            if (bed != null) append("\n🌙 خاموشی ${Sleep.text(bed)}")
        }
        val shown = post(app, 2100 + spec.priority, text.title, body, spec.channel,
            mentor = spec.id == "morning", pose = NotificationAppearance.coach(spec.id, text.mood.phoenix()))
        if (!shown) return
        mark(app, key(spec.id))
        NotifyLog.remember(app, text.poolKey, text.index)
        if (spec.voice == NoticeVoice.COACH) NotifyLog.recordCoachSent(app, day)
    }

    private fun sp(c: Context) = c.getSharedPreferences("haps_once", Context.MODE_PRIVATE)
    private fun sent(c: Context, key: String) = sp(c).contains(key)
    private fun mark(c: Context, key: String) = sp(c).edit().putBoolean(key, true).apply()
    private inline fun once(c: Context, key: String, send: () -> Boolean) {
        if (!sent(c, key) && send()) mark(c, key)
    }

    @SuppressLint("MissingPermission")
    private fun post(
        c: Context, id: Int, title: String, body: String,
        channel: NoticeChannel = NoticeChannel.COACH, mentor: Boolean = false, pose: PhoenixMood = PhoenixMood.THINKING,
    ): Boolean {
        val nm = NotificationManagerCompat.from(c)
        if (!nm.areNotificationsEnabled()) return false
        val target = if (mentor) MentorActivity::class.java else MainActivity::class.java
        val open = PendingIntent.getActivity(
            c, id, Intent(c, target).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val channelId = if (channel == NoticeChannel.REPORTS) Notifications.CHANNEL_REPORTS else Notifications.CHANNEL_COACH
        val text = body.toPersianDigits()
        nm.notify(
            id,
            NotificationAppearance.apply(
                NotificationCompat.Builder(c, channelId), c, title.toPersianDigits(), text, pose,
            )
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        return true
    }
}
