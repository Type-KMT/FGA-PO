package io.github.fate_grand_automata.runner

import io.github.fate_grand_automata.prefs.core.GameAreaMode
import io.github.fate_grand_automata.util.ScriptState
import io.github.lib_automata.EntryPoint
import io.github.lib_automata.ExitManager
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PendingStartScreenOffTest {
    private class Attempt {
        val guard = PendingStartScreenOff()
        val reservation = AtomicBoolean(false)
        var current: ScriptState = ScriptState.Stopped
        var interactive = true
        var width = 1440
        var height = 720
        var mode = GameAreaMode.Default
        var recordings = 0
        var closed = 0
        var launches = 0

        fun reserve(playEnabled: Boolean = true) = guard.reserveStart(current, playEnabled, reservation)

        fun turnOff() {
            interactive = false
            guard.screenOff(current, reservation.get())
        }

        fun turnOn() {
            interactive = true
        }

        fun launch(duringRecording: () -> Unit = {}) = launchRunWithRecording(
            canStart = { guard.permitsLaunch && canStartFromScreen(interactive, width, height, mode) },
            startRecording = {
                recordings++
                duringRecording()
                AutoCloseable { closed++ }
            },
            closeAbortedRecording = { it.close() },
            launch = { launches++ },
        )
    }

    @Test
    fun screenOffAndOnDuringPreparationStillRejectsAndFreshExplicitPlayRecovers() {
        val attempt = Attempt()
        assertTrue(attempt.reserve())
        attempt.turnOff()
        attempt.turnOn()
        assertFalse(attempt.launch())
        assertEquals(0, attempt.recordings)
        assertEquals(0, attempt.launches)
        attempt.reservation.set(false)
        assertTrue(attempt.reserve())
        assertTrue(attempt.launch())
        assertEquals(1, attempt.launches)
    }

    @Test
    fun rejectedDuplicatePlayCannotClearPreparationInterruption() {
        val attempt = Attempt()
        assertTrue(attempt.reserve())
        attempt.turnOff()
        attempt.turnOn()
        assertFalse(attempt.reserve())
        assertFalse(attempt.launch())
        assertEquals(0, attempt.launches)
    }

    @Test
    fun screenOffAndOnDuringRecordingClosesAbortedHandleWithoutStartingWorker() {
        val attempt = Attempt()
        assertTrue(attempt.reserve())
        assertFalse(
            attempt.launch {
                attempt.turnOff()
                attempt.turnOn()
            },
        )
        assertEquals(1, attempt.recordings)
        assertEquals(1, attempt.closed)
        assertEquals(0, attempt.launches)
    }

    @Test
    fun unrelatedScreenOffDoesNotPoisonPreparationOrLatchAnAlreadyRunningScript() {
        val attempt = Attempt()
        attempt.turnOff() // no preparation owns this event
        assertTrue(attempt.guard.permitsLaunch)
        attempt.turnOn()
        assertTrue(attempt.reserve())
        assertTrue(attempt.guard.permitsLaunch)

        attempt.current = ScriptState.Started(
            object : EntryPoint(ExitManager()) {
                override fun script(): Nothing = error("No actual worker needed")
            },
            recording = null,
        )
        attempt.turnOff() // already running; the established pause path owns this event
        attempt.turnOn()
        assertTrue(attempt.guard.permitsLaunch)

        attempt.reservation.set(false)
        attempt.current = ScriptState.Stopped
        assertTrue(attempt.reserve())
        assertTrue(attempt.launch())
    }

    @Test
    fun temporaryPortraitThenLandscapeAndDuoPortraitDoNotLatchScreenOff() {
        val attempt = Attempt()
        assertTrue(attempt.reserve())
        attempt.width = 720
        attempt.height = 1440
        assertFalse(runnerOrientationAllowed(attempt.width, attempt.height, attempt.mode))
        attempt.width = 1440
        attempt.height = 720
        assertTrue(attempt.launch())
        assertEquals(1, attempt.launches)

        val duo = Attempt()
        duo.width = 720
        duo.height = 1440
        duo.mode = GameAreaMode.Duo
        assertTrue(duo.reserve())
        assertTrue(duo.launch())
    }
}
