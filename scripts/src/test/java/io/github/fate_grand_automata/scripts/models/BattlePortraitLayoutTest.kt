package io.github.fate_grand_automata.scripts.models

import io.github.fate_grand_automata.scripts.FgoGameAreaManager
import io.github.fate_grand_automata.scripts.locations.BattlePortraitLayout
import io.github.lib_automata.Location
import io.github.lib_automata.RealScale
import io.github.lib_automata.Region
import io.github.lib_automata.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BattlePortraitLayoutTest {
    private fun regions(size: Size): List<Region> {
        val game = FgoGameAreaManager(size) { Location() }
        val scale = RealScale(game)
        val area = game.gameArea
        val layout = BattlePortraitLayout(Region(Location(), area.size * (1 / scale.scriptToScreen)))
        return FieldSlot.list.map { slot ->
            assertTrue(layout.portrait(slot) in layout.preview(slot))
            (layout.portrait(slot) * scale.scriptToImage) + (area * (scale.screenToImage ?: 1.0)).location
        }
    }

    @Test
    fun wideScreenshotUsesSameSlotsAndRoundingAsLiveRecognition() {
        assertEquals(listOf(226, 544, 861).map { Region(it, 433, 20, 40) }, regions(Size(1536, 709)))
    }

    @Test
    fun regularAndPillarboxedScreensKeepTheRuntimeOrigin() {
        assertEquals(Region(172, 433, 20, 40), regions(Size(1920, 1080)).first())
        assertEquals(Region(252, 433, 20, 40), regions(Size(1440, 720)).first())
    }
}
