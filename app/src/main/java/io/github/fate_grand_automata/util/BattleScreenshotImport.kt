package io.github.fate_grand_automata.util

import android.content.Context
import android.graphics.BitmapFactory
import io.github.fate_grand_automata.imaging.DroidCvPattern
import io.github.fate_grand_automata.imaging.use
import io.github.fate_grand_automata.scripts.FgoGameAreaManager
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.locations.BattlePortraitLayout
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.lib_automata.Location
import io.github.lib_automata.Pattern
import io.github.lib_automata.RealScale
import io.github.lib_automata.Region
import io.github.lib_automata.Size
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.ByteArrayOutputStream

data class SelectedNpPortrait(val template: ByteArray, val preview: ByteArray)

internal object BattleScreenshotImport {
    const val MAX_INPUT_BYTES = 12 * 1024 * 1024

    /** Limit decoded allocation before either rasterization or rescaling. No persistent URI grant. */
    fun extract(context: Context, bytes: ByteArray, slot: FieldSlot): SelectedNpPortrait {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outMimeType in setOf("image/png", "image/jpeg"))
        val size = Size(bounds.outWidth, bounds.outHeight)
        require(size.width in 640..4096 && size.height in 360..2160 && size.width > size.height)
        require(size.width.toLong() * size.height <= 8_000_000)
        val game = FgoGameAreaManager(size) { Location() }
        val scale = RealScale(game)
        val factor = scale.screenToImage ?: 1.0
        val area = game.gameArea
        val layout = BattlePortraitLayout(Region(Location(), area.size * (1 / scale.scriptToScreen)))
        val target = size * factor
        val gameOrigin = (area * factor).location
        fun inImage(region: Region) = (region * scale.scriptToImage) + gameOrigin

        // Decode a bounded raster and use the same gray conversion, scaling, coordinates and
        // battle/slot anchors as live recognition. Reject unsupported insets/cropped captures.
        val decoded = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
        return decoded.use { bitmap ->
            require(bitmap.width == size.width && bitmap.height == size.height)
            Mat().use { rgba ->
                Utils.bitmapToMat(bitmap, rgba)
                Mat().use { alpha ->
                    Core.extractChannel(rgba, alpha, 3)
                    require(Core.minMaxLoc(alpha).minVal == 255.0)
                }
                val gray = Mat()
                try {
                    Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
                    DroidCvPattern(gray, ownsMat = false).resize(target).use { frame ->
                        fun anchor(region: Region, image: Images, similarity: Double) {
                            val path = if (context.assets.list("Jp")?.contains(image.path) == true) {
                                "Jp/${image.path}"
                            } else {
                                "En/${image.path}"
                            }
                            context.assets.open(path).use { stream ->
                                DroidCvPattern(stream, isColor = false).use { reference ->
                                    frame.crop(inImage(region)).use { candidate ->
                                        require(candidate.findBestMatch(reference, similarity) != null)
                                    }
                                }
                            }
                        }
                        anchor(layout.idle, Images.BattleScreen, 0.8)
                        anchor(layout.present(slot), Images.ServantExist, 0.70)
                        val template = frame.png(inImage(layout.portrait(slot)))
                        DroidCvPattern.npFormTemplate(template).use {}
                        SelectedNpPortrait(template, frame.png(inImage(layout.preview(slot))))
                    }
                } finally {
                    gray.release()
                }
            }
        }
    }

    private fun Pattern.png(region: Region): ByteArray {
        require(region in Region(0, 0, width, height))
        return crop(region).use { crop ->
            ByteArrayOutputStream().use { out ->
                crop.save(out)
                out.toByteArray()
            }
        }
    }
}
