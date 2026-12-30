package com.example.msgtransfer.sms

/**
 * Hides the middle of a phone number: `+79012344567` becomes `+790****4567`.
 *
 * Alphanumeric sender names and short service numbers (fewer than [MIN_DIGITS] digits) are
 * returned unchanged: they do not identify a person.
 */
object SenderMasker {

    private const val MIN_DIGITS = 7
    private const val FULL_NUMBER_DIGITS = 11
    private val PHONE = Regex("^\\+?[0-9][0-9 ()\\-]*$")

    fun mask(sender: String): String {
        val trimmed = sender.trim()
        if (!PHONE.matches(trimmed)) return sender
        val digits = trimmed.filter { it in '0'..'9' }
        if (digits.length < MIN_DIGITS) return sender
        // Shorter numbers keep fewer digits, so that at least three stay hidden.
        val (head, tail) = if (digits.length >= FULL_NUMBER_DIGITS) 3 to 4 else 2 to 2
        val plus = if (trimmed.startsWith("+")) "+" else ""
        return plus + digits.take(head) + "****" + digits.takeLast(tail)
    }
}
