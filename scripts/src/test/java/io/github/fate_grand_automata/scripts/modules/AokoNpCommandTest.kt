package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.enums.SpamEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.NpSpamConfig
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.ServantSpamConfig
import io.github.fate_grand_automata.scripts.models.SpamConfigPerTeamSlot
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifySequence
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration

class AokoNpCommandTest {
    private val tracker = mockk<ServantTracker>(relaxed = true)
    private val caster = mockk<Caster>(relaxed = true)
    private val parser = mockk<CardParser>()
    private val api = object : IFgoAutomataApi by mockk<IFgoAutomataApi>(relaxed = true) {
        override fun <T> useSameSnapIn(block: () -> T): T = block()
        override fun Duration.wait(applyMultiplier: Boolean) = Unit
    }
    private val card = Card(
        api = api,
        servantTracker = tracker,
        state = mockk(),
        spamConfig = SpamConfigPerTeamSlot(
            listOf(ServantSpamConfig(), ServantSpamConfig(np = NpSpamConfig(spam = SpamEnum.Spam))),
        ),
        caster = caster,
        parser = parser,
        priority = mockk(),
        battleConfig = mockk(),
    )
    private val hand = listOf(
        ParsedCard(CommandCard.Face.A, TeamSlot.A, FieldSlot.A, CardTypeEnum.Buster, swapMarked = true),
        ParsedCard(CommandCard.Face.B, TeamSlot.A, FieldSlot.A, CardTypeEnum.Quick),
        ParsedCard(CommandCard.Face.C, TeamSlot.A, FieldSlot.A, CardTypeEnum.Arts),
        ParsedCard(CommandCard.Face.D, TeamSlot.A, FieldSlot.A, CardTypeEnum.Arts),
        ParsedCard(CommandCard.Face.E, TeamSlot.A, FieldSlot.A, CardTypeEnum.Buster, swapMarked = false),
    )
    private fun usage(text: String) = (AutoSkillCommand.parse(text)[0, 0].last() as AutoSkillAction.Atk).toNPUsage()

    @Test
    fun parsedQbCommandArmsOnlyItsNpThenTapsQuickAndTheOtherBuster() {
        every { tracker.deployed } returns mapOf(FieldSlot.A to TeamSlot.A, FieldSlot.B to TeamSlot.B)
        every { caster.canSpam(SpamEnum.Spam) } returns true
        val usage = usage("a14^1!qb")
        every { parser.parse(true, true, TeamSlot.A, false) } returns hand
        every { tracker.tryArmNpOnCurrentFrame(usage, setOf(CommandCard.NP.A)) } returns true
        card.clickTransformingAttack(usage)
        verify(exactly = 1) { tracker.tryArmNpOnCurrentFrame(usage, setOf(CommandCard.NP.A)) }
        verifySequence {
            caster.use(CommandCard.NP.A)
            caster.use(CommandCard.Face.B)
            caster.use(CommandCard.Face.E)
        }
    }

    @Test
    fun uncertainMarkerFailsBeforeAnNpOrFaceIsTapped() {
        val usage = usage("4^1!qb")
        val badHand = hand.map { it.copy(swapMarked = false) }
        every { parser.parse(true, true, TeamSlot.A, false) } returns badHand
        assertIs<AutoBattle.ExitReason.AokoNpFollowUpUnverified>(
            assertFailsWith<AutoBattle.BattleExitException> { card.clickTransformingAttack(usage) }.reason,
        )
        verify(exactly = 3) { parser.parse(true, true, TeamSlot.A, false) }
        verify(exactly = 0) { tracker.tryArmNpOnCurrentFrame(any(), any()) }
        verify(exactly = 0) { caster.use(any<CommandCard.NP>()) }
        verify(exactly = 0) { caster.use(any<CommandCard.Face>()) }
    }

    @Test
    fun suffixIsOptInTerminalAndOnlyValidWithOneNpFirst() {
        assertTrue(usage("5^3!QB").aokoNpQb)
        assertEquals(TeamSlot.C, usage("5^3!qb").npTransformOwner)
        assertEquals(setOf(CommandCard.NP.B), usage("5^3!qb").nps)
        assertFalse(usage("4^1").aokoNpQb)
        assertFalse(usage("4").aokoNpQb)
        val command = AutoSkillCommand.parse("4^1!qb,#,&1qab,#,&1qab")
        for (wave in 1..2) {
            val later = (command[wave, 0].last() as AutoSkillAction.Atk).toNPUsage()
            assertFalse(later.aokoNpQb)
            assertEquals("&1qab", later.strictCards.toString())
        }
        listOf("4!qb", "45^1!qb", "4^1!q", "4^1!bq", "4^1!qba", "4^1!qb4", "n14^1!qb", "&1qab!qb").forEach {
            assertFailsWith<AutoBattle.BattleExitException> { AutoSkillCommand.parse(it) }
        }
    }
}
