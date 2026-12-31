package io.github.fate_grand_automata.ui.skill_maker

import androidx.lifecycle.SavedStateHandle
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SkillMakerRecreationTest {
    private fun append(first: String, wave: Boolean, second: String, expected: String) {
        val f = EditorFixture()
        val vm = f.open()
        if (wave) vm.nextWave(f.attack(first)) else vm.nextTurn(f.attack(first))
        val resumed = f.recreate(vm)

        vm.nextTurn(f.attack(second))
        resumed.nextTurn(f.attack(second))
        assertEquals(expected, vm.finish())
        val actual = resumed.finish()
        assertEquals(expected, actual)
        val stages = AutoSkillCommand.parse(actual).stages
        assertEquals(if (wave) listOf(1, 1) else listOf(2), stages.map { it.size })
        assertEquals(f.attack(second), stages.last().last().single())
    }

    @Test
    fun repeatedNpStaysOnTwoTurns() = append("4", false, "4", "4,4")

    @Test
    fun differentNpsDoNotBecomeAChain() = append("4", false, "5", "4,5")

    @Test
    fun transformationIsNotMovedToThePreviousTurn() = append("4", false, "4^1!qb", "4,4^1!qb")

    @Test
    fun earlierTransformationStillEndsItsTurn() = append("4^1", false, "4", "4^1,4")

    @Test
    fun waveIsNotCollapsed() = append("4", true, "4", "4,#,4")

    @Test
    fun strictAttackStartsANewWave() = append("4^1!qb", true, "&1qab", "4^1!qb,#,&1qab")

    @Test
    fun emptyTurnKeepsItsBoundary() = append("0", false, "4", ",4")

    @Test
    fun editingAnExistingCommandKeepsTheDefaultWaveAfterItsLastAttack() {
        val f = EditorFixture("4,4")
        val resumed = f.recreate(f.open())
        resumed.nextTurn(f.attack("4"))
        assertEquals("4,4,#,4", resumed.finish())
        assertEquals("4,4", f.saved)
    }

    @Test
    fun deleteRestoresPositionCountersAndEnemyTarget() {
        val f = EditorFixture()
        val vm = f.open()
        vm.setEnemyTarget(2)
        vm.nextTurn(f.attack("54"))
        vm.nextWave(f.attack("5^6!qb"))
        val resumed = f.recreate(vm)
        assertIs<SkillMakerEntry.Next.Wave>(resumed.skillCommand.last())
        assertEquals(null, resumed.enemyTarget.value)
        resumed.onDeleteSelected()
        assertEquals(2, resumed.currentIndex.value)
        assertEquals(1, resumed.wave.value)
        assertEquals(2, resumed.turn.value)
        assertEquals(2, resumed.enemyTarget.value)
        resumed.onDeleteSelected()
        assertEquals(1, resumed.turn.value)
        assertEquals("t2", resumed.finish())
    }

    @Test
    fun finishingAndReopeningDoesNotAddATrailingSeparator() {
        for (text in listOf("", "4,4", "54", "n26^4", "a14^1!qb,#,&1qab", "4~1qab", "cM", "x235^6!qb")) {
            val f = EditorFixture(text)
            val vm = f.open()
            assertEquals(text, f.recreate(vm).finish())
            assertEquals(text, vm.finish())
            assertEquals(text, f.saved)
        }
    }

    @Test
    fun pauseWithoutRecreationDoesNotChangeFollowingActions() {
        val f = EditorFixture()
        val vm = f.open()
        vm.nextWave(f.attack("4^1!qb"))
        vm.saveState()
        vm.nextWave(f.attack("&1qab"))
        assertEquals("4^1!qb,#,&1qab", vm.finish())
    }

    private fun typesAndRows(vm: SkillMakerViewModel) = vm.skillCommand.map { it.javaClass to it.toString() }

    @Test
    fun temporarilyInvalidTransformAfterDeletingBoundarySurvivesRecreationAndCanBeRepaired() {
        val f = EditorFixture("4a,b4^1!qb")
        val vm = f.open()
        vm.setCurrentIndex(3)
        vm.onDeleteSelected()
        val invalid = f.snapshot(vm)
        assertEquals("4ab4^1!qb,#,", invalid.skillString)
        assertFails { AutoSkillCommand.parse(checkNotNull(invalid.skillString)) }
        val restored = f.recreate(vm)
        assertEquals(typesAndRows(vm), typesAndRows(restored))
        assertEquals(invalid, f.snapshot(restored))
        assertFalse(restored.restoreWarning.value)
        assertEquals("4a,b4^1!qb", f.saved)
        restored.nextTurn(f.attack("0"))
        assertEquals(f.saved, restored.finish())
        AutoSkillCommand.parse(restored.finish())
    }

    @Test
    fun adjacentAttacksDoNotMergeDuringRecreationOrInvalidateCursor() {
        val f = EditorFixture("4a")
        val vm = f.open()
        vm.setCurrentIndex(1)
        vm.nextTurn(f.attack("5"))
        vm.setCurrentIndex(3)
        val restored = f.recreate(vm)
        assertEquals(typesAndRows(vm), typesAndRows(restored))
        assertEquals(f.snapshot(vm), f.snapshot(restored))
        assertEquals(3, restored.currentIndex.value)
        assertFalse(restored.restoreWarning.value)
        restored.onDeleteSelected()
        assertEquals("45", restored.finish())
        assertEquals("4a", f.saved)
    }

    @Test
    fun validLegacySnapshotIsStillAcceptedAndGetsStructuredEntries() {
        val f = EditorFixture("a")
        val restored = f.from(SkillMakerSavedState(skillString = "4,#,", wave = 2, turn = 2, currentIndex = 1))
        assertFalse(restored.restoreWarning.value)
        assertEquals("4,#,", f.snapshot(restored).skillString)
        assertEquals(
            arrayListOf("4,#,"),
            restored.savedState.get<ArrayList<String>>(SkillMakerViewModel.EDITOR_ENTRIES_KEY),
        )
        assertEquals("4", restored.finish())
        assertEquals("a", f.saved)
    }

    @Test
    fun invalidLegacySnapshotRestoresSavedCommandWithPersistentDismissibleWarning() {
        val f = EditorFixture("4a,b4^1!qb")
        val invalid = SkillMakerSavedState(skillString = "4ab4^1!qb,#,", wave = 8, turn = 9, currentIndex = 2)
        val restored = f.from(invalid)
        assertTrue(restored.restoreWarning.value)
        assertEquals(typesAndRows(f.open()), typesAndRows(restored))
        assertEquals(f.snapshot(f.open()), f.snapshot(restored))
        val resumed = f.recreate(restored)
        assertTrue(resumed.restoreWarning.value)
        resumed.dismissRestoreWarning()
        assertFalse(f.recreate(resumed).restoreWarning.value)
        assertEquals("4a,b4^1!qb", f.saved)
    }

    @Test
    fun legacyCursorOutsideReparsedRowsFallsBackWithoutMutatingSavedCommand() {
        val f = EditorFixture("4a")
        val restored = f.from(SkillMakerSavedState(skillString = "45,a", currentIndex = 3, turn = 2))
        assertTrue(restored.restoreWarning.value)
        assertEquals(typesAndRows(f.open()), typesAndRows(restored))
        restored.onDeleteSelected()
        assertEquals("4", restored.finish())
        assertEquals("4a", f.saved)
    }

    @Test
    fun damagedStructuredSnapshotDoesNotSilentlyFallBackToFlattenedDraft() {
        val f = EditorFixture("4a")
        val state = SkillMakerSavedState(skillString = "45,a", currentIndex = 2, turn = 2)
        for (bad in listOf(arrayListOf("45,", "b"), arrayListOf("4a", "5"))) {
            val restored = f.open(
                SavedStateHandle(
                    mapOf(
                        "savedState" to state,
                        SkillMakerViewModel.EDITOR_ENTRIES_KEY to bad,
                    ),
                ),
            )
            assertTrue(restored.restoreWarning.value)
            assertEquals(typesAndRows(f.open()), typesAndRows(restored))
            assertEquals("4a", f.saved)
        }
    }

    @Test
    fun emptyFallbackForInvalidSavedCommandWarnsWithoutChangingSavedText() {
        val f = EditorFixture("4ab4^1!qb")
        val restored = f.from(SkillMakerSavedState(skillString = "4ab4^1!qb,#,", currentIndex = 3))
        assertTrue(restored.restoreWarning.value)
        assertEquals("", restored.finish())
        assertEquals("4ab4^1!qb", f.saved)
    }

    @Test
    fun rejectedSaveLeavesCursorAndTrailingBoundariesAvailableForRepair() {
        val f = EditorFixture("4a,b4^1!qb")
        val vm = f.open()
        vm.setCurrentIndex(3)
        vm.onDeleteSelected()
        vm.setCurrentIndex(vm.skillCommand.lastIndex)
        vm.nextTurn(f.attack("0"))
        vm.setCurrentIndex(2)
        val before = f.snapshot(vm)
        val rows = typesAndRows(vm)
        assertFails { AutoSkillCommand.parse(vm.finish()) }
        assertEquals(before, f.snapshot(vm))
        assertEquals(rows, typesAndRows(vm))
        assertEquals("4a,b4^1!qb", f.saved)
        vm.nextTurn(f.attack("0"))
        assertEquals("4a,b4^1!qb", vm.finish())
        AutoSkillCommand.parse(vm.finish())
    }

    @Test
    fun validSaveTrimsOnlyOutputAndKeepsEditorStateIntact() {
        val f = EditorFixture()
        val vm = f.open()
        vm.nextTurn(f.attack("4^1!qb"))
        vm.nextWave(f.attack("0"))
        vm.nextTurn(f.attack("0"))
        vm.setCurrentIndex(1)
        val before = f.snapshot(vm)
        val rows = typesAndRows(vm)
        assertEquals("4^1!qb", vm.finish())
        assertEquals(before, f.snapshot(vm))
        assertEquals(rows, typesAndRows(vm))
        assertEquals("", f.saved)
    }
}
