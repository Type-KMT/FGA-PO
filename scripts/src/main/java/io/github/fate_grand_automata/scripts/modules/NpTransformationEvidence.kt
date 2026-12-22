package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.TeamSlot

/** One explicit launcher answer, restricted to the first observed turn of the current quest.
 * A later quest, field change, second turn or consumed marker cannot inherit it.
 */
internal class CurrentNpLineup {
    private var confirmed = false
    private var firstTurnStarted = false

    fun confirm() {
        confirmed = true
        firstTurnStarted = false
    }

    fun beginTurn() {
        if (firstTurnStarted) clear() else firstTurnStarted = true
    }

    fun take(): Boolean = (confirmed && firstTurnStarted).also { clear() }

    fun clear() {
        confirmed = false
        firstTurnStarted = false
    }
}

internal data class KnownPortraitForm(val owner: TeamSlot, val index: Int)

internal sealed interface PortraitEvidence {
    data class Known(val form: KnownPortraitForm) : PortraitEvidence
    data object Ambiguous : PortraitEvidence
    data object NoKnownMatch : PortraitEvidence
}

/** A score below the search floor is not a known portrait; a weak or competing match is ambiguous. */
internal fun classifyPortrait(scores: Map<KnownPortraitForm, Double>, minimum: Double): PortraitEvidence {
    if (scores.isEmpty() || !minimum.isFinite() || scores.values.any { !it.isFinite() || it !in 0.0..1.0 }) {
        return PortraitEvidence.Ambiguous
    }
    val ranked = scores.entries.sortedByDescending { it.value }
    val best = ranked.first()
    if (best.value < 0.5) return PortraitEvidence.NoKnownMatch
    if (best.value < minimum || (ranked.size > 1 && best.value - ranked[1].value <= 0.05)) {
        return PortraitEvidence.Ambiguous
    }
    return PortraitEvidence.Known(best.key)
}

internal data class NpIdentityFrame(
    val stableBattleScreen: Boolean,
    val portraits: Map<FieldSlot, PortraitEvidence>,
    val support: Set<FieldSlot>,
)

internal data class NpTransformationTicket(
    val owner: TeamSlot,
    val slot: FieldSlot,
    val before: NpIdentityFrame,
    val knownForms: Int,
)

internal sealed interface NpTransformationDecision {
    data class Known(val index: Int) : NpTransformationDecision
    data object Reject : NpTransformationDecision
}

/** Only an explicit expectation, verified unchanged roster, and two consistent frames can yield a ticket. */
internal fun prepareTransformation(
    owner: TeamSlot,
    slot: FieldSlot,
    roster: Map<FieldSlot, TeamSlot>,
    unverified: Set<TeamSlot>,
    expectedSupport: Set<FieldSlot>,
    frames: List<NpIdentityFrame>,
    knownForms: Int,
    confirmedUniqueLineup: Boolean = false,
): NpTransformationTicket? {
    if (frames.size != 2 || frames[0] != frames[1]) return null
    val frame = frames.first()
    if (!frame.stableBattleScreen || frame.portraits.keys != roster.keys || frame.support != expectedSupport) {
        return null
    }
    // A missing badge is never evidence of ownership. Without a tracked support companion,
    // require a human-confirmed unique full party and two independently recognized field companions.
    val hasSupportWitness = expectedSupport.size == 1 && slot !in expectedSupport
    val hasLineupWitness = confirmedUniqueLineup && expectedSupport.isEmpty() &&
        roster.size == FieldSlot.list.size &&
        roster.all { (position, identity) -> position.position == identity.position }
    if (owner !in TeamSlot.list || roster[slot] != owner || (!hasSupportWitness && !hasLineupWitness) ||
        knownForms != 2
    ) {
        return null
    }
    if (roster.values.toSet().size != roster.size || roster.values.any { it !in TeamSlot.list || it in unverified }) {
        return null
    }
    if (roster.any { (position, identity) ->
            val known = frame.portraits[position] as? PortraitEvidence.Known
            known?.form?.owner != identity
        }
    ) {
        return null
    }
    val previous = (frame.portraits.getValue(slot) as PortraitEvidence.Known).form
    if (previous.index !in 0 until knownForms || (hasLineupWitness && previous.index != 0)) return null
    return NpTransformationTicket(owner, slot, frame, knownForms)
}

/** An unknown portrait may be a replacement, even with an empty-looking slot. Never learn it. */
internal fun resolveTransformation(
    ticket: NpTransformationTicket,
    frames: List<NpIdentityFrame>,
    armed: Boolean,
): NpTransformationDecision {
    if (!armed || frames.size != 2 || frames[0] != frames[1]) return NpTransformationDecision.Reject
    val after = frames.first()
    val before = ticket.before
    if (!after.stableBattleScreen || after.portraits.keys != before.portraits.keys || after.support != before.support) {
        return NpTransformationDecision.Reject
    }
    if (before.portraits.any { (slot, evidence) -> slot != ticket.slot && after.portraits[slot] != evidence }) {
        return NpTransformationDecision.Reject
    }
    val previous = (before.portraits.getValue(ticket.slot) as PortraitEvidence.Known).form
    return when (val target = after.portraits[ticket.slot]) {
        is PortraitEvidence.Known -> if (
            target.form.owner == ticket.owner && target.form.index in 0 until ticket.knownForms &&
            target.form.index != previous.index
        ) {
            NpTransformationDecision.Known(target.form.index)
        } else {
            NpTransformationDecision.Reject
        }

        else -> NpTransformationDecision.Reject
    }
}
