package io.github.fate_grand_automata.scripts.entrypoints

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.locations.Locations
import io.github.fate_grand_automata.scripts.locations.ScriptAreaTransforms
import io.github.fate_grand_automata.scripts.modules.Battle
import io.github.fate_grand_automata.scripts.modules.ServantTracker
import io.github.lib_automata.Clicker
import io.github.lib_automata.ExitManager
import io.github.lib_automata.GestureService
import io.github.lib_automata.Location
import io.github.lib_automata.Pattern
import io.github.lib_automata.RealClicker
import io.github.lib_automata.Region
import io.github.lib_automata.ScreenshotManager
import io.github.lib_automata.ScreenshotService
import io.github.lib_automata.SingleStroke
import io.github.lib_automata.Transformer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

class AutoBattleAnimationTest {
    private class Screen : IFgoAutomataApi by mockk<IFgoAutomataApi>(relaxed = true) {
        var cards = false
        val cardRegion = Region(0, 1060, 512, 200)
        var loading = false
        var white = false
        var battleMenu = false
        val menu = Region(2000, 360, 400, 80)
        var freshFrame: () -> Boolean = { true }
        var beforeWait: (Long) -> Unit = {}
        var reads = 0
        val waits = mutableListOf<Pair<Long, Boolean>>()
        val clicks = mutableListOf<Int>()
        val indicator = Region(1800, 1100, 700, 300)

        init {
            every { locations.attack.typeRegion(any()) } returns cardRegion
            every { prefs.gameServer } returns GameServer.Jp.BetterFGO
            every { prefs.useShizuku } returns false
            every { prefs.useRootForScreenshots } returns false
            every { locations.fadeSamples } returns listOf(Region(880, 500, 800, 400))
            every { locations.loadingIndicatorRegion } returns indicator
            every { locations.battle.master.battleMenuRegion } returns menu
            every { locations.battle.battleSafeMiddleOfScreenClick } returns Location(1280, 550)
        }

        override fun <T> useSameSnapIn(block: () -> T) = block()
        override fun <T> useFreshSnapIn(block: () -> T): T? = if (freshFrame()) block() else null
        override fun Region.contains(image: Pattern) = (this == menu && battleMenu) || (this == cardRegion && cards)
        override fun Region.isWhite() = white
        override fun Region.isBlack() = !white
        override fun Region.matchesTone(white: Boolean): Boolean {
            reads++
            if (this == menu) return !white && !battleMenu
            return white == this@Screen.white && !(this == indicator && loading)
        }

        override fun Location.click(times: Int) {
            clicks += times
        }
        override fun Duration.wait(applyMultiplier: Boolean) {
            beforeWait(inWholeMilliseconds)
            waits += inWholeMilliseconds to applyMultiplier
        }
    }

    private val screen = Screen()
    private val tracker = mockk<ServantTracker>(relaxed = true)
    private val clicker = mockk<Clicker> { every { tap(any(), any()) } returns true }
    private val exitManager = ExitManager()
    private val battle = mockk<Battle>(relaxed = true)
    private val auto = AutoBattle(
        exitManager, screen, clicker, mockk(), battle, mockk(), mockk(), mockk(relaxed = true),
        mockk(), mockk(), mockk(), mockk(), mockk(), tracker, mockk(),
    )

    @Test
    fun failedSelectionDoesNotStartTaps() {
        auto.skip.enterBattle()
        every { battle.performBattle() } throws IllegalStateException()
        assertFailsWith<IllegalStateException> { auto.performTurn(emptySet()) }
        verify(exactly = 0) { clicker.tap(any(), any()) }
    }

    @Test
    fun cardsReturningEndTheSequence() {
        auto.skip.enterBattle()
        screen.beforeWait = { screen.cards = true }
        auto.performTurn(emptySet())
        verify(exactly = 1) { clicker.tap(any(), any()) }
    }

    @Test
    fun completedTurnWaitsForCardsThenTapsUntilKnownScreen() {
        auto.skip.enterBattle()
        screen.cards = true
        screen.beforeWait = { screen.cards = false }
        auto.performTurn(setOf({ screen.waits.size == 3 }))
        verify(exactly = 1) { battle.performBattle() }
        verify(exactly = 2) { clicker.tap(Location(1280, 550), 0L) }
        assertEquals(List(3) { 100L to false }, screen.waits)
        assertFalse(auto.skip.scanning)
    }

    @Test
    fun deadlineIncludesTimeSpentCheckingScreens() {
        auto.skip.enterBattle()
        val clock = TestTimeSource()
        screen.beforeWait = { clock += it.milliseconds }
        auto.performTurn(
            setOf({
                clock += 7450.milliseconds
                false
            }),
            clock,
        )
        verify(exactly = 1) { clicker.tap(any(), any()) }
    }

