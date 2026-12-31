package io.github.fate_grand_automata.runner

import androidx.annotation.MainThread
import io.github.fate_grand_automata.prefs.core.GameAreaMode
import io.github.fate_grand_automata.util.ScriptState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

/** Hide the overlay in portrait orientation unless Surface Duo mode permits it. */
internal fun runnerOrientationAllowed(width: Int, height: Int, mode: GameAreaMode) =
    width >= height || mode == GameAreaMode.Duo

internal fun canStartFromScreen(interactive: Boolean, width: Int, height: Int, mode: GameAreaMode) =
    interactive && runnerOrientationAllowed(width, height, mode)

internal fun reserveRunStart(state: ScriptState, playEnabled: Boolean, starting: AtomicBoolean) =
    state is ScriptState.Stopped && playEnabled && starting.compareAndSet(false, true)

/** A preparation owns its screen-off latch until the next successfully reserved Play. */
internal class PendingStartScreenOff {
    // Main-thread confined, including the read at the actual launch boundary.
    private var interrupted = false
    val permitsLaunch: Boolean get() = !interrupted

    @MainThread
    fun reserveStart(state: ScriptState, playEnabled: Boolean, starting: AtomicBoolean): Boolean {
        if (!reserveRunStart(state, playEnabled, starting)) return false
        interrupted = false
        return true
    }

    @MainThread
    fun screenOff(state: ScriptState, starting: Boolean) {
        if (state is ScriptState.Stopped && starting) interrupted = true
    }
}

internal fun launchRunWithRecording(
    canStart: () -> Boolean,
    startRecording: () -> AutoCloseable?,
    closeAbortedRecording: (AutoCloseable) -> Unit,
    launch: (AutoCloseable?) -> Unit,
): Boolean {
    if (!canStart()) return false
    val recording = startRecording()
    if (!canStart()) {
        recording?.let(closeAbortedRecording)
        return false
    }
    launch(recording)
    return true
}

internal suspend fun completeRunCooldown(
    current: () -> ScriptState,
    publishStopped: () -> Unit,
    enablePlay: () -> Unit,
    waitForCooldown: suspend () -> Unit = { delay(250.milliseconds) },
    onControlThread: suspend (() -> Unit) -> Unit = { change -> withContext(Dispatchers.Main.immediate) { change() } },
) {
    // Keep Stopping throughout the disabled cooldown; do not admit stale Play actions.
    val finishing = current() as? ScriptState.Stopping ?: return
    waitForCooldown()
    onControlThread {
        if (current() === finishing) {
            publishStopped()
            enablePlay()
        }
    }
}

internal fun completeRecordingUi(current: ScriptState, finished: AutoCloseable, clearRecording: () -> Unit) {
    val currentRecording = when (current) {
        is ScriptState.Started -> current.recording
        is ScriptState.Stopping -> current.start.recording
        ScriptState.Stopped -> null
    }
    if (currentRecording == null || currentRecording === finished) clearRecording()
}
