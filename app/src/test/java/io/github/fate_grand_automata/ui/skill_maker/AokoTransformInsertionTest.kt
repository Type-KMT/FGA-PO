package io.github.fate_grand_automata.ui.skill_maker

import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AokoTransformInsertionTest {
    private fun rejected(text: String, index: Int, next: String) {
        for (wave in listOf(false, true)) {
            val fixture = EditorFixture(text)
            val vm = fixture.open()
            vm.setCurrentIndex(index)
            vm.setEnemyTarget(2)
            vm.navigation.value = SkillMakerNav.Atk
            val before = fixture.snapshot(vm)
            val entries = vm.skillCommand.toList()
            assertFalse(vm.canInsertTransformAttack(), text)
            if (wave) vm.nextWave(fixture.attack(next)) else vm.nextTurn(fixture.attack(next))
            assertEquals(before, fixture.snapshot(vm), text)
            assertEquals(entries, vm.skillCommand.toList(), text)
            assertEquals(SkillMakerNav.Atk, vm.navigation.value, text)
            assertEquals(text, fixture.saved)
        }
    }

    @Test
    fun rejectsExistingAttackFromCurrentTurnWithoutMutatingEitherNavigationPath() {
        rejected("4a", 1, "4^6!qb")
        rejected("4a", 1, "5^6!qb")
        rejected("4ab", 2, "5^6!qb")
        rejected("n2a", 1, "5^6")
        rejected("0a", 1, "5^6!qb")
    }

    @Test
    fun acceptsInsertAfterABoundaryAtStartOrAfterSkillsWithoutLosingTheSuffix() {
        for ((text, index, expected) in listOf(
            Triple("4,a", 1, "4,5^6!qb,a"),
            Triple("4,#,a", 1, "4,#,5^6!qb,a"),
            Triple("4a", 0, "5^6!qb,4a"),
            Triple("ab", 1, "a5^6!qb,b"),
        )) {
            val fixture = EditorFixture(text)
            val vm = fixture.open()
            vm.setCurrentIndex(index)
            vm.navigation.value = SkillMakerNav.Atk
            assertTrue(vm.canInsertTransformAttack(), text)
            vm.nextTurn(fixture.attack("5^6!qb"))
            assertEquals(SkillMakerNav.Main, vm.navigation.value)
            assertEquals(expected, fixture.recreate(vm).finish())
            AutoSkillCommand.parse(expected)
            vm.onDeleteSelected()
            assertEquals(text, vm.finish())
        }
    }

    @Test
    fun rejectsThenAllowsReselectionAndWaveInstead() {
        val fixture = EditorFixture("4a")
        val vm = fixture.open()
        vm.setCurrentIndex(1)
        vm.navigation.value = SkillMakerNav.Atk
        vm.nextTurn(fixture.attack("4^1!qb"))
        assertEquals(SkillMakerNav.Atk, vm.navigation.value)
        vm.setCurrentIndex(0)
        vm.nextWave(fixture.attack("n25^6"))
        assertEquals(SkillMakerNav.Main, vm.navigation.value)
        assertEquals("n25^6,#,4a", vm.finish())
    }

    @Test
    fun ordinaryNpUsesExistingUnguardedBehavior() {
        val fixture = EditorFixture("4a")
        val vm = fixture.open()
        vm.setCurrentIndex(1)
        vm.nextTurn(fixture.attack("5"))
        assertEquals("45,a", vm.finish())
    }

    @Test
    fun transformSubmissionClosesOnceAndIgnoresReentryUntilTheDoubleTapWindowEnds() {
        for (wave in listOf(false, true)) {
            val f = EditorFixture()
            val vm = f.open()
            var now = 0L
            val nav = SkillMakerAttackNavigation { now }
            nav.open(vm, 300)
            val next = if (wave) vm::nextWave else vm::nextTurn
            val atk = f.attack("4^1!qb")
            nav.submit(vm, atk, next)
            val snapshot = f.snapshot(vm)
            nav.submit(vm, atk, next)
            nav.open(vm, 300)
            now = 299_999_999
            nav.open(vm, 300)
            assertEquals(SkillMakerNav.Main, vm.navigation.value)
            assertEquals(snapshot, f.snapshot(vm))
            now = 300_000_000
            nav.open(vm, 300)
            assertEquals(SkillMakerNav.Atk, vm.navigation.value)
            assertEquals(snapshot, f.snapshot(vm))
        }
    }

    @Test
    fun rejectedTransformAndOrdinaryAttackDoNotArmTheReentryGuard() {
        val f = EditorFixture("4a")
        val vm = f.open()
        vm.setCurrentIndex(1)
        val nav = SkillMakerAttackNavigation { 0L }
        nav.open(vm, 300)
        nav.submit(vm, f.attack("4^1!qb"), vm::nextWave)
        assertEquals(SkillMakerNav.Atk, vm.navigation.value)
        vm.back()
        nav.open(vm, 300)
        assertEquals(SkillMakerNav.Atk, vm.navigation.value)
        nav.submit(vm, f.attack("5"), vm::nextTurn)
        assertEquals(SkillMakerNav.Main, vm.navigation.value)
        nav.open(vm, 300)
        assertEquals(SkillMakerNav.Atk, vm.navigation.value)
    }
}
