package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.CardPriorityPerWave
import io.github.fate_grand_automata.scripts.models.CardScore
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.ServantColorPriority
import io.github.fate_grand_automata.scripts.models.ServantPriorityPerWave
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject

@ScriptScope
class FaceCardPriority @Inject constructor(
    private val cardPriority: CardPriorityPerWave,
    private val servantPriority: ServantPriorityPerWave,
) {

    private fun applyCardPriority(cards: List<ParsedCard>, stage: Int): List<ParsedCard> {
        val groupedByScore = cards.groupBy { CardScore(it.type, it.affinity) }

        return cardPriority
            .atWave(stage)
            .mapNotNull { groupedByScore[it] }
            .flatten()
    }

    private fun applyServantPriority(
        cards: List<ParsedCard>,
        stage: Int,
        servantColors: ServantColorPriority?,
    ): List<ParsedCard> {
        val groupedByServant = cards.groupBy { it.servant }

        return servantPriority
            .atWave(stage)
            .mapNotNull { groupedByServant[it] }
            .map { servantCards ->
                val normalOrder = applyCardPriority(
                    // Stunned cards at the end
                    cards = servantCards.filter { it.type != CardTypeEnum.Unknown },
                    stage = stage,
                )
                val colorOrder = servantColors?.orders?.get(servantCards.first().servant)
                if (colorOrder == null) normalOrder else normalOrder.sortedBy { colorOrder.indexOf(it.type) }
            }
            .flatten()
            .let { picked ->
                // In case less than 3 cards are picked
                val notPicked = cards - picked

                if (servantColors == null) {
                    picked + notPicked
                } else {
                    val fallback = applyCardPriority(notPicked, stage)
                    picked + fallback + (notPicked - fallback)
                }
            }
    }

    fun sort(
        cards: List<ParsedCard>,
        stage: Int,
        useServantPriority: Boolean,
        servantColors: ServantColorPriority? = null,
    ): List<ParsedCard> =
        if (servantColors != null) {
            applyServantPriority(cards, stage, servantColors).distinctBy { it.card }
        } else if (useServantPriority) {
            applyServantPriority(cards, stage, null)
        } else {
            applyCardPriority(cards, stage)
        }
}
