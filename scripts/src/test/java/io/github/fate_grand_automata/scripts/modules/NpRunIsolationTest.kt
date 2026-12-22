package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.lib_automata.Pattern
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NpRunIsolationTest {
    @Test
    fun aMarkedQuestReleasesBaseAndAlternatePortraitsBeforeNextRun() {
        val api = mockk<IFgoAutomataApi>(relaxed = true)
        val tracker = ServantTracker(api, mockk(), AutoSkillCommand.parse("4^1,&1qab"))
        val original = mockk<Pattern>(relaxed = true)
        val alternate = mockk<Pattern>(relaxed = true)
        tracker.checkImages[TeamSlot.A] = ServantTracker.TeamSlotData(mutableListOf(original, alternate), emptyList())
        tracker.nextRun()
        tracker.close()
        assertTrue(tracker.checkImages.isEmpty())
        verify(exactly = 1) { original.close() }
        verify(exactly = 1) { alternate.close() }
    }

    @Test
    fun ordinaryConfigurationStillUsesUpstreamCrossRunPortraitCache() {
        val api = mockk<IFgoAutomataApi>(relaxed = true)
        val tracker = ServantTracker(api, mockk(), AutoSkillCommand.parse("4"))
        val original = mockk<Pattern>(relaxed = true)
        tracker.checkImages[TeamSlot.A] = ServantTracker.TeamSlotData(mutableListOf(original), emptyList())
        tracker.nextRun()
        assertEquals(listOf(original), tracker.checkImages.getValue(TeamSlot.A).checkImage.toList())
        verify(exactly = 0) { original.close() }
        tracker.close()
        verify(exactly = 1) { original.close() }
    }
}
