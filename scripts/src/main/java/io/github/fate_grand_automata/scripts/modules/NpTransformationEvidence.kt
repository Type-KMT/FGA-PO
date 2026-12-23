package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.TeamSlot

/** Known on-field portraits from one battle frame. A missing slot is not an unknown portrait. */
internal typealias NpField = Map<FieldSlot, Set<TeamSlot>>

internal data class NpTransformationTicket(val slot: FieldSlot, val owner: TeamSlot, val before: NpField) {
    fun canRefresh(after: NpField, armed: Boolean, sawDeparture: Boolean): Boolean =
        armed && !sawDeparture && before.keys == after.keys &&
            after.getValue(slot).none { it != owner } &&
            before.all { (position, faces) -> position == slot || (faces.isNotEmpty() && after[position] == faces) }

    companion object {
        fun prepare(
            slot: FieldSlot,
            owner: TeamSlot,
            deployed: Map<FieldSlot, TeamSlot>,
            before: NpField,
        ): NpTransformationTicket? {
            if (owner !in TeamSlot.list || deployed[slot] != owner || before.keys != deployed.keys ||
                before[slot] != setOf(owner) || before.any { (other, faces) -> other != slot && owner in faces }
            ) {
                return null
            }
            return NpTransformationTicket(slot, owner, before)
        }
    }
}
