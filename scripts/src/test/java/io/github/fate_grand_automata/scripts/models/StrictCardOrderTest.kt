package io.github.fate_grand_automata.scripts.models

import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.CardAffinityEnum
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.modules.strictOwnerFromScores
import io.github.fate_grand_automata.scripts.modules.uniqueCardType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StrictCardOrderTest {
    private val q = CardTypeEnum.Quick
    private val a = CardTypeEnum.Arts
    private val b = CardTypeEnum.Buster
    private val cards = listOf(
        ParsedCard(CommandCard.Face.A, TeamSlot.B, FieldSlot.B, q, CardAffinityEnum.Weak),
        ParsedCard(CommandCard.Face.B, TeamSlot.A, FieldSlot.C, a),
        ParsedCard(CommandCard.Face.C, TeamSlot.A, FieldSlot.C, q),
        ParsedCard(CommandCard.Face.D, TeamSlot.A, FieldSlot.C, b),
        ParsedCard(CommandCard.Face.E, TeamSlot.B, FieldSlot.B, b),
    )

    @Test
    fun mixedOwnersAndChangedFieldSlot() {
        val order = StrictCardOrder.parse("&1QAB")
        assertEquals("&1qab", order.toString())
        assertEquals(listOf(CommandCard.Face.C, CommandCard.Face.B, CommandCard.Face.D), order.resolve(cards))
        assertEquals(
            listOf(CommandCard.Face.A, CommandCard.Face.B, CommandCard.Face.D),
            StrictCardOrder.parse("&qab").resolve(cards),
        )
    }

    @Test
    fun missingOrUnknownOwnerNeverFallsBack() {
        val order = StrictCardOrder.parse("&1qab")
        val unknownOwner = cards.map { if (it.card == CommandCard.Face.C) it.copy(servant = TeamSlot.Unknown) else it }
        assertNull(order.resolve(unknownOwner))
        assertNull(order.resolve(cards.map { if (it.card == CommandCard.Face.C) it.copy(isStunned = true) else it }))
        assertNull(order.resolve(cards.map { if (it.card == CommandCard.Face.C) it.copy(fieldSlot = null) else it }))
        assertNull(order.resolve(cards.dropLast(1)))
        assertNull(order.resolve(cards.dropLast(1) + cards.first()))
    }

    @Test
    fun repeatedColorsUseDistinctCardsInDeterministicOrder() {
        val repeated = cards.map { if (it.card == CommandCard.Face.B) it.copy(type = b) else it }
        assertEquals(
            listOf(CommandCard.Face.B, CommandCard.Face.D, CommandCard.Face.E),
            StrictCardOrder.parse("&bbb").resolve(repeated),
        )
        assertNull(StrictCardOrder.parse("&1bbb").resolve(repeated))
    }

    @Test
    fun parserAndWaveTurnRouting() {
        val command = AutoSkillCommand.parse("a&1QAB,&bqa,#,&abb")
        assertTrue(command.usesStrictCards)
        assertTrue(command.usesStrictOwner)
        assertFalse(AutoSkillCommand.parse("n14").usesStrictCards)
        assertFalse(AutoSkillCommand.parse("&qab").usesStrictOwner)
        assertEquals("&1qab", (command[0, 0].last() as AutoSkillAction.Atk).strictCards.toString())
        assertEquals("&bqa", (command[0, 1].last() as AutoSkillAction.Atk).strictCards.toString())
        assertEquals("&abb", (command[1, 0].last() as AutoSkillAction.Atk).strictCards.toString())
        assertEquals(
            NPUsage(setOf(CommandCard.NP.A), 1),
            (AutoSkillCommand.parse("n14")[0, 0].last() as AutoSkillAction.Atk).toNPUsage(),
        )
    }

    @Test
    fun malformedCommandsAndNpConflict() {
        listOf("&", "&qa", "&qabq", "&7qab", "&qax", "4&qab", "n1&qab", "&qab4", "&qab&qab").forEach {
            assertFailsWith<AutoBattle.BattleExitException> { AutoSkillCommand.parse(it) }
        }
    }

    @Test
    fun colorAmbiguityIsUnknown() {
        assertEquals(q, uniqueCardType(listOf(q to true, a to false, b to false)))
        assertEquals(CardTypeEnum.Unknown, uniqueCardType(listOf(q to true, a to true, b to false)))
        assertEquals(CardTypeEnum.Unknown, uniqueCardType(listOf(q to false, a to false, b to false)))
    }

    @Test
    fun ownerAmbiguityIsUnknown() {
        assertEquals(TeamSlot.A, strictOwnerFromScores(mapOf(TeamSlot.A to 0.95, TeamSlot.B to 0.84), 0.8))
        assertNull(strictOwnerFromScores(mapOf(TeamSlot.A to 0.95, TeamSlot.B to 0.94), 0.8))
        assertNull(strictOwnerFromScores(mapOf(TeamSlot.A to 0.79), 0.8))
        assertNull(strictOwnerFromScores(mapOf(TeamSlot.A to Double.NaN), 0.8))
    }
}
