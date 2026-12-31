package io.github.fate_grand_automata.scripts.models

data class NPUsage(
    val nps: Set<CommandCard.NP>,
    val cardsBeforeNP: Int,
    val strictCards: StrictCardOrder? = null,
    val servantColors: ServantColorPriority? = null,
    val npTransformOwner: TeamSlot? = null,
    val aokoNpQb: Boolean = false,
) {
    init {
        require(!aokoNpQb || (npTransformOwner != null && cardsBeforeNP == 0)) {
            "!qb requires the transforming NP first"
        }
        require(strictCards == null || (nps.isEmpty() && cardsBeforeNP == 0 && servantColors == null))
        require(
            npTransformOwner == null ||
                (
                    npTransformOwner in TeamSlot.list && nps.size == 1 &&
                        strictCards == null && servantColors == null &&
                        cardsBeforeNP in 0..2
                    ),
        )
    }

    companion object {
        val none = NPUsage(emptySet(), 0)
    }
}
