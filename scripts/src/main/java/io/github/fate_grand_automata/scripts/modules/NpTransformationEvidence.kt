package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.TeamSlot

/** One frame: missing key = no presence signal; empty set = present but no known portrait. */
internal typealias NpField = Map<FieldSlot, Set<TeamSlot>>

/** The roster comes from this quest's tracker; unreadable HUD pixels never delete a candidate. */
internal data class NpTransformationTicket(
    val slot: FieldSlot,
    val owner: TeamSlot,
    val roster: Map<FieldSlot, TeamSlot>,
) {
    fun contradicts(field: NpField) = field.any { (position, matches) ->
        position !in roster || matches.any { it != roster[position] }
    }

    /** A real solo roster needs no witness. With allies, one independently matching ally is enough;
     * unreadable allies are not affirmative matches, nor evidence of a substitution.
     */
    private fun hasWitness(field: NpField) = roster.size == 1 ||
        field.any { (position, matches) -> position != slot && matches == setOf(roster[position]) }

    fun canPrepare(field: NpField, strictQb: Boolean = false) =
        !contradicts(field) && field[slot] == setOf(owner) && (strictQb || hasWitness(field))

    fun canRefresh(after: NpField, armed: Boolean, sawDeparture: Boolean, learning: Boolean = true): Boolean =
        armed && !sawDeparture && slot in after && !contradicts(after) &&
            if (learning) {
                roster.all { (position, companion) -> position == slot || after[position] == setOf(companion) }
            } else {
                hasWitness(after)
            }

    companion object {
        fun fromRoster(slot: FieldSlot, owner: TeamSlot, deployed: Map<FieldSlot, TeamSlot>): NpTransformationTicket? {
            if (owner !in TeamSlot.list || deployed[slot] != owner || TeamSlot.Unknown in deployed.values ||
                deployed.values.toSet().size != deployed.size
            ) {
                return null
            }
            return NpTransformationTicket(slot, owner, deployed.toMap())
        }

        fun prepare(slot: FieldSlot, owner: TeamSlot, deployed: Map<FieldSlot, TeamSlot>, before: NpField) =
            fromRoster(slot, owner, deployed)?.takeIf { it.canPrepare(before) }
    }
}

internal enum class NpCheckStage {
    ROSTER,
    BEFORE_ATTACK,
    NP_FACE,
    DEPARTURE,
    AFTER_NP,
    INFO,
    TIMEOUT,
}
