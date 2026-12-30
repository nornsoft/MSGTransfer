package com.example.msgtransfer.sms

import java.util.Locale

/**
 * Heuristic that recognises confirmation codes and bank messages.
 *
 * It is deliberately biased towards "sensitive": a false positive only means that a message is
 * not forwarded. A message it does not recognise is forwarded as an ordinary one.
 */
object SensitiveClassifier {

    private const val START = "(?<![\\p{L}\\p{N}])"
    private const val END = "(?![\\p{L}\\p{N}])"

    private val CODE_WORD = Regex(
        START + "(?:код|кода|коду|кодом|коде|коды|кодов|пароль|пароля|паролем|пароли|пин|pin|" +
            "code|codes|otp|password|passcode|cvv|cvc|verification|" +
            "одноразов\\p{L}*|подтвержд\\p{L}*)" + END
    )

    /** A group of 4 to 8 digits, or two groups of three such as `123-456`. */
    private val CODE_DIGITS = Regex("(?<![0-9])(?:[0-9]{4,8}|[0-9]{3}[- ][0-9]{3})(?![0-9])")

    private val BANK_SENDERS = listOf(
        "sber", "сбер", "tinkoff", "тинькофф", "tbank", "t-bank", "alfa", "альфа", "vtb", "втб",
        "bank", "банк", "raiffeisen", "gpb", "psb", "rshb", "sovcom", "otkritie", "mkb", "qiwi",
        "yoomoney", "paypal",
    )
    private val BANK_SHORT_NUMBERS = setOf("900")

    /** A masked card number such as `*1234`, `VISA1234` or `карта 1234`. */
    private val CARD = Regex(
        "(?:\\*{1,4}|•{2,4}|x{2,4})\\s?[0-9]{4}(?![0-9])|" +
            START + "(?:visa|mir|мир|ecmc|maes|mastercard)-?[0-9]{4}(?![0-9])|" +
            START + "карт\\p{L}{1,2}\\s?\\*{0,4}[0-9]{4}(?![0-9])"
    )

    private val BANK_WORD = Regex(
        START + "(?:баланс\\p{L}{0,2}|остат\\p{L}{1,3}|списан\\p{L}{1,3}|зачислен\\p{L}{1,3}|" +
            "покупк\\p{L}|перевод\\p{L}{0,2}|оплат\\p{L}{1,3}|плат[её]ж\\p{L}{0,3}|" +
            "пополнен\\p{L}{1,3}|сч[её]т\\p{L}{0,2}|карт\\p{L}{1,3}|кредит\\p{L}{0,3}|" +
            "снят\\p{L}{1,3}|balance|payment|purchase|transaction|withdrawal|debited|credited|" +
            "card|account|transfer)" + END
    )

    /** An amount with a currency, such as `500р`, `1 200 руб.` or `$20`. */
    private val MONEY = Regex(
        "[0-9][0-9 .,]*\\s?(?:₽|\\$|€|(?:руб\\p{L}{0,4}|р|rub|rur|usd|eur)\\.?" + END + ")|" +
            "[₽\\$€]\\s?[0-9]"
    )

    fun isSensitive(sender: String, text: String): Boolean {
        // The sender check is the cheapest one: it may save running the patterns over the text.
        if (isBankSender(sender)) return true
        val body = text.lowercase(Locale.ROOT)
        return isCode(body) || isBankText(body)
    }

    private fun isCode(body: String): Boolean =
        CODE_WORD.containsMatchIn(body) && CODE_DIGITS.containsMatchIn(body)

    private fun isBankSender(sender: String): Boolean {
        val name = sender.trim().lowercase(Locale.ROOT)
        return name in BANK_SHORT_NUMBERS || BANK_SENDERS.any { name.contains(it) }
    }

    private fun isBankText(body: String): Boolean =
        CARD.containsMatchIn(body) ||
            (BANK_WORD.containsMatchIn(body) && MONEY.containsMatchIn(body))
}
