package io.github.fate_grand_automata.scripts.entrypoints

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

internal enum class Fade { BLACK, WHITE }

internal class AnimationSkip(val enabled: Boolean, private val pause: (Duration) -> Unit) {
    var inBattle = false
        private set
    private var starting = false
    private var suspendedForNp = false
    private var consumed = false
    private val active get() = enabled && (starting || inBattle)
    val scanning get() = active && !consumed && !suspendedForNp

    fun consumeTurn() {
        consumed = true
    }

    fun interrupt() {
        // An unknown/short-lived interruption is not proof of a new animation.
        starting = false
    }

    fun leaveBattle() {
        interrupt()
        consumed = false
        suspendedForNp = false
        inBattle = false
    }

    fun enterBattle(confirmedTurn: Boolean = true) {
        interrupt()
        consumed = !confirmedTurn
        suspendedForNp = false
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
        // Revalidation of a stroke pair still needs the detector after its one-shot
        // budget has been consumed. Only discovery of another pair uses scanning.
        !active || samples.isEmpty() -> null

        samples.all(black) -> Fade.BLACK

        inBattle && samples.all(white) -> Fade.WHITE

        else -> null
    }

    // True means this cycle already waited. Otherwise resume the normal battle loop cadence.
    fun poll(fade: Fade?, awaitingNp: () -> Boolean, refresh: () -> Fade?, tap: () -> Boolean): Boolean {
        if (!scanning) return false
        if (awaitingNp()) {
            suspendedForNp = true
            return false
        }
        if (suspendedForNp || consumed) return false
        if (fade == null) {
            pause(150.milliseconds)
            return true
        }
        if (starting && fade != Fade.BLACK) return false
        // Consume this opportunity before the first wait. A single bad or missing frame,
        // a colour change, or a refused stroke is not evidence of a new battle animation.
        consumed = true

        fun stillVisible(): Boolean {
            if (awaitingNp()) return false
            val observed = refresh()
            if (awaitingNp()) return false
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
