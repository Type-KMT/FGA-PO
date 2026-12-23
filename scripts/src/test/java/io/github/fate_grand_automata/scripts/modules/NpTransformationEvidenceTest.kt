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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NpTransformationEvidenceTest {
    private val roster = mapOf(FieldSlot.A to TeamSlot.A, FieldSlot.B to TeamSlot.B)
    private val before = roster.mapValues { setOf(it.value) }
    private val after = before + (FieldSlot.A to emptySet<TeamSlot>())
    private val ticket get() = assertNotNull(NpTransformationTicket.prepare(FieldSlot.A, TeamSlot.A, roster, before))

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
    fun liveFrontlineWorksWithoutACompanionBadgeUserInputOrPreviousForm() {
        assertTrue(ticket.canRefresh(after, armed = true, sawDeparture = false))
        val solo: Map<FieldSlot, TeamSlot> = mapOf(FieldSlot.A to TeamSlot.A)
        val soloTicket =
            assertNotNull(
                NpTransformationTicket.prepare(
                    FieldSlot.A,
                    TeamSlot.A,
                    solo,
                    solo.mapValues {
                        setOf(it.value)
                    },
                ),
            )
        assertTrue(soloTicket.canRefresh(mapOf(FieldSlot.A to emptySet()), armed = true, sawDeparture = false))
    }

    @Test
    fun originalPartyPositionIsNotTheCurrentNpButton() {
        val swapped = roster + (FieldSlot.A to TeamSlot.D)
        val visible = swapped.mapValues { setOf(it.value) }
        assertNull(NpTransformationTicket.prepare(FieldSlot.A, TeamSlot.A, swapped, visible))
        assertNotNull(NpTransformationTicket.prepare(FieldSlot.A, TeamSlot.D, swapped, visible))
    }

    @Test
    fun sameFaceInTwoActivePositionsOrOwnerMismatchCannotArm() {
        assertNull(NpTransformationTicket.prepare(FieldSlot.A, TeamSlot.B, roster, before))
        val duplicateFace = before + (FieldSlot.B to setOf(TeamSlot.A, TeamSlot.B))
        assertNull(NpTransformationTicket.prepare(FieldSlot.A, TeamSlot.A, roster, duplicateFace))
        val uncertain = before + (FieldSlot.A to emptySet<TeamSlot>())
        assertNull(NpTransformationTicket.prepare(FieldSlot.A, TeamSlot.A, roster, uncertain))
    }

    @Test
    fun knownReplacementMissingTargetAndChangedCompanionDoNotLearnAnAlternate() {
        for (invalid in listOf(
            after + (FieldSlot.A to setOf(TeamSlot.D)),
            after + (FieldSlot.A to setOf(TeamSlot.A, TeamSlot.B)),
            after - FieldSlot.A,
            after - FieldSlot.B,
            after + (FieldSlot.B to setOf(TeamSlot.D)),
        )) {
            assertFalse(ticket.canRefresh(invalid, armed = true, sawDeparture = false))
        }
    }

    @Test
    fun withoutDeclaredNpOrAfterAnObservedDepartureCannotRefresh() {
        assertFalse(ticket.canRefresh(after, armed = false, sawDeparture = false))
        assertFalse(ticket.canRefresh(after, armed = true, sawDeparture = true))
    }
}