    @Test
    fun pauseResumeAndStopInvalidateFurtherTaps() {
        auto.skip.enterBattle()
        screen.beforeWait = {
            exitManager.pause()
            exitManager.resume()
        }
        auto.performTurn(emptySet())
        auto.skip.enterBattle()
        screen.beforeWait = { exitManager.exit() }
        auto.performTurn(emptySet())
        verify(exactly = 2) { clicker.tap(any(), any()) }
    }

    @Test
    fun transformationAndMissingFrameBlockTurnTaps() {
        auto.skip.enterBattle()
        every { tracker.awaitingNp } returns true
        auto.performTurn(emptySet())
        every { tracker.awaitingNp } returns false
        auto.skip.enterBattle()
        screen.freshFrame = { false }
        auto.performTurn(emptySet())
        verify(exactly = 0) { clicker.tap(any(), any()) }
    }

    @Test
    fun loadingDoesNotSpendStartPair() {
        auto.startQuest()
        assertEquals(2000L to false, screen.waits.first())
        auto.skip.startQuest(false)
        screen.loading = true
        auto.runCycle(emptyMap())
        verify(exactly = 0) { clicker.tap(any(), any()) }
        screen.loading = false
        auto.runCycle(emptyMap())
        // No loading indicator on a uniformly black frame is not positive battle evidence.
        verify(exactly = 0) { clicker.tap(any(), any()) }
        screen.battleMenu = true
        auto.runCycle(emptyMap())
        verify(exactly = 2) { clicker.tap(Location(1280, 550), any()) }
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
        verify(exactly = 0) { clicker.tap(any(), any()) }
    }

    @Test
    fun freshSnapshotPinsOneImageAndNeverFallsBackToTheCachedBuffer() {
        val area = Region(0, 0, 1200, 720)
        val cropped = mockk<Pattern>(relaxed = true)
        val image = mockk<Pattern> { every { crop(area) } returns cropped }
        val service = mockk<ScreenshotService> { every { takeFreshScreenshot() } returnsMany listOf(image, null) }
        val manager = ScreenshotManager(
            mockk { every { gameArea } returns area },
            service,
            mockk { every { screenToImage } returns null },
        )
        manager.use {
            assertEquals(
                true,
                manager.useFreshSnapIn {
                    assertSame(cropped, manager.getScreenshot())
                    assertSame(cropped, manager.getScreenshot())
                    assertNull(manager.useFreshSnapIn { error("Cannot replace outer snapshot") })
                    true
                },
            )
            assertNull(manager.useFreshSnapIn { error("No new frame") })
            assertFalse(manager.usePreviousSnap)
        }
        verify(exactly = 0) { service.takeScreenshot() }
        verify(exactly = 2) { service.takeFreshScreenshot() }
        verify(exactly = 1) { cropped.close() }
    }

    @Test
    fun staleImageReaderFrameCannotAuthorizeEitherStroke() {
        screen.white = true
        auto.skip.enterBattle()
        screen.freshFrame = { false }
        auto.runCycle(emptyMap())
        verify(exactly = 0) { clicker.tap(any(), any()) }

        auto.skip.enterBattle()
        var captures = 0
        // First capture selects a candidate, second confirms a stroke, third misses.
        screen.freshFrame = { ++captures != 3 }
        auto.runCycle(emptyMap())
        auto.runCycle(emptyMap())
        verify(exactly = 1) { clicker.tap(any(), any()) }
    }

    @Test
    fun cachedInitialCandidateCannotAuthorizeRefreshOrStroke() {
        screen.white = true
        auto.skip.enterBattle()
        var captures = 0
        // A later acquisition would succeed, but the initial observation was cached.
        screen.freshFrame = { ++captures > 1 }
        auto.runCycle(emptyMap())
        assertEquals(1, captures)
        verify(exactly = 0) { clicker.tap(any(), any()) }
        // The next cycle independently observes a fresh candidate and verifies both strokes.
        auto.runCycle(emptyMap())
        verify(exactly = 2) { clicker.tap(any(), any()) }
    }

    @Test
    fun withdrawalArrivingAfterFirstStrokeDefersToNormalLoopWithoutSecondStroke() {
        screen.white = true
        auto.skip.enterBattle()
        var fresh = 0
        screen.freshFrame = {
            fresh++
            true
        }
        var handled = false
        val screens = mapOf<() -> Boolean, () -> Unit>({ fresh >= 3 } to { handled = true })
        auto.runCycle(screens)
        assertFalse(handled)
        verify(exactly = 1) { clicker.tap(any(), any()) }
        auto.runCycle(screens)
        assertTrue(handled)
        verify(exactly = 1) { clicker.tap(any(), any()) }
    }

    @Test
    fun completedPauseResumeInvalidatesAnInFlightWhiteFlash() {
        screen.white = true
        auto.skip.enterBattle()
        screen.beforeWait = {
            if (it == 50L) {
                exitManager.pause()
                exitManager.resume()
            }
        }
        auto.runCycle(emptyMap())
        auto.runCycle(emptyMap())
        verify(exactly = 0) { clicker.tap(any(), any()) }
    }

