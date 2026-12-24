package io.github.fate_grand_automata.scripts.entrypoints

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

internal enum class Fade { BLACK, WHITE }

internal class AnimationSkip(
    val enabled: Boolean,
    private val pause: (Duration) -> Unit,
    private val tap: () -> Boolean,
) {
    var inBattle = false
        private set
    private var starting = false
    private var suspendedForNp = false
    private var consumed: Fade? = null
    val scanning get() = enabled && (starting || inBattle)

    fun interrupt() {
        starting = false
        suspendedForNp = false
        consumed = null
    }

    fun leaveBattle() {
        interrupt()
        inBattle = false
    }

    fun enterBattle() {
        interrupt()
        inBattle = true
    }

    fun startQuest(repeat: Boolean) {
        leaveBattle()
        if (!enabled) return
        // Initial start already waits after the Start button. Repeat goes straight from support.
        if (repeat) pause(2000.milliseconds)
        starting = true
    }

    fun <T> detect(samples: List<T>, black: (T) -> Boolean, white: (T) -> Boolean): Fade? = when {
        !scanning || samples.isEmpty() -> null
        samples.all(black) -> Fade.BLACK
        inBattle && samples.all(white) -> Fade.WHITE
        else -> null
    }

    // True means this cycle already waited. Otherwise resume the normal battle loop cadence.
    fun poll(fade: Fade?, awaitingNp: () -> Boolean, refresh: () -> Fade?): Boolean {
        if (!scanning) return false
        if (awaitingNp()) {
            suspendedForNp = true
            return false
        }
        if (suspendedForNp) {
            if (fade != null) return false
            suspendedForNp = false
        }
        if (fade == null) {
            consumed = null
            pause(150.milliseconds)
            return true
        }
        if (fade == consumed || (starting && fade != Fade.BLACK)) return false
        consumed = fade

        fun stillVisible(): Boolean {
            if (awaitingNp()) return false
            val observed = refresh()
            if (awaitingNp()) return false
            if (observed != fade) consumed = null
            return observed == fade
        }

        // Target the flash itself, never an unidentified screen after it.
        pause(if (fade == Fade.WHITE) 50.milliseconds else 120.milliseconds)
        if (!stillVisible()) return false
        // Spend the single start attempt even if dispatch fails or the screen changes mid-pair.
        val wasStarting = starting
        try {
            if (tap()) {
                // First stroke has completed. Leave more than one 30 fps frame before the next.
                pause(60.milliseconds)
                if (stillVisible()) tap()
            }
        } finally {
            if (wasStarting) starting = false
        }
        return false
    }
}
