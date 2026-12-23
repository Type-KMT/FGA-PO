package io.github.fate_grand_automata.scripts.models

import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.CardAffinityEnum
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.modules.FaceCardPriority
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServantColorPriorityTest {
    private val cards = listOf(
        ParsedCard(CommandCard.Face.A, TeamSlot.A, FieldSlot.A, CardTypeEnum.Buster),
        ParsedCard(CommandCard.Face.B, TeamSlot.A, FieldSlot.A, CardTypeEnum.Quick, CardAffinityEnum.Resist),
        ParsedCard(CommandCard.Face.C, TeamSlot.A, FieldSlot.A, CardTypeEnum.Quick, CardAffinityEnum.Weak),
        ParsedCard(CommandCard.Face.D, TeamSlot.B, FieldSlot.B, CardTypeEnum.Arts),
        ParsedCard(CommandCard.Face.E, TeamSlot.B, FieldSlot.B, CardTypeEnum.Buster),
    )
    private val sorter = FaceCardPriority(CardPriorityPerWave.default, ServantPriorityPerWave.default)

    @Test
    fun differentOwnerColorRanksAndAffinityTies() {
        val chosen = sorter.sort(cards, 0, false, ServantColorPriority.parse("~1qab2abq"))
        assertEquals(
            listOf(
                CommandCard.Face.C,
                CommandCard.Face.B,
                CommandCard.Face.A,
                CommandCard.Face.D,
                CommandCard.Face.E,
            ),
            chosen.map { it.card },
        )
    }

    @Test
    fun unknownOwnerFallsBackWithoutDuplicatingCards() {
        val changed = cards.map { if (it.card == CommandCard.Face.B) it.copy(servant = TeamSlot.Unknown) else it }
        val chosen = sorter.sort(changed, 0, false, ServantColorPriority.parse("~1qab2abq"))
        assertEquals(
            listOf(
                CommandCard.Face.C,
                CommandCard.Face.A,
                CommandCard.Face.D,
                CommandCard.Face.E,
                CommandCard.Face.B,
            ),
            chosen.map { it.card },
        )
    }

    @Test
    fun allUnknownOwnersUseOrdinaryGlobalOrdering() {
        val changed = cards.map { it.copy(servant = TeamSlot.Unknown, fieldSlot = null) }
        val preferences = ServantColorPriority.parse("~1qab2abq")
        assertEquals(
            sorter.sort(cards, 0, false).map { it.card },
            sorter.sort(changed, 0, false, preferences).map { it.card },
        )
    }

    @Test
    fun ordinaryOrderingIsUnchangedWithNoPreference() {
        assertEquals(
            listOf(
                CommandCard.Face.C,
                CommandCard.Face.A,
                CommandCard.Face.E,
                CommandCard.Face.D,
                CommandCard.Face.B,
            ),
            sorter.sort(cards, 0, false).map { it.card },
        )
    }

    @Test
    fun parseWaveTurnAndNps() {
        val command = AutoSkillCommand.parse("a4~2ABQ1QAB,~1BQA,#,0~1qab")
        assertTrue(command.usesPersonalCardSelection)
        assertTrue(command.usesServantColors)
        assertFalse(command.usesStrictCards)
        val first = (command[0, 0].last() as AutoSkillAction.Atk).toNPUsage()
        assertEquals(setOf(CommandCard.NP.A), first.nps)
        assertEquals("~1qab2abq", first.servantColors.toString())
        assertEquals("~1bqa", (command[0, 1].last() as AutoSkillAction.Atk).servantColors.toString())
        assertEquals("~1qab", (command[1, 0].last() as AutoSkillAction.Atk).servantColors.toString())
    }

    @Test
    fun invalidPriorityAndConflictAreRejected() {
        listOf("~", "~1qaa", "~7qab", "~1qab1abq", "~qab", "~1qab4", "~1qab&qab", "4a~1qab").forEach {
            assertFailsWith<AutoBattle.BattleExitException> { AutoSkillCommand.parse(it) }
        }
        assertFailsWith<AutoBattle.BattleExitException> { AutoSkillCommand.parse("&qab~1qab") }
        assertFailsWith<IllegalArgumentException> {
            NPUsage(emptySet(), 0, StrictCardOrder.parse("&qab"), ServantColorPriority.parse("~1qab"))
        }
    }
}
