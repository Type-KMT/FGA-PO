package io.github.fate_grand_automata.accessibility

import android.view.MotionEvent
import io.github.fate_grand_automata.shizuku.pressedTouch
import io.github.fate_grand_automata.util.KnownException
import io.github.fate_grand_automata.util.requireGesture
import io.github.lib_automata.Location
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GestureDeliveryTest {
    @Test
    fun requiredStrokeStopsRepeatedClicksAndLaterCardsOnRefusalOrCancellation() = runBlocking {
        for (refused in listOf(true, false)) {
            val submitted = mutableListOf<String>()
            assertFailsWith<KnownException> {
                for (input in listOf("repeat1", "repeat2", "NP", "Q", "B")) {
                    requireGesture(
                        awaitGestureResult(1_000, { true }) { finish ->
                            submitted += input
                            when {
                                input != "repeat2" -> true.also { finish(true) }
                                refused -> false
                                else -> true.also { finish(false) }
                            }
                        },
                    )
                }
            }
            assertEquals(listOf("repeat1", "repeat2"), submitted)
        }
    }

    @Test
    fun optionalStrokeDoesNotRetryEvenOnMissingCallbackOrLateSuccess() = runBlocking {
        var late: ((Boolean) -> Unit)? = null
        var attempts = 0
        assertFalse(
            awaitGestureResult(10, { true }) {
                attempts++
                late = it
                true
            },
        )
        late!!(true)
        late!!(false)
        assertEquals(1, attempts)
    }

    @Test
    fun serviceAbsenceOrReplacementIsNotAnAcknowledgement() = runBlocking {
        assertFalse(awaitGestureResult(1_000, { false }) { error("stale binding dispatched") })
        var sameSession = true
        assertFalse(
            awaitGestureResult(1_000, { sameSession }) { finish ->
                sameSession = false
                finish(true)
                true
            },
        )
        assertTrue(
            awaitGestureResult(1_000, { true }) {
                it(true)
                true
            },
        )
    }

    @Test
    fun permissionFailureIsUnconfirmedButCoroutineCancellationStillPropagates() = runBlocking {
        assertFalse(awaitGestureResult(1_000, { true }) { throw SecurityException("unbound") })
        assertFailsWith<CancellationException> {
            awaitGestureResult(1_000, { true }) { throw CancellationException("stopped") }
        }
        Unit
    }

    @Test
    fun synchronousDuplicateCallbacksCannotReplaceFirstResultOrThrow() = runBlocking {
        for (completed in listOf(false, true)) {
            assertEquals(
                completed,
                awaitGestureResult(1_000, { true }) { finish ->
                    finish(completed)
                    finish(!completed)
                    true
                },
            )
            assertFalse(
                awaitGestureResult(1_000, { true }) { finish ->
                    finish(true)
                    false
                },
            )
        }
    }

    @Test
    fun timeoutAlsoCoversAQueuedDispatchThatCannotStart() = runBlocking {
        var submitted = false
        try {
            assertFalse(
                awaitGestureResult(10, { true }) {
                    // A delayed dispatcher must not send a late stroke after the deadline.
                    delay(1_000)
                    submitted = true
                    true
                },
            )
        } finally {
            assertFalse(submitted)
        }
    }

    private val start = Location(10, 20)
    private val end = Location(30, 40)

    @Test
    fun shizukuKeepsAcceptedClickHoldAndSwipeOrder() {
        val events = mutableListOf<Pair<Int, Location>>()
        val send = { action: Int, point: Location -> events.add(action to point) }
        pressedTouch(start, start, send) {}
        pressedTouch(start, end, send) { move -> move(end) }
        assertEquals(
            listOf(
                MotionEvent.ACTION_DOWN to start,
                MotionEvent.ACTION_UP to start,
                MotionEvent.ACTION_DOWN to start,
                MotionEvent.ACTION_MOVE to end,
                MotionEvent.ACTION_UP to end,
            ),
            events,
        )
    }

    @Test
    fun shizukuStopsAfterRefusalWithoutSendingAnotherTap() {
        for (failed in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) {
            val sent = mutableListOf<Int>()
            assertFailsWith<KnownException> {
                repeat(2) {
                    pressedTouch(start, end, { action, _ ->
                        sent += action
                        action != failed
                    }) { move -> move(end) }
                }
            }
            val expected = when (failed) {
                MotionEvent.ACTION_DOWN -> listOf(MotionEvent.ACTION_DOWN)

                MotionEvent.ACTION_MOVE -> listOf(
                    MotionEvent.ACTION_DOWN,
                    MotionEvent.ACTION_MOVE,
                    MotionEvent.ACTION_CANCEL,
                )

                else -> listOf(
                    MotionEvent.ACTION_DOWN,
                    MotionEvent.ACTION_MOVE,
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL,
                )
            }
            assertEquals(expected, sent)
        }
    }

    @Test
    fun interruptedTouchDoesNotReplaceOriginalFailureOrResumeSequence() {
        val first = IllegalStateException("connection lost")
        val attempted = mutableListOf<Int>()
        val thrown = assertFailsWith<IllegalStateException> {
            pressedTouch(start, end, { action, _ ->
                attempted += action
                when (action) {
                    MotionEvent.ACTION_MOVE -> throw first
                    MotionEvent.ACTION_CANCEL -> error("binder gone")
                    else -> true
                }
            }) { move -> move(end) }
        }
        assertTrue(thrown === first)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL), attempted)
    }
}
