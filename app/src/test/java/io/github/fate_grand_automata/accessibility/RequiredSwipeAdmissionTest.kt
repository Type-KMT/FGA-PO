package io.github.fate_grand_automata.accessibility

import android.view.MotionEvent
import io.github.fate_grand_automata.shizuku.pressedTouch
import io.github.fate_grand_automata.util.KnownException
import io.github.fate_grand_automata.util.requireGesture
import io.github.fate_grand_automata.util.startRequiredContact
import io.github.lib_automata.ExitManager
import io.github.lib_automata.Location
import io.github.lib_automata.ScriptAbortException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RequiredSwipeAdmissionTest {
    // Exercise the same initial-contact guard and OS delivery helper used by swipe7/swipe8.
    // Android's Path and StrokeDescription construction is deliberately outside this JVM seam.
    private class SwipeQueue(private val continued: Boolean) {
        private val queue = Channel<Runnable>(Channel.UNLIMITED)
        private val dispatcherLock = Any()
        private var draining = false
        private val main = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                val runNow = synchronized(dispatcherLock) {
                    if (draining) {
                        true
                    } else {
                        queue.trySend(block).getOrThrow()
                        false
                    }
                }
                if (runNow) block.run()
            }
        }
        val exit = ExitManager()
        private val originalBinding = Any()

        @Volatile
        var binding = originalBinding
        val sent = mutableListOf<String>()

        private suspend fun deliver(tag: String, beforeSend: () -> Unit = {}) {
            requireGesture(
                awaitBoundGestureResult(10_000, main, { binding === originalBinding }, {
                    beforeSend()
                    true
                }) { finish ->
                    sent += tag
                    finish(true)
                    true
                },
            )
        }

        fun start(scope: CoroutineScope) = scope.async(Dispatchers.Default) {
            runCatching {
                startRequiredContact(exit) { beforeSend -> deliver(if (continued) "down" else "swipe", beforeSend) }
                if (continued) {
                    deliver("move")
                    deliver("end")
                }
            }
        }

        suspend fun next() = withTimeout(5_000) { queue.receive() }

        suspend fun complete() {
            next().run()
            if (continued) {
                next().run()
                next().run()
            }
        }

        suspend fun finish(swipe: Job) = withContext(NonCancellable) {
            // RED assertions can leave a worker suspended on a later queued Main dispatch.
            // Only during teardown, invalidate the binding and let cancellation continuations
            // finish instead of leaving the enclosing runBlocking waiting for that child.
            binding = Any()
            exit.exit()
            synchronized(dispatcherLock) { draining = true }
            swipe.cancel()
            while (true) {
                val pending = queue.tryReceive().getOrNull() ?: break
                pending.run()
            }
            withTimeout(5_000) { swipe.join() }
        }

        fun expected() = if (continued) listOf("down", "move", "end") else listOf("swipe")
    }

    @Test
    fun stoppedRunDoesNotPrepareANewSwipe() {
        val exit = ExitManager()
        exit.exit()
        var prepared = 0
        assertFailsWith<ScriptAbortException> {
            startRequiredContact(exit) { beforeSend ->
                prepared++
                beforeSend()
            }
        }
        assertEquals(0, prepared)
    }

    @Test
    fun stopWhileInitialSwipeGestureIsQueuedPreventsOsSubmission() = runBlocking {
        for (continued in listOf(false, true)) {
            val q = SwipeQueue(continued)
            val swipe = q.start(this)
            try {
                val start = q.next()
                q.exit.exit()
                start.run()
                assertEquals(emptyList(), q.sent)
                val result = withTimeout(5_000) { swipe.await() }
                assertFailsWith<ScriptAbortException> { result.getOrThrow() }
            } finally {
                q.finish(swipe)
            }
        }
    }

    @Test
    fun changedPauseEpochDefersOnlyUnsentSwipeUntilFreshAdmission() = runBlocking {
        for (continued in listOf(false, true)) {
            val q = SwipeQueue(continued)
            val swipe = q.start(this)
            try {
                repeat(2) {
                    val staleStart = q.next()
                    q.exit.pause()
                    q.exit.resume()
                    staleStart.run()
                    assertEquals(emptyList(), q.sent)
                }
                q.complete()
                withTimeout(5_000) { swipe.await().getOrThrow() }
                assertEquals(q.expected(), q.sent)
            } finally {
                q.finish(swipe)
            }
        }
    }

    @Test
    fun stopWhileDeferredSwipeWaitsForResumeAbortsWithoutStartingContact() = runBlocking {
        val q = SwipeQueue(continued = true)
        val swipe = q.start(this)
        try {
            val start = q.next()
            q.exit.pause()
            start.run()
            assertEquals(emptyList(), q.sent)
            q.exit.exit()
            val result = withTimeout(5_000) { swipe.await() }
            assertFailsWith<ScriptAbortException> { result.getOrThrow() }
            assertEquals(emptyList(), q.sent)
        } finally {
            q.finish(swipe)
        }
    }

    @Test
    fun deferredSwipeDoesNotMigrateToNewBinding() = runBlocking {
        val q = SwipeQueue(continued = true)
        val swipe = q.start(this)
        try {
            val start = q.next()
            q.exit.pause()
            start.run()
            assertEquals(emptyList(), q.sent)
            q.binding = Any()
            q.exit.resume()
            val result = withTimeout(5_000) { swipe.await() }
            assertEquals(
                KnownException.Reason.GestureNotCompleted,
                assertFailsWith<KnownException> { result.getOrThrow() }.reason,
            )
            assertEquals(emptyList(), q.sent)
        } finally {
            q.finish(swipe)
        }
    }

    @Test
    fun alreadyAcceptedSwipeFinishesContinuedContactEvenWhenStoppedOrPaused() = runBlocking {
        for (stop in listOf(false, true)) {
            val q = SwipeQueue(continued = true)
            val swipe = q.start(this)
            try {
                q.next().run()
                val move = q.next()
                assertEquals(listOf("down"), q.sent)
                if (stop) q.exit.exit() else q.exit.pause()
                move.run()
                q.next().run()
                withTimeout(5_000) { swipe.await().getOrThrow() }
                assertEquals(q.expected(), q.sent)
            } finally {
                q.finish(swipe)
            }
        }
    }

    @Test
    fun interruptedBindingAfterAcceptedDownNeverContinuesOnReplacement() = runBlocking {
        val q = SwipeQueue(continued = true)
        val swipe = q.start(this)
        try {
            q.next().run()
            val move = q.next()
            q.binding = Any()
            move.run()
            val result = withTimeout(5_000) { swipe.await() }
            assertEquals(
                KnownException.Reason.GestureNotCompleted,
                assertFailsWith<KnownException> { result.getOrThrow() }.reason,
            )
            assertEquals(listOf("down"), q.sent)
        } finally {
            q.finish(swipe)
        }
    }

    @Test
    fun rejectedCancelledOrUnacknowledgedSwipeIsNeverRetried() = runBlocking {
        // Refusal, cancelled callback and missing acknowledgement are distinct delivery outcomes.
        for (outcome in listOf("refused", "cancelled", "unknown")) {
            val exit = ExitManager()
            var submissions = 0
            val failure = assertFailsWith<KnownException> {
                startRequiredContact(exit) { beforeSend ->
                    requireGesture(
                        awaitBoundGestureResult(100, Dispatchers.Unconfined, { true }, {
                            beforeSend()
                            true
                        }) { finish ->
                            submissions++
                            exit.pause()
                            exit.resume()
                            if (outcome == "cancelled") finish(false)
                            outcome != "refused"
                        },
                    )
                }
            }
            assertEquals(KnownException.Reason.GestureNotCompleted, failure.reason)
            assertEquals(1, submissions)
        }
    }

    private val start = Location(10, 20)
    private val end = Location(100, 200)

    @Test
    fun stopDuringShizukuBinderPreparationNeverStartsSwipeContact() {
        val exit = ExitManager()
        val sent = mutableListOf<Int>()
        assertFailsWith<ScriptAbortException> {
            startRequiredContact(exit) { beforeDown ->
                exit.exit()
                pressedTouch(start, end, { action, _ -> sent.add(action) }, beforeDown) { move -> move(end) }
            }
        }
        assertEquals(emptyList(), sent)
    }

    @Test
    fun pauseResumeDuringShizukuBinderPreparationOnlyDefersUnsentSwipe() {
        val exit = ExitManager()
        val sent = mutableListOf<Int>()
        var preparations = 0
        startRequiredContact(exit) { beforeDown ->
            if (++preparations == 1) {
                exit.pause()
                exit.resume()
            }
            pressedTouch(start, end, { action, _ -> sent.add(action) }, beforeDown) { move -> move(end) }
        }
        assertEquals(2, preparations)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP), sent)
    }

    @Test
    fun shizukuSwipeAlreadyDownCompletesSameContactEvenAfterStopOrPause() {
        for (stop in listOf(false, true)) {
            val exit = ExitManager()
            val sent = mutableListOf<Int>()
            startRequiredContact(exit) { beforeDown ->
                pressedTouch(start, end, { action, _ -> sent.add(action) }, beforeDown) { move ->
                    if (stop) exit.exit() else exit.pause()
                    move(end)
                }
            }
            assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP), sent)
            exit.exit()
        }
    }

    @Test
    fun rejectedShizukuMoveStillCancelsOnlyExistingContactAndDoesNotStartAnother() {
        val exit = ExitManager()
        val sent = mutableListOf<Int>()
        var preparations = 0
        assertFailsWith<KnownException> {
            startRequiredContact(exit) { beforeDown ->
                preparations++
                pressedTouch(start, end, { action, _ ->
                    sent += action
                    action != MotionEvent.ACTION_MOVE
                }, beforeDown) { move -> move(end) }
            }
        }
        assertEquals(1, preparations)
        assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL), sent)
    }
}
