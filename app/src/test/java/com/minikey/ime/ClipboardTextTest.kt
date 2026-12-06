package com.minikey.ime

import org.junit.Assert.*
import org.junit.Test

class ClipboardTextTest {
    @Test fun extractsOneExplicitCandidate() {
        assertEquals("041209", ClipboardText.code("Mã đăng nhập của bạn: 041209"))
        assertEquals("728145", ClipboardText.code("728145"))
    }
    @Test fun refusesAmbiguousAndPhoneNumbers() {
        assertNull(ClipboardText.code("Mã 123456 hoặc 654321"))
        assertNull(ClipboardText.code("0912345678"))
        assertNull(ClipboardText.code("123"))
        assertNull(ClipboardText.code("abcdef"))
    }
    @Test fun refusesOversizedInput() {
        assertNull(ClipboardText.code("a".repeat(2001) + " 123456"))
    }
}
