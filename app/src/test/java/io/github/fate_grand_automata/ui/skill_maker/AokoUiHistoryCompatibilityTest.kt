package io.github.fate_grand_automata.ui.skill_maker

import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Independent regressions for the SkillMaker Aoko editing contract: shared front-field selection,
 * the six battle-start slots, normal priority versus fixed QB, history addition, and saved-state /
 * saved-command compatibility. Uses only production models and the ViewModel.
 */
class AokoUiHistoryCompatibilityTest {
    private fun historyRoundTrip(attack: AutoSkillAction.Atk, token: String, wave: Boolean = false) {
        val fixture = EditorFixture()
        val vm = fixture.open()
        if (wave) vm.nextWave(attack) else vm.nextTurn(attack)

        val row = if (wave) "$token,#," else "$token,"
        assertEquals(2, vm.skillCommand.size)
        assertIs<SkillMakerEntry.Start>(vm.skillCommand[0])
        val history = vm.skillCommand[1]
        assertIs<SkillMakerEntry.Next>(history)
        assertEquals(row, history.toString())
        assertEquals(token, vm.finish())

        val snapshot = fixture.snapshot(vm)
        assertEquals(row, snapshot.skillString)
        assertEquals(
            arrayListOf(row),
            vm.savedState.get<ArrayList<String>>(SkillMakerViewModel.EDITOR_ENTRIES_KEY),
        )
        val recreated = fixture.recreate(vm)
        assertEquals(token, recreated.finish())
        assertEquals(listOf(row), recreated.skillCommand.drop(1).map { it.toString() })
        assertEquals("", fixture.saved)
        val command = recreated.finish()
        AutoSkillCommand.parse(command)
        recreated.battleConfig.skillCommand = command
        assertEquals(token, fixture.saved)
        assertEquals(token, fixture.open().finish())
    }

    @Test
    fun normalAndTransformAttacksEnterHistoryAndSaveAfterReload() {
        val cases = listOf(
            assertNotNull(makeAtkAction("1", 0)) to "4",
            assertNotNull(makeAtkAction("2", 2)) to "n25",
            assertNotNull(makeAtkAction("3", 0, 6, true)) to "6^6!qb",
            assertNotNull(makeAtkAction("2", 1, 4, false)) to "n15^4",
        )
        for ((attack, token) in cases) {
            historyRoundTrip(attack, token, wave = false)
            historyRoundTrip(attack, token, wave = true)
        }
    }

    @Test
    fun allThreeFieldsAndSixStartingSlotsKeepHistoryAndBothPriorityModes() {
        for (field in 1..3) {
            for (owner in 1..6) {
                val plain = assertNotNull(
                    resolveAtkAction(AttackMode.Transform, field.toString(), 0, owner, false),
                )
                val plainToken = "${field + 3}^$owner"
                assertEquals(plainToken, SkillMakerEntry.Action(plain).toString())
                val plainUse = plain.toNPUsage()
                assertEquals(owner, plainUse.npTransformOwner?.position)
                assertEquals(0, plainUse.cardsBeforeNP)
                assertFalse(plainUse.aokoNpQb)
                assertEquals(plain, AutoSkillCommand.parse(plainToken)[0, 0].single() as AutoSkillAction.Atk)
                historyRoundTrip(plain, plainToken)

                val qb = assertNotNull(
                    resolveAtkAction(AttackMode.Transform, field.toString(), 0, owner, true),
                )
                val qbToken = "$plainToken!qb"
                assertEquals(qbToken, SkillMakerEntry.Action(qb).toString())
                val qbUse = qb.toNPUsage()
                assertEquals(owner, qbUse.npTransformOwner?.position)
                assertEquals(0, qbUse.cardsBeforeNP)
                assertTrue(qbUse.aokoNpQb)
                assertEquals(qb, AutoSkillCommand.parse(qbToken)[0, 0].single() as AutoSkillAction.Atk)
                historyRoundTrip(qb, qbToken, wave = true)
            }
        }
    }

    @Test
    fun sharedFrontFieldNormalModeIgnoresTransformOwnerAndQbState() {
        for (field in 1..3) {
            for (before in 0..2) {
                val normal = assertNotNull(
                    resolveAtkAction(
                        npSequence = field.toString(),
                        cardsBeforeNp = before,
                        mode = AttackMode.Normal,
                        chosenOwner = 6,
                        aokoNpQb = true,
                    ),
                )
                assertEquals(makeAtkAction(field.toString(), before), normal)
                assertNull(normal.npTransformOwner)
                assertFalse(normal.aokoNpQb)
            }
        }
    }

