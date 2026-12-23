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
private enum class MarkCell(val area: Region) {
    TOP(Region(112, 8, 8, 6)),
    RIGHT(Region(123, 20, 5, 8)),
    BOTTOM(Region(103, 35, 9, 4)),
    LEFT(Region(97, 20, 5, 8)),
    CENTER(Region(110, 21, 6, 6)),
}

private enum class Tone { DARK, MID, BRIGHT }

private fun Pattern.brighterThan(level: Int): Boolean = threshold(level / 255.0).use { it.isWhite() }

/**
 * Reads only the frozen, grayscale card-type ROI already used by the parser. A high-confidence
 * Buster glyph anchors a compact bright circular rim around a dark center. No image extracted
 * from the game is stored. Mixed rim evidence is ambiguous, not a missing marker.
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
        val tones = mutableMapOf<MarkCell, Tone>()
        for (cell in MarkCell.entries) {
            val area = cell.area + anchor.region.location
            if (area !in bounds) return@use AokoSwapMark.UNKNOWN
            val darkLimit = if (cell == MarkCell.TOP || cell == MarkCell.LEFT) 92 else 70
            // INTER_AREA shrinking to one pixel gives the mean over the cell. Never store the frame.
            tones[cell] = roi.crop(area).use { patch ->
                patch.resize(Size(1, 1)).use { mean ->
                    when {
                        mean.brighterThan(108) -> Tone.BRIGHT
                        mean.brighterThan(darkLimit) -> Tone.MID
                        else -> Tone.DARK
                    }
                }
            }
        }

        val rim = listOf(MarkCell.TOP, MarkCell.RIGHT, MarkCell.BOTTOM, MarkCell.LEFT)
        when {
            tones[MarkCell.CENTER] != Tone.DARK -> AokoSwapMark.UNKNOWN
            rim.all { tones[it] == Tone.BRIGHT } -> AokoSwapMark.PRESENT
            rim.all { tones[it] == Tone.DARK } -> AokoSwapMark.CLEAR
            else -> AokoSwapMark.UNKNOWN
        }
    }
}
