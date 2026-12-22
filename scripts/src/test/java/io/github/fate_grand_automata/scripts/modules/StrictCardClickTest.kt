package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.IScriptMessages
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.NPUsage
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.ServantColorPriority
import io.github.fate_grand_automata.scripts.models.StrictCardOrder
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifySequence
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class StrictCardClickTest {
    private val messages = mockk<IScriptMessages>(relaxed = true)
    private val prefs = mockk<IPreferences>().apply {
        every { useRootForScreenshots } returns false
        every { useShizuku } returns false
    }
    private val api = mockk<IFgoAutomataApi>().apply {
        every { messages } returns this@StrictCardClickTest.messages
        every { prefs } returns this@StrictCardClickTest.prefs
    }
    private val caster = mockk<Caster>(relaxed = true)
    private val battleConfig = mockk<IBattleConfig>()

    // Strict mode must not consult legacy priority, NP spam or rearrangement. Non-relaxed dependencies catch it.
    private val card = Card(
        api = api,
        servantTracker = mockk(),
        state = mockk(),
        spamConfig = mockk(),
        caster = caster,
        parser = mockk(),
        priority = mockk(),
        battleConfig = battleConfig,
    )
    private val hand = listOf(
        ParsedCard(CommandCard.Face.A, TeamSlot.B, FieldSlot.B, CardTypeEnum.Quick),
        ParsedCard(CommandCard.Face.B, TeamSlot.A, FieldSlot.A, CardTypeEnum.Arts),
        ParsedCard(CommandCard.Face.C, TeamSlot.A, FieldSlot.A, CardTypeEnum.Quick),
        ParsedCard(CommandCard.Face.D, TeamSlot.A, FieldSlot.A, CardTypeEnum.Buster),
        ParsedCard(CommandCard.Face.E, TeamSlot.B, FieldSlot.B, CardTypeEnum.Buster),
    )
    private val order = NPUsage(emptySet(), 0, StrictCardOrder.parse("&1qab"))

    @Test
    fun exactCardsAreClickedInOrderWithoutNpOrOtherActions() {
        card.clickCommandCards(hand, order)

        verifySequence {
            caster.use(CommandCard.Face.C)
            caster.use(CommandCard.Face.B)
            caster.use(CommandCard.Face.D)
        }
    }

    @Test
    fun rootOrShizukuModesNeverExecuteStrictClicks() {
        every { prefs.useRootForScreenshots } returns true
        assertIs<AutoBattle.ExitReason.StrictCardRequiresAccessibility>(
            assertFailsWith<AutoBattle.BattleExitException> { card.clickCommandCards(hand, order) }.reason,
        )
        every { prefs.useRootForScreenshots } returns false
        every { prefs.useShizuku } returns true
        assertIs<AutoBattle.ExitReason.StrictCardRequiresAccessibility>(
            assertFailsWith<AutoBattle.BattleExitException> { card.clickCommandCards(hand, order) }.reason,
        )
        val preference = NPUsage(emptySet(), 0, servantColors = ServantColorPriority.parse("~1qab"))
        assertIs<AutoBattle.ExitReason.StrictCardRequiresAccessibility>(
            assertFailsWith<AutoBattle.BattleExitException> { card.clickCommandCards(hand, preference) }.reason,
        )
        verify(exactly = 0) { caster.use(any<CommandCard.Face>()) }
        verify(exactly = 0) { caster.use(any<CommandCard.NP>()) }
    }

    @Test
    fun cardSwapDetectionBlocksPrivilegedModesBeforeFirstTap() {
        every { battleConfig.cardSwapDetection } returns true
        val ordinary = NPUsage(emptySet(), 0)
        every { prefs.useRootForScreenshots } returns true
        assertIs<AutoBattle.ExitReason.StrictCardRequiresAccessibility>(
            assertFailsWith<AutoBattle.BattleExitException> { card.clickCommandCards(hand, ordinary) }.reason,
        )
        every { prefs.useRootForScreenshots } returns false
        every { prefs.useShizuku } returns true
        assertIs<AutoBattle.ExitReason.StrictCardRequiresAccessibility>(
            assertFailsWith<AutoBattle.BattleExitException> { card.clickCommandCards(hand, ordinary) }.reason,
        )
        verify(exactly = 0) { caster.use(any<CommandCard.Face>()) }
        verify(exactly = 0) { caster.use(any<CommandCard.NP>()) }
    }

    @Test
    fun missingRequiredCardStopsBeforeFirstTap() {
        val changed = hand.map {
            if (it.card == CommandCard.Face.C) it.copy(servant = TeamSlot.Unknown) else it
        }
        assertFailsWith<AutoBattle.BattleExitException> { card.clickCommandCards(changed, order) }
        verify(exactly = 0) { caster.use(any<CommandCard.Face>()) }
        verify(exactly = 0) { caster.use(any<CommandCard.NP>()) }
    }
}
