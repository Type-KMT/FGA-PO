package io.github.lib_automata

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.time.Duration

/**
 * Manages the termination of running scripts
 */
class ExitManager {
    private val scope = CoroutineScope(Dispatchers.Default)
    private data class PauseState(val paused: Boolean, val epoch: Long)

    private val pauseState = MutableStateFlow(PauseState(paused = false, epoch = 0L))

    fun wait(duration: Duration) {
        checkExitRequested()

        runBlockingOnScope {
            delay(duration)
        }
    }

    private fun runBlockingOnScope(block: suspend () -> Unit) = runBlocking {
        try {
            withContext(scope.coroutineContext) {
                block()
            }
        } catch (e: CancellationException) {
            throw ScriptAbortException()
        }
    }

    /**
     * Checks if the stop button has been pressed.
     *
     * @throws ScriptAbortException if the button has been pressed
     */
    fun checkExitRequested() {
        /* Every image search, tap and highlight lands here, so the running-and-not-paused case
           has to skip the dispatch below. Reading both states without locking is enough: this is
           a polling checkpoint, and a stop or pause arriving just after is caught by the next. */
        if (mayTapNow) {
            return
        }

        runBlockingOnScope {
            pauseState.first { !it.paused }
        }
    }

    /** A delayed optional input must not survive a pause/resume cycle. */
    val pauseEpoch get() = pauseState.value.epoch

    val mayTapNow get() = scope.isActive && !pauseState.value.paused

    /** Never wait for a resume on the control thread. Only the first effective pause invalidates input. */
    fun setPaused(paused: Boolean): Boolean {
        while (scope.isActive) {
            val old = pauseState.value
            if (old.paused == paused) return false
            val next = PauseState(paused, if (paused) old.epoch + 1 else old.epoch)
            if (pauseState.compareAndSet(old, next)) return true
        }
        return false
    }

    fun pause() {
        setPaused(true)
    }

    fun resume() {
        setPaused(false)
    }

    /**
     * Requests exit
     */
    fun exit() = scope.cancel()

    /** An OS input dispatcher must never wait for the script's pause to end. */
    fun throwIfStopped() {
        if (!scope.isActive) throw ScriptAbortException()
    }
}
