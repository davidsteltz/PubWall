package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.unit.IntSize
import com.example.data.WallStroke
import com.example.viewmodel.CameraState
import kotlin.math.min

/**
 * Renders the currently visible region of the infinite wall into a compact Bitmap
 * suitable for multimodal Gemini Vision inspection (well under the 20 MB payload limit).
 */
object WallSnapshotRenderer {
    private const val SNAPSHOT_SIZE = 512
    private const val LIMESTONE_BG_ARGB = 0xFFF4EFE6.toInt()
    private const val GRID_COLOR_ARGB = 0xFFE5DDD0.toInt()

    fun renderViewportBitmap(
        strokes: List<WallStroke>,
        camera: CameraState,
        viewportSizePx: IntSize
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(SNAPSHOT_SIZE, SNAPSHOT_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(LIMESTONE_BG_ARGB)

        val safeW = if (viewportSizePx.width > 0) viewportSizePx.width.toFloat() else 1080f
        val safeH = if (viewportSizePx.height > 0) viewportSizePx.height.toFloat() else 1920f
        val worldW = safeW / camera.zoom
        val worldH = safeH / camera.zoom
        val minWorldX = camera.centerX - worldW * 0.5f
        val maxWorldX = camera.centerX + worldW * 0.5f
        val minWorldY = camera.centerY - worldH * 0.5f
        val maxWorldY = camera.centerY + worldH * 0.5f

        val scale = min(SNAPSHOT_SIZE / worldW, SNAPSHOT_SIZE / worldH)
        val offsetX = (SNAPSHOT_SIZE - worldW * scale) * 0.5f
        val offsetY = (SNAPSHOT_SIZE - worldH * scale) * 0.5f

        fun toSnapX(wx: Float): Float = offsetX + (wx - minWorldX) * scale
        fun toSnapY(wy: Float): Float = offsetY + (wy - minWorldY) * scale

        // Subtle studio grid reference
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GRID_COLOR_ARGB
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val step = 128f
        var g = step
        while (g < SNAPSHOT_SIZE) {
            canvas.drawLine(g, 0f, g, SNAPSHOT_SIZE.toFloat(), gridPaint)
            canvas.drawLine(0f, g, SNAPSHOT_SIZE.toFloat(), g, gridPaint)
            g += step
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (stroke in strokes) {
            if (stroke.maxX < minWorldX - 40f || stroke.minX > maxWorldX + 40f ||
                stroke.maxY < minWorldY - 40f || stroke.minY > maxWorldY + 40f
            ) {
                continue
            }
            val count = min(stroke.pointsX.size, stroke.pointsY.size)
            if (count < 2) continue

            val path = Path()
            path.moveTo(
                toSnapX(stroke.pointsX[0].toFloat()),
                toSnapY(stroke.pointsY[0].toFloat())
            )
            for (i in 1 until count) {
                path.lineTo(
                    toSnapX(stroke.pointsX[i].toFloat()),
                    toSnapY(stroke.pointsY[i].toFloat())
                )
            }

            strokePaint.color = stroke.colorArgb.toInt()
            strokePaint.alpha = (stroke.opacity.coerceIn(0.15, 1.0) * 255.0).toInt()
            strokePaint.strokeWidth = (stroke.strokeWidth.toFloat() * scale).coerceIn(1.5f, 22f)
            canvas.drawPath(path, strokePaint)
        }

        return bitmap
    }
}
