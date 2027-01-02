package io.github.fate_grand_automata.ui.skill_maker

import androidx.lifecycle.SavedStateHandle
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttackSavedCommandEditTest {
    @Test
    fun applyingUnchangedEmptyBoundaryDoesNotOverrideOrDuplicateAnAttack() {
        for (text in listOf("4a,5", "4a0,5", "4a0", "4a,#,5", "4a0,#,5")) {
            val fixture = EditorFixture(text)
            val vm = fixture.open()
            val boundary = vm.skillCommand.indexOfFirst { it is SkillMakerEntry.Next }
            assertTrue(vm.openEditAttack(boundary))
            assertTrue(vm.replaceAttackAt(boundary, AutoSkillAction.Atk.noOp()))
            assertEquals(text, fixture.recreate(vm).finish())
        }
    }

    @Test
    fun strictInsertionCannotInvalidateAnEarlierAttack() {
        val fixture = EditorFixture("4a")
        val vm = fixture.open()
        vm.nextTurn(fixture.attack("&qab"))
        vm.nextWave(fixture.attack("&qab"))
        assertEquals("4a", vm.finish())
    }

    @Test
    fun nonAttackAndOutOfRangeRowsCannotBeOpenedOrReplaced() {
        val fixture = EditorFixture("4,a")
        val vm = fixture.open()
        val skillIndex = vm.skillCommand.indexOfFirst {
            it is SkillMakerEntry.Action && it.action !is AutoSkillAction.Atk
        }
        assertTrue(skillIndex > 0)

        val beforeSnapshot = fixture.snapshot(vm)
        val beforeRows = vm.skillCommand.map { it.toString() }
        val beforeIndex = vm.currentIndex.value
        val replacement = fixture.attack("5")

        for (index in listOf(-1, 0, skillIndex, vm.skillCommand.size)) {
            assertFalse(vm.isEditableAttack(index), "index=$index")
            assertNull(vm.attackAt(index), "index=$index")
            assertFalse(vm.openEditAttack(index), "index=$index")
            assertFalse(vm.replaceAttackAt(index, replacement), "index=$index")
        }

        assertEquals(beforeIndex, vm.currentIndex.value)
        assertEquals(SkillMakerNav.Main, vm.navigation.value)
        assertNull(vm.editingAttackIndex.value)
        assertEquals(beforeRows, vm.skillCommand.map { it.toString() })
        assertEquals(beforeSnapshot, fixture.snapshot(vm))
    }

    @Test
    fun rejectedTerminalReplacementLeavesSelectedRowAndEditModeIntact() {
        val fixture = EditorFixture("4a")
        val vm = fixture.open()
        val attackIndex = vm.skillCommand.indexOfFirst {
            it is SkillMakerEntry.Action && it.action is AutoSkillAction.Atk
        }
        assertTrue(attackIndex > 0)
        assertTrue(vm.openEditAttack(attackIndex))

        val terminal = fixture.attack("4^1!qb")
        val beforeRows = vm.skillCommand.map { it.toString() }
        assertFalse(vm.canReplaceAttackAt(attackIndex, terminal))
        assertFalse(vm.replaceAttackAt(attackIndex, terminal))

        assertEquals(attackIndex, vm.editingAttackIndex.value)
        assertEquals(attackIndex, vm.currentIndex.value)
        assertEquals(SkillMakerNav.Atk, vm.navigation.value)
        assertEquals(beforeRows, vm.skillCommand.map { it.toString() })
        assertEquals("4a", vm.finish())
    }

    @Test
    fun editingSavedAttackUsesPrecedingOrderChangeAndReloadsCleanly() {
        val original = "x23,4^1!qb,a,5"
        val fixture = EditorFixture(original)
        val vm = fixture.open()
        assertEquals(original, vm.finish())

        val editIndex = vm.skillCommand.indexOfFirst { it.toString().startsWith("4^1!qb") }
        assertTrue(editIndex > 0)
        assertEquals(listOf(1, 6, 3), vm.rosterBefore(editIndex).frontSlots)
        assertEquals(1 to 2, vm.waveAndTurnAt(editIndex))
        assertTrue(vm.openEditAttack(editIndex))
        assertTrue(vm.isEditableAttack())
        assertEquals(editIndex, vm.currentIndex.value)
        assertEquals(editIndex, vm.editingAttackIndex.value)
        assertEquals(SkillMakerNav.Atk, vm.navigation.value)

        val beforeRows = vm.skillCommand.map { it.toString() }
        val replacement = assertNotNull(
            resolveAttackDraft(
                AttackDraft(npSequence = "2", transformEnabled = true, aokoNpQb = true),
                vm.rosterBefore(editIndex).frontSlots,
            ),
        )
        assertEquals("5^6!qb", SkillMakerEntry.Action(replacement).toString())
        assertTrue(vm.replaceAttackAt(editIndex, replacement))

        assertNull(vm.editingAttackIndex.value)
        assertEquals(SkillMakerNav.Main, vm.navigation.value)
        val expected = "x23,5^6!qb,a,5"
        assertEquals(expected, vm.finish())
        assertEquals(
            beforeRows.filterIndexed { index, _ -> index != editIndex },
            vm.skillCommand.filterIndexed { index, _ -> index != editIndex }.map { it.toString() },
        )

        val command = vm.finish()
        AutoSkillCommand.parse(command)
        val resumed = fixture.recreate(vm)
        assertEquals(command, resumed.finish())
        assertNull(resumed.editingAttackIndex.value)
        assertEquals(SkillMakerNav.Main, resumed.navigation.value)

        vm.battleConfig.skillCommand = command
        assertEquals(command, fixture.saved)
        assertEquals(command, fixture.open().finish())
    }

    @Test
    fun replacingBoundaryWithNoOpKeepsExplicitZeroOnlyAfterAttackInSameTurn() {
        val withAttack = EditorFixture("4a6,5")
        val vm = withAttack.open()
        val boundaryIndex = vm.skillCommand.indexOfFirst { it is SkillMakerEntry.Next.Turn }
        assertTrue(boundaryIndex > 0)
        assertTrue(vm.openEditAttack(boundaryIndex))
        assertTrue(vm.replaceAttackAt(boundaryIndex, AutoSkillAction.Atk.noOp()))
        assertEquals("4a0,5", vm.finish())
        val resumed = withAttack.recreate(vm)
        assertEquals("4a0,5", resumed.finish())
        assertTrue(
            resumed.skillCommand.any {
                it is SkillMakerEntry.Action && it.action == AutoSkillAction.Atk.noOp()
            },
        )

        val withoutAttack = EditorFixture("a,5")
        val plainVm = withoutAttack.open()
        val plainBoundary = plainVm.skillCommand.indexOfFirst { it is SkillMakerEntry.Next.Turn }
        assertTrue(plainBoundary > 0)
        val rowsBefore = plainVm.skillCommand.map { it.javaClass to it.toString() }
        assertTrue(plainVm.openEditAttack(plainBoundary))
        assertTrue(plainVm.replaceAttackAt(plainBoundary, AutoSkillAction.Atk.noOp()))
        assertEquals("a,5", plainVm.finish())
        assertEquals(rowsBefore, plainVm.skillCommand.map { it.javaClass to it.toString() })
    }

    @Test
    fun newAttackDeleteAndClearDropEditingState() {
        val fixture = EditorFixture("4,a")
        val vm = fixture.open()
        val editIndex = vm.skillCommand.indexOfFirst { it is SkillMakerEntry.Next }
        assertTrue(editIndex > 0)

        assertTrue(vm.openEditAttack(editIndex))
        vm.openNewAttack()
        assertNull(vm.editingAttackIndex.value)
        assertEquals(SkillMakerNav.Atk, vm.navigation.value)

        assertTrue(vm.openEditAttack(editIndex))
        vm.onDeleteSelected()
        assertNull(vm.editingAttackIndex.value)
        assertEquals(0, vm.currentIndex.value)
        assertEquals("a", vm.finish())

        val clearFixture = EditorFixture("4,a")
        val clearVm = clearFixture.open()
        assertTrue(clearVm.openEditAttack(editIndex))
        clearVm.clearAll()
        assertNull(clearVm.editingAttackIndex.value)
        assertEquals(0, clearVm.currentIndex.value)
        assertEquals("", clearVm.finish())
        assertEquals("4,a", clearFixture.saved)
    }

    @Test
    fun savedEditingIndexIsIgnoredWhenItPointsAtNonAttackRow() {
        val fixture = EditorFixture("4,a")
        val state = fixture.snapshot(fixture.open())

        for (index in listOf(0, 2)) {
            val restored = fixture.open(
                SavedStateHandle(
                    mapOf(
                        "savedState" to state.copy(currentIndex = index),
                        SkillMakerViewModel.EDITING_ATTACK_INDEX_KEY to index,
                    ),
                ),
            )
            assertNull(restored.editingAttackIndex.value, "index=$index")
            assertEquals(SkillMakerNav.Main, restored.navigation.value, "index=$index")
            assertEquals("4,a", restored.finish())
        }
    }
}
