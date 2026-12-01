package com.otium.audio.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerControllerTest {

    @Test
    fun `addMinutes increases remaining seconds without being overwritten by timer loop`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        var finished = false
        val controller = SleepTimerController(
            coroutineScope = scope,
            onTimerFinished = { finished = true },
            onVolumeChange = {},
            dispatcher = Dispatchers.Default
        )

        controller.startTimer(1) // 60s
        assertTrue(controller.state.value.isActive)
        assertEquals(60L, controller.state.value.remainingSeconds)

        delay(1150L) // allow at least 1 tick
        controller.addMinutes(2) // +120s -> should be ~179s, NOT ~58s
        delay(1150L) // another tick must continue from ~178s

        val remaining = controller.state.value.remainingSeconds
        assertTrue("Expected remaining > 150s after addMinutes(2), got $remaining", remaining > 150L)
        assertFalse(finished)

        controller.cancelTimer()
        assertFalse(controller.state.value.isActive)
        scope.cancel()
    }

    @Test
    fun `end of track timer fires once when track ends`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        var finishedCount = 0
        val controller = SleepTimerController(
            coroutineScope = scope,
            onTimerFinished = { finishedCount++ },
            onVolumeChange = {},
            dispatcher = Dispatchers.Default
        )

        controller.startEndOfTrackTimer()
        assertTrue(controller.state.value.isActive)
        assertTrue(controller.state.value.isEndOfTrack)

        controller.onTrackEnded()
        delay(200L)

        assertEquals(1, finishedCount)
        assertFalse(controller.state.value.isActive)
        scope.cancel()
    }
}
