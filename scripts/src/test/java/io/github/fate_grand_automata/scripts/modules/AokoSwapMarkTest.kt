package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.lib_automata.Match
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.lib_automata.Size
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals

class AokoSwapMarkTest {
    // Synthetic intensities, no game pixels. Exercise the production entry point including the
    // moving label anchor, uncertain/obscured evidence, bounds, and sign of the threshold.
    private fun classify(
        profile: Map<Int, Int>,
        anchor: Region? = Region(54, 12, 89, 26),
        card: CommandCard.Face = CommandCard.Face.E,
        belowRight: Int = 44,
        server: GameServer = GameServer.Jp.Original,
    ): AokoSwapMark {
        val api = mockk<IFgoAutomataApi>(relaxed = true)
        val buster = mockk<Pattern>(relaxed = true)
        val roi = mockk<Pattern>(relaxed = true)
        val source = Region(0, 0, 512, 200)
        every { api.prefs.gameServer } returns server
        every { api.prefs.platformPrefs.minSimilarity } returns 0.8
        every { api.images[Images.Buster] } returns buster
        every { buster.width } returns 89
        every { buster.height } returns 26
        every { api.locations.attack.typeRegion(card) } returns source
        every { with(api) { source.getPattern() } } returns roi
        every { roi.width } returns 256
        every { roi.height } returns 100
        every { roi.findBestMatch(buster, 0.88) } returns anchor?.let { Match(it, 0.96) }
        every { roi.crop(any()) } answers {
            val area = firstArg<Region>()
            val offset = area.x - requireNotNull(anchor).x
            val level = if (offset == 122 && area.y - anchor.y == 28) {
                belowRight
            } else {
                profile.getValue(offset)
            }
            val mean = mockk<Pattern>(relaxed = true)
            every { mean.threshold(any()) } answers {
                val white = level > firstArg<Double>() * 255
                mockk<Pattern>(relaxed = true).also { every { it.isWhite() } returns white }
            }
            mockk<Pattern>(relaxed = true).also { every { it.resize(Size(1, 1)) } returns mean }
        }
        val result = api.aokoSwapMark(card)
        if (server is GameServer.Jp) verify(exactly = 1) { roi.close() }
        return result
    }

    private val ring = mapOf(112 to 155, 123 to 145, 103 to 140, 97 to 125, 110 to 24, 101 to 169, 121 to 181)
    private val plain = mapOf(112 to 67, 123 to 40, 103 to 40, 97 to 70, 110 to 30, 130 to 20, 101 to 30, 121 to 35)

    @Test
    fun fringeIncludesLimitsButRequiresTheEntireExterior() {
        val edge = plain + mapOf(123 to 74, 122 to 70, 130 to 50)
        assertEquals(AokoSwapMark.CLEAR, classify(edge, Region(121, 12, 89, 26), belowRight = 70))
        assertEquals(AokoSwapMark.UNKNOWN, classify(edge, Region(122, 12, 89, 26), belowRight = 70))
    }

    @Test
    fun resampledRightEdgeRequiresDarkNeighborsAndExterior() {
        val fringe = plain + mapOf(123 to 71, 122 to 58, 130 to 38)
        for (card in CommandCard.Face.list) {
            assertEquals(AokoSwapMark.CLEAR, classify(fringe, card = card))
            assertEquals(AokoSwapMark.PRESENT, classify(ring, card = card))
        }
        assertEquals(AokoSwapMark.UNKNOWN, classify(fringe, belowRight = 71))
        for (fragment in listOf(122 to 71, 130 to 51, 123 to 75, 101 to 71, 121 to 71)) {
            assertEquals(AokoSwapMark.UNKNOWN, classify(fringe + fragment))
        }
    }

    @Test
    fun anchoredRingAndClearAreSeparate() {
        assertEquals(AokoSwapMark.PRESENT, classify(ring))
        assertEquals(AokoSwapMark.CLEAR, classify(plain, Region(36, 30, 89, 26)))
    }

    @Test
    fun partialOrOccludedRingIsUnknownNotClear() {
        assertEquals(AokoSwapMark.UNKNOWN, classify(ring + (103 to 34)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(ring + (110 to 100)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(plain + (123 to 80)))
    }

    @Test
    fun cardinalSpotsWithoutArcsOrDarkSpotsWithRingFragmentsAreAmbiguous() {
        for (arc in listOf(101, 121)) {
            assertEquals(AokoSwapMark.UNKNOWN, classify(ring + (arc to 108)))
            assertEquals(AokoSwapMark.UNKNOWN, classify(plain + (arc to 71)))
        }
        assertEquals(AokoSwapMark.UNKNOWN, classify(ring + mapOf(101 to 25, 121 to 30)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(plain + mapOf(101 to 165, 121 to 185)))
    }

    @Test
    fun rightSideBackgroundNeedsIndependentEvidenceToBeClear() {
        val background = plain + mapOf(123 to 96, 130 to 135)
        assertEquals(AokoSwapMark.CLEAR, classify(background))
        // A luminous point without outward continuation or a partially visible arc is ambiguous.
        assertEquals(AokoSwapMark.UNKNOWN, classify(background + (130 to 128)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(background + mapOf(123 to 108, 130 to 109)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(background + (101 to 71)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(background + (121 to 71)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(background + mapOf(101 to 150, 121 to 165)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(background + (123 to 109)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(background + (110 to 71)))
        // Original probes fit; the extra outside evidence is clipped by the ROI.
        assertEquals(AokoSwapMark.UNKNOWN, classify(background, Region(126, 10, 89, 26)))
    }

    @Test
    fun sameBackgroundBesideRealRingCannotTurnItIntoAnOrdinaryBuster() {
        val ringWithBackground = ring + mapOf(130 to 135, 101 to 169, 121 to 181)
        assertEquals(AokoSwapMark.PRESENT, classify(ringWithBackground))
        assertEquals(AokoSwapMark.UNKNOWN, classify(ringWithBackground + (123 to 96)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(ringWithBackground + (97 to 80)))
    }

    @Test
    fun missingAnchorClippedProbeOrUncalibratedServerIsUnknown() {
        assertEquals(AokoSwapMark.UNKNOWN, classify(ring, null))
        assertEquals(AokoSwapMark.UNKNOWN, classify(ring, Region(156, 0, 89, 26)))
        assertEquals(AokoSwapMark.UNKNOWN, classify(ring, server = GameServer.En.Original))
    }
}
