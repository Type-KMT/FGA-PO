package io.github.fate_grand_automata.scripts.modules

import io.github.lib_automata.GameAreaManager
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.lib_automata.Scale
import io.github.lib_automata.ScreenshotManager
import io.github.lib_automata.ScreenshotService
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame

/** Tests the actual screenshot cache boundary, not an Android ImageReader or its timestamps. */
class FreshSnapshotBoundaryTest {
    private val region = Region(0, 0, 16, 16)
    private val provider = mockk<ScreenshotService>()
    private val area = mockk<GameAreaManager> { every { gameArea } returns region }
    private val scale = mockk<Scale> { every { screenToImage } returns 1.0 }

    private fun sourceWithCrop(cropped: Pattern) = mockk<Pattern> {
        every { crop(region) } returns cropped
    }

    @Test
    fun unavailableFreshFrameNeverInvokesInspectionOfTheOldCachedPattern() {
        val old = mockk<Pattern>(relaxed = true)
        val next = mockk<Pattern>(relaxed = true)
        every { provider.takeScreenshot() } returns sourceWithCrop(old)
        every { provider.takeFreshScreenshot() } returnsMany listOf(null, sourceWithCrop(next))
        ScreenshotManager(area, provider, scale).use { manager ->
            manager.useSameSnapIn { assertSame(old, manager.getScreenshot()) }
            assertNull(manager.useFreshSnapIn<Unit> { error("old cached image was inspected") })
            verify(exactly = 0) { old.close() }
            val answer = manager.useFreshSnapIn {
                assertSame(next, manager.getScreenshot())
                assertSame(next, manager.getScreenshot())
                "new"
            }
            assertEquals("new", answer)
            assertFalse(manager.usePreviousSnap)
            verify(exactly = 1) { old.close() }
            verify(exactly = 1) { provider.takeScreenshot() }
            verify(exactly = 2) { provider.takeFreshScreenshot() }
        }
        verify(exactly = 1) { next.close() }
    }

    @Test
    fun nestedFreshRequestCannotReplaceTheOuterFrozenFrame() {
        val outer = mockk<Pattern>(relaxed = true)
        every { provider.takeScreenshot() } returns sourceWithCrop(outer)
        ScreenshotManager(area, provider, scale).use { manager ->
            manager.useSameSnapIn {
                assertSame(outer, manager.getScreenshot())
                assertNull(manager.useFreshSnapIn<Unit> { error("nested block ran") })
                assertSame(outer, manager.getScreenshot())
                verify(exactly = 0) { outer.close() }
                verify(exactly = 0) { provider.takeFreshScreenshot() }
            }
            assertFalse(manager.usePreviousSnap)
        }
        verify(exactly = 1) { outer.close() }
    }

    @Test
    fun failedFreshInspectionDoesNotFreezeItsImageIntoTheNextOrdinaryRead() {
        val before = mockk<Pattern>(relaxed = true)
        val afterward = mockk<Pattern>(relaxed = true)
        every { provider.takeFreshScreenshot() } returns sourceWithCrop(before)
        every { provider.takeScreenshot() } returns sourceWithCrop(afterward)
        ScreenshotManager(area, provider, scale).use { manager ->
            assertFailsWith<IllegalStateException> {
                manager.useFreshSnapIn<Unit> {
                    assertSame(before, manager.getScreenshot())
                    error("inspection rejected")
                }
            }
            assertFalse(manager.usePreviousSnap)
            assertSame(afterward, manager.getScreenshot())
            verify(exactly = 1) { before.close() }
        }
        verify(exactly = 1) { afterward.close() }
    }
}
