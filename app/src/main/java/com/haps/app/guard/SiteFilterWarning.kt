package com.haps.app.guard

import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.haps.app.R

/** Shows a short-lived warning only over the browser currently in use. */
internal class SiteFilterWarning(
    private val context: Context,
    private val handler: Handler,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val usage = context.getSystemService(UsageStatsManager::class.java)
    private var panel: View? = null
    private var foreground: String? = null
    private var foregroundClass: String? = null
    private var lastEvent = 0L
    private var lastCheck = 0L
    private var nextWarning = 0L

    fun show() {
        val elapsed = SystemClock.elapsedRealtime()
        if (panel != null || elapsed < nextWarning || !FocusLock.ready(context) || !canShow()) return
        val browser = foregroundPackage() ?: return
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://haps-browser-check.invalid"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        if (context.packageManager.queryIntentActivities(web, PackageManager.MATCH_ALL)
                .none { it.activityInfo.packageName == browser }) return

        val root = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            setBackgroundColor(0xE6090B0F.toInt())
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(16), dp(18), dp(12))
            background = GradientDrawable().apply {
                setColor(0xFF1E222D.toInt())
                cornerRadius = dp(24).toFloat()
            }
        }
        card.addView(ImageView(context).apply {
            setImageResource(R.drawable.phoenix_focused)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, dp(76), dp(76))
        card.addView(label("این سایت بسته است", 22f, Color.WHITE))
        card.addView(label("فیلتر تا پایان مهلت یک‌ساعته فعال است.", 15f, 0xFFE0E2E9.toInt()))
        card.addView(Button(context).apply {
            text = "برگشت به صفحهٔ اصلی"
            setOnClickListener {
                close()
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }, -1, -2)
        card.addView(Button(context).apply {
            text = "بستن پیام"
            setOnClickListener { close() }
        }, -1, -2)
        root.addView(card, LinearLayout.LayoutParams(-1, -2))

        val layout = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        if (runCatching { windows.addView(root, layout) }.isFailure) return
        panel = root
        nextWarning = elapsed + 15_000
        val expires = elapsed + 8_000
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (panel !== root) return
                if (SystemClock.elapsedRealtime() >= expires || !canShow() || foregroundPackage() != browser) {
                    close()
                } else {
                    handler.postDelayed(this, 500)
                }
            }
        }, 500)
    }

    private fun canShow() = context.getSystemService(PowerManager::class.java).isInteractive &&
        !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun foregroundPackage(): String? {
        val now = System.currentTimeMillis()
        if (lastCheck > now) {
            lastCheck = 0L
            lastEvent = 0L
            foregroundClass = null
            foreground = null
        }
        val since = if (lastCheck == 0L) now - 60 * 60_000L else lastCheck - 1_000
        val events = usage.queryEvents(since, now) ?: return null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.timeStamp <= lastEvent) continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    foreground = event.packageName
                    foregroundClass = event.className
                    lastEvent = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (foreground == event.packageName && foregroundClass == event.className) {
                        foreground = null
                        foregroundClass = null
                        lastEvent = event.timeStamp
                    }
                }
            }
        }
        lastCheck = now
        return foreground
    }

    private fun label(message: String, size: Float, color: Int) = TextView(context).apply {
        text = message
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        setPadding(0, dp(2), 0, dp(9))
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    fun close() {
        panel?.let { runCatching { windows.removeViewImmediate(it) } }
        panel = null
    }
}