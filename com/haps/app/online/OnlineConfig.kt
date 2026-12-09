package com.haps.app.online

/** Where the Haps backend lives. The bot link normally comes from the server (/ping -> bot_url). */
object OnlineConfig {
    const val BASE_URL = "https://mehdibaneshi.ir/haps"
    /** Used only if the server could not be reached; the Telegram sign-up bot. */
    const val FALLBACK_BOT_URL = "https://t.me/TheHapsbot"
}