    @Test
    fun transformModeDefaultsToSharedFrontFieldAndAcceptsExplicitStartingSlots() {
        for (field in 1..3) {
            val defaultPlain = assertNotNull(resolveAtkAction(AttackMode.Transform, field.toString(), 0, null, false))
            assertEquals("${field + 3}^$field", SkillMakerEntry.Action(defaultPlain).toString())
            val defaultQb = assertNotNull(resolveAtkAction(AttackMode.Transform, field.toString(), 0, null, true))
            assertEquals("${field + 3}^$field!qb", SkillMakerEntry.Action(defaultQb).toString())
            for (owner in 1..6) {
                for (before in 0..2) {
                    val plain =
                        assertNotNull(resolveAtkAction(AttackMode.Transform, field.toString(), before, owner, false))
                    val token = (if (before == 0) "" else "n$before") + "${field + 3}^$owner"
                    assertEquals(token, SkillMakerEntry.Action(plain).toString())
                    assertEquals(owner, plain.toNPUsage().npTransformOwner?.position)
                    assertEquals(before, plain.toNPUsage().cardsBeforeNP)
                    assertFalse(plain.toNPUsage().aokoNpQb)
                }
                val qb = assertNotNull(resolveAtkAction(AttackMode.Transform, field.toString(), 0, owner, true))
                assertEquals("${field + 3}^$owner!qb", SkillMakerEntry.Action(qb).toString())
                assertEquals(owner, qb.toNPUsage().npTransformOwner?.position)
                assertTrue(qb.toNPUsage().aokoNpQb)
            }
        }
    }

    @Test
    fun onlyExplicitCardModesCanProceedWithoutAnNp() {
        assertNull(resolveAtkAction(AttackMode.Normal, "", 0, null, false))
        assertNull(resolveAtkAction(AttackMode.Transform, "", 0, null, false))
        assertEquals(AutoSkillAction.Atk.noOp(), resolveAtkAction(AttackMode.NoNp, "1", 0, 6, true))
        assertNull(resolveAtkAction(AttackMode.Strict, "2", 0, 6, true, "QA", 1))
        val strict = assertNotNull(resolveAtkAction(AttackMode.Strict, "2", 0, 6, true, "QAB", 1))
        assertEquals("&1qab", SkillMakerEntry.Action(strict).toString())
    }

    @Test
    fun invalidSelectionsAreRejectedWithoutDowngradingOrMutatingHistory() {
        for (fields in listOf("", "0", "4", "-1", "1x", "11")) {
            assertNull(makeAtkAction(fields, 0, 1))
        }
        for (fields in listOf("0", "4", "-1", "1x", "11")) {
            assertNull(makeAtkAction(fields, 0))
        }
        for (owner in listOf(-1, 0, 7)) {
            assertNull(makeAtkAction("1", 0, owner))
        }
        for (before in listOf(-1, 3)) {
            assertNull(makeAtkAction("1", before, 1))
            assertNull(makeAtkAction("1", before))
        }
        assertNull(makeAtkAction("12", 2))
        assertNull(makeAtkAction("12", 0, 1))
        assertNull(makeAtkAction("12", 0, 1, true))
        assertNull(resolveAtkAction(AttackMode.Transform, "", 0, 1, false))
        assertNull(resolveAtkAction(AttackMode.Transform, "12", 0, null, false))
        assertNull(resolveAtkAction(AttackMode.Transform, "1", 0, 7, false))
        assertNull(resolveAtkAction(AttackMode.Transform, "1", 1, 1, true))

        for (text in listOf(
            "4^",
            "4^0",
            "4^7",
            "4^1!x",
            "45^1",
            "n14^1!qb",
            "4^1^2",
            "4a^1",
            "n3",
        )) {
            assertFails {
                AutoSkillCommand.parse(text)
            }
        }

        val fixture = EditorFixture("4a")
        val vm = fixture.open()
        vm.setCurrentIndex(1)
        vm.setEnemyTarget(2)
        vm.navigation.value = SkillMakerNav.Atk
        val before = fixture.snapshot(vm)
        val rows = vm.skillCommand.toList()
        vm.nextTurn(fixture.attack("4^1!qb"))
        assertEquals(before, fixture.snapshot(vm))
        assertEquals(rows, vm.skillCommand.toList())
        assertEquals(SkillMakerNav.Atk, vm.navigation.value)
        assertEquals("4a", fixture.saved)
    }

    @Test
    fun legacyAndStructuredSavedStatesRemainCompatibleForNormalAndTransformHistory() {
        for (token in listOf("4", "n25", "4^1", "6^6!qb")) {
            val fixture = EditorFixture()
            val legacy = fixture.from(
                SkillMakerSavedState(skillString = token, wave = 1, turn = 1, currentIndex = 1),
            )
            assertFalse(legacy.restoreWarning.value)
            assertEquals(token, legacy.finish())
            assertEquals(token, fixture.recreate(legacy).finish())
            val reloaded = EditorFixture(token).open()
            assertFalse(reloaded.restoreWarning.value)
            assertEquals(token, reloaded.finish())
        }

        val fixture = EditorFixture()
        val vm = fixture.open()
        vm.nextTurn(fixture.attack("4^1"))
        vm.nextWave(fixture.attack("n16^6"))
        assertEquals("4^1,n16^6", vm.finish())
        val restored = fixture.recreate(vm)
        assertEquals("4^1,n16^6", restored.finish())
        assertEquals(
            listOf("4^1,", "n16^6,#,"),
            restored.skillCommand.drop(1).map { it.toString() },
        )
        val reloaded = EditorFixture("4^1,n16^6").open()
        assertEquals("4^1,n16^6", reloaded.finish())
    }
}
