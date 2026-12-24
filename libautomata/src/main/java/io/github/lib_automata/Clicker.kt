package io.github.lib_automata

import javax.inject.Inject

/** Optional completed stroke without a trailing wait. The caller controls pacing. */
interface SingleStroke {
    fun tap(location: Location): Boolean
}

interface Clicker {
    fun tap(location: Location): Boolean
    operator fun invoke(location: Location, times: Int = 1)
}

class RealClicker @Inject constructor(
    private val gestureService: GestureService,
    private val exitManager: ExitManager,
    private val transform: Transformer,
) : Clicker {
    override fun tap(location: Location): Boolean {
        // Optional strokes target a transient animation. Never wait across pause/resume.
        if (!exitManager.mayTapNow) return false
        return (gestureService as? SingleStroke)?.tap(transform.toScreen(location)) ?: false
    }

    override fun invoke(location: Location, times: Int) {
        exitManager.checkExitRequested()
        gestureService.click(transform.toScreen(location), times)
    }
}
