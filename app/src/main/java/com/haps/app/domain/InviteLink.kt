package com.haps.app.domain

/** Group invite links. Plain Kotlin so it can be unit-tested. */
object InviteLink {
    private val LINK = Regex("""(?:haps://join/|https?://[^\s/]+/(?:haps/)?g/)([A-Za-z0-9]{8})(?![A-Za-z0-9])""")
    private val BARE = Regex("[A-Za-z0-9]{8}")

    /** The group code inside a link ("haps://join/CODE", "https://host/haps/g/CODE"), a whole pasted message, or a typed bare code. Null if none. */
    fun extract(text: String): String? {
        LINK.find(text)?.let { return it.groupValues[1].uppercase() }
        val bare = text.trim().replace(" ", "")
        return if (BARE.matches(bare)) bare.uppercase() else null
    }
}
