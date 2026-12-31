package io.github.fate_grand_automata.ui.drag_sort

import androidx.compose.runtime.toMutableStateList
import io.github.fate_grand_automata.scripts.enums.ChainTypeEnum
import io.github.fate_grand_automata.scripts.models.CardPriority
import io.github.fate_grand_automata.scripts.models.CardPriorityPerWave
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.models.battle.ChainPriorityPerWave
import kotlin.test.Test
import kotlin.test.assertEquals

class DragSortTest {
    @Test
    fun repeatedMoveFromTheSameLayoutDoesNotUndoTheSwap() {
        val row = listOf("Q", "A", "B").toMutableStateList()
        val order = DragSortOrder(row) { it }
        repeat(2) { order.move(0, "Q#0", 1, "A#0") }
        assertEquals(listOf("A", "Q", "B"), row.toList())
    }

    @Test
    fun twoTargetsFromOneLayoutMoveTheSameCardBothTimes() {
        val row = listOf("Q", "A", "B").toMutableStateList()
        val order = DragSortOrder(row) { it }
        order.move(0, "Q#0", 1, "A#0")
        order.move(0, "Q#0", 2, "B#0")
        assertEquals(listOf("A", "B", "Q"), row.toList())
    }

    @Test
    fun targetThatHasMovedIsStillIdentifiedByKey() {
        val row = listOf("Q", "A", "B").toMutableStateList()
        val order = DragSortOrder(row) { it }
        order.move(1, "A#0", 2, "B#0")
        order.move(0, "Q#0", 2, "B#0")
        assertEquals(listOf("B", "Q", "A"), row.toList())
    }

    @Test
    fun newlyMeasuredReverseDragRemainsPossible() {
        val row = listOf("Q", "A", "B").toMutableStateList()
        val order = DragSortOrder(row) { it }
        order.move(0, "Q#0", 2, "B#0")
        assertEquals(listOf("A", "B", "Q"), row.toList())
        order.move(2, "Q#0", 0, "A#0")
        assertEquals(listOf("Q", "A", "B"), row.toList())
    }

    @Test
    fun crossingAnEqualSlotDoesNotHandTheDragToItsTwin() {
        val row = listOf(TeamSlot.A, TeamSlot.B, TeamSlot.A, TeamSlot.C).toMutableStateList()
        val order = DragSortOrder(row) { it.position }
        order.move(0, "1#0", 3, "3#0")
        assertEquals(listOf("2#0", "1#1", "3#0", "1#0"), order.rows().map { it.first })
        order.move(0, "1#0", 3, "3#0")
        assertEquals(listOf(2, 1, 3, 1), row.map { it.position })
        order.move(3, "1#0", 0, "2#0")
        assertEquals(listOf("1#0", "2#0", "1#1", "3#0"), order.rows().map { it.first })
    }

    @Test
    fun unknownEndpointsCannotMutateTheRow() {
        val row = listOf("Q", "A", "B").toMutableStateList()
        val order = DragSortOrder(row) { it }
        order.move(0, "gone#0", 1, "A#0")
        order.move(1, "A#0", 2, "gone#0")
        assertEquals(listOf("Q", "A", "B"), row.toList())
    }

    @Test
    fun reorderedWaveRoundTripsInTheExistingCardPriorityFormat() {
        val original = CardPriorityPerWave.default.first()
        val second = original.toMutableStateList()
        val order = DragSortOrder(second) { "${it.type}-${it.affinity}" }
        repeat(2) { order.move(0, "Buster-Weak#0", 1, "Arts-Weak#0") }
        val saved = CardPriorityPerWave.from(listOf(original, CardPriority.from(second.toList()))).toString()
        val reopened = CardPriorityPerWave.of(saved)
        assertEquals(original.toList(), reopened[0].toList())
        assertEquals("WA, WB, WQ, B, A, Q, RB, RA, RQ", reopened[1].toString())
    }

    @Test
    fun aTapStillTogglesTheDisplayedChainAfterItsIndexChanges() {
        val row = ChainPriorityPerWave.of("Mighty,!Buster,Arts,Quick,!Avoid").first().toMutableStateList()
        val order = DragSortOrder(row) { it.type }
        val displayed = order.rows()
        val tappedKey = displayed[1].first
        order.move(1, tappedKey, 0, displayed[0].first)
        assertEquals(ChainTypeEnum.Buster, displayed[1].second.type)
        assertEquals("!Buster,Mighty,Arts,Quick,!Avoid", ChainPriorityPerWave.from(listOf(row.toList())).toString())
        val index = order.indexOf(tappedKey)
        row[index] = row[index].copy(isEnabled = true)
        assertEquals(tappedKey, order.rows()[0].first)
        val saved = ChainPriorityPerWave.from(listOf(row.toList())).toString()
        assertEquals("Buster,Mighty,Arts,Quick,!Avoid", saved)
        assertEquals(ChainTypeEnum.Buster, ChainPriorityPerWave.of(saved).enabledAtWave(0).first())
    }
}
