package io.github.lib_automata

import javax.inject.Inject

/** Optional completed stroke without a trailing wait. The caller controls pacing. */
interface SingleStroke {
    fun tap(location: Location, maySend: () -> Boolean): Boolean
}

interface Clicker {
    fun tap(location: Location, observedEpoch: Long): Boolean
    operator fun invoke(location: Location, times: Int = 1)
}

class RealClicker @Inject constructor(
    private val gestureService: GestureService,
    private val exitManager: ExitManager,
    private val transform: Transformer,
) : Clicker {
    override fun tap(location: Location, observedEpoch: Long): Boolean {
        // Optional strokes target a transient animation. Never wait across pause/resume.
        val maySend = { exitManager.mayTapNow && exitManager.pauseEpoch == observedEpoch }
        if (!maySend()) return false
        return (gestureService as? SingleStroke)?.tap(transform.toScreen(location), maySend) ?: false
    }

    override fun invoke(location: Location, times: Int) {
        exitManager.checkExitRequested()
        gestureService.click(transform.toScreen(location), times)
    }
}
