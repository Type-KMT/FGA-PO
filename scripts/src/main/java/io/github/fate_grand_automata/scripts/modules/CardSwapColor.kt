package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum

/**
 * The experimental JP card swap changes a displayed Buster/Quick to Arts only on
 * positive icon evidence. A missing/invalid/near-threshold measurement is not evidence
 * of absence. A null result means stop before selecting any cards.
 */
internal fun resolveCardSwapColor(
    original: CardTypeEnum,
    stunned: Boolean,
    enabled: Boolean,
    minimum: Double,
    iconScore: () -> Double?,
): CardTypeEnum? {
    if (!enabled || stunned || original == CardTypeEnum.Arts) return original
    if (original == CardTypeEnum.Unknown || !minimum.isFinite() || minimum !in 0.8..1.0) return null
    val score = iconScore()?.takeIf { it.isFinite() && it in -1.0..1.0 } ?: return null
    return when {
        score >= minimum -> CardTypeEnum.Arts

        // An uncalibrated margin deliberately stops instead of guessing around the threshold.
        score >= minimum - 0.1 -> null

        else -> original
    }
}
