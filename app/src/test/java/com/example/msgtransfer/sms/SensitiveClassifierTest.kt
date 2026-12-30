package com.example.msgtransfer.sms

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveClassifierTest {

    private val person = "+79012344567"

    @Test
    fun confirmationCodes_areSensitive() {
        assertTrue(SensitiveClassifier.isSensitive(person, "Ваш код подтверждения: 123456"))
        assertTrue(SensitiveClassifier.isSensitive(person, "Your verification code is 4821"))
        assertTrue(SensitiveClassifier.isSensitive(person, "Код 123-456. Никому не сообщайте."))
        assertTrue(SensitiveClassifier.isSensitive(person, "Одноразовый пароль 90211 для входа"))
        assertTrue(SensitiveClassifier.isSensitive(person, "G-481516 is your OTP"))
    }

    @Test
    fun bankSenders_areSensitive_whateverTheText() {
        assertTrue(SensitiveClassifier.isSensitive("900", "Добрый день"))
        assertTrue(SensitiveClassifier.isSensitive("Tinkoff", "Добрый день"))
        assertTrue(SensitiveClassifier.isSensitive("ALFA-BANK", "Добрый день"))
        assertTrue(SensitiveClassifier.isSensitive(" Sberbank ", "Добрый день"))
    }

    @Test
    fun bankTexts_areSensitive() {
        assertTrue(SensitiveClassifier.isSensitive(person, "Покупка 500р MAGNIT. Баланс 1200р"))
        assertTrue(SensitiveClassifier.isSensitive(person, "MIR-1234 14:02 списание"))
        assertTrue(SensitiveClassifier.isSensitive(person, "Карта *1234: операция отклонена"))
        assertTrue(SensitiveClassifier.isSensitive(person, "Зачисление 15 000 руб. на счёт"))
        assertTrue(SensitiveClassifier.isSensitive(person, "Payment of \$20 was declined"))
    }

    @Test
    fun ordinaryMessages_areNotSensitive() {
        assertFalse(SensitiveClassifier.isSensitive(person, "Привет, как дела? Буду в 18:30"))
        assertFalse(SensitiveClassifier.isSensitive(person, "Встреча перенесена на 2025 год"))
        assertFalse(SensitiveClassifier.isSensitive(person, "Заказ 12345 готов к выдаче"))
        assertFalse(SensitiveClassifier.isSensitive(person, "Купи картошку и 5 раз позвони"))
        assertFalse(SensitiveClassifier.isSensitive("Apteka", "Скидка 500 руб на заказ"))
    }

    @Test
    fun wordsThatOnlyStartLikeCodeWords_areNotSensitive() {
        assertFalse(SensitiveClassifier.isSensitive(person, "Кодекс 2024 года уже в продаже"))
        assertFalse(SensitiveClassifier.isSensitive(person, "Decoder 1234 shipped"))
    }

    @Test
    fun codeWordWithoutDigits_isNotSensitive() {
        assertFalse(SensitiveClassifier.isSensitive(person, "Напомни код от домофона"))
    }
}
