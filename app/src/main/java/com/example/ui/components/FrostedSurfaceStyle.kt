package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Rect
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CharcoalPanelElevated
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaPrimary
import kotlin.math.max
import kotlin.math.min

/**
 * Controls whether translucent HUD surfaces and canvas drafting guides/stencils
 * render with frosted acrylic blur and specular sheen (mirrors Web `frostedOverlays`).
 */
val LocalFrostedOverlaysEnabled = staticCompositionLocalOf { true }

/**
 * Shared frosted-acrylic surface colors and specular rim borders for Android HUD parity with Web.
 */
object FrostedSurfaceStyle {

    fun lightContainer(frosted: Boolean): Color =
        LimestonePaperLight.copy(alpha = if (frosted) 0.84f else 0.98f)

    fun darkContainer(frosted: Boolean): Color =
        CharcoalPanel.copy(alpha = if (frosted) 0.86f else 0.98f)

    fun terracottaContainer(frosted: Boolean): Color =
        TerracottaPrimary.copy(alpha = if (frosted) 0.88f else 0.98f)

    fun sageContainer(frosted: Boolean): Color =
        SageSync.copy(alpha = if (frosted) 0.88f else 0.98f)

    fun lightBorder(frosted: Boolean): BorderStroke = if (frosted) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.72f),
                    0.5f to LimestoneBorder.copy(alpha = 0.78f),
                    1.0f to LimestoneBorder.copy(alpha = 0.92f)
                )
            )
        )
    } else {
        BorderStroke(1.dp, LimestoneBorder)
    }

    fun darkBorder(frosted: Boolean): BorderStroke = if (frosted) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.22f),
                    0.45f to Color.White.copy(alpha = 0.09f),
                    1.0f to CharcoalPanelElevated.copy(alpha = 0.95f)
                )
            )
        )
    } else {
        BorderStroke(1.dp, CharcoalPanelElevated)
    }
}

/**
 * Lightweight offscreen frosted-backdrop generator for canvas drafting guides and stencils.
 * Downscales the cached wall snapshot to ~1/6th resolution and applies a fast 2-pass separable
 * box blur in preallocated buffers (0ms per frame while dragging a ruler/protractor/stencil since
 * it only refreshes when the underlying wall snapshot changes).
 */
