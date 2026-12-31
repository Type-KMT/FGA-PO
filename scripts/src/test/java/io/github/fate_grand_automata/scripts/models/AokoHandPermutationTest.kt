package io.github.fate_grand_automata.scripts.models

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Permutation oracle: card identities and swap markers are observations, not pixels, in these tests. */
class AokoHandPermutationTest {
    private val faces = CommandCard.Face.list
    private val owner = TeamSlot.A
    private val front = FieldSlot.A

    private fun hand(q: Int, marked: Int, plain: Int) = faces.mapIndexed { i, face ->
        when (i) {
            q -> ParsedCard(face, owner, front, CardTypeEnum.Quick)
            marked -> ParsedCard(face, owner, front, CardTypeEnum.Buster, swapMarked = true)
            plain -> ParsedCard(face, owner, front, CardTypeEnum.Buster, swapMarked = false)
            else -> ParsedCard(face, owner, front, CardTypeEnum.Arts)
        }
    }

    @Test
    fun allSixtyPlacementsChooseCurrentQuickAndUnchangingBuster() {
        var count = 0
        for (q in faces.indices) {
            for (marked in faces.indices) {
                for (plain in faces.indices) {
                    if (setOf(q, marked, plain).size < 3) continue
                    val cards = hand(q, marked, plain)
                    val expected = listOf(faces[q], faces[plain])
                    // The input traversal order is deliberately unrelated to the screen order.
                    assertEquals(expected, AokoNpFollowUp.resolve(cards.reversed(), owner, front))
                    assertEquals(CardTypeEnum.Buster, cards[marked].type)
                    count++
                }
            }
        }
        assertEquals(60, count)
    }

    @Test
    fun onlyTheMarkedAndPlainPairInTheRequestedTeamAndFieldSlotQualifies() {
        val initial = hand(1, 0, 4)
        val wrongQuick = listOf(
            initial[1].copy(servant = TeamSlot.B),
            initial[1].copy(fieldSlot = null),
            initial[1].copy(isStunned = true),
        )
        for (q in wrongQuick) {
            val changed = initial.toMutableList().apply { set(1, q) }
            assertNull(AokoNpFollowUp.resolve(changed, owner, front))
        }
        val wrongBuster = listOf(
            initial[4].copy(servant = TeamSlot.Unknown),
            initial[4].copy(fieldSlot = FieldSlot.C),
            initial[4].copy(isStunned = true),
        )
        for (wrong in wrongBuster) {
            val changed = initial.toMutableList().apply { set(4, wrong) }
            assertNull(AokoNpFollowUp.resolve(changed, owner, front))
        }
    }

    @Test
    fun anotherMembersSimilarColoredCardsAreNeverSubstituted() {
        val cards = hand(2, 3, 4).toMutableList()
        cards[0] = cards[0].copy(servant = TeamSlot.C, fieldSlot = FieldSlot.C, type = CardTypeEnum.Quick)
        cards[1] = cards[1].copy(
            servant = TeamSlot.B,
            fieldSlot = FieldSlot.B,
            type = CardTypeEnum.Buster,
            swapMarked = false,
        )
        assertEquals(listOf(faces[2], faces[4]), AokoNpFollowUp.resolve(cards, owner, front))
        cards[2] = cards[2].copy(type = CardTypeEnum.Arts)
        assertNull(AokoNpFollowUp.resolve(cards, owner, front))
        cards[2] = cards[2].copy(type = CardTypeEnum.Quick)
        cards[4] = cards[4].copy(swapMarked = null)
        assertNull(AokoNpFollowUp.resolve(cards, owner, front))
    }

    @Test
    fun uncertainOrContradictoryBusterMarkerNeverResolvesToAPositionGuess() {
        val states = listOf<Boolean?>(true, false, null)
        for (first in states) {
            for (last in states) {
                val cards = hand(2, 0, 4).toMutableList()
                cards[0] = cards[0].copy(swapMarked = first)
                cards[4] = cards[4].copy(swapMarked = last)
                val expected = when {
                    first == true && last == false -> listOf(faces[2], faces[4])
                    first == false && last == true -> listOf(faces[2], faces[0])
                    else -> null
                }
                assertEquals(expected, AokoNpFollowUp.resolve(cards, owner, front))
            }
        }
    }
}
