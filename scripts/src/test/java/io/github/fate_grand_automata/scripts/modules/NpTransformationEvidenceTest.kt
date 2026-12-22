package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.TeamSlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NpTransformationEvidenceTest {
    private val roster = mapOf(FieldSlot.A to TeamSlot.A, FieldSlot.B to TeamSlot.B)
    private fun known(owner: TeamSlot, index: Int = 0) = PortraitEvidence.Known(KnownPortraitForm(owner, index))
    private val before = NpIdentityFrame(
        true,
        mapOf(FieldSlot.A to known(TeamSlot.A), FieldSlot.B to known(TeamSlot.B)),
        setOf(FieldSlot.B),
    )
    private fun pair(frame: NpIdentityFrame) = listOf(frame, frame)
    private fun ticket(forms: Int = 2) = assertNotNull(
        prepareTransformation(
            TeamSlot.A,
            FieldSlot.A,
            roster,
            emptySet(),
            before.support,
            pair(before),
            forms,
        ),
    )
    private fun changedTarget(evidence: PortraitEvidence) = before.copy(
        portraits = before.portraits + (FieldSlot.A to evidence),
    )

    @Test
    fun explicitMarkerOnlyAfterOneNpAndTerminal() {
        val command = AutoSkillCommand.parse("4^1,&1qab")
        assertTrue(command.usesNpTransformation)
        assertTrue(command.usesPersonalCardSelection)
        val first = command[0, 0].last() as AutoSkillAction.Atk
        assertEquals(TeamSlot.A, first.toNPUsage().npTransformOwner)
        assertEquals(setOf(CommandCard.NP.A), first.nps)
        assertNull((AutoSkillCommand.parse("4")[0, 0].last() as AutoSkillAction.Atk).npTransformOwner)
        listOf("^1", "45^1", "4^0", "4^7", "4^1a", "4^1^1", "&qab^1", "4a^1", "4~1qab^1").forEach {
            assertFailsWith<AutoBattle.BattleExitException> { AutoSkillCommand.parse(it) }
        }
    }

    @Test
    fun ownerMismatchAndUnverifiedOrSupportAreRejectedBeforeNp() {
        assertNull(
            prepareTransformation(
                TeamSlot.B,
                FieldSlot.A,
                roster,
                emptySet(),
                before.support,
                pair(before),
                2,
            ),
        )
        assertNull(
            prepareTransformation(
                TeamSlot.A,
                FieldSlot.A,
                roster,
                setOf(TeamSlot.A),
                before.support,
                pair(before),
                2,
            ),
        )
        val ownerUnclear = before.copy(support = emptySet())
        assertNull(
            prepareTransformation(
                TeamSlot.A,
                FieldSlot.A,
                roster,
                emptySet(),
                emptySet(),
                pair(ownerUnclear),
                2,
            ),
        )
        val support = before.copy(support = setOf(FieldSlot.A))
        assertNull(
            prepareTransformation(
                TeamSlot.A,
                FieldSlot.A,
                roster,
                emptySet(),
                support.support,
                pair(support),
                2,
            ),
        )
    }

    @Test
    fun ambiguousCompetingOrWeakScoresAreNotKnown() {
        val a = KnownPortraitForm(TeamSlot.A, 0)
        val b = KnownPortraitForm(TeamSlot.B, 0)
        assertEquals(PortraitEvidence.Known(a), classifyPortrait(mapOf(a to 0.93, b to 0.81), 0.8))
        assertEquals(PortraitEvidence.Ambiguous, classifyPortrait(mapOf(a to 0.93, b to 0.91), 0.8))
        assertEquals(PortraitEvidence.Ambiguous, classifyPortrait(mapOf(a to 0.79, b to 0.2), 0.8))
        assertEquals(PortraitEvidence.NoKnownMatch, classifyPortrait(mapOf(a to 0.2, b to 0.4), 0.8))
    }

    @Test
    fun unknownAlternateNeverLearnedEvenWithEmptyFrontSlot() {
        val unknown = changedTarget(PortraitEvidence.NoKnownMatch)
        assertEquals(NpTransformationDecision.Reject, resolveTransformation(ticket(), pair(unknown), true))
        assertEquals(NpTransformationDecision.Reject, resolveTransformation(ticket(), listOf(before, unknown), true))
        assertNull(
            prepareTransformation(
                TeamSlot.A,
                FieldSlot.A,
                roster,
                emptySet(),
                before.support,
                pair(before),
                1,
            ),
        )
    }

    @Test
    fun unchangedUnarmedDeathReplacementAndSupportChangeAreRejected() {
        val changed = changedTarget(known(TeamSlot.D))
        val after = changedTarget(PortraitEvidence.NoKnownMatch)
        val variants = listOf(
            before,
            changed,
            before.copy(portraits = before.portraits - FieldSlot.A),
            after.copy(portraits = after.portraits + (FieldSlot.B to known(TeamSlot.C))),
            after.copy(support = emptySet()),
            after.copy(stableBattleScreen = false),
        )
        variants.forEach {
            assertEquals(NpTransformationDecision.Reject, resolveTransformation(ticket(), pair(it), true))
        }
        assertEquals(NpTransformationDecision.Reject, resolveTransformation(ticket(), pair(after), false))
    }

    @Test
    fun unlabelledFullFrontlineRequiresThisQuestConfirmationAndKnownDifferentForm() {
        val fullRoster = roster + (FieldSlot.C to TeamSlot.C)
        val full = before.copy(portraits = before.portraits + (FieldSlot.C to known(TeamSlot.C)), support = emptySet())
        fun prepare(frame: NpIdentityFrame, confirmed: Boolean) = prepareTransformation(
            TeamSlot.A,
            FieldSlot.A,
            fullRoster,
            emptySet(),
            emptySet(),
            pair(frame),
            2,
            confirmed,
        )
        assertNull(prepare(full, false))
        val ticket = assertNotNull(prepare(full, true))
        val after = full.copy(portraits = full.portraits + (FieldSlot.A to known(TeamSlot.A, 1)))
        assertEquals(NpTransformationDecision.Known(1), resolveTransformation(ticket, pair(after), true))
        assertEquals(NpTransformationDecision.Reject, resolveTransformation(ticket, pair(after), false))
        assertNull(prepare(after, true)) // A fresh declaration may not start from an already-transformed target.
        assertNull(prepare(full.copy(support = setOf(FieldSlot.B)), true))
        assertNull(prepare(full.copy(portraits = full.portraits - FieldSlot.B), true))
        assertNull(prepare(full.copy(portraits = full.portraits + (FieldSlot.C to known(TeamSlot.A))), true))
        assertNull(prepare(full.copy(portraits = full.portraits + (FieldSlot.B to PortraitEvidence.Ambiguous)), true))
        val changedCompanion = after.copy(portraits = after.portraits + (FieldSlot.B to known(TeamSlot.D)))
        assertEquals(NpTransformationDecision.Reject, resolveTransformation(ticket, pair(changedCompanion), true))
        assertEquals(
            NpTransformationDecision.Reject,
            resolveTransformation(ticket, pair(after.copy(support = setOf(FieldSlot.A))), true),
        )
    }

    @Test
    fun noSupportLineupConfirmationOnlyAppliesToOriginalFrontline() {
        val swappedRoster = mapOf(FieldSlot.A to TeamSlot.D, FieldSlot.B to TeamSlot.B, FieldSlot.C to TeamSlot.C)
        val swapped = NpIdentityFrame(
            true,
            swappedRoster.mapValues { known(it.value) },
            emptySet(),
        )
        assertNull(
            prepareTransformation(
                TeamSlot.D,
                FieldSlot.A,
                swappedRoster,
                emptySet(),
                emptySet(),
                pair(swapped),
                2,
                true,
            ),
        )
        val short = before.copy(support = emptySet())
        assertNull(prepareTransformation(TeamSlot.A, FieldSlot.A, roster, emptySet(), emptySet(), pair(short), 2, true))
    }

    @Test
    fun currentLineupAnswerCannotBeUsedBeforeTurnReplayedOrCarriedPastAChange() {
        val lineup = CurrentNpLineup()
        assertEquals(false, lineup.take())
        lineup.confirm()
        assertEquals(false, lineup.take())
        lineup.confirm()
        lineup.beginTurn()
        assertTrue(lineup.take())
        assertEquals(false, lineup.take())
        lineup.confirm()
        lineup.beginTurn()
        lineup.beginTurn()
        assertEquals(false, lineup.take())
        lineup.confirm()
        lineup.beginTurn()
        lineup.clear()
        lineup.beginTurn()
        assertEquals(false, lineup.take())
    }

    @Test
    fun fullLineupRequiresPreviouslyKnownDifferentForm() {
        val full = before.copy(portraits = before.portraits + (FieldSlot.C to known(TeamSlot.C)))
        val fullRoster = roster + (FieldSlot.C to TeamSlot.C)
        val fullTicket = assertNotNull(
            prepareTransformation(
                TeamSlot.A,
                FieldSlot.A,
                fullRoster,
                emptySet(),
                full.support,
                pair(full),
                2,
            ),
        )
        val unknown = full.copy(portraits = full.portraits + (FieldSlot.A to PortraitEvidence.NoKnownMatch))
        val alternate = full.copy(portraits = full.portraits + (FieldSlot.A to known(TeamSlot.A, 1)))
        assertEquals(NpTransformationDecision.Reject, resolveTransformation(fullTicket, pair(unknown), true))
        assertEquals(NpTransformationDecision.Known(1), resolveTransformation(fullTicket, pair(alternate), true))
    }
}