class FrostedBackdropCache {
    private var smallBitmap: Bitmap? = null
    private var smallCanvas: AndroidCanvas? = null
    private var imageBitmap: ImageBitmap? = null
    private var pixelsA: IntArray = IntArray(0)
    private var pixelsB: IntArray = IntArray(0)
    private val downsamplePaint = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG or AndroidPaint.ANTI_ALIAS_FLAG)
    private val srcRect = Rect()
    private val dstRect = Rect()

    private var cachedSourceRef: ImageBitmap? = null
    private var cachedVersion: Int = -1
    private var cachedFastMode: Boolean = false

    val bitmap: ImageBitmap? get() = imageBitmap

    fun updateIfNeeded(source: ImageBitmap?, sourceVersion: Int, fastMode: Boolean): ImageBitmap? {
        if (source == null || source.width <= 2 || source.height <= 2) return null
        if (cachedSourceRef === source && cachedVersion == sourceVersion && cachedFastMode == fastMode && imageBitmap != null) {
            return imageBitmap
        }
        val scaleDiv = if (fastMode) 8 else 6
        val dw = max(4, min(320, source.width / scaleDiv))
        val dh = max(4, min(320, source.height / scaleDiv))

        val bmp = ensureSmallBitmap(dw, dh) ?: return null
        val canvas = smallCanvas ?: AndroidCanvas(bmp).also { smallCanvas = it }
        val androidSrc = try {
            source.asAndroidBitmap()
        } catch (_: Throwable) {
            return null
        }

        srcRect.set(0, 0, androidSrc.width, androidSrc.height)
        dstRect.set(0, 0, dw, dh)
        canvas.drawBitmap(androidSrc, srcRect, dstRect, downsamplePaint)

        // When resting (not fastMode), run 2 fast separable box-blur passes (radius 2) for silky Gaussian frost
        if (!fastMode) {
            val count = dw * dh
            if (pixelsA.size < count) {
                pixelsA = IntArray(count)
                pixelsB = IntArray(count)
            }
            bmp.getPixels(pixelsA, 0, dw, 0, 0, dw, dh)
            boxBlurPass(pixelsA, pixelsB, dw, dh, radius = 2)
            boxBlurPass(pixelsB, pixelsA, dw, dh, radius = 2)
            bmp.setPixels(pixelsA, 0, dw, 0, 0, dw, dh)
        }

        cachedSourceRef = source
        cachedVersion = sourceVersion
        cachedFastMode = fastMode
        imageBitmap = bmp.asImageBitmap()
        return imageBitmap
    }

    private fun ensureSmallBitmap(w: Int, h: Int): Bitmap? {
        val current = smallBitmap
        if (current != null && current.width == w && current.height == h && !current.isRecycled) {
            return current
        }
        smallBitmap = null
        smallCanvas = null
        imageBitmap = null
        return try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                smallBitmap = it
                smallCanvas = AndroidCanvas(it)
            }
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun clear() {
        smallBitmap = null
        smallCanvas = null
        imageBitmap = null
        pixelsA = IntArray(0)
        pixelsB = IntArray(0)
        cachedSourceRef = null
        cachedVersion = -1
    }

    companion object {
        /**
         * Pure-Kotlin 2-pass separable box blur (horizontal then vertical) over ARGB_8888 pixels.
         * O(W * H) with sliding window sums so blur cost is independent of radius.
         */
        internal fun boxBlurPass(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
            val window = radius * 2 + 1
            // Horizontal pass: src -> dst
            for (y in 0 until h) {
                val rowOff = y * w
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (kx in -radius..radius) {
                    val cx = kx.coerceIn(0, w - 1)
                    val p = src[rowOff + cx]
                    sumR += (p ushr 16) and 0xFF
                    sumG += (p ushr 8) and 0xFF
                    sumB += p and 0xFF
                }
                for (x in 0 until w) {
                    dst[rowOff + x] = (0xFF shl 24) or
                        ((sumR / window) shl 16) or
                        ((sumG / window) shl 8) or
                        (sumB / window)
                    val outX = (x - radius).coerceIn(0, w - 1)
                    val inX = (x + radius + 1).coerceIn(0, w - 1)
                    val pOut = src[rowOff + outX]
                    val pIn = src[rowOff + inX]
                    sumR += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                    sumG += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                    sumB += (pIn and 0xFF) - (pOut and 0xFF)
                }
            }
            // Vertical pass: dst -> src, then copy back into dst? Avoid extra copy by writing dst->src
            // Wait: caller passes (src, dst) expecting result in dst. Use src as intermediate for vertical pass!
            // Re-run vertical pass reading dst and writing into src, then swap/copy into dst:
            for (x in 0 until w) {
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (ky in -radius..radius) {
                    val cy = ky.coerceIn(0, h - 1)
                    val p = dst[cy * w + x]
                    sumR += (p ushr 16) and 0xFF
                    sumG += (p ushr 8) and 0xFF
                    sumB += p and 0xFF
                }
                for (y in 0 until h) {
                    src[y * w + x] = (0xFF shl 24) or
                        ((sumR / window) shl 16) or
                        ((sumG / window) shl 8) or
                        (sumB / window)
                    val outY = (y - radius).coerceIn(0, h - 1)
                    val inY = (y + radius + 1).coerceIn(0, h - 1)
                    val pOut = dst[outY * w + x]
                    val pIn = dst[inY * w + x]
                    sumR += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                    sumG += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                    sumB += (pIn and 0xFF) - (pOut and 0xFF)
                }
            }
            System.arraycopy(src, 0, dst, 0, w * h)
        }
    }
}
