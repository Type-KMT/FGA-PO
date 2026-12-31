package io.github.fate_grand_automata.scripts.models

sealed class AutoSkillAction {
    data class Atk constructor(
        val nps: Set<CommandCard.NP>,
        val cardsBeforeNP: Int,
        val strictCards: StrictCardOrder? = null,
        val servantColors: ServantColorPriority? = null,
        val npTransformOwner: TeamSlot? = null,
        val aokoNpQb: Boolean = false,
    ) : AutoSkillAction() {
        init {
            require(cardsBeforeNP in 0..2) { "Only 0, 1 or 2 cards can be used before NP" }
            require(!aokoNpQb || (npTransformOwner != null && cardsBeforeNP == 0)) {
                "!qb requires the transforming NP first"
            }
            require(strictCards == null || (nps.isEmpty() && cardsBeforeNP == 0 && servantColors == null))
            require(
                npTransformOwner == null ||
                    (
                        npTransformOwner in TeamSlot.list && nps.size == 1 &&
                            strictCards == null && servantColors == null
                        ),
            )
        }

        operator fun plus(other: Atk): Atk {
            require(strictCards == null && other.strictCards == null) {
                "Strict order cannot be combined with another attack"
            }
            require(servantColors == null || other.servantColors == null) { "Duplicate servant color priority" }
            require(npTransformOwner == null && other.npTransformOwner == null) { "NP transformation must be terminal" }
            return Atk(
                nps + other.nps,
                cardsBeforeNP + other.cardsBeforeNP,
                servantColors = servantColors ?: other.servantColors,
            )
        }

        fun toNPUsage() = NPUsage(nps, cardsBeforeNP, strictCards, servantColors, npTransformOwner, aokoNpQb)

        companion object {
            fun noOp() = Atk(emptySet(), 0)

            fun np(np: CommandCard.NP) = Atk(setOf(np), 0)

            fun cardsBeforeNP(cards: Int) = Atk(emptySet(), cards)
        }
    }

    class ServantSkill(val skill: Skill.Servant, val targets: List<ServantTarget>) : AutoSkillAction()

    class MasterSkill(val skill: Skill.Master, val target: ServantTarget?) : AutoSkillAction()

    class TargetEnemy(val enemy: EnemyTarget) : AutoSkillAction()

    class CommandSpell(val skill: Skill.CommandSpell, val target: ServantTarget?) : AutoSkillAction()

    class OrderChange(val starting: OrderChangeMember.Starting, val sub: OrderChangeMember.Sub) : AutoSkillAction()
}
