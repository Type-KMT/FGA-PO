package io.github.fate_grand_automata.runner

import io.github.fate_grand_automata.prefs.core.GameAreaMode
import io.github.fate_grand_automata.util.ScriptState
import io.github.lib_automata.EntryPoint
import io.github.lib_automata.ExitManager
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RunLifecycleControlTest {
    private class Recorder : AutoCloseable {
        var closed = 0
        override fun close() {
            closed++
        }
    }

    private class Attempt(
        var interactive: Boolean = true,
        var width: Int = 1440,
        var height: Int = 720,
        var mode: GameAreaMode = GameAreaMode.Default,
    ) {
        val recorder = Recorder()
        var recordingStarts = 0
        val launches = mutableListOf<AutoCloseable?>()

        fun launch(record: Boolean = true, duringRecording: () -> Unit = {}) = launchRunWithRecording(
            canStart = { canStartFromScreen(interactive, width, height, mode) },
            startRecording = {
                if (record) recordingStarts++
                duringRecording()
                if (record) recorder else null
            },
            closeAbortedRecording = { it.close() },
            launch = { launches += it },
        )
    }

    private fun stoppedRun(recording: AutoCloseable? = null) = ScriptState.Started(
        object : EntryPoint(ExitManager()) {
            override fun script(): Nothing = error("No Android script worker needed")
        },
        recording,
    )

    @Test
    fun landscapeInteractiveStartsRecordingAndWorkerOnce() {
        val attempt = Attempt()
        assertTrue(attempt.launch())
        assertEquals(1, attempt.recordingStarts)
        assertSame(attempt.recorder, attempt.launches.single())
        assertEquals(0, attempt.recorder.closed)
    }

    @Test
    fun duoStillPermitsPortraitAndOrdinaryLandscapeDoesNotRequireRecording() {
        val attempt = Attempt(width = 720, height = 1440, mode = GameAreaMode.Duo)
        assertTrue(attempt.launch(record = false))
        assertEquals(1, attempt.launches.size)
        assertEquals(null, attempt.launches.single())
        assertEquals(0, attempt.recordingStarts)
        assertTrue(runnerOrientationAllowed(720, 720, GameAreaMode.Default))
    }

    @Test
    fun portraitWithoutDuoDoesNotAllocateOrLaunch() {
        for (mode in listOf(GameAreaMode.Default, GameAreaMode.Custom)) {
            val attempt = Attempt(width = 720, height = 1440, mode = mode)
            assertFalse(attempt.launch())
            assertEquals(0, attempt.recordingStarts)
            assertTrue(attempt.launches.isEmpty())
        }
    }

    @Test
    fun screenOffInLandscapeDoesNotAllocateOrLaunch() {
        val attempt = Attempt(interactive = false)
        assertFalse(attempt.launch())
        assertEquals(0, attempt.recordingStarts)
        assertTrue(attempt.launches.isEmpty())
    }

    @Test
    fun screenOffDuringRecordingAbortsAndClosesOnlyThatRecording() {
        val attempt = Attempt()
        assertFalse(attempt.launch { attempt.interactive = false })
        assertEquals(1, attempt.recordingStarts)
        assertEquals(1, attempt.recorder.closed)
        assertTrue(attempt.launches.isEmpty())
    }

    @Test
    fun orientationChangeDuringRecordingAbortsAndClosesOnlyThatRecording() {
        val attempt = Attempt()
        assertFalse(
            attempt.launch {
                attempt.width = 720
                attempt.height = 1440
            },
        )
        assertEquals(1, attempt.recordingStarts)
        assertEquals(1, attempt.recorder.closed)
        assertTrue(attempt.launches.isEmpty())
    }

    @Test
    fun freshAllowedConditionPermitsNextExplicitStartAfterRejection() {
        val attempt = Attempt(interactive = false)
        assertFalse(attempt.launch())
        attempt.interactive = true
        assertTrue(attempt.launch())
        assertEquals(1, attempt.recordingStarts)
        assertSame(attempt.recorder, attempt.launches.single())
    }

    @Test
    fun disabledPlayRejectsStaleStartWithoutTakingReservation() {
        val reservation = AtomicBoolean(false)
        assertFalse(reserveRunStart(ScriptState.Stopped, false, reservation))
        assertFalse(reservation.get())
        assertTrue(reserveRunStart(ScriptState.Stopped, true, reservation))
        assertFalse(reserveRunStart(ScriptState.Stopped, true, reservation))
    }

    @Test
    fun cooldownKeepsOldRunStoppingAndBlocksStaleRequestUntilReady() = runBlocking {
        val old = ScriptState.Stopping(stoppedRun())
        var current: ScriptState = old
        var enabled = false
        val reservation = AtomicBoolean(false)
        completeRunCooldown(
            current = { current },
            publishStopped = { current = ScriptState.Stopped },
            enablePlay = { enabled = true },
            waitForCooldown = {
                assertSame(old, current)
                assertFalse(enabled)
                assertFalse(reserveRunStart(current, enabled, reservation))
            },
            onControlThread = { it() },
        )
        assertSame(ScriptState.Stopped, current)
        assertTrue(enabled)
        assertTrue(reserveRunStart(current, enabled, reservation))
    }

    @Test
    fun staleCooldownCannotReenablePlayAfterRunReplacement() = runBlocking {
        var current: ScriptState = ScriptState.Stopping(stoppedRun())
        val next = stoppedRun()
        var enabled = false
        completeRunCooldown(
            current = { current },
            publishStopped = { current = ScriptState.Stopped },
            enablePlay = { enabled = true },
            waitForCooldown = { current = next },
            onControlThread = { it() },
        )
        assertSame(next, current)
        assertFalse(enabled)
    }

    @Test
    fun completedRecordingCannotClearNewRunsRecordingIndicator() {
        val old = Recorder()
        val next = Recorder()
        val current = stoppedRun(next)
        var cleared = 0
        completeRecordingUi(current, old) { cleared++ }
        completeRecordingUi(ScriptState.Stopping(current), old) { cleared++ }
        assertEquals(0, cleared)
        completeRecordingUi(ScriptState.Stopping(current), next) { cleared++ }
        assertEquals(1, cleared)
        completeRecordingUi(ScriptState.Stopped, next) { cleared++ }
        assertEquals(2, cleared)
    }
}
