package com.example.msgtransfer.work

import org.junit.Assert.assertEquals
import org.junit.Test

class BackoffTest {

    @Test
    fun failureDelay_doublesFromFiveSeconds() {
        assertEquals(5_000L, Backoff.failureDelay(1, null))
        assertEquals(10_000L, Backoff.failureDelay(2, null))
        assertEquals(20_000L, Backoff.failureDelay(3, null))
        assertEquals(160_000L, Backoff.failureDelay(6, null))
    }

    @Test
    fun failureDelay_isCappedAtFiveMinutes() {
        assertEquals(300_000L, Backoff.failureDelay(7, null))
        assertEquals(300_000L, Backoff.failureDelay(100, null))
        assertEquals(300_000L, Backoff.failureDelay(Int.MAX_VALUE, null))
    }

    @Test
    fun failureDelay_treatsNonPositiveAttemptAsFirst() {
        assertEquals(5_000L, Backoff.failureDelay(0, null))
        assertEquals(5_000L, Backoff.failureDelay(-3, null))
    }

    @Test
    fun failureDelay_respectsLongerServerDelay() {
        assertEquals(120_000L, Backoff.failureDelay(1, 120))
        assertEquals(600_000L, Backoff.failureDelay(7, 600))
    }

    @Test
    fun failureDelay_ignoresShorterOrInvalidServerDelay() {
        assertEquals(300_000L, Backoff.failureDelay(7, 10))
        assertEquals(5_000L, Backoff.failureDelay(1, 0))
        assertEquals(5_000L, Backoff.failureDelay(1, -5))
    }

    @Test
    fun rateLimitDelay_usesServerValueOrOneMinute() {
        assertEquals(30_000L, Backoff.rateLimitDelay(30))
        assertEquals(60_000L, Backoff.rateLimitDelay(null))
        assertEquals(60_000L, Backoff.rateLimitDelay(0))
    }

    @Test
    fun serverDelay_isCappedAtOneDay() {
        assertEquals(86_400_000L, Backoff.rateLimitDelay(Long.MAX_VALUE))
        assertEquals(86_400_000L, Backoff.failureDelay(1, 1_000_000_000L))
    }
}
