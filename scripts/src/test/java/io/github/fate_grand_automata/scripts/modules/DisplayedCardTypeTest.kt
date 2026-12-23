package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.StrictCardOrder
import io.github.fate_grand_automata.scripts.models.TeamSlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Label/owner fixtures, not screenshots and not evidence of native image recognition. */
class DisplayedCardTypeTest {
    private val b = CardTypeEnum.Buster
    private val a = CardTypeEnum.Arts
    private val q = CardTypeEnum.Quick
    private val unknown = CardTypeEnum.Unknown

    private fun hand(labels: List<CardTypeEnum>, owners: List<TeamSlot> = List(5) { TeamSlot.A }) =
        labels.mapIndexed { index, label ->
            val owner = owners[index]
            ParsedCard(
                CommandCard.Face.list[index],
                owner,
                FieldSlot.list[owner.position - 1],
                displayedCardType(strict = true) { it == label },
            )
        }

    private fun assertHand(labels: List<CardTypeEnum>, expectedQab: List<Int>) {
        val cards = hand(labels)
        assertEquals(labels, cards.map { it.type })
        assertEquals(expectedQab, StrictCardOrder.parse("&1qab").resolve(cards)?.map { it.index })
    }

    @Test
    fun leftChangingSlotRemainsBusterBeforeNpAndDisplaysArtsOnTheNextHand() {
        assertHand(listOf(b, q, a, a, b), listOf(2, 3, 1))
        assertHand(listOf(a, q, a, a, b), listOf(2, 1, 5))
    }

    @Test
    fun rightChangingSlotDoesNotChangeQuickOrTheOtherBuster() {
        assertHand(listOf(a, b, q, a, b), listOf(3, 1, 2))
        assertHand(listOf(a, b, q, a, a), listOf(3, 1, 2))
    }

    @Test
    fun mixedHandHasMiddleBusterButNoQuickForTheRequestedOwner() {
        val cards = hand(listOf(a, a, b, a, a), listOf(TeamSlot.B, TeamSlot.A, TeamSlot.A, TeamSlot.C, TeamSlot.A))
        assertEquals(b, cards[2].type)
        assertNull(StrictCardOrder.parse("&1qab").resolve(cards))
        val otherOwnerQuick = cards.mapIndexed { i, c -> if (i == 0) c.copy(type = q) else c }
        assertNull(StrictCardOrder.parse("&1qab").resolve(otherOwnerQuick))
    }

    @Test
    fun ambiguousOrAbsentLabelIsNotAColorButLegacyPriorityIsUnchanged() {
        assertEquals(unknown, displayedCardType(true) { it == b || it == a })
        assertEquals(unknown, displayedCardType(true) { false })
        val tried = mutableListOf<CardTypeEnum>()
        assertEquals(
            b,
            displayedCardType(false) {
                tried += it
                it == b || it == a
            },
        )
        assertEquals(listOf(b), tried)
        assertEquals(q, displayedCardType(false) { it == q })
        assertEquals(unknown, displayedCardType(false) { false })
    }
}
