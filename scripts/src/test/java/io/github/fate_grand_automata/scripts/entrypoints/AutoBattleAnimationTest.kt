package io.github.fate_grand_automata.scripts.entrypoints

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.locations.Locations
import io.github.fate_grand_automata.scripts.locations.ScriptAreaTransforms
import io.github.fate_grand_automata.scripts.modules.ServantTracker
import io.github.lib_automata.Clicker
import io.github.lib_automata.ExitManager
import io.github.lib_automata.GestureService
import io.github.lib_automata.Location
import io.github.lib_automata.RealClicker
import io.github.lib_automata.Region
import io.github.lib_automata.SingleStroke
import io.github.lib_automata.Transformer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration

class AutoBattleAnimationTest {
    private class Screen : IFgoAutomataApi by mockk<IFgoAutomataApi>(relaxed = true) {
        var loading = false
        var white = false
        var reads = 0
        val waits = mutableListOf<Pair<Long, Boolean>>()
        val clicks = mutableListOf<Int>()
        val indicator = Region(1800, 1100, 700, 300)

        init {
            every { prefs.gameServer } returns GameServer.Jp.BetterFGO
            every { prefs.useShizuku } returns false
            every { locations.fadeSamples } returns listOf(Region(880, 500, 800, 400))
            every { locations.loadingIndicatorRegion } returns indicator
            every { locations.battle.battleSafeMiddleOfScreenClick } returns Location(1280, 550)
        }

        override fun <T> useSameSnapIn(block: () -> T) = block()
        override fun Region.isWhite() = white
        override fun Region.matchesTone(white: Boolean): Boolean {
            reads++
            return white == this@Screen.white && !(this == indicator && loading)
        }

        override fun Location.click(times: Int) {
            clicks += times
        }
        override fun Duration.wait(applyMultiplier: Boolean) {
            waits += inWholeMilliseconds to applyMultiplier
        }
    }

    private val screen = Screen()
    private val tracker = mockk<ServantTracker>(relaxed = true)
    private val clicker = mockk<Clicker> { every { tap(any()) } returns true }
    private val auto = AutoBattle(
        ExitManager(), screen, clicker, mockk(), mockk(), mockk(), mockk(), mockk(relaxed = true),
        mockk(), mockk(), mockk(), mockk(), mockk(), tracker, mockk(),
    )

    @Test
    fun loadingDoesNotSpendStartPair() {
        auto.startQuest()
        assertEquals(2000L to false, screen.waits.first())
        auto.skip.startQuest(false)
        screen.loading = true
        auto.runCycle(emptyMap())
        verify(exactly = 0) { clicker.tap(any()) }
        screen.loading = false
        auto.runCycle(emptyMap())
        verify(exactly = 2) { clicker.tap(Location(1280, 550)) }
        assertFalse(auto.skip.scanning)
    }

    @Test
    fun screensAndPendingNpTakePrecedenceThenLeaveClearsState() {
        auto.skip.enterBattle()
        var acted = false
        auto.runCycle(mapOf({ true } to { acted = true }))
        assertTrue(acted)
        every { tracker.awaitingNp } returns true
        auto.runCycle(emptyMap())
        auto.leaveBattle()
        verify { tracker.abandonNpTransformation() }
        assertFalse(auto.skip.inBattle)
        every { tracker.awaitingNp } returns false
        auto.runCycle(emptyMap())
        assertEquals(0, screen.reads)
        verify(exactly = 0) { clicker.tap(any()) }
    }

    @Test
    fun legacyNpOnlyForBetterFgoWithShizuku() {
        every { screen.prefs.useShizuku } returns true
        auto.startQuest()
        assertEquals(2000L to true, screen.waits.first())
        screen.clicks.clear()
        screen.white = true
        auto.skip.enterBattle()
        every { tracker.awaitingNp } returns true
        auto.runCycle(emptyMap())
        assertTrue(screen.clicks.isEmpty())
        every { tracker.awaitingNp } returns false
        auto.runCycle(emptyMap())
        assertTrue(600L to true in screen.waits)
        assertEquals(listOf(10), screen.clicks)
        verify(exactly = 0) { clicker.tap(any()) }
    }

    @Test
    fun originalServerDoesNotSkipWhite() {
        every { screen.prefs.gameServer } returns GameServer.Jp.Original
        screen.white = true
        auto.skip.enterBattle()
        auto.runCycle(emptyMap())
        assertTrue(screen.clicks.isEmpty())
        assertEquals(0, screen.reads)
    }

    @Test
    fun interiorSamplesStayCentredAndLoadingCheckTracksRightEdge() {
        for (width in listOf(2560, 3200)) {
            val transforms = ScriptAreaTransforms(
                screen.prefs,
                mockk { every { scriptToScreen } returns 1.0 },
                mockk { every { gameArea } returns Region(0, 0, width, 1440) },
                mockk(relaxed = true),
            )
            val locations = Locations(transforms, mockk(), mockk(), mockk(), mockk(), mockk(), mockk(), mockk())
            val mid = width / 2
            assertEquals(
                listOf(
                    Region(mid - 400, 500, 800, 400),
                    Region(mid - 860, 240, 240, 160),
                    Region(mid + 620, 240, 240, 160),
                ),
                locations.fadeSamples,
            )
            assertEquals(Region(width - 780, 1080, 760, 340), locations.loadingIndicatorRegion)
        }
    }

    private interface Accessible :
        GestureService,
        SingleStroke

    @Test
    fun realClickerTransformsAndPropagatesDispatchResult() {
        val from = Location(1280, 550)
        val to = Location(640, 275)
        val transform = mockk<Transformer> { every { toScreen(from) } returns to }
        val service = mockk<Accessible> { every { tap(to) } returnsMany listOf(true, false) }
        val real = RealClicker(service, ExitManager(), transform)
        assertTrue(real.tap(from))
        assertFalse(real.tap(from))
        assertFalse(RealClicker(mockk<GestureService>(), ExitManager(), transform).tap(from))
    }
}
