package io.github.fate_grand_automata.scripts.models

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum

/** Optional per-turn, nonstrict servant color orders. Existing servant and chain priorities still apply. */
data class ServantColorPriority(val orders: Map<TeamSlot, List<CardTypeEnum>>) {
    init {
        val colors = setOf(CardTypeEnum.Quick, CardTypeEnum.Arts, CardTypeEnum.Buster)
        require(orders.isNotEmpty() && orders.keys.all { it in TeamSlot.list })
        require(orders.values.all { it.size == colors.size && it.toSet() == colors })
    }

    override fun toString() = orders.entries.sortedBy { it.key.position }.joinToString("", prefix = "~") {
        val code = it.value.joinToString("") { color ->
            when (color) {
                CardTypeEnum.Quick -> "q"
                CardTypeEnum.Arts -> "a"
                CardTypeEnum.Buster -> "b"
                CardTypeEnum.Unknown -> error("Unknown card color")
            }
        }
        "${it.key.position}$code"
    }

    companion object {
        fun parse(token: String): ServantColorPriority {
            require(token.startsWith("~") && token.length in 5..25 && (token.length - 1) % 4 == 0)
            val orders = linkedMapOf<TeamSlot, List<CardTypeEnum>>()
            token.drop(1).chunked(4).forEach { part ->
                // Reuse the exact-order tokenizer for the slot/color grammar, then require a permutation.
                val selection = StrictCardOrder.parse("&$part")
                val owner = requireNotNull(selection.owner)
                require(owner !in orders) { "Duplicate servant color priority" }
                orders[owner] = selection.colors
            }
            return ServantColorPriority(orders)
        }
    }
}
