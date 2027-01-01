package io.github.fate_grand_automata.runner

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RunnerShutdownTest {
    private val shutdown = RunnerShutdown(Dispatchers.Unconfined)
    private val service = Job()
    private val events = mutableListOf<String>()

    private fun stop(worker: Job? = null) = shutdown.request(
        service,
        worker,
        stopScript = { events += "stop" },
        release = { events += "close" },
        stopService = { events += "leave foreground" },
    )

    @Test
    fun idleStopAndDestroyCloseOnceBeforeLeavingForeground() {
        stop()
        stop()
        assertTrue(shutdown.requested)
        assertTrue(service.isCancelled)
        assertEquals(listOf("stop", "close", "leave foreground"), events)
    }

    @Test
    fun stoppingWorkerRetainsCaptureUntilExitEvenAfterDuplicateStop() {
        val worker = Job()
        stop(worker)
        stop(worker)
        assertEquals(listOf("stop"), events)
        worker.complete()
        assertEquals(listOf("stop", "close", "leave foreground"), events)
    }

    @Test
    fun cancellingPreparationWaitsForCleanupAndRejectsLateStart() {
        val allowCleanup = CompletableDeferred<Unit>()
        CoroutineScope(service + Dispatchers.Unconfined).launch {
            try {
                awaitCancellation()
            } finally {
                withContext(NonCancellable) {
                    allowCleanup.await()
                    events += "prepared resources freed"
                }
            }
        }
        stop()
        CoroutineScope(service + Dispatchers.Unconfined).launch { events += "late launch" }
        assertEquals(listOf("stop"), events)
        allowCleanup.complete(Unit)
        assertEquals(listOf("stop", "prepared resources freed", "close", "leave foreground"), events)
    }
}
