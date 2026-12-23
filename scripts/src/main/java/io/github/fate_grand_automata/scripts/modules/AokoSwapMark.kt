package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.lib_automata.Size

internal enum class AokoSwapMark { PRESENT, CLEAR, UNKNOWN }

/** Image-space cells relative to the existing 720p Buster text match, never to a hand slot or the screen. */
private enum class MarkCell(val area: Region, val darkLimit: Int = 70, val brightLimit: Int = 108) {
    TOP(Region(112, 8, 8, 6), 92),
    RIGHT(Region(123, 20, 5, 8)),
    BOTTOM(Region(103, 35, 9, 4)),
    LEFT(Region(97, 20, 5, 8), 92),
    CENTER(Region(110, 21, 6, 6)),
    UPPER_LEFT_ARC(Region(101, 13, 4, 4)),
    LOWER_RIGHT_ARC(Region(121, 30, 4, 4)),
    OUTSIDE_RIGHT(Region(130, 22, 5, 5), brightLimit = 128),
}

private enum class Tone { DARK, MID, BRIGHT }

private fun Pattern.brighterThan(level: Int): Boolean = threshold(level / 255.0).use { it.isWhite() }

/**
 * Reads only the frozen, grayscale card-type ROI already used by the parser. A high-confidence
 * Buster glyph anchors a compact bright circular rim around a dark center. No image extracted
 * from the game is stored. A right-side HUD edge is distinguished from a partial ring
 * by probing beyond the rim and at two other, non-overlapping points on its circumference.
 *
 * CLEAR by itself does not prove the other Buster will change. The planner must corroborate it
 * with exactly one marked Buster belonging to the same servant before selecting either.
 */
internal fun IFgoAutomataApi.aokoSwapMark(card: CommandCard.Face): AokoSwapMark {
    if (prefs.gameServer !is GameServer.Jp) return AokoSwapMark.UNKNOWN
    val buster = images[Images.Buster]
    if (buster.width != 89 || buster.height != 26) return AokoSwapMark.UNKNOWN

    return locations.attack.typeRegion(card).getPattern().use { roi ->
        val anchor = roi.findBestMatch(buster, maxOf(0.88, prefs.platformPrefs.minSimilarity))
            ?: return@use AokoSwapMark.UNKNOWN
        val bounds = Region(0, 0, roi.width, roi.height)
        fun tone(cell: MarkCell): Tone? {
            val area = cell.area + anchor.region.location
            if (area !in bounds) return null
            // INTER_AREA shrinking to one pixel gives the mean over the cell. Never store the frame.
            return roi.crop(area).use { patch ->
                patch.resize(Size(1, 1)).use { mean ->
                    when {
                        mean.brighterThan(cell.brightLimit) -> Tone.BRIGHT
                        mean.brighterThan(cell.darkLimit) -> Tone.MID
                        else -> Tone.DARK
                    }
                }
            }
        }

        if (tone(MarkCell.CENTER) != Tone.DARK) return@use AokoSwapMark.UNKNOWN
        val rim = listOf(MarkCell.TOP, MarkCell.RIGHT, MarkCell.BOTTOM, MarkCell.LEFT).map(::tone)
        // Four isolated bright points are not a ring; four dark points can hide an obscured one.
        val arcs = listOf(MarkCell.UPPER_LEFT_ARC, MarkCell.LOWER_RIGHT_ARC).map(::tone)
        when {
            rim.all { it == Tone.BRIGHT } && arcs.all { it == Tone.BRIGHT } -> AokoSwapMark.PRESENT

            rim.all { it == Tone.DARK } && arcs.all { it == Tone.DARK } -> AokoSwapMark.CLEAR

            // If only the right rim is intermediate, it may lie on the edge of a bright
            // background status icon. Require that the brightness continues *outside* the rim
            // (outside >128, right <=108), and that both diagonal arc segments are dark.
            // A clipped or mixed sample is not CLEAR.
            rim == listOf(Tone.DARK, Tone.MID, Tone.DARK, Tone.DARK) &&
                tone(MarkCell.OUTSIDE_RIGHT) == Tone.BRIGHT &&
                arcs.all { it == Tone.DARK } -> AokoSwapMark.CLEAR

            else -> AokoSwapMark.UNKNOWN
        }
    }
}
