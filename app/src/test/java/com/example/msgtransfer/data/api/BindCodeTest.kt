package com.example.msgtransfer.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BindCodeTest {

    @Test
    fun sanitize_keepsDigitsOnly() {
        assertEquals("12345678", BindCode.sanitize("12 34-56 78"))
        assertEquals("1234", BindCode.sanitize("/bind 1234"))
        assertEquals("", BindCode.sanitize("abc"))
    }

    @Test
    fun sanitize_cutsToEightDigits() {
        assertEquals("12345678", BindCode.sanitize("1234567890"))
    }

    @Test
    fun sanitize_dropsNonAsciiDigits() {
        assertEquals("", BindCode.sanitize("١٢٣٤٥٦٧٨"))
    }

    @Test
    fun isValid_requiresExactlyEightAsciiDigits() {
        assertTrue(BindCode.isValid("12345678"))
        assertTrue(BindCode.isValid("00000000"))
        assertFalse(BindCode.isValid(""))
        assertFalse(BindCode.isValid("1234567"))
        assertFalse(BindCode.isValid("123456789"))
        assertFalse(BindCode.isValid("1234567a"))
        assertFalse(BindCode.isValid("١٢٣٤٥٦٧٨"))
    }
}
