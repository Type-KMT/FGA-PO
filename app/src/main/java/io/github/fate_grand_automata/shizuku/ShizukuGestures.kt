package io.github.fate_grand_automata.shizuku

import android.os.RemoteException
import android.os.SystemClock
import android.view.MotionEvent
import io.github.fate_grand_automata.scripts.prefs.IGesturesPreferences
import io.github.fate_grand_automata.util.KnownException
import io.github.fate_grand_automata.util.repeatRequiredClicks
import io.github.fate_grand_automata.util.requireGesture
import io.github.fate_grand_automata.util.startRequiredContact
import io.github.lib_automata.ExitManager
import io.github.lib_automata.GestureService
import io.github.lib_automata.Location
import io.github.lib_automata.Waiter
import timber.log.Timber
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Performs gestures by injecting touch events through [ShizukuUserService].
 *
 * Uses the same timing preferences as the accessibility implementation.
 */
class ShizukuGestures @Inject constructor(
    private val gesturePrefs: IGesturesPreferences,
    private val wait: Waiter,
    private val exit: ExitManager,
    private val connection: ShizukuConnection,
) : GestureService {
    private companion object {
        val fingerDownHold = 200.milliseconds
        val fingerUpHold = 400.milliseconds

        // Roughly the report rate of a 120 Hz touchscreen
        val moveInterval = 8.milliseconds
    }

    // Acquired on first input, in the script thread. Never reconnect mid-run.
    private val input by lazy { connection.service() }

    override fun click(location: Location, times: Int) {
        Timber.d("click $location x$times")

        repeatRequiredClicks(times, exit, { wait(gesturePrefs.clickWaitTime) }) { beforeSend ->
            sleep(gesturePrefs.clickDelay)
            stroke(location, location, beforeDown = beforeSend) { sleep(gesturePrefs.clickDuration) }
        }
    }

    /**
     * Holds the finger still before and after moving, so FGO registers a drag instead of a fling
     * and the list stops exactly where the swipe ends.
     */
    override fun swipe(start: Location, end: Location) {
        Timber.d("swipe $start, $end")

        startRequiredContact(exit) { beforeDown ->
            stroke(start, end, beforeDown = beforeDown) { move ->
                sleep(fingerDownHold)

                val steps = (gesturePrefs.swipeDuration / moveInterval).toInt().coerceAtLeast(1)
                val stepDuration = gesturePrefs.swipeDuration / steps

                for (step in 1..steps) {
                    move(start + (end - start) * (step.toDouble() / steps))
                    sleep(stepDuration)
                }

                sleep(fingerUpHold)
            }
        }
    }

    private fun stroke(
        start: Location,
        end: Location,
        beforeDown: () -> Unit = {},
        body: ((Location) -> Unit) -> Unit,
    ) {
        val service = input
        val downTime = SystemClock.uptimeMillis()
        try {
            pressedTouch(
                start,
                end,
                send = { action, point ->
                    if (connection.connectedOrNull() !== service || !service.asBinder().isBinderAlive) {
                        throw KnownException(KnownException.Reason.ShizukuConnectionLost)
                    }
                    service.injectTouch(action, point.x.toFloat(), point.y.toFloat(), downTime)
                },
                beforeDown = beforeDown,
                body = body,
            )
        } catch (_: RemoteException) {
            throw KnownException(KnownException.Reason.ShizukuConnectionLost)
        }
    }

    // Not [wait]: a stop request in the middle of a gesture would leave the finger pressed
    private fun sleep(duration: Duration) = Thread.sleep(duration.inWholeMilliseconds)

    override fun close() {}
}

/** Never retry a rejected input. If DOWN was accepted, only try to release that same contact. */
internal fun pressedTouch(
    start: Location,
    end: Location,
    send: (Int, Location) -> Boolean,
    beforeDown: () -> Unit = {},
    body: ((Location) -> Unit) -> Unit,
) {
    beforeDown()
    requireGesture(send(MotionEvent.ACTION_DOWN, start))
    var last = start
    try {
        body { point ->
            requireGesture(send(MotionEvent.ACTION_MOVE, point))
            last = point
        }
        requireGesture(send(MotionEvent.ACTION_UP, end))
    } catch (e: Exception) {
        try {
            // Same binder, same down time. CANCEL is not a tap or an input retry.
            send(MotionEvent.ACTION_CANCEL, last)
        } catch (_: Exception) {
            // The endpoint may already be gone. Preserve the original failure.
        }
        throw e
    }
}
