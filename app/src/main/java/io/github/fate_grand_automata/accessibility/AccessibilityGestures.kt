package io.github.fate_grand_automata.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import androidx.annotation.RequiresApi
import io.github.fate_grand_automata.scripts.prefs.IGesturesPreferences
import io.github.fate_grand_automata.util.repeatRequiredClicks
import io.github.fate_grand_automata.util.requireGesture
import io.github.fate_grand_automata.util.startRequiredContact
import io.github.lib_automata.ExitManager
import io.github.lib_automata.GestureService
import io.github.lib_automata.Location
import io.github.lib_automata.SingleStroke
import io.github.lib_automata.Waiter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Class to perform gestures using Android's [AccessibilityService].
 */
class AccessibilityGestures @Inject constructor(
    private val gesturePrefs: IGesturesPreferences,
    private val wait: Waiter,
    private val exit: ExitManager,
) : GestureService,
    SingleStroke {
    // GestureService is scoped to this run. Never finish an old action on a new binding.
    private val binding = TapperService.binding

    fun Path.moveTo(location: Location) = apply {
        moveTo(location.x.toFloat(), location.y.toFloat())
    }

    fun Path.lineTo(location: Location) = apply {
        lineTo(location.x.toFloat(), location.y.toFloat())
    }

    /**
     * On Android 7, swipe is like a flick.
     * If the swipe distance is too long, FGO won't detect it correctly and have occasional weird behaviour like sudden jumps
     */
    suspend fun swipe7(start: Location, end: Location) {
        val swipePath = Path()
            .moveTo(start)
            .lineTo(end)

        val swipeStroke = GestureDescription.StrokeDescription(
            swipePath,
            0,
            gesturePrefs.swipeDuration.inWholeMilliseconds,
        )
        performRequiredStart(swipeStroke)

        wait(gesturePrefs.swipeWaitTime)
    }

    /**
     * Android 8+ swipe is precise due to use of continued gestures.
     *
     * Instead of swiping the whole distance as a single gesture,
     * it is split into multiple small swipes, which is similar to how events are sent if a real human is doing it.
     * There is a finger down delay, followed by multiple small swipe events, followed by a finger lift delay.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    suspend fun swipe8(start: Location, end: Location) {
        val xDiff = (end.x - start.x).toFloat()
        val yDiff = (end.y - start.y).toFloat()
        val direction = atan2(xDiff, yDiff)
        var distanceLeft = sqrt(xDiff.pow(2) + yDiff.pow(2))

        val swipeDelay = 1L
        val swipeDuration = 1L

        val timesToSwipe = gesturePrefs.swipeDuration.inWholeMilliseconds / (swipeDelay + swipeDuration)
        val thresholdDistance = distanceLeft / timesToSwipe

        var from = start
        val mouseDownPath = Path().moveTo(start)

        var lastStroke = GestureDescription.StrokeDescription(
            mouseDownPath,
            0,
            200L,
            true,
        ).also {
            performRequiredStart(it)
        }

        while (distanceLeft > 0) {
            val distanceToScroll = minOf(thresholdDistance, distanceLeft)

            val x = (from.x + distanceToScroll * sin(direction)).roundToInt()
            val y = (from.y + distanceToScroll * cos(direction)).roundToInt()
            val to = Location(x, y)

            val swipePath = Path()
                .moveTo(from)
                .lineTo(to)

            lastStroke = lastStroke.continueStroke(
                swipePath,
                swipeDelay,
                swipeDuration,
                true,
            ).also {
                requireGesture(performGesture(it))
            }

            from = to
            distanceLeft -= distanceToScroll
        }

        val mouseUpPath = Path().moveTo(from)

        lastStroke.continueStroke(
            mouseUpPath,
            1,
            400L,
            false,
        ).also {
            requireGesture(performGesture(it))
        }
    }

    override fun swipe(start: Location, end: Location) = runBlocking {
        Timber.d("swipe $start, $end")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            swipe8(start, end)
        } else {
            swipe7(start, end)
        }
    }

    override fun tap(location: Location, maySend: () -> Boolean): Boolean = runBlocking {
        performGesture(
            GestureDescription.StrokeDescription(
                Path().moveTo(location),
                0,
                // Limit this isolated stroke to the default hold even with long normal clicks.
                gesturePrefs.clickDuration.inWholeMilliseconds.coerceAtMost(50L),
            ),
            maySend,
        )
    }

    override fun click(location: Location, times: Int) = runBlocking {
        val swipePath = Path().moveTo(location)

        val stroke = GestureDescription.StrokeDescription(
            swipePath,
            gesturePrefs.clickDelay.inWholeMilliseconds,
            gesturePrefs.clickDuration.inWholeMilliseconds,
        )

        Timber.d("click $location x$times")

        repeatRequiredClicks(times, exit, { wait(gesturePrefs.clickWaitTime) }) { beforeSend ->
            requireGesture(
                performGesture(stroke) {
                    beforeSend()
                    true
                },
            )
        }
    }

    private suspend fun performRequiredStart(stroke: GestureDescription.StrokeDescription) =
        startRequiredContact(exit) { beforeSend ->
            requireGesture(
                performGesture(stroke) {
                    beforeSend()
                    true
                },
            )
        }

    private suspend fun performGesture(
        stroke: GestureDescription.StrokeDescription,
        maySend: () -> Boolean = { true },
    ): Boolean {
        val session = binding ?: return false
        val description = GestureDescription.Builder().addStroke(stroke).build()
        // Accepted strokes can lose their callback when the service goes away. The deadline
        // includes the configured start delay and hold; timeout is not permission to retry.
        return awaitBoundGestureResult(
            timeoutMillis = stroke.startTime + stroke.duration + 2_000L,
            dispatcher = Dispatchers.Main.immediate,
            sameSession = { TapperService.binding === session },
            maySend = maySend,
        ) { finish ->
            session.service.dispatchGesture(
                description,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        finish(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        finish(false)
                    }
                },
                null,
            )
        }
    }

    override fun close() {}
}

/** Only submission runs on the service thread; the script thread still awaits the callback. */
internal suspend fun awaitBoundGestureResult(
    timeoutMillis: Long,
    dispatcher: CoroutineDispatcher,
    sameSession: () -> Boolean,
    maySend: () -> Boolean = { true },
    send: ((Boolean) -> Unit) -> Boolean,
): Boolean = awaitGestureResult(timeoutMillis, sameSession) { finish ->
    // Revalidate after the Main queue and immediately before the OS submission.
    // Once accepted, a physical stroke cannot be retracted by a later pause.
    withContext(dispatcher) { sameSession() && maySend() && send(finish) }
}

/** A rejected dispatch, a cancellation and a missing callback are all unconfirmed input. */
internal suspend fun awaitGestureResult(
    timeoutMillis: Long,
    sameSession: () -> Boolean,
    dispatch: suspend ((Boolean) -> Unit) -> Boolean,
): Boolean {
    val result = CompletableDeferred<Boolean>()
    if (!sameSession()) return false
    return withTimeoutOrNull(timeoutMillis) {
        val accepted = try {
            dispatch { result.complete(it) }
        } catch (_: SecurityException) {
            // The system may revoke the input service while a script is running.
            false
        }
        accepted && result.await() && sameSession()
    } == true
}
