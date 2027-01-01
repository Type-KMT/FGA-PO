package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.locations.BattleScreenLocations
import io.github.fate_grand_automata.scripts.locations.ScriptAreaTransforms
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.scripts.models.ServantTarget.SpecialTarget
import io.github.fate_grand_automata.scripts.models.Skill
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.lib_automata.Location
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifySequence
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class CasterTest {
    private class Screen : IFgoAutomataApi by mockk<IFgoAutomataApi>(relaxed = true) {
        init {
            every { prefs.gameServer } returns GameServer.Jp.Original
        }

        private val transforms = ScriptAreaTransforms(
            prefs,
            mockk { every { scriptToScreen } returns 1.0 },
            mockk { every { gameArea } returns Region(0, 0, 2560, 1440) },
            mockk(relaxed = true),
        )
        val battle = BattleScreenLocations(transforms, mockk())
        var battleVisible = true
        val taps = mutableListOf<Location>()
        val waits = mutableListOf<Pair<Int, Duration>>()

        init {
            every { locations.battle } returns battle
            every { prefs.skillDelay } returns 500.milliseconds
        }

        override fun Location.click(times: Int) {
            repeat(times) { taps.add(this) }
        }

        override fun Duration.wait(applyMultiplier: Boolean) {
            waits.add(taps.size to this)
        }

        override fun Region.exists(image: Pattern, timeout: Duration, similarity: Double?) =
            this == battle.screenCheckRegion && battleVisible
    }

    private val screen = Screen()
    private val tracker = mockk<ServantTracker>(relaxed = true)
    private val caster = Caster(screen, mockk(), tracker)

    @Test
    fun ordinaryChoicesNeverRequestServantDetailsEvenAfterTimeout() {
        for (visible in listOf(true, false)) {
            screen.battleVisible = visible
            caster.castServantSkill(Skill.Servant.A1, SpecialTarget.Choice2OptionA)
            caster.castServantSkill(Skill.Servant.B2, SpecialTarget.Choice3OptionC)
        }
        verify(exactly = 0) {
            tracker.refreshNpCardType(any())
            tracker.npCardTypeMayHaveChanged(any())
        }
    }

    @Test
    fun threeNpOptionsKeepTheirPositionsWithOneServantAndRefreshTheCaster() {
        every { tracker.deployed } returns mapOf(FieldSlot.B to TeamSlot.A)
        val options = listOf(
            SpecialTarget.ChangeNp3OptionA to ServantTarget.A,
            SpecialTarget.ChangeNp3OptionB to ServantTarget.B,
            SpecialTarget.ChangeNp3OptionC to ServantTarget.C,
        )
        for ((choice, position) in options) {
            screen.taps.clear()
            caster.castServantSkill(Skill.Servant.B2, choice)
            assertEquals(screen.battle.locate(position), screen.taps[1])
        }
        verify(exactly = 3) { tracker.refreshNpCardType(FieldSlot.B) }
        verify(exactly = 0) { tracker.npCardTypeMayHaveChanged(any()) }
    }

    @Test
    fun twoWayNpChoiceDefersRefreshOnlyWhenBattleScreenDoesNotReturn() {
        caster.castServantSkill(Skill.Servant.A3, ServantTarget.Left)
        screen.battleVisible = false
        caster.castServantSkill(Skill.Servant.C3, ServantTarget.Right)
        verifySequence {
            tracker.refreshNpCardType(FieldSlot.A)
            tracker.npCardTypeMayHaveChanged(FieldSlot.C)
        }
    }

    @Test
    fun masterMenuOnlyWaitsForTheRemainingDelayBetweenTaps() {
        val menu = Location(1, 1)
        val skill = Location(2, 2)
        every { screen.battle.master.masterSkillOpenClick } returns menu
        every { screen.battle.master.locate(Skill.Master.A) } returns skill

        fun checkDelay(total: Int, click: Int, remaining: Int) {
            every { screen.prefs.masterSkillDelay } returns total.milliseconds
            every { screen.prefs.gestures.clickWaitTime } returns click.milliseconds
            screen.taps.clear()
            screen.waits.clear()
            caster.castMasterSkill(Skill.Master.A)
            assertEquals(listOf(menu, skill), screen.taps.take(2))
            assertEquals(listOf(1 to remaining.milliseconds), screen.waits, "total=$total, click=$click")
        }

        checkDelay(300, 300, 0)
        checkDelay(300, 500, 0)
        checkDelay(1500, 300, 1200)
        checkDelay(3000, 100, 2900)
    }
}
