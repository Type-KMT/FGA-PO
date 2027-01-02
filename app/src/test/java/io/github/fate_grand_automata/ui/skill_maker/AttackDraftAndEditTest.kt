package io.github.fate_grand_automata.ui.skill_maker

import androidx.lifecycle.SavedStateHandle
import io.github.fate_grand_automata.scripts.enums.SpamEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.NpSpamConfig
import io.github.fate_grand_automata.scripts.models.ServantSpamConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttackDraftAndEditTest {
    private val inferred = listOf(1, 2, 3)

    private fun firstTurnAtk(text: String): AutoSkillAction.Atk {
        val turn = AutoSkillCommand.parse(text).stages.first().first()
        return turn.filterIsInstance<AutoSkillAction.Atk>().last()
    }

    private fun serialized(atk: AutoSkillAction.Atk) = SkillMakerEntry.Action(atk).toString()

    private fun assertRoundTrip(token: String, slots: List<Int> = inferred) {
        val atk = firstTurnAtk(token)
        val draft = AttackDraft.fromAtk(atk, slots)
        val back = draft.toAtk(slots)
        assertNotNull(back, token)
        assertEquals(serialized(atk), serialized(back), token)
        assertEquals(draft, AttackDraft.fromAtk(back, slots), token)
    }

    @Test
    fun attackDraftRoundTripsAllTokens() {
        listOf(
            "0",
            "n1",
            "n2",
            "4",
            "45",
            "54",
            "n15",
            "4^1",
            "n15^6",
            "4^1!qb",
            "6^2!qb",
            "&qab",
            "&1qab",
            "&2bqa",
            "4~1qab",
            "~1qab2abq",
        ).forEach(::assertRoundTrip)
    }

    @Test
    fun npSequencePreservesFieldOrderNotSetEquality() {
        val d45 = AttackDraft.fromAtk(EditorFixture().attack("45"), inferred)
        val d54 = AttackDraft.fromAtk(EditorFixture().attack("54"), inferred)
        assertEquals("12", d45.npSequence)
        assertEquals("21", d54.npSequence)
        assertEquals("45", serialized(checkNotNull(d45.toAtk(inferred))))
        assertEquals("54", serialized(checkNotNull(d54.toAtk(inferred))))
    }

    @Test
    fun invalidDraftsReturnNull() {
        assertNull(AttackDraft(strictMode = true, npSequence = "1").toAtk(inferred))
        assertNull(AttackDraft(strictMode = true, strictSequence = "QA").toAtk(inferred))
        assertNull(AttackDraft(transformEnabled = true, npSequence = "").toAtk(inferred))
        assertNull(AttackDraft(transformEnabled = true, npSequence = "12").toAtk(inferred))
        assertNull(
            AttackDraft(transformEnabled = true, npSequence = "1", aokoNpQb = true, cardsBeforeNp = 1)
                .toAtk(inferred),
        )
        assertNull(AttackDraft(npSequence = "112").toAtk(inferred))
        assertNull(AttackDraft(npSequence = "12", cardsBeforeNp = 2).toAtk(inferred))
    }

    @Test
    fun orderChangeRosterTracksSwapsAcrossWaves() {
        fun entriesOf(vararg pieces: String) = buildList {
            add(SkillMakerEntry.Start)
            pieces.forEach { SkillMakerModel(it).skillCommand.drop(1).forEach(::add) }
        }

        val plain = OrderChangeRoster.fromEntries(entriesOf("4"), 2)
        assertEquals(listOf(1, 2, 3), plain.frontSlots)
        assertFalse(plain.hasOrderChange)

        val x23 = OrderChangeRoster.fromEntries(
            entriesOf("4", "x23"),
            3,
        )
        assertEquals(listOf(1, 6, 3), x23.frontSlots)
        assertEquals(listOf(4, 5, 2), x23.subSlots)

        val double = OrderChangeRoster.fromEntries(
            entriesOf("x11", "x23"),
            3,
        )
        assertEquals(listOf(4, 6, 3), double.frontSlots)
        assertEquals(listOf(1, 5, 2), double.subSlots)

        val acrossWave = OrderChangeRoster.fromEntries(
            SkillMakerModel("x23,4,#,5").skillCommand,
            5,
        )
        assertEquals(listOf(1, 6, 3), acrossWave.frontSlots)
    }

    @Test
    fun orderChangeRosterHelpers() {
        val roster = OrderChangeRoster(listOf(1, 6, 3), listOf(4, 5, 2), true)
        assertEquals(6, roster.inferredSlotForField(2))
        assertEquals(2, roster.currentFieldForParty(6))
        assertNull(roster.currentFieldForParty(5))
    }

    @Test
    fun explicitTrailingZeroSurvivesModelAndViewModelRoundTrip() {
        for (text in listOf("4a0", "4a0,5", "4a0,#,5")) {
            val model = SkillMakerModel(text)
            assertEquals(text, model.completedCommand(), text)
            assertEquals(text, model.toString(), text)

            val f = EditorFixture(text)
            assertEquals(text, f.open().finish(), text)
            assertEquals(text, f.recreate(f.open()).finish(), text)
            AutoSkillCommand.parse(text)
        }
    }

    @Test
    fun emptyTurnWithoutPrecedingAtkStillCollapses() {
        assertEquals(",4", SkillMakerModel("0,4").completedCommand())
        val f = EditorFixture("0,4")
        assertEquals(",4", f.open().finish())
    }

    @Test
    fun replaceAttackPreservesBoundariesAndRejectsTerminals() {
        val f = EditorFixture("4,a,5")
        val vm = f.open()
        val turnIndex = vm.skillCommand.indexOfFirst { it is SkillMakerEntry.Next.Turn }
        assertTrue(vm.openEditAttack(turnIndex))
        assertTrue(vm.replaceAttackAt(turnIndex, f.attack("6")))
        assertEquals("6,a,5", vm.finish())

        val waveFixture = EditorFixture("4,#,a")
        val waveVm = waveFixture.open()
        val waveIndex = waveVm.skillCommand.indexOfFirst { it is SkillMakerEntry.Next.Wave }
        assertTrue(waveVm.openEditAttack(waveIndex))
        assertTrue(waveVm.replaceAttackAt(waveIndex, waveFixture.attack("5")))
        assertEquals("5,#,a", waveVm.finish())
    }

    @Test
    fun terminalReplaceRejectedWithPrecedingAttackOrTrailingSkills() {
        val f = EditorFixture("4a")
        val vm = f.open()
        val atkIndex = 1
        assertFalse(vm.canReplaceAttackAt(atkIndex, f.attack("4^1!qb")))
        assertFalse(vm.canReplaceAttackAt(atkIndex, f.attack("&1qab")))

        val transformTurn = EditorFixture("4,a")
        val transformVm = transformTurn.open()
        assertTrue(transformVm.canReplaceAttackAt(1, f.attack("4^1!qb")))
        assertTrue(transformVm.replaceAttackAt(1, f.attack("4^1!qb")))
        assertEquals("4^1!qb,a", transformVm.finish())
        AutoSkillCommand.parse(transformVm.finish())

        val strictTurn = EditorFixture("4,a")
        val strictVm = strictTurn.open()
        assertTrue(strictVm.canReplaceAttackAt(1, f.attack("&1qab")))
        assertTrue(strictVm.replaceAttackAt(1, f.attack("&1qab")))
        assertEquals("&1qab,a", strictVm.finish())
        AutoSkillCommand.parse(strictVm.finish())
    }

    @Test
    fun editingAttackIndexPersistsAndClearsSafely() {
        val f = EditorFixture("4,5")
        val vm = f.open()
        val editIndex = vm.skillCommand.indexOfFirst { it is SkillMakerEntry.Next.Turn }
        vm.openEditAttack(editIndex)
        vm.saveState()
        vm.savedState[SkillMakerViewModel.EDITING_ATTACK_INDEX_KEY] = editIndex
        val resumed = f.recreate(vm)
        assertEquals(editIndex, resumed.editingAttackIndex.value)
        assertEquals(SkillMakerNav.Atk, resumed.navigation.value)

        resumed.setCurrentIndex(0)
        assertNull(resumed.editingAttackIndex.value)

        resumed.openEditAttack(editIndex)
        resumed.back()
        assertNull(resumed.editingAttackIndex.value)
        assertEquals(SkillMakerNav.Main, resumed.navigation.value)

        val badHandle = SavedStateHandle(
            mapOf(
                "savedState" to f.snapshot(vm).copy(currentIndex = editIndex),
                SkillMakerViewModel.EDITING_ATTACK_INDEX_KEY to 999,
            ),
        )
        val ignored = f.open(badHandle)
        assertNull(ignored.editingAttackIndex.value)
        assertEquals(SkillMakerNav.Main, ignored.navigation.value)
    }

    @Test
    fun replacingLastAttackIn4a4WithNoOpKeepsExplicitZero() {
        val f = EditorFixture("4a4")
        val vm = f.open()
        val lastAtk = vm.skillCommand.lastIndex
        assertTrue(vm.openEditAttack(lastAtk))
        assertTrue(vm.replaceAttackAt(lastAtk, AutoSkillAction.Atk.noOp()))
        assertEquals("4a0", vm.finish())
    }

    @Test
    fun waveAndTurnAtCountsBoundariesBeforeIndex() {
        val model = SkillMakerModel("4,5,#,a,6")
        val entries = model.skillCommand
        val vm = EditorFixture("4,5,#,a,6").open()
        val indices = entries.indices.toList()
        for (i in indices) {
            assertEquals(waveAndTurnFromEntries(entries, i), vm.waveAndTurnAt(i), "index=$i")
        }
    }

    private fun waveAndTurnFromEntries(entries: List<SkillMakerEntry>, index: Int): Pair<Int, Int> {
        var wave = 1
        var turn = 1
        for (i in 0 until index.coerceAtMost(entries.size)) {
            when (entries[i]) {
                is SkillMakerEntry.Next.Wave -> {
                    wave++
                    turn++
                }

                is SkillMakerEntry.Next.Turn -> turn++

                else -> Unit
            }
        }
        return wave to turn
    }

    @Test
    fun repeatWarningOnlyCountsOtherOwnersOnTheSelectedWave() {
        val fixture = EditorFixture("4")
        fixture.spam = listOf(ServantSpamConfig(), ServantSpamConfig(np = NpSpamConfig(setOf(2), SpamEnum.Danger)))
        val vm = fixture.open()
        assertFalse(vm.hasCompetingNpSpam(1, 1))
        assertFalse(vm.hasCompetingNpSpam(2, 2))
        assertTrue(vm.hasCompetingNpSpam(2, 1))
    }

    @Test
    fun editingEarlierAttackRestoresItsEnemySelection() {
        val vm = EditorFixture("t24,a,#,t3a").open()
        assertEquals(3, vm.enemyTarget.value)
        assertTrue(vm.openEditAttack(2))
        vm.back()
        assertEquals(2, vm.enemyTarget.value)
    }

    @Test
    fun strictAttackCannotReopenFromASecondTap() {
        val fixture = EditorFixture()
        val vm = fixture.open()
        val nav = SkillMakerAttackNavigation { 0L }
        nav.open(vm, 300)
        nav.submit(vm, fixture.attack("&qab"), vm::nextWave)
        nav.open(vm, 300)
        assertEquals(SkillMakerNav.Main, vm.navigation.value)
        assertEquals("&qab", vm.finish())
    }

    @Test
    fun skillMakerRecreationStillPassesForKnownStrings() {
        for (text in listOf("4a", ",4", "4a0", "4,4", "54", "4^1!qb,#,&1qab")) {
            val f = EditorFixture(text)
            assertEquals(text, f.recreate(f.open()).finish(), text)
        }
    }
}
