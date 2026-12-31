package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.IStorageProvider
import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.enums.GameServers
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import io.github.lib_automata.Pattern
import io.github.lib_automata.ScreenshotService
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class ScreenshotBondTest {
    private val visibilityChanges = mutableListOf<Boolean>()
    private var hidden = false
    private val prefs = mockk<IPreferences>().apply {
        every { screenshotBond } returns true
        every { gameServer } returns GameServers.default
        every { hidePlayButton = any() } answers {
            hidden = firstArg()
            visibilityChanges.add(hidden)
        }
    }
    private val api = mockk<IFgoAutomataApi>()
    private val screenshot = mockk<Pattern>()
    private val copy = mockk<Pattern>()
    private val screenshotService = mockk<ScreenshotService>().apply {
        every { takeScreenshot() } answers {
            assertTrue(hidden)
            screenshot
        }
    }
    private val storage = mockk<IStorageProvider>().apply {
        every { dropBondScreenShot(copy, GameServers.default) } answers { assertTrue(hidden) }
    }
    private val sut = ScreenshotDrops(api, screenshotService, storage)

    init {
        every { api.prefs } returns prefs
        every { api.useColor<Unit>(any()) } answers { firstArg<() -> Unit>()() }
        every { api.run { 1.seconds.wait() } } answers { assertTrue(hidden) }
        every { screenshot.copy() } returns copy
    }

    @Test
    fun hidesOverlayUntilCaptureAndSaveFinish() {
        sut.screenshotBond()

        verify(exactly = 1) { screenshotService.takeScreenshot() }
        verify(exactly = 1) { storage.dropBondScreenShot(copy, GameServers.default) }
        assertEquals(listOf(true, false), visibilityChanges)
        assertFalse(hidden)
    }

    @Test
    fun restoresOverlayIfCaptureFails() {
        every { screenshotService.takeScreenshot() } throws IllegalStateException("capture failed")

        assertFailsWith<IllegalStateException> { sut.screenshotBond() }

        verify(exactly = 0) { storage.dropBondScreenShot(any(), any()) }
        assertEquals(listOf(true, false), visibilityChanges)
        assertFalse(hidden)
    }

    @Test
    fun restoresOverlayIfStorageFails() {
        every { storage.dropBondScreenShot(copy, GameServers.default) } throws IllegalStateException("save failed")

        assertFailsWith<IllegalStateException> { sut.screenshotBond() }

        assertEquals(listOf(true, false), visibilityChanges)
        assertFalse(hidden)
    }

    @Test
    fun disabledBondScreenshotsLeaveOverlayAndCaptureUntouched() {
        every { prefs.screenshotBond } returns false

        sut.screenshotBond()

        verify(exactly = 0) { screenshotService.takeScreenshot() }
        verify(exactly = 0) { storage.dropBondScreenShot(any(), any()) }
        assertTrue(visibilityChanges.isEmpty())
        assertFalse(hidden)
    }
}
