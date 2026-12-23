package io.github.fate_grand_automata.scripts.models

import io.github.fate_grand_automata.scripts.enums.CardAffinityEnum
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum

/** An exact, terminal three-face-card attack, optionally restricted to an original party slot. */
data class StrictCardOrder(val colors: List<CardTypeEnum>, val owner: TeamSlot? = null) {
    init {
        require(colors.size == 3 && colors.none { it == CardTypeEnum.Unknown })
        require(owner == null || owner in TeamSlot.list)
    }

    fun resolve(cards: List<ParsedCard>): List<CommandCard.Face>? {
        if (cards.size != 5 || cards.map { it.card }.toSet() != CommandCard.Face.list.toSet()) return null
        val remaining = cards.filter { card ->
            !card.isStunned && card.type != CardTypeEnum.Unknown &&
                (owner == null || (card.servant == owner && card.fieldSlot != null))
        }.sortedWith(
            compareBy<ParsedCard> {
                when (it.affinity) {
                    CardAffinityEnum.Weak -> 0
                    CardAffinityEnum.Normal -> 1
                    CardAffinityEnum.Resist -> 2
                }
            }.thenBy { it.card.index },
        ).toMutableList()
        return colors.map { color ->
            val match = remaining.firstOrNull { it.type == color } ?: return null
            remaining.remove(match)
            match.card
        }
    }

    override fun toString(): String {
        val colorCode = colors.joinToString("") {
            when (it) {
                CardTypeEnum.Quick -> "q"
                CardTypeEnum.Arts -> "a"
                CardTypeEnum.Buster -> "b"
                CardTypeEnum.Unknown -> error("Unknown card color")
            }
        }
        return "&${owner?.position ?: ""}$colorCode"
    }

    companion object {
        fun parse(token: String): StrictCardOrder {
            val match = Regex("&([1-6]?)([qab]{3})", RegexOption.IGNORE_CASE).matchEntire(token)
                ?: throw IllegalArgumentException("Expected &qab or &1qab (party slot 1-6, three Q/A/B colors)")
            val owner = match.groupValues[1].takeIf { it.isNotEmpty() }?.toInt()?.let { TeamSlot.list[it - 1] }
            val colors = match.groupValues[2].lowercase().map {
                when (it) {
                    'q' -> CardTypeEnum.Quick
                    'a' -> CardTypeEnum.Arts
                    'b' -> CardTypeEnum.Buster
                    else -> error("Unknown card color")
                }
            }
            return StrictCardOrder(colors, owner)
        }
    }
}
