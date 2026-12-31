package io.github.fate_grand_automata.accessibility

import android.view.MotionEvent
import io.github.fate_grand_automata.shizuku.pressedTouch
import io.github.fate_grand_automata.util.KnownException
import io.github.fate_grand_automata.util.repeatRequiredClicks
import io.github.fate_grand_automata.util.requireGesture
import io.github.lib_automata.ExitManager
import io.github.lib_automata.Location
import io.github.lib_automata.ScriptAbortException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RequiredClickBatchTest {
    @Test
    fun configuredNumberOfClicksCompletesBeforeTheSingleTrailingWait() {
        for (times in listOf(0, 1, 15, 20, 70)) {
            val events = mutableListOf<String>()
            repeatRequiredClicks(times, ExitManager(), { events += "wait" }) { beforeSend ->
                beforeSend()
                events += "send"
            }
            assertEquals(List(times) { "send" } + "wait", events)
        }
    }

    @Test
    fun stopAfterAnAcknowledgedClickDoesNotPrepareAnotherClick() {
        val exit = ExitManager()
        var prepared = 0
        var sent = 0
        var waits = 0
        assertFailsWith<ScriptAbortException> {
            repeatRequiredClicks(70, exit, { waits++ }) { beforeSend ->
                prepared++
                beforeSend()
                sent++
                exit.exit()
            }
        }
        assertEquals(1, prepared)
        assertEquals(1, sent)
        assertEquals(0, waits)
    }

    @Test
    fun pausedAndResumedRequiredClicksAreNotDiscardedAsStaleOptionalTaps() {
        val exit = ExitManager()
        var sent = 0
        var waits = 0
        var pausedOnce = false
        repeatRequiredClicks(3, exit, { waits++ }) { beforeSend ->
            if (!pausedOnce) {
                pausedOnce = true
                exit.pause()
                exit.resume()
            }
            beforeSend()
            sent++
        }
        assertEquals(3, sent)
        assertEquals(1, waits)
    }

    @Test
    fun stopAfterSecondClickIsQueuedAbortsWithoutCallingTheOsOrWaitingForTheBatch() = runBlocking {
        val queue = Channel<Runnable>(Channel.UNLIMITED)
        val main = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                queue.trySend(block).getOrThrow()
            }
        }
        val exit = ExitManager()
        var sent = 0
        var waits = 0
        val batch = async(start = CoroutineStart.UNDISPATCHED) {
            // Keep the exception inside this coroutine: it must not cancel the test driver.
            runCatching {
                repeatRequiredClicks(2, exit, { waits++ }) { beforeSend ->
                    requireGesture(
                        awaitBoundGestureResult(10_000, main, { true }, {
                            beforeSend()
                            true
                        }) { finish ->
                            sent++
                            finish(true)
                            true
                        },
                    )
                }
            }
        }
        withTimeout(5_000) { queue.receive() }.run()
        val queuedSecond = withTimeout(5_000) { queue.receive() }
        assertEquals(1, sent)
        exit.exit()
        queuedSecond.run()
        assertFailsWith<ScriptAbortException> { batch.await().getOrThrow() }
        assertEquals(1, sent)
        assertEquals(0, waits)
    }

    private class RequiredQueue {
        private val queue = Channel<Runnable>(Channel.UNLIMITED)
        private val main = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                queue.trySend(block).getOrThrow()
            }
        }
        val exit = ExitManager()
        private val originalBinding = Any()

        @Volatile
        var binding = originalBinding
        var sent = 0
        var waits = 0

        fun start(scope: CoroutineScope) = scope.async(Dispatchers.Default) {
            runCatching {
                repeatRequiredClicks(2, exit, { waits++ }) { beforeSend ->
                    requireGesture(
                        awaitBoundGestureResult(10_000, main, { binding === originalBinding }, {
                            beforeSend()
                            true
                        }) { finish ->
                            sent++
                            finish(true)
                            true
                        },
                    )
                }
            }
        }

        suspend fun next() = withTimeout(5_000) { queue.receive() }
    }

    @Test
    fun repeatedPauseResumeWhileSecondRequiredClickIsQueuedDefersOnlyUnsentAttempts() = runBlocking {
        val q = RequiredQueue()
        val batch = q.start(this)
        try {
            q.next().run()
            repeat(2) {
                val staleSecond = q.next()
                q.exit.pause()
                q.exit.resume()
                staleSecond.run()
                assertEquals(1, q.sent)
            }
            q.next().run()
            withTimeout(5_000) { batch.await().getOrThrow() }
            assertEquals(2, q.sent)
            assertEquals(1, q.waits)
        } finally {
            q.exit.exit()
            batch.cancel()
        }
    }

    @Test
    fun stopWhileDeferredRequiredClickWaitsForResumeDoesNotSendAndAborts() = runBlocking {
        val q = RequiredQueue()
        val batch = q.start(this)
        try {
            q.next().run()
            val queuedSecond = q.next()
            q.exit.pause()
            queuedSecond.run()
            assertEquals(1, q.sent)
            q.exit.exit()
            val result = withTimeout(5_000) { batch.await() }
            assertFailsWith<ScriptAbortException> { result.getOrThrow() }
            assertEquals(1, q.sent)
            assertEquals(0, q.waits)
        } finally {
            q.exit.exit()
            batch.cancel()
        }
    }

    @Test
    fun deferredRequiredClickNeverMigratesToNewBindingAfterResume() = runBlocking {
        val q = RequiredQueue()
        val batch = q.start(this)
        try {
            q.next().run()
            val queuedSecond = q.next()
            q.exit.pause()
            queuedSecond.run()
            assertEquals(1, q.sent)
            q.binding = Any()
            q.exit.resume()
            val result = withTimeout(5_000) { batch.await() }
            val failure = assertFailsWith<KnownException> { result.getOrThrow() }
            assertEquals(KnownException.Reason.GestureNotCompleted, failure.reason)
            assertEquals(1, q.sent)
            assertEquals(0, q.waits)
        } finally {
            q.exit.exit()
            batch.cancel()
        }
    }

    @Test
    fun missingAcknowledgementAfterAcceptedRequiredClickIsNotResentAcrossPauseResume() = runBlocking {
        val exit = ExitManager()
        var submitted = 0
        var waits = 0
        val failure = assertFailsWith<KnownException> {
            repeatRequiredClicks(3, exit, { waits++ }) { beforeSend ->
                requireGesture(
                    awaitGestureResult(50, { true }) {
                        beforeSend()
                        submitted++
                        exit.pause()
                        exit.resume()
                        true // Accepted, but the callback never arrives.
                    },
                )
            }
        }
        assertEquals(KnownException.Reason.GestureNotCompleted, failure.reason)
        assertEquals(1, submitted)
        assertEquals(0, waits)
    }

    private val point = Location(10, 20)

    @Test
    fun pauseResumeDuringShizukuStartDelayDefersOnlyTheUnsentContact() {
        val exit = ExitManager()
        val events = mutableListOf<Int>()
        var prepared = 0
        var waits = 0
        repeatRequiredClicks(2, exit, { waits++ }) { beforeDown ->
            if (++prepared == 1) {
                exit.pause()
                exit.resume()
            }
            pressedTouch(point, point, { action, _ -> events.add(action) }, beforeDown) {}
        }
        assertEquals(3, prepared)
        assertEquals(
            List(2) { listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP) }.flatten(),
            events,
        )
        assertEquals(1, waits)
    }

    @Test
    fun stopDuringShizukuStartDelayDoesNotSendDownEvenWithLiveBinder() {
        val exit = ExitManager()
        val events = mutableListOf<Int>()
        var waits = 0
        assertFailsWith<ScriptAbortException> {
            repeatRequiredClicks(2, exit, { waits++ }) { beforeDown ->
                exit.exit() // The start delay completed after the user stopped.
                pressedTouch(point, point, { action, _ -> events.add(action) }, beforeDown) {}
            }
        }
        assertEquals(emptyList(), events)
        assertEquals(0, waits)
    }

    @Test
    fun stopDuringShizukuHoldReleasesSameContactAndStartsNoNewContact() {
        val exit = ExitManager()
        val events = mutableListOf<Int>()
        var waits = 0
        assertFailsWith<ScriptAbortException> {
            repeatRequiredClicks(15, exit, { waits++ }) { beforeDown ->
                pressedTouch(point, point, { action, _ -> events.add(action) }, beforeDown) {
                    exit.exit()
                }
            }
        }
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP), events)
        assertEquals(0, waits)
    }

    @Test
    fun requiredDispatchFailureIsNotAUserStopAndIsNotRetried() {
        var attempts = 0
        var waits = 0
        val failure = assertFailsWith<KnownException> {
            repeatRequiredClicks(20, ExitManager(), { waits++ }) { beforeSend ->
                beforeSend()
                requireGesture(++attempts != 2)
            }
        }
        assertEquals(KnownException.Reason.GestureNotCompleted, failure.reason)
        assertEquals(2, attempts)
        assertEquals(0, waits)
    }
}
