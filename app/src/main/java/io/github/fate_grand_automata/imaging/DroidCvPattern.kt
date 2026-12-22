package io.github.fate_grand_automata.imaging

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import io.github.fate_grand_automata.scripts.models.CardSwapTemplatePng
import io.github.fate_grand_automata.scripts.models.NpFormTemplatePng
import io.github.lib_automata.Match
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.lib_automata.Size
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfDouble
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import timber.log.Timber
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.roundToInt
import org.opencv.core.Size as CvSize

class DroidCvPattern(
    private var mat: Mat = Mat(),
    private val ownsMat: Boolean = true,
    override var tag: String = "",
    private val templateMask: Mat? = null,
) : Pattern {
    companion object {
        private fun makeMat(stream: InputStream, isColor: Boolean): Mat {
            val byteArray = stream.readBytes()

            return MatOfByte(*byteArray).use {
                Imgcodecs.imdecode(
                    it,
                    if (isColor) Imgcodecs.IMREAD_COLOR else Imgcodecs.IMREAD_GRAYSCALE,
                )
            }
        }

        /** Reject incomplete, transparent or uninformative user-selected portrait crops. */
        fun npFormTemplate(bytes: ByteArray): DroidCvPattern {
            require(NpFormTemplatePng.isAllowed(bytes))
            val source = MatOfByte(*bytes).use { Imgcodecs.imdecode(it, Imgcodecs.IMREAD_UNCHANGED) }
            val gray = Mat()
            try {
                require(
                    !source.empty() && source.width() == 20 && source.height() == 40 && source.depth() == CvType.CV_8U,
                )
                when (source.channels()) {
                    1 -> source.copyTo(gray)

                    3 -> Imgproc.cvtColor(source, gray, Imgproc.COLOR_BGR2GRAY)

                    4 -> {
                        Mat().use { alpha ->
                            Core.extractChannel(source, alpha, 3)
                            require(Core.minMaxLoc(alpha).minVal == 255.0)
                        }
                        Imgproc.cvtColor(source, gray, Imgproc.COLOR_BGRA2GRAY)
                    }

                    else -> error("Unsupported portrait channels")
                }
                MatOfDouble().use { mean ->
                    MatOfDouble().use { deviation ->
                        Core.meanStdDev(gray, mean, deviation)
                        require(deviation.toArray().firstOrNull()?.let { it.isFinite() && it >= 5.0 } == true)
                    }
                }
                return DroidCvPattern(gray, tag = "LocalNpForm")
            } catch (error: Throwable) {
                gray.release()
                throw error
            } finally {
                source.release()
            }
        }

        /** A distinct file must also have a distinct grayscale image. */
        fun validateNpFormPair(before: DroidCvPattern, after: DroidCvPattern) {
            require(Core.norm(before.mat, after.mat, Core.NORM_L1) > 0.0)
        }

        /**
         * The mask uses only fully opaque pixels from a locally imported RGBA PNG.
         * Reject uniform/empty masks before correlation (undefined normalised scores).
         */
        fun maskedCardSwapTemplate(bytes: ByteArray, isColor: Boolean): DroidCvPattern {
            require(CardSwapTemplatePng.isAllowed(bytes))
            val rgba = MatOfByte(*bytes).use { Imgcodecs.imdecode(it, Imgcodecs.IMREAD_UNCHANGED) }
            val gray = Mat()
            val alpha = Mat()
            val mask = Mat()
            val result = Mat()
            try {
                require(!rgba.empty() && rgba.channels() == 4 && rgba.depth() == CvType.CV_8U)
                require(rgba.width() in 8..136 && rgba.height() in 8..120)
                Core.extractChannel(rgba, alpha, 3)
                Core.compare(alpha, Scalar(255.0), mask, Core.CMP_EQ)
                val opaqueCount = Core.countNonZero(mask)
                require(opaqueCount >= 16 && opaqueCount < rgba.width() * rgba.height())
                Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_BGRA2GRAY)
                MatOfDouble().use { mean ->
                    MatOfDouble().use { deviation ->
                        Core.meanStdDev(gray, mean, deviation, mask)
                        require(deviation.toArray().firstOrNull()?.let { it.isFinite() && it >= 5.0 } == true)
                    }
                }
                if (isColor) {
                    Imgproc.cvtColor(rgba, result, Imgproc.COLOR_BGRA2BGR)
                } else {
                    gray.copyTo(result)
                }
                return DroidCvPattern(result, tag = "LocalCardSwap", templateMask = mask)
            } catch (error: Throwable) {
                result.release()
                mask.release()
                throw error
            } finally {
                alpha.release()
                gray.release()
                rgba.release()
            }
        }
    }

    constructor(stream: InputStream, isColor: Boolean, tag: String = "") : this(makeMat(stream, isColor), tag = tag)

    override fun toString() = tag.ifBlank { super.toString() }

    override fun close() {
        if (ownsMat) {
            mat.release()
        }
        templateMask?.release()
    }

    /**
     * Shrinks with INTER_AREA, which the templates' similarity thresholds are tuned for. Enlarges
     * with INTER_CUBIC, since INTER_AREA enlarges blockily and that breaks OCR of upscaled text.
     */
    private fun resize(source: Mat, target: Mat, size: Size) {
        val isEnlarging = size.width > source.width()
        val interpolation = if (isEnlarging) Imgproc.INTER_CUBIC else Imgproc.INTER_AREA

        Imgproc.resize(
            source,
            target,
            CvSize(size.width.toDouble(), size.height.toDouble()),
            0.0,
            0.0,
            interpolation,
        )
    }

    override fun resize(size: Size): Pattern {
        check(templateMask == null)
        val resizedMat = Mat().apply { resize(mat, this, size) }

        return DroidCvPattern(resizedMat, tag = tag)
    }

    override fun resize(target: Pattern, size: Size) {
        check(templateMask == null && (target as? DroidCvPattern)?.templateMask == null)
        if (target is DroidCvPattern) {
            resize(mat, target.mat, size)
        }

        target.tag = tag
    }

    private fun match(template: Pattern): Mat? {
        check(templateMask == null)
        if (template is DroidCvPattern) {
            if (template.width <= width && template.height <= height) {
                val result = Mat()
                try {
                    val mask = template.templateMask
                    if (mask == null) {
                        Imgproc.matchTemplate(mat, template.mat, result, Imgproc.TM_CCOEFF_NORMED)
                    } else {
                        Imgproc.matchTemplate(mat, template.mat, result, Imgproc.TM_CCOEFF_NORMED, mask)
                        Mat().use { valid ->
                            Mat().use { invalid ->
                                // Reject NaN/Inf/out-of-range values, including degenerate source windows.
                                Core.inRange(result, Scalar(-1.0), Scalar(1.0), valid)
                                Core.bitwise_not(valid, invalid)
                                result.setTo(Scalar(-2.0), invalid)
                            }
                        }
                    }
                    return result
                } catch (error: Throwable) {
                    result.release()
                    throw error
                }
            } else {
                Timber.v("Skipped matching $template: Region out of bounds")
            }
        }
        return null
    }

    override fun findMatches(template: Pattern, similarity: Double) = sequence {
        val result = match(template)

        result?.use {
            while (true) {
                val minMaxLocResult = Core.minMaxLoc(it)
                val score = minMaxLocResult.maxVal

                if (score >= similarity) {
                    val loc = minMaxLocResult.maxLoc
                    val region = Region(
                        loc.x.roundToInt(),
                        loc.y.roundToInt(),
                        template.width,
                        template.height,
                    )

                    val match = Match(region, score)

                    Timber.d("Matched $template with a score of ${match.score}")
                    yield(match)

                    // Flood fill eliminates the problem of nearby points to a high similarity point also having high similarity
                    result.floodFill(loc, 0.3, 0.0)
                } else {
                    Timber.v("Stopped matching $template at score ($score) < similarity ($similarity)")
                    break
                }
            }
        }
    }

    // Reads only the best score, so the result Mat is released before returning
    // instead of staying open in a suspended findMatches sequence
    override fun findBestMatch(template: Pattern, similarity: Double): Match? = match(template)?.use {
        val minMaxLocResult = Core.minMaxLoc(it)
        val score = minMaxLocResult.maxVal

        if (score >= similarity) {
            val loc = minMaxLocResult.maxLoc
            Match(
                Region(
                    loc.x.roundToInt(),
                    loc.y.roundToInt(),
                    template.width,
                    template.height,
                ),
                score,
            ).also { match -> Timber.d("Matched $template with a score of ${match.score}") }
        } else {
            null
        }
    }

    override val width get() = mat.width()
    override val height get() = mat.height()

    override fun crop(region: Region): Pattern {
        check(templateMask == null)
        val clippedRegion = Region(0, 0, width, height)
            .clip(region)

        val rect = Rect(clippedRegion.x, clippedRegion.y, clippedRegion.width, clippedRegion.height)

        return DroidCvPattern(Mat(mat, rect), tag = tag)
    }

    fun asBitmap(): Bitmap {
        val bmp = createBitmap(width, height)

        Mat().use {
            val conversion = if (mat.type() == CvType.CV_8UC1) {
                Imgproc.COLOR_GRAY2RGB
            } else {
                Imgproc.COLOR_BGR2RGBA
            }

            Imgproc.cvtColor(mat, it, conversion)
            org.opencv.android.Utils.matToBitmap(it, bmp)
        }

        return bmp
    }

    override fun save(stream: OutputStream) {
        asBitmap().use { bmp ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
    }

    override fun copy(): DroidCvPattern {
        check(templateMask == null)
        return DroidCvPattern(mat.clone(), tag = tag)
    }

    override fun threshold(value: Double): Pattern {
        check(templateMask == null)
        val result = Mat()

        Imgproc.threshold(mat, result, value * 255, 255.0, Imgproc.THRESH_BINARY)

        return DroidCvPattern(result, tag = "$tag[threshold=$value]")
    }

    override fun isWhite(): Boolean {
        val minMaxLocResult = Core.minMaxLoc(mat)
        // 0 = black, 255 = white
        return minMaxLocResult.minVal >= 200
    }

    override fun isBlack(): Boolean {
        val minMaxLocResult = Core.minMaxLoc(mat)
        // 0 = black, 255 = white
        return minMaxLocResult.maxVal <= 55
    }

    override fun floodFill(x: Double, y: Double, maxDiff: Double, newValue: Double): Pattern {
        val point = Point(x, y)
        this.mat.floodFill(point, maxDiff, newValue)
        return this
    }

    /**
     * Fills in outlined text. Only use this on binary images produced by [threshold].
     */
    override fun fillText(): Pattern {
        val mask = Mat.zeros(org.opencv.core.Size(width + 2.0, height + 2.0), mat.type())

        for (point in getPointInHoles(this.mat)) {
            mat.floodFillMask(point, 255.0, mask)
        }

        Core.bitwise_not(mask, mask)
        return DroidCvPattern(mask)
    }

    /**
     * Flood fills the mat.
     */
    private fun Mat.floodFill(startingPoint: Point, maxDiff: Double, newValue: Double) {
        Mat().use { mask ->
            Imgproc.floodFill(
                this,
                mask,
                startingPoint,
                Scalar(newValue),
                Rect(),
                Scalar(maxDiff),
                Scalar(maxDiff),
                Imgproc.FLOODFILL_FIXED_RANGE,
            )
        }
    }

    /**
     * Flood fills the mask instead of the mat.
     */
    private fun Mat.floodFillMask(startingPoint: Point, newValue: Double, mask: Mat) {
        Imgproc.floodFill(
            this,
            mask,
            startingPoint,
            Scalar(newValue),
            Rect(),
            Scalar(0.0),
            Scalar(0.0),
            4 + (newValue.toInt() shl 8) + Imgproc.FLOODFILL_MASK_ONLY,
        )
    }

    /**
     * Identifies the point in the hole with the lowest y value.
     */
    private fun findTopHolePoint(holePoints: MatOfPoint): Point {
        var topPoint = Point(0.0, Double.MAX_VALUE)
        for (point in holePoints.toList()) {
            if (point.y < topPoint.y) {
                topPoint = point
            }
        }
        return Point(topPoint.x, topPoint.y + 1.0)
    }

    /**
     * Finds holes in outlined text and returns a list of [Point]s to be used as starting point for [floodFill].
     */
    private fun getPointInHoles(img: Mat): List<Point> {
        val contours = mutableListOf<MatOfPoint>()
        val hierarchy = Mat()
        try {
            Mat().use { work ->
                Core.bitwise_not(img, work)
                Imgproc.findContours(work, contours, hierarchy, Imgproc.RETR_TREE, Imgproc.CHAIN_APPROX_SIMPLE)
            }
            val holePoints = mutableListOf<Point>()
            contours.forEachIndexed { index, matOfPoint ->
                val parent = hierarchy[0, index][3].toInt()
                // top level holes have a parent but no grandparent...
                if ((parent >= 0) && (hierarchy[0, parent][3] < 0)) {
                    holePoints.add(findTopHolePoint(matOfPoint))
                }
            }
            return holePoints
        } finally {
            hierarchy.release()
            contours.forEach { it.release() }
        }
    }
}
