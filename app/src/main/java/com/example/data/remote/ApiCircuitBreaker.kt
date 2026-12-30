package com.example.data.remote

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * হালকা ও রিয়েল ক্লায়েন্ট-সাইড সার্কিট ব্রেকার।
 * কোনো বাহ্যিক সার্ভিস বারবার ব্যর্থ হলে নির্দিষ্ট সময়ের জন্য অপ্রয়োজনীয় কল আটকে রেখে
 * অ্যাপকে দ্রুত ও স্থিতিশীল রাখে।
 */
class ApiCircuitBreaker(
    private val failureThreshold: Int = 4,
    private val openCooldownMs: Long = 60_000L,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val consecutiveFailures = AtomicInteger(0)
    private val openedAtMs = AtomicLong(0L)

    fun allowRequest(): Boolean {
        val openedAt = openedAtMs.get()
        if (openedAt == 0L) return true
        val elapsed = nowMsProvider() - openedAt
        return elapsed >= openCooldownMs
    }

    fun isOpen(): Boolean = !allowRequest()

    fun recordSuccess() {
        consecutiveFailures.set(0)
        openedAtMs.set(0L)
    }

    fun recordFailure() {
        val count = consecutiveFailures.incrementAndGet()
        if (count >= failureThreshold) {
            openedAtMs.set(nowMsProvider())
        }
    }

    fun remainingCooldownSeconds(): Long {
        val openedAt = openedAtMs.get()
        if (openedAt == 0L) return 0L
        val rem = openCooldownMs - (nowMsProvider() - openedAt)
        return (rem / 1000L).coerceAtLeast(0L)
    }
}
