package io.github.fate_grand_automata.accessibility

import io.github.lib_automata.ExitManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals

class QueuedGestureAdmissionTest {
    private class QueuedMain : CoroutineDispatcher() {
        val tasks = ArrayDeque<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            tasks.addLast(block)
        }
    }

    private class Run {
        val exit = ExitManager()
        val observedEpoch = exit.pauseEpoch
        var bound = true
    }

    private fun assertDelivery(expected: Int, optional: Boolean = true, whileQueued: Run.() -> Unit = {}) {
        runBlocking {
            val run = Run()
            val main = QueuedMain()
            var sends = 0
            val send: ((Boolean) -> Unit) -> Boolean = { finish ->
                sends++
                finish(true)
                true
            }
            val result = async(start = CoroutineStart.UNDISPATCHED) {
                if (optional) {
                    awaitBoundGestureResult(10_000, main, { run.bound }, {
                        run.exit.mayTapNow && run.exit.pauseEpoch == run.observedEpoch
                    }, send)
                } else {
                    // Normal clicks/swipes retain their pre-existing binding-only admission.
                    awaitBoundGestureResult(10_000, main, { run.bound }, send = send)
                }
            }
            assertEquals(1, main.tasks.size)
            assertEquals(0, sends)
            run.whileQueued()
            main.tasks.removeFirst().run()
            assertEquals(expected, sends)
            assertEquals(expected == 1, result.await())
        }
    }

    // A Binding is a fresh token on each onServiceConnected, even if the service object is reused.
    private class TestBinding(val service: Any)

    private class PairQueue {
        private val main = QueuedMain()
        val exit = ExitManager()
        var binding = TestBinding(Any())
        val sent = mutableListOf<String>()

        suspend fun submit(scope: CoroutineScope, tag: String, whileQueued: () -> Unit = {}): Boolean {
            val observedEpoch = exit.pauseEpoch
            val originalBinding = binding
            val result = scope.async(start = CoroutineStart.UNDISPATCHED) {
                awaitBoundGestureResult(10_000, main, { binding === originalBinding }, {
                    exit.mayTapNow && exit.pauseEpoch == observedEpoch
                }) { finish ->
                    sent += tag
                    finish(true)
                    true
                }
            }
            assertEquals(1, main.tasks.size)
            whileQueued()
            main.tasks.removeFirst().run()
            assertEquals(0, main.tasks.size)
            return result.await()
        }
    }

    @Test
    fun rebindingSameServiceRejectsOldTokenAndAcceptsNewToken() = runBlocking {
        val q = PairQueue()
        assertEquals(false, q.submit(this, "old") { q.binding = TestBinding(q.binding.service) })
        assertEquals(true, q.submit(this, "new"))
        assertEquals(listOf("new"), q.sent)
    }

    @Test
    fun newObservationAfterResumeCanSubmitAfterStaleOneWasDiscarded() = runBlocking {
        val q = PairQueue()
        assertEquals(
            false,
            q.submit(this, "stale") {
                q.exit.pause()
                q.exit.resume()
            },
        )
        assertEquals(true, q.submit(this, "fresh"))
        assertEquals(listOf("fresh"), q.sent)
    }

    @Test
    fun stoppingDuringQueueWaitForSecondStrokeLeavesOnlyFirstDelivered() = runBlocking {
        val q = PairQueue()
        assertEquals(true, q.submit(this, "first"))
        assertEquals(false, q.submit(this, "second") { q.exit.exit() })
        assertEquals(listOf("first"), q.sent)
    }

    @Test
    fun stopWhileMainIsQueuedDoesNotSendOptionalGesture() = assertDelivery(0) { exit.exit() }

    @Test
    fun pauseWhileMainIsQueuedDoesNotSendOptionalGesture() = assertDelivery(0) { exit.pause() }

    @Test
    fun completedPauseResumeWhileMainIsQueuedDoesNotReviveOptionalGesture() = assertDelivery(0) {
        exit.pause()
        exit.resume()
    }

    @Test
    fun lostBindingWhileMainIsQueuedDoesNotSendGesture() = assertDelivery(0) { bound = false }

    @Test
    fun unchangedRunAndBindingSendOptionalGestureOnce() = assertDelivery(1)

    @Test
    fun requiredGestureStillUsesBindingOnly() = assertDelivery(1, optional = false) {
        exit.pause()
        exit.resume()
    }
}
