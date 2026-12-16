package com.haps.app.guard

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast

/** فقط نوار آدرس مرورگر را روی خود گوشی می‌خواند؛ چیزی ذخیره یا ارسال نمی‌شود. */
class SiteBlockService : AccessibilityService() {
    private val bars = mapOf(
        "com.android.chrome" to "url_bar", "com.brave.browser" to "url_bar", "com.microsoft.emmx" to "url_bar",
        "org.mozilla.firefox" to "mozac_browser_toolbar_url_view",
        "com.sec.android.app.sbrowser" to "location_bar_edit_text", "com.opera.browser" to "url_field"
    )
    private var lastBlock = 0L

    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { instance = null; web = null; super.onDestroy() }

    /** اگر صفحه دو‌نیمه باشد، بسته‌ی همه‌ی پنجره‌های دیده‌شده؛ وگرنه خالی */
    fun splitApps(): List<String> {
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        return if (apps.size < 2) emptyList() else apps.mapNotNull { it.root?.packageName?.toString() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        val id = bars[pkg] ?: return
        val node = rootInActiveWindow?.findAccessibilityNodeInfosByViewId("$pkg:id/$id")?.firstOrNull() ?: return
        if (node.isFocused) return   // هنوز در حال تایپ است
        val host = node.text?.toString().orEmpty().trim().lowercase()
            .substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':')
        val isHost = '.' in host && ' ' !in host
        // نسخه‌ی وب هم مثل خود اپ دروازه و تایمر می‌گیرد
        web = if (!isHost) null else webApps.entries.firstOrNull { host == it.key || host.endsWith("." + it.key) }?.value
        if (!isHost || !blocked(this, host)) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlock < 800) return
        // بار اول برمی‌گردد؛ اگر صفحه همان‌جا ماند، به خانه می‌رود
        performGlobalAction(if (now - lastBlock < 4000) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        lastBlock = now
        Toast.makeText(this, "این سایت بسته‌ست. تو برای چیز بهتری این‌جایی 🌱", Toast.LENGTH_LONG).show()
    }

    override fun onInterrupt() {}

    companion object {
        var instance: SiteBlockService? = null
        var web: String? = null
        val browsers = setOf("com.android.chrome", "com.brave.browser", "com.microsoft.emmx",
            "org.mozilla.firefox", "com.sec.android.app.sbrowser", "com.opera.browser")
        private val webApps = mapOf("instagram.com" to "com.instagram.android",
            "youtube.com" to "com.google.android.youtube", "web.telegram.org" to "org.telegram.messenger")

        private val words = listOf("porn", "xvideos", "xnxx", "xhamster", "xxx", "redtube", "youporn", "hentai",
            "brazzers", "spankbang", "chaturbate", "onlyfans", "stripchat", "bongacams", "livejasmin",
            "eporner", "tnaflix", "beeg.com", "rule34", "sexvid")

        fun custom(c: Context): Set<String> =
            c.getSharedPreferences("guard", Context.MODE_PRIVATE).getStringSet("sites", emptySet()).orEmpty()

        fun add(c: Context, input: String) {
            val site = input.trim().lowercase().substringAfter("://").substringBefore('/').removePrefix("www.")
            if ('.' in site) c.getSharedPreferences("guard", Context.MODE_PRIVATE).edit()
                .putStringSet("sites", custom(c) + site).apply()
        }

        fun blocked(c: Context, host: String) =
            words.any { it in host } || custom(c).any { host == it || host.endsWith(".$it") }
    }
}
