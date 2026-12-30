package com.example

import com.example.domain.perf.StartupTimingTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupTimingTrackerTest {

    @Test
    fun startupTimingTracker_recordsMonotonicElapsedAndFirstFrameIsIdempotent() {
        var fakeMs = 1_000L
        StartupTimingTracker.resetForTest()
        StartupTimingTracker.setClockProviderForTest { fakeMs }

        StartupTimingTracker.markAppCreate()
        fakeMs += 180L
        StartupTimingTracker.markActivityCreate()
        assertEquals(180L, StartupTimingTracker.elapsedSinceAppStartMs())

        fakeMs += 420L
        StartupTimingTracker.markViewModelCreate()
        assertEquals(600L, StartupTimingTracker.elapsedSinceAppStartMs())

        fakeMs += 250L
        assertTrue(StartupTimingTracker.markFirstFrameDrawn())
        assertEquals(850L, StartupTimingTracker.elapsedSinceAppStartMs())

        fakeMs += 500L
        assertFalse(StartupTimingTracker.markFirstFrameDrawn())
        assertEquals(1_350L, StartupTimingTracker.elapsedSinceAppStartMs())
    }
}
