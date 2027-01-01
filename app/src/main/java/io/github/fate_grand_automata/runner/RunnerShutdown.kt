package io.github.fate_grand_automata.runner

import androidx.annotation.MainThread
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

/** One shutdown per service instance, including an unexpected onDestroy. */
internal class RunnerShutdown(private val dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate) {
    var requested = false
        private set

    @MainThread
    fun request(serviceJob: Job, worker: Job?, stopScript: () -> Unit, release: () -> Unit, stopService: () -> Unit) {
        if (requested) return
        requested = true
        stopScript()

        // Cleanup must outlive the cancelled picker and never block Main waiting for a script.
        CoroutineScope(dispatcher).launch {
            serviceJob.cancelAndJoin()
            worker?.join()
            try {
                release()
            } finally {
                stopService()
            }
        }
    }
}

/** The exit recording delay can outlast the run cooldown and overlap the next run. Main thread only. */
internal class RunRecordings {
    private val open = mutableSetOf<AutoCloseable>()

    fun track(recording: AutoCloseable) {
        open.add(recording)
    }

    fun finish(recording: AutoCloseable) {
        if (open.remove(recording)) recording.close()
    }

    fun finishAll(onFailure: (Throwable) -> Unit) {
        open.toList().forEach { recording ->
            runCatching { finish(recording) }.onFailure(onFailure)
        }
    }
}
