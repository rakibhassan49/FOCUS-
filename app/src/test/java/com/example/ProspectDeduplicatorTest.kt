package com.example

import com.example.data.model.Prospect
import com.example.data.remote.ApiCircuitBreaker
import com.example.domain.prospect.ProspectDeduplicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProspectDeduplicatorTest {

    @Test
    fun deduplicate_collapsesOfflineAndCloudRecordWithSameNormalizedPhone_preferringCloudDoc() {
        val offline = Prospect(
            id = "offline_abc123",
            ownerUid = "u1",
            namePrimary = "রহিম",
            phones = listOf("01711-223344"),
            normalizedPhones = listOf("01711223344"),
            status = "LEAD",
            createdEpochMs = 1_000L
        )
        val cloud = Prospect(
            id = "cloud_xyz999",
            ownerUid = "u1",
            namePrimary = "মোঃ রহিম উদ্দিন",
            phones = listOf("+8801711223344"),
            normalizedPhones = listOf("01711223344"),
            status = "PLAN_SHOWN",
            occupation = "ব্যাবসা",
            createdEpochMs = 2_000L
        )

        val result = ProspectDeduplicator.deduplicate(listOf(offline, cloud))
        assertEquals(1, result.size)
        assertEquals("cloud_xyz999", result.first().id)
        assertEquals("PLAN_SHOWN", result.first().status)
    }

    @Test
    fun deduplicate_mergesSameIdKeepingRicherEntry() {
        val sparse = Prospect(
            id = "p1",
            ownerUid = "u1",
            namePrimary = "করিম",
            phones = listOf("01811223344"),
            normalizedPhones = listOf("01811223344"),
            status = "LEAD"
        )
        val rich = sparse.copy(
            occupation = "চাকরী",
            address = "ঢাকা",
            lastComment = "আগামীকাল কল"
        )

        val result = ProspectDeduplicator.deduplicate(listOf(sparse, rich))
        assertEquals(1, result.size)
        assertEquals("চাকরী", result.first().occupation)
        assertEquals("আগামীকাল কল", result.first().lastComment)
    }

    @Test
    fun findDuplicateInList_detectsMatchingBdPhoneAcrossFormats() {
        val existing = Prospect(
            id = "p1",
            ownerUid = "u1",
            namePrimary = "হাসান",
            phones = listOf("01912-345678"),
            normalizedPhones = listOf("01912345678")
        )
        val found = ProspectDeduplicator.findDuplicateInList(listOf(existing), listOf("+880 1912-345678"))
        assertNotNull(found)
        assertEquals("p1", found?.id)

        val notFound = ProspectDeduplicator.findDuplicateInList(listOf(existing), listOf("01999999999"))
        assertNull(notFound)
    }

    @Test
    fun circuitBreaker_opensAfterThresholdAndRecoversAfterCooldown() {
        var fakeNow = 10_000L
        val breaker = ApiCircuitBreaker(
            failureThreshold = 3,
            openCooldownMs = 30_000L,
            nowMsProvider = { fakeNow }
        )

        assertTrue(breaker.allowRequest())
        breaker.recordFailure()
        breaker.recordFailure()
        assertTrue(breaker.allowRequest())

        breaker.recordFailure()
        assertFalse(breaker.allowRequest())
        assertTrue(breaker.isOpen())
        assertEquals(30L, breaker.remainingCooldownSeconds())

        fakeNow += 30_000L
        assertTrue(breaker.allowRequest())
        breaker.recordSuccess()
        assertFalse(breaker.isOpen())
    }
}
