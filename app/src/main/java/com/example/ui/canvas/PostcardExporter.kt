package com.example.ui.canvas

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.unit.IntSize
import androidx.core.content.FileProvider
import com.example.data.StrokeBlendMode
import com.example.data.StudioSurfaceTone
import com.example.data.WallSectorMath
import com.example.data.WallStroke
import com.example.viewmodel.CameraState
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object PostcardExporter {

    private const val WEB_WALL_BASE_URL = "https://pubwall.art/"

    fun buildSpotLink(camera: CameraState): String {
        val x = camera.centerX.toInt()
        val y = camera.centerY.toInt()
        val z = String.format(Locale.US, "%.2f", camera.zoom)
        return "$WEB_WALL_BASE_URL?x=$x&y=$y&z=$z"
    }

    fun copyAndShareSpotLink(context: Context, camera: CameraState) {
        val url = buildSpotLink(camera)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("PubWall Spot Link", url))

        val sx = WallSectorMath.sectorCoord(camera.centerX)
        val sy = WallSectorMath.sectorCoord(camera.centerY)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "PubWall · Sector ($sx, $sy)")
            putExtra(Intent.EXTRA_TEXT, "Come look at this spot on PubWall (Sector $sx, $sy):\n$url")
        }
        val chooser = Intent.createChooser(shareIntent, "Share PubWall Spot").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: Exception) {
            // Link is already copied to clipboard
        }
    }

    fun shareViewportPostcard(
        context: Context,
        strokes: List<WallStroke>,
        camera: CameraState,
        viewportSizePx: IntSize,
        surfaceTone: StudioSurfaceTone = StudioSurfaceTone.LIMESTONE,
        studioTitle: String? = null
    ): Boolean {
        return try {
            val bitmap = renderPostcardBitmap(strokes, camera, viewportSizePx, surfaceTone, studioTitle)
            val dir = File(context.cacheDir, "postcards").apply { mkdirs() }
            val prefix = if (studioTitle.isNullOrBlank()) "pubwall_postcard" else "pubwall_studio"
            val outFile = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 96, stream)
            }
            bitmap.recycle()

            // Clean up older temporary postcard files
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach {
                runCatching { it.delete() }
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val sx = WallSectorMath.sectorCoord(camera.centerX)
            val sy = WallSectorMath.sectorCoord(camera.centerY)
            val shareText = if (studioTitle.isNullOrBlank()) {
                "Postcard from PubWall · Sector ($sx, $sy) · ${buildSpotLink(camera)}"
            } else {
                "Artwork exported from $studioTitle · PubWall Private Studio"
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooserTitle = if (studioTitle.isNullOrBlank()) "Share PubWall Postcard" else "Export Studio Artwork"
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun renderPostcardBitmap(
        strokes: List<WallStroke>,
        camera: CameraState,
        viewportSizePx: IntSize,
        surfaceTone: StudioSurfaceTone = StudioSurfaceTone.LIMESTONE,
        studioTitle: String? = null
    ): Bitmap {
        val cardW = 1600
        val cardH = 1200
        val pad = 52f
        val footerH = 112f
        val artLeft = pad
        val artTop = pad
        val artW = cardW - pad * 2f
        val artH = cardH - pad - footerH

        val bitmap = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Outer museum mat
        canvas.drawColor(Color.parseColor("#FBF8F2"))

        // Subtle card inner frame shadow
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#DDD4C3")
            strokeWidth = 3f
        }
        val artRect = RectF(artLeft, artTop, artLeft + artW, artTop + artH)

        canvas.save()
        canvas.clipRect(artRect)
        canvas.translate(artLeft, artTop)

        // Studio wall surface radial gradient
        val (gradCenter, gradEdge) = when (surfaceTone) {
            StudioSurfaceTone.LIMESTONE -> Color.parseColor("#FBF8F2") to Color.parseColor("#F2ECE1")
            StudioSurfaceTone.PAPER -> Color.parseColor("#FFFDF8") to Color.parseColor("#F6F1E6")
            StudioSurfaceTone.SLATE -> Color.parseColor("#262A30") to Color.parseColor("#1A1D21")
            StudioSurfaceTone.BLUEPRINT -> Color.parseColor("#213C59") to Color.parseColor("#16293E")
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                artW * 0.5f,
                artH * 0.35f,
                max(artW, artH) * 0.9f,
                gradCenter,
                gradEdge,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, artW, artH, bgPaint)

        // Match visible world span to user's viewport aspect so postcard frames what they see
        val safeVpW = if (viewportSizePx.width > 0) viewportSizePx.width.toFloat() else 1080f
        val safeVpH = if (viewportSizePx.height > 0) viewportSizePx.height.toFloat() else 1920f
        val worldSpanW = safeVpW / camera.zoom
        val worldSpanH = safeVpH / camera.zoom
        val scale = max(artW / worldSpanW, artH / worldSpanH)
        val halfW = artW * 0.5f
        val halfH = artH * 0.5f

        val worldLeft = camera.centerX - halfW / scale
        val worldRight = camera.centerX + halfW / scale
        val worldTop = camera.centerY - halfH / scale
        val worldBottom = camera.centerY + halfH / scale

        // Draw visible strokes on clean limestone surface (no grid on postcards)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        for (s in strokes) {
            if (s.maxX < worldLeft - 40f || s.minX > worldRight + 40f ||
                s.maxY < worldTop - 40f || s.minY > worldBottom + 40f
            ) continue
            val count = min(s.pointsX.size, s.pointsY.size)
            if (count < 2) continue

            val baseColor = s.colorArgb.toInt()
            val sw = max(1.6f, s.strokeWidth.toFloat() * scale)
            val toolId = s.toolId
            paint.color = baseColor
            val effectiveOpacity = s.opacity.toFloat().coerceIn(0.1f, 1.0f)
            paint.alpha = (effectiveOpacity * 255f).toInt().coerceIn(26, 255)
            paint.xfermode = when (s.strokeBlendMode) {
                StrokeBlendMode.NORMAL -> null
                StrokeBlendMode.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                StrokeBlendMode.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                StrokeBlendMode.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            }
            paint.strokeCap = if (toolId == "felt_marker") Paint.Cap.SQUARE else Paint.Cap.ROUND

            if (toolId == "sumi_brush") {
                for (i in 0 until count - 1) {
                    val x0 = (s.pointsX[i].toFloat() - camera.centerX) * scale + halfW
                    val y0 = (s.pointsY[i].toFloat() - camera.centerY) * scale + halfH
                    val x1 = (s.pointsX[i + 1].toFloat() - camera.centerX) * scale + halfW
                    val y1 = (s.pointsY[i + 1].toFloat() - camera.centerY) * scale + halfH
                    val dist = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
                    val t = i.toFloat() / max(1, count - 1)
                    val taper = sin(min(1f, t * 4f) * PI * 0.5).toFloat() *
                        sin(min(1f, (1f - t) * 4f) * PI * 0.5).toFloat()
                    val speed = max(0.35f, 1.15f - dist / (sw * 3.5f + 14f))
                    paint.strokeWidth = max(1.4f, sw * speed * (0.35f + 0.75f * taper))
                    canvas.drawLine(x0, y0, x1, y1, paint)
                }
            } else {
                val path = Path()
                path.moveTo(
                    (s.pointsX[0].toFloat() - camera.centerX) * scale + halfW,
                    (s.pointsY[0].toFloat() - camera.centerY) * scale + halfH
                )
                for (i in 1 until count) {
                    path.lineTo(
                        (s.pointsX[i].toFloat() - camera.centerX) * scale + halfW,
                        (s.pointsY[i].toFloat() - camera.centerY) * scale + halfH
                    )
                }
                paint.strokeWidth = sw
                canvas.drawPath(path, paint)
            }
        }

        canvas.restore()
        canvas.drawRect(artRect, borderPaint)

        // Bottom gallery placard typography
        val sx = WallSectorMath.sectorCoord(camera.centerX)
        val sy = WallSectorMath.sectorCoord(camera.centerY)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#231D19")
            textSize = 34f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B6056")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C98E34")
        }

        val baselineY = artTop + artH + 68f
        val placardTitle = if (studioTitle.isNullOrBlank()) "PubWall" else studioTitle.take(36)
        val placardSub = if (studioTitle.isNullOrBlank()) "·  pubwall.art" else "·  PubWall Studio"
        canvas.drawCircle(artLeft + 10f, baselineY - 11f, 7f, accentPaint)
        canvas.drawText(placardTitle, artLeft + 30f, baselineY, titlePaint)
        val titleW = titlePaint.measureText(placardTitle)
        val domainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8C7F72")
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(placardSub, artLeft + 30f + titleW + 14f, baselineY - 2f, domainPaint)

        val dateLabel = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date())
        val rightText = "Sector ($sx, $sy)  ·  X ${camera.centerX.toInt()}, Y ${camera.centerY.toInt()}  ·  $dateLabel"
        val rightW = metaPaint.measureText(rightText)
        canvas.drawText(rightText, artLeft + artW - rightW, baselineY - 2f, metaPaint)

        return bitmap
    }
}
