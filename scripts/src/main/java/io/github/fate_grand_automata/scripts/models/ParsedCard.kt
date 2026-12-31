package io.github.fate_grand_automata.scripts.models

import io.github.fate_grand_automata.scripts.enums.CardAffinityEnum
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum

data class ParsedCard(
    val card: CommandCard.Face,
    val servant: TeamSlot,
    val fieldSlot: FieldSlot?,
    /** Color visible on this attack screen; not a prediction of the color after an NP. */
    val type: CardTypeEnum,
    val affinity: CardAffinityEnum = CardAffinityEnum.Normal,
    val isStunned: Boolean = false,
    /** Optional evidence from this frame for a Buster in Aoko's declared NP follow-up. */
    val swapMarked: Boolean? = null,
) {
    override fun equals(other: Any?) = other is ParsedCard && card == other.card

    override fun hashCode() = card.hashCode()
}
