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
    private val defaultRoster = OrderChangeRoster(listOf(1, 2, 3), listOf(4, 5, 6), hasOrderChange = false)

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
                val plainDraft = AttackDraft(
                    npSequence = field.toString(),
                    cardsBeforeNp = 0,
                    transformEnabled = true,
                    chosenOwner = owner,
                    aokoNpQb = false,
                )
                val plain = assertNotNull(resolveAttackDraft(plainDraft, defaultRoster.frontSlots))
                val plainToken = "${field + 3}^$owner"
                assertEquals(plainToken, SkillMakerEntry.Action(plain).toString())
                assertEquals(plainDraft, AttackDraft.fromAtk(plain, defaultRoster.frontSlots))
                val plainUse = plain.toNPUsage()
                assertEquals(owner, plainUse.npTransformOwner?.position)
                assertEquals(0, plainUse.cardsBeforeNP)
                assertFalse(plainUse.aokoNpQb)
                assertEquals(plain, AutoSkillCommand.parse(plainToken)[0, 0].single() as AutoSkillAction.Atk)
                historyRoundTrip(plain, plainToken)

                val qbDraft = AttackDraft(
                    npSequence = field.toString(),
                    cardsBeforeNp = 0,
                    transformEnabled = true,
                    chosenOwner = owner,
                    aokoNpQb = true,
                )
                val qb = assertNotNull(resolveAttackDraft(qbDraft, defaultRoster.frontSlots))
                val qbToken = "$plainToken!qb"
                assertEquals(qbToken, SkillMakerEntry.Action(qb).toString())
                assertEquals(qbDraft, AttackDraft.fromAtk(qb, defaultRoster.frontSlots))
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
                    resolveAttackDraft(
                        AttackDraft(
                            npSequence = field.toString(),
                            cardsBeforeNp = before,
                            transformEnabled = false,
                            chosenOwner = 6,
                            aokoNpQb = true,
                        ),
                        defaultRoster.frontSlots,
                    ),
                )
                assertEquals(makeAtkAction(field.toString(), before), normal)
                assertNull(normal.npTransformOwner)
                assertFalse(normal.aokoNpQb)
            }
        }
    }

    @Test
    fun transformModeDefaultsToInferredRosterSlotAndAcceptsExplicitStartingSlots() {
        val swappedRoster = OrderChangeRoster.fromEntries(SkillMakerModel("x23").skillCommand, 2)
        assertEquals(listOf(1, 6, 3), swappedRoster.frontSlots)
        val swappedInferred = assertNotNull(
            resolveAttackDraft(
                AttackDraft(npSequence = "2", transformEnabled = true),
                swappedRoster.frontSlots,
            ),
        )
        assertEquals("5^6", SkillMakerEntry.Action(swappedInferred).toString())

        for (field in 1..3) {
            val defaultPlain = assertNotNull(
                resolveAttackDraft(
                    AttackDraft(npSequence = field.toString(), transformEnabled = true),
                    defaultRoster.frontSlots,
                ),
            )
            assertEquals("${field + 3}^$field", SkillMakerEntry.Action(defaultPlain).toString())
            val defaultQb = assertNotNull(
                resolveAttackDraft(
                    AttackDraft(npSequence = field.toString(), transformEnabled = true, aokoNpQb = true),
                    defaultRoster.frontSlots,
                ),
            )
            assertEquals("${field + 3}^$field!qb", SkillMakerEntry.Action(defaultQb).toString())
            for (owner in 1..6) {
                for (before in 0..2) {
                    val plain = assertNotNull(
                        resolveAttackDraft(
                            AttackDraft(
                                npSequence = field.toString(),
                                cardsBeforeNp = before,
                                transformEnabled = true,
                                chosenOwner = owner,
                                aokoNpQb = false,
                            ),
                            defaultRoster.frontSlots,
                        ),
                    )
                    val token = (if (before == 0) "" else "n$before") + "${field + 3}^$owner"
                    assertEquals(token, SkillMakerEntry.Action(plain).toString())
                    assertEquals(owner, plain.toNPUsage().npTransformOwner?.position)
                    assertEquals(before, plain.toNPUsage().cardsBeforeNP)
                    assertFalse(plain.toNPUsage().aokoNpQb)
                }
                val qb = assertNotNull(
                    resolveAttackDraft(
                        AttackDraft(
                            npSequence = field.toString(),
                            cardsBeforeNp = 0,
                            transformEnabled = true,
                            chosenOwner = owner,
                            aokoNpQb = true,
                        ),
                        defaultRoster.frontSlots,
                    ),
                )
                assertEquals("${field + 3}^$owner!qb", SkillMakerEntry.Action(qb).toString())
                assertEquals(owner, qb.toNPUsage().npTransformOwner?.position)
                assertTrue(qb.toNPUsage().aokoNpQb)
            }
        }
    }

    @Test
    fun zeroNpDefaultIsUpstreamNoOpWhileTransformAndStrictStayGuarded() {
        assertEquals(
            AutoSkillAction.Atk.noOp(),
            resolveAttackDraft(AttackDraft(), defaultRoster.frontSlots),
        )
        assertEquals(
            AutoSkillAction.Atk.cardsBeforeNP(1),
            resolveAttackDraft(AttackDraft(cardsBeforeNp = 1), defaultRoster.frontSlots),
        )
        assertNull(
            resolveAttackDraft(
                AttackDraft(npSequence = "", transformEnabled = true),
                defaultRoster.frontSlots,
            ),
        )
        assertNull(
            resolveAttackDraft(
                AttackDraft(npSequence = "12", transformEnabled = true),
                defaultRoster.frontSlots,
            ),
        )
        assertNull(
            resolveAttackDraft(
                AttackDraft(npSequence = "1", cardsBeforeNp = 1, transformEnabled = true, aokoNpQb = true),
                defaultRoster.frontSlots,
            ),
        )
        assertNull(
            resolveAttackDraft(
                AttackDraft(strictMode = true, strictSequence = "QA", strictOwner = 1),
                defaultRoster.frontSlots,
            ),
        )
        val strict = assertNotNull(
            resolveAttackDraft(
                AttackDraft(strictMode = true, strictSequence = "QAB", strictOwner = 1),
                defaultRoster.frontSlots,
            ),
        )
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
        assertNull(
            resolveAttackDraft(
                AttackDraft(npSequence = "", transformEnabled = true, chosenOwner = 1),
                defaultRoster.frontSlots,
            ),
        )
        assertNull(
            resolveAttackDraft(
                AttackDraft(npSequence = "12", transformEnabled = true),
                defaultRoster.frontSlots,
            ),
        )
        assertNull(
            resolveAttackDraft(
                AttackDraft(npSequence = "1", transformEnabled = true, chosenOwner = 7),
                defaultRoster.frontSlots,
            ),
        )
        assertNull(
            resolveAttackDraft(
                AttackDraft(
                    npSequence = "1",
                    cardsBeforeNp = 1,
                    transformEnabled = true,
                    chosenOwner = 1,
                    aokoNpQb = true,
                ),
                defaultRoster.frontSlots,
            ),
        )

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
