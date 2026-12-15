package com.haps.app

import com.haps.app.domain.InviteLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteLinkTest {
    @Test fun appLink() = assertEquals("ABCD2345", InviteLink.extract("haps://join/ABCD2345"))
    @Test fun webLink() = assertEquals("ABCD2345", InviteLink.extract("https://mehdibaneshi.ir/haps/g/abcd2345"))
    @Test fun webLinkWithQuery() = assertEquals("ABCD2345", InviteLink.extract("https://mehdibaneshi.ir/haps/g/ABCD2345?x=1"))
    @Test fun bareCodeTypedWithSpaces() = assertEquals("ABCD2345", InviteLink.extract("  abcd 2345 "))
    @Test fun wholeSharedMessage() =
        assertEquals("ABCD2345", InviteLink.extract("بیا با هم درس بخونیم! به گروه «تیم ۱۰+» بپیوند:\nhttps://mehdibaneshi.ir/haps/g/ABCD2345\n"))
    @Test fun tooShortOrTooLong() {
        assertNull(InviteLink.extract("ABC123"))
        assertNull(InviteLink.extract("https://mehdibaneshi.ir/haps/g/ABCD23456"))
    }
    @Test fun unrelatedLinkIsRejected() {
        assertNull(InviteLink.extract("https://example.com/page/ABCD2345"))
        assertNull(InviteLink.extract(""))
    }
}
