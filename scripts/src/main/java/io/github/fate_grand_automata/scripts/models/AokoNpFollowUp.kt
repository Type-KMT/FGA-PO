package io.github.fate_grand_automata.scripts.models

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum

/** JP Aoko starts with one Quick and two Busters. Exactly one of those Busters becomes Arts. */
internal object AokoNpFollowUp {
    fun resolve(cards: List<ParsedCard>, owner: TeamSlot, field: FieldSlot): List<CommandCard.Face>? {
        if (owner !in TeamSlot.list || cards.size != 5 ||
            cards.map { it.card }.toSet() != CommandCard.Face.list.toSet()
        ) {
            return null
        }
        val owned = cards.filter { it.servant == owner }
        if (owned.any { it.fieldSlot != field }) return null
        val quick = owned.singleOrNull { !it.isStunned && it.type == CardTypeEnum.Quick } ?: return null
        val busters = owned.filter { !it.isStunned && it.type == CardTypeEnum.Buster }
        // Never infer a normal B from a detector miss: require a positively identified partner
        // on this same hand, plus a clear reading on the B we are actually going to tap.
        if (busters.size != 2 || busters.count { it.swapMarked == true } != 1) return null
        val stableBuster = busters.singleOrNull { it.swapMarked == false } ?: return null
        return listOf(quick.card, stableBuster.card)
    }
}
