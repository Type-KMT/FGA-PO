package io.github.fate_grand_automata.scripts.models

data class NPUsage(
    val nps: Set<CommandCard.NP>,
    val cardsBeforeNP: Int,
    val strictCards: StrictCardOrder? = null,
    val servantColors: ServantColorPriority? = null,
) {
    init {
        require(strictCards == null || (nps.isEmpty() && cardsBeforeNP == 0 && servantColors == null))
    }

    companion object {
        val none = NPUsage(emptySet(), 0)
    }
}
