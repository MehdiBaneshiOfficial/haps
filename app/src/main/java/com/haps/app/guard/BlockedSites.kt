package com.haps.app.guard

import android.content.Context
import java.net.IDN
import java.net.URI
import java.util.Locale

object BlockedSites {
    private val words = listOf("porn", "xvideos", "xnxx", "xhamster", "xxx", "redtube", "youporn", "hentai",
        "brazzers", "spankbang", "chaturbate", "onlyfans", "stripchat", "bongacams", "livejasmin",
        "eporner", "tnaflix", "beeg.com", "rule34", "sexvid")

    fun custom(c: Context): Set<String> =
        c.getSharedPreferences("guard", Context.MODE_PRIVATE).getStringSet("sites", emptySet()).orEmpty()

    fun add(c: Context, input: String): Boolean {
        val value = input.trim()
        val site = runCatching {
            val address = if ("://" in value) value else "https://$value"
            val authority = URI(address).rawAuthority ?: return false
            if ('@' in authority) return false
            IDN.toASCII(authority.substringBefore(':').trimEnd('.'), IDN.USE_STD3_ASCII_RULES)
                .lowercase(Locale.ROOT)
        }.getOrNull()?.removePrefix("www.") ?: return false
        if ('.' !in site || site.substringAfterLast('.').none { it.isLetter() }) return false
        c.getSharedPreferences("guard", Context.MODE_PRIVATE).edit()
            .putStringSet("sites", custom(c) + site).apply()
        return true
    }

    fun blocked(c: Context, host: String) =
        words.any { it in host } || custom(c).any { host == it || host.endsWith(".$it") }
}

/** Share the same hostname interpretation for typed navigation and WebView requests. */
internal fun browserHost(url: String): String? = runCatching {
    val parsed = URI(url)
    if (!parsed.scheme.equals("https", ignoreCase = true)) return null
    val authority = parsed.rawAuthority ?: return null
    if (authority.any { it == '@' || it == '%' || it == '[' }) return null
    val host = IDN.toASCII(authority.removeSuffix(":443").trimEnd('.'), IDN.USE_STD3_ASCII_RULES)
        .lowercase(Locale.ROOT)
    host.takeIf { '.' in it && it.substringAfterLast('.').any(Char::isLetter) }
}.getOrNull()