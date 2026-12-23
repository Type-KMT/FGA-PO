package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.TeamSlot

/** Fail closed for tied, weak or non-finite owner scores. */
internal fun strictOwnerFromScores(scores: Map<TeamSlot, Double>, minimum: Double): TeamSlot? {
    if (scores.isEmpty() || !minimum.isFinite() || scores.any { it.key == TeamSlot.Unknown || !it.value.isFinite() }) {
        return null
    }
    val ordered = scores.entries.sortedByDescending { it.value }
    val best = ordered.first()
    if (best.value < minimum) return null
    // Conservative ambiguity rejection; real-device recognition still requires fixture validation.
    if (ordered.size > 1 && best.value - ordered[1].value <= 0.05) return null
    return best.key
}

/** Color and owner recognizers are independent; conflicting or absent labels never invent a color. */
internal fun uniqueCardType(matches: List<Pair<CardTypeEnum, Boolean>>): CardTypeEnum =
    matches.filter { it.second }.singleOrNull()?.first ?: CardTypeEnum.Unknown
