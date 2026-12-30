package com.example.msgtransfer.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class SenderMaskerTest {

    @Test
    fun fullNumber_keepsThreeFirstAndFourLastDigits() {
        assertEquals("+790****4567", SenderMasker.mask("+79012344567"))
        assertEquals("890****4567", SenderMasker.mask("89012344567"))
    }

    @Test
    fun formattedNumber_isMaskedByDigits() {
        assertEquals("+790****4567", SenderMasker.mask("+7 (901) 234-45-67"))
    }

    @Test
    fun shorterNumber_keepsFewerDigits() {
        assertEquals("12****67", SenderMasker.mask("1234567"))
        assertEquals("90****67", SenderMasker.mask("9012344567"))
    }

    @Test
    fun maskNeverContainsHiddenDigits() {
        val masked = SenderMasker.mask("+79012344567")
        assertEquals(false, masked.contains("1234"))
    }

    @Test
    fun shortServiceNumbers_areUnchanged() {
        assertEquals("900", SenderMasker.mask("900"))
        assertEquals("123456", SenderMasker.mask("123456"))
    }

    @Test
    fun alphanumericSenders_areUnchanged() {
        assertEquals("Sberbank", SenderMasker.mask("Sberbank"))
        assertEquals("Shop24", SenderMasker.mask("Shop24"))
        assertEquals("", SenderMasker.mask(""))
    }
}
