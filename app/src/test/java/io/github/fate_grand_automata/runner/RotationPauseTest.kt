package io.github.fate_grand_automata.runner

import io.github.fate_grand_automata.ui.runner.ScriptRunnerUIState
import io.github.fate_grand_automata.util.ScriptState
import io.github.lib_automata.EntryPoint
import io.github.lib_automata.ExitManager
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RotationPauseTest {
    private fun runState() = ScriptState.Started(
        object : EntryPoint(ExitManager()) {
            override fun script(): Nothing = error("No script thread is needed")
        },
        recording = null,
    )

    private class Request(val original: ScriptState.Started) {
        var current: ScriptState = original
        var visible = false
        val notices = mutableListOf<ScriptState.Started>()

        fun deliver(whileDelayed: () -> Unit = {}): Boolean = runBlocking {
            pauseAfterScreenChange(
                current = { current },
                overlayVisible = { visible },
                pause = {
                    notices += it
                    it.entryPoint.exitManager.setPaused(true)
                },
                waitForScreenOff = { whileDelayed() },
            )
        }
    }

    @Test
    fun sameHiddenRunPausesOnceEvenWithRepeatedConfigurationCallback() {
        val request = Request(runState())
        assertTrue(request.deliver())
        assertFalse(request.deliver { error("Already paused") })
        assertSame(request.original, request.notices.single())
        assertEquals(1L, request.original.entryPoint.exitManager.pauseEpoch)
    }

    @Test
    fun returningToLandscapeDiscardsDelayedPause() {
        val request = Request(runState())
        assertFalse(request.deliver { request.visible = true })
        assertTrue(request.notices.isEmpty())
        assertTrue(request.original.entryPoint.exitManager.mayTapNow)
    }

    @Test
    fun stopAndNewRunCannotInheritOldOrientationCallback() {
        val request = Request(runState())
        val next = runState()
        assertFalse(
            request.deliver {
                request.original.entryPoint.exitManager.exit()
                request.current = next
            },
        )
        assertTrue(request.notices.isEmpty())
        assertTrue(next.entryPoint.exitManager.mayTapNow)
    }

    @Test
    fun screenOffPauseThenExplicitResumeIsNotReversedByOldCallback() {
        val request = Request(runState())
        val exit = request.original.entryPoint.exitManager
        assertFalse(
            request.deliver {
                assertTrue(exit.setPaused(true))
                assertFalse(exit.setPaused(true))
                assertTrue(exit.setPaused(false))
            },
        )
        assertTrue(request.notices.isEmpty())
        assertEquals(1L, exit.pauseEpoch)
        assertTrue(exit.mayTapNow)
    }

    @Test
    fun stopIsFinalEvenWhenRunStateHasNotYetChanged() {
        val request = Request(runState())
        val exit = request.original.entryPoint.exitManager
        assertFalse(request.deliver { exit.exit() })
        assertTrue(request.notices.isEmpty())
        assertFalse(exit.setPaused(true))
        assertFalse(exit.setPaused(false))
        assertEquals(0L, exit.pauseEpoch)
    }

    @Test
    fun rotationWhileStoppedCannotPauseTheNextRun() {
        val request = Request(runState())
        request.current = ScriptState.Stopped
        assertFalse(request.deliver { error("No active run to pause") })
        assertTrue(request.notices.isEmpty())
    }

    @Test
    fun exitWhileStatusIsCollectedDoesNotOverwriteIdleUi() {
        lateinit var current: ScriptState
        var ui: ScriptRunnerUIState = ScriptRunnerUIState.Running
        val entryPoint = object : EntryPoint(ExitManager()) {
            override fun script(): Nothing = error("No script thread is needed")

            override fun pausedStatus(): Exception {
                // Force the state change after the pause was accepted but before its UI is published.
                current = ScriptState.Stopping(current as ScriptState.Started)
                ui = ScriptRunnerUIState.Idle
                return Exception("Old pause status")
            }
        }
        val run = ScriptState.Started(entryPoint, recording = null)
        current = run

        assertFalse(
            transitionRunPause(run, { current }, paused = true, publish = { ui = it }),
        )
        assertSame(ScriptRunnerUIState.Idle, ui)
        assertSame(run, (current as ScriptState.Stopping).start)
    }

    @Test
    fun pauseAndResumeOfCurrentRunPublishOnlyActualTransitions() {
        val run = runState()
        val published = mutableListOf<ScriptRunnerUIState>()
        fun transition(paused: Boolean) = transitionRunPause(run, { run }, paused, { published += it })
        assertTrue(transition(true))
        assertFalse(transition(true))
        assertTrue(transition(false))
        assertFalse(transition(false))
        assertEquals(2, published.size)
        assertTrue(published[0] is ScriptRunnerUIState.Paused)
        assertSame(ScriptRunnerUIState.Running, published[1])
    }
}