    @Test
    fun optionalTapCarriesTheEpochOfTheObservedFrame() {
        // Start at a nonzero epoch so neither a constant nor a late snapshot can pass.
        exitManager.pause()
        exitManager.resume()
        val observed = exitManager.pauseEpoch
        every { screen.locations.battle.battleSafeMiddleOfScreenClick } answers {
            exitManager.pause()
            exitManager.resume()
            Location(1280, 550)
        }
        screen.white = true
        auto.skip.enterBattle()
        auto.runCycle(emptyMap())
        verify(exactly = 1) { clicker.tap(Location(1280, 550), observed) }
        verify(exactly = 1) { clicker.tap(any(), any()) }
    }

    @Test
    fun legacyNpOnlyForBetterFgoWithShizuku() {
        assertUnsupportedCaptureDoesNotSkip()
    }

    @Test
    fun betterFgoRootHasNoAnimationOrDarkFallback() {
        every { screen.prefs.useRootForScreenshots } returns true
        assertUnsupportedCaptureDoesNotSkip(shizuku = false)
    }

    private fun assertUnsupportedCaptureDoesNotSkip(shizuku: Boolean = true) {
        every { screen.prefs.useShizuku } returns shizuku
        auto.startQuest()
        assertEquals(2000L to true, screen.waits.first())
        assertFalse(auto.skip.enabled)
        screen.waits.clear()
        screen.clicks.clear()
        screen.white = true
        screen.freshFrame = { error("Unsupported screenshot source") }
        auto.skip.enterBattle()
        every { tracker.awaitingNp } returns true
        auto.runCycle(emptyMap())
        every { tracker.awaitingNp } returns false
        auto.runCycle(emptyMap())
        screen.white = false
        assertFalse(auto.shouldSkipBetweenWaves())
        // Previously expected an unconditional 10-stroke white-echo path; it is unsafe
        // without a fresh frame and optional stroke result.
        assertTrue(screen.clicks.isEmpty())
        assertFalse(600L to true in screen.waits)
        verify(exactly = 0) { clicker.tap(any(), any()) }
    }

    @Test
    fun onlyFreshConfirmedIdleRearmsAfterAConsumedTurn() {
        val idle = { true }
        val screens = mapOf<() -> Boolean, () -> Unit>(idle to {})
        val onMatched: (() -> Boolean, Boolean) -> Unit = { _, confirmed -> auto.skip.enterBattle(confirmed) }
        auto.skip.enterBattle()
        screen.white = true
        auto.runCycle(emptyMap())
        verify(exactly = 2) { clicker.tap(any(), any()) }
        screen.freshFrame = { false }
        auto.runCycle(screens, onMatched)
        screen.freshFrame = { true }
        auto.runCycle(emptyMap())
        verify(exactly = 2) { clicker.tap(any(), any()) }
        auto.runCycle(screens, onMatched)
        auto.runCycle(emptyMap())
        verify(exactly = 4) { clicker.tap(any(), any()) }
    }

    @Test
    fun originalServerDoesNotSkipWhite() {
        every { screen.prefs.gameServer } returns GameServer.Jp.Original
        screen.white = true
        auto.skip.enterBattle()
        auto.performTurn(emptySet())
        auto.runCycle(emptyMap())
        assertTrue(screen.clicks.isEmpty())
        assertEquals(0, screen.reads)
        screen.white = false
        assertTrue(auto.shouldSkipBetweenWaves())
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
    fun realClickerPassesALiveRunGuardWithoutRecapturingTheEpoch() {
        val from = Location(1280, 550)
        val exit = ExitManager()
        val transform = mockk<Transformer> { every { toScreen(from) } returns from }
        val service = mockk<Accessible> {
            every { tap(from, any()) } answers {
                val maySend = secondArg<() -> Boolean>()
                assertTrue(maySend())
                exit.pause()
                exit.resume()
                maySend()
            }
        }
        val real = RealClicker(service, exit, transform)
        val epoch = exit.pauseEpoch
        assertFalse(real.tap(from, epoch))
        assertFalse(real.tap(from, epoch))
        verify(exactly = 1) { service.tap(from, any()) }
    }

    @Test
    fun realClickerTransformsAndPropagatesDispatchResult() {
        val from = Location(1280, 550)
        val to = Location(640, 275)
        val transform = mockk<Transformer> { every { toScreen(from) } returns to }
        val service = mockk<Accessible> { every { tap(to, any()) } returnsMany listOf(true, false) }
        val real = RealClicker(service, ExitManager(), transform)
        assertTrue(real.tap(from, 0L))
        assertFalse(real.tap(from, 0L))
        assertFalse(RealClicker(mockk<GestureService>(), ExitManager(), transform).tap(from, 0L))
    }
}
