package io.github.fate_grand_automata.scripts.entrypoints

internal enum class Fade { BLACK, WHITE }

internal class AnimationSkip(private val enabled: Boolean) {
    private var previous: Fade? = null
    private var tapped = false

    // Require two matching observations and consume only one pair per continuous fade.
    fun observe(fade: Fade?, inBattle: Boolean, starting: Boolean, awaitingNp: Boolean): Boolean {
        if (!enabled) return false
        val candidate = fade?.takeIf { inBattle || (starting && it == Fade.BLACK) }
        if (previous != candidate) {
            previous = candidate
            tapped = false
        } else if (candidate != null && !tapped && !awaitingNp) {
            tapped = true
            return true
        }
        // A transformation may finish while the same fade is still visible.
        if (awaitingNp) tapped = true
        return false
    }
}
