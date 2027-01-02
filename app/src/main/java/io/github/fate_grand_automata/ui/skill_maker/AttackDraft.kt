package io.github.fate_grand_automata.ui.skill_maker

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.ServantColorPriority
import io.github.fate_grand_automata.scripts.models.StrictCardOrder
import io.github.fate_grand_automata.scripts.models.TeamSlot

data class OrderChangeRoster(val frontSlots: List<Int>, val subSlots: List<Int>, val hasOrderChange: Boolean) {
    fun inferredSlotForField(field: Int): Int = frontSlots[field - 1]

    fun currentFieldForParty(party: Int): Int? = frontSlots.indexOf(party).takeIf { it >= 0 }?.plus(1)

    companion object {
        fun fromEntries(entries: List<SkillMakerEntry>, limitExclusive: Int): OrderChangeRoster {
            val front = mutableListOf(1, 2, 3)
            val sub = mutableListOf(4, 5, 6)
            var changed = false
            val limit = limitExclusive.coerceIn(0, entries.size)
            for (index in 0 until limit) {
                val entry = entries[index]
                if (entry is SkillMakerEntry.Action && entry.action is AutoSkillAction.OrderChange) {
                    val action = entry.action
                    val startingIndex = action.starting.autoSkillCode - '1'
                    val subIndex = action.sub.autoSkillCode - '1'
                    val tmp = front[startingIndex]
                    front[startingIndex] = sub[subIndex]
                    sub[subIndex] = tmp
                    changed = true
                }
            }
            return OrderChangeRoster(front, sub, changed)
        }
    }
}

data class AttackDraft(
    val npSequence: String = "",
    val cardsBeforeNp: Int = 0,
    val transformEnabled: Boolean = false,
    val chosenOwner: Int? = null,
    val aokoNpQb: Boolean = false,
    val strictMode: Boolean = false,
    val strictSequence: String = "",
    val strictOwner: Int = 0,
    val preservedServantColors: ServantColorPriority? = null,
) {
    fun effectiveTransformOwner(inferredSlots: List<Int>): Int? {
        if (chosenOwner != null) return chosenOwner
        if (npSequence.length != 1) return null
        return inferredSlots.getOrNull(npSequence[0].digitToInt() - 1)
    }

    fun effectiveCardsBeforeNp(): Int = if (transformEnabled && aokoNpQb) {
        0
    } else if (strictMode) {
        0
    } else {
        cardsBeforeNp
    }

    fun toAtk(inferredSlots: List<Int>): AutoSkillAction.Atk? {
        if (strictMode) {
            if (npSequence.isNotEmpty()) return null
            if (strictSequence.length != 3) return null
            if (!strictSequence.all { it in "QAB" }) return null
            if (strictOwner !in 0..6) return null
            val colors = strictSequence.map {
                when (it) {
                    'Q' -> CardTypeEnum.Quick
                    'A' -> CardTypeEnum.Arts
                    'B' -> CardTypeEnum.Buster
                    else -> return null
                }
            }
            val owner = TeamSlot.list.firstOrNull { it.position == strictOwner }
            return AutoSkillAction.Atk(emptySet(), 0, strictCards = StrictCardOrder(colors, owner))
        }

        if (!npSequence.all { it in '1'..'3' }) return null
        if (npSequence.toSet().size != npSequence.length) return null
        if (cardsBeforeNp !in 0..2) return null
        if (effectiveCardsBeforeNp() + npSequence.length > 3) return null
        if (transformEnabled && aokoNpQb && cardsBeforeNp > 0) return null
        if (transformEnabled && npSequence.isEmpty()) return null

        if (npSequence.isEmpty() && cardsBeforeNp == 0 && preservedServantColors == null) {
            return AutoSkillAction.Atk.noOp()
        }

        val npSet = linkedSetOf<CommandCard.NP>()
        for (digit in npSequence) {
            val np = when (digit) {
                '1' -> CommandCard.NP.A
                '2' -> CommandCard.NP.B
                '3' -> CommandCard.NP.C
                else -> return null
            }
            npSet.add(np)
        }

        if (transformEnabled) {
            if (npSequence.length != 1) return null
            val ownerPos = chosenOwner
                ?: inferredSlots.getOrNull(npSequence[0].digitToInt() - 1)
                ?: return null
            if (ownerPos !in 1..6) return null
            val cards = if (aokoNpQb) 0 else cardsBeforeNp
            return AutoSkillAction.Atk(
                npSet,
                cards,
                npTransformOwner = TeamSlot.list[ownerPos - 1],
                aokoNpQb = aokoNpQb,
            )
        }

        return AutoSkillAction.Atk(npSet, cardsBeforeNp, servantColors = preservedServantColors)
    }

    companion object {
        private fun fieldDigit(np: CommandCard.NP): Char = when (np) {
            CommandCard.NP.A -> '1'
            CommandCard.NP.B -> '2'
            CommandCard.NP.C -> '3'
        }

        fun fromAtk(atk: AutoSkillAction.Atk, inferredSlots: List<Int>): AttackDraft {
            atk.strictCards?.let { strict ->
                val sequence = strict.colors.joinToString("") {
                    when (it) {
                        CardTypeEnum.Quick -> "Q"
                        CardTypeEnum.Arts -> "A"
                        CardTypeEnum.Buster -> "B"
                        CardTypeEnum.Unknown -> error("Unknown card color")
                    }
                }
                return AttackDraft(
                    strictMode = true,
                    strictSequence = sequence,
                    strictOwner = strict.owner?.position ?: 0,
                )
            }

            val transformOwner = atk.npTransformOwner
            if (transformOwner != null) {
                val npSequence = atk.nps.joinToString("") { fieldDigit(it).toString() }
                return AttackDraft(
                    npSequence = npSequence,
                    cardsBeforeNp = atk.cardsBeforeNP,
                    transformEnabled = true,
                    chosenOwner = transformOwner.position,
                    aokoNpQb = atk.aokoNpQb,
                )
            }

            if (atk == AutoSkillAction.Atk.noOp()) {
                return AttackDraft()
            }

            val npSequence = atk.nps.joinToString("") { fieldDigit(it).toString() }
            return AttackDraft(
                npSequence = npSequence,
                cardsBeforeNp = atk.cardsBeforeNP,
                preservedServantColors = atk.servantColors,
            )
        }
    }
}
