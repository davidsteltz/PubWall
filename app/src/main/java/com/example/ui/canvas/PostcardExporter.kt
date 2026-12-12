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
import kotlin.math.pow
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
            try {
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 96, stream)
                }
            } finally {
                bitmap.recycle()
            }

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
        } catch (_: Throwable) {
            false
        }
    }

    private fun pressureWidthScale(p: Float): Float {
        val clamped = p.coerceIn(0.05f, 1f)
        return 0.30f + 1.05f * clamped.pow(0.85f)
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
        val outerPad = 54f
        val bevelPad = 14f
        val pad = outerPad + bevelPad
        val footerH = 132f
        val artLeft = pad
        val artTop = pad
        val artW = cardW - pad * 2f
        val artH = cardH - pad - footerH

        val bitmap = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        try {
        val canvas = Canvas(bitmap)

        // Archival double-bevel museum mat
        val matPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, cardW.toFloat(), cardH.toFloat(),
                Color.parseColor("#FAF6EE"),
                Color.parseColor("#F2EAE0"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, cardW.toFloat(), cardH.toFloat(), matPaint)

        // Outer archival framing rule
        val outerRulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(56, 110, 96, 82)
            strokeWidth = 2f
        }
        canvas.drawRect(20f, 20f, cardW - 20f, cardH - 20f, outerRulePaint)

        // Recessed inner mat bevel step (45-degree museum mat cut)
        val bevelRect = RectF(outerPad, outerPad, cardW - outerPad, outerPad + artH + bevelPad * 2f)
        val bevelFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#EFE7DA")
        }
        canvas.drawRect(bevelRect, bevelFillPaint)
        val bevelHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(216, 255, 253, 248)
            strokeWidth = 2f
        }
        canvas.drawRect(
            bevelRect.left + 1f,
            bevelRect.top + 1f,
            bevelRect.right - 1f,
            bevelRect.bottom - 1f,
            bevelHighlightPaint
        )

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

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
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
            val hasPressure = s.pointsP.size == count
            val effectiveOpacity = s.opacity.toFloat().coerceIn(0.1f, 1.0f)
            val xfer = when (s.strokeBlendMode) {
                StrokeBlendMode.NORMAL -> null
                StrokeBlendMode.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                StrokeBlendMode.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                StrokeBlendMode.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            }
            paint.xfermode = xfer
            fillPaint.xfermode = xfer
            paint.strokeCap = if (toolId == "felt_marker") Paint.Cap.SQUARE else Paint.Cap.ROUND

            val sxArr = FloatArray(count) { i -> (s.pointsX[i].toFloat() - camera.centerX) * scale + halfW }
            val syArr = FloatArray(count) { i -> (s.pointsY[i].toFloat() - camera.centerY) * scale + halfH }
            val spArr = if (hasPressure) FloatArray(count) { i -> s.pointsP[i].toFloat().coerceIn(0.05f, 1f) } else null

            fun drawPass(dx: Float, dy: Float, widthMul: Float, alphaMul: Float, colorOverride: Int? = null) {
                paint.color = colorOverride ?: baseColor
                if (spArr != null) {
                    for (i in 0 until count - 1) {
                        val avgP = (spArr[i] + spArr[i + 1]) * 0.5f
                        paint.alpha = (effectiveOpacity * alphaMul * (0.68f + 0.32f * avgP) * 255f).toInt().coerceIn(14, 255)
                        paint.strokeWidth = max(1.1f, sw * widthMul * pressureWidthScale(avgP))
                        canvas.drawLine(sxArr[i] + dx, syArr[i] + dy, sxArr[i + 1] + dx, syArr[i + 1] + dy, paint)
                    }
                } else {
                    paint.alpha = (effectiveOpacity * alphaMul * 255f).toInt().coerceIn(16, 255)
                    paint.strokeWidth = max(1.1f, sw * widthMul)
                    val path = Path()
                    path.moveTo(sxArr[0] + dx, syArr[0] + dy)
                    for (i in 1 until count) {
                        path.lineTo(sxArr[i] + dx, syArr[i] + dy)
                    }
                    canvas.drawPath(path, paint)
                }
            }

            when (toolId) {
                "spray_fine", "spray_mist", "spray_fat" -> {
                    val haloSpread = when (toolId) {
                        "spray_mist" -> 1.65f
                        "spray_fat" -> 1.48f
                        else -> 1.15f
                    }
                    val coreAlpha = if (toolId == "spray_mist") 0.14f else 0.24f
                    val radius = max(4f, sw * 0.55f)
                    val step = max(1, count / 110)
                    for (i in 0 until count step step) {
                        val pm = if (spArr != null) 0.5f + 0.7f * spArr[i] else 1f
                        val rOuter = radius * haloSpread * pm
                        val rInner = radius * 0.56f * pm
                        fillPaint.color = baseColor
                        fillPaint.alpha = (effectiveOpacity * coreAlpha * 0.35f * 255f).toInt().coerceIn(8, 120)
                        canvas.drawCircle(sxArr[i], syArr[i], rOuter, fillPaint)
                        fillPaint.alpha = (effectiveOpacity * coreAlpha * 0.72f * 255f).toInt().coerceIn(12, 180)
                        canvas.drawCircle(sxArr[i], syArr[i], rInner, fillPaint)
                    }
                }
                "stone_scratch" -> {
                    val bevel = max(1.2f, sw * 0.38f)
                    drawPass(bevel, bevel, 0.86f, 0.76f, Color.parseColor("#FFFDF8"))
                    drawPass(0f, 0f, 0.78f, 0.94f)
                }
                "graphite_pencil" -> {
                    drawPass(0f, 0f, 0.94f, 0.56f)
                    drawPass(-sw * 0.20f, sw * 0.14f, 0.52f, 0.36f)
                    drawPass(sw * 0.18f, -sw * 0.16f, 0.48f, 0.34f)
                }
                "vine_charcoal" -> {
                    drawPass(0f, 0f, 1.38f, 0.24f)
                    drawPass(0f, 0f, 1.02f, 0.58f)
                    drawPass(sw * 0.14f, -sw * 0.12f, 0.62f, 0.44f)
                }
                "sumi_brush" -> {
                    paint.color = baseColor
                    for (i in 0 until count - 1) {
                        val x0 = sxArr[i]
                        val y0 = syArr[i]
                        val x1 = sxArr[i + 1]
                        val y1 = syArr[i + 1]
                        val dist = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
                        val t = i.toFloat() / max(1, count - 1)
                        val taper = sin(min(1f, t * 4f) * PI * 0.5).toFloat() *
                            sin(min(1f, (1f - t) * 4f) * PI * 0.5).toFloat()
                        val speed = max(0.35f, 1.15f - dist / (sw * 3.5f + 14f))
                        if (spArr != null) {
                            val avgP = (spArr[i] + spArr[i + 1]) * 0.5f
                            val blended = pressureWidthScale(avgP) * 0.72f + (speed * (0.45f + 0.55f * taper)) * 0.28f
                            paint.alpha = (effectiveOpacity * (0.76f + 0.24f * avgP) * 255f).toInt().coerceIn(22, 255)
                            paint.strokeWidth = max(1.2f, sw * blended)
                        } else {
                            paint.alpha = (effectiveOpacity * 255f).toInt().coerceIn(26, 255)
                            paint.strokeWidth = max(1.4f, sw * speed * (0.35f + 0.75f * taper))
                        }
                        canvas.drawLine(x0, y0, x1, y1, paint)
                    }
                }
                "gouache_paint" -> {
                    drawPass(0f, 0f, 1.0f, 1.0f)
                    drawPass(-sw * 0.15f, -sw * 0.15f, 0.28f, 0.24f, Color.WHITE)
                }
                "technical_pen" -> {
                    drawPass(0f, 0f, 1.0f, 1.0f)
                    drawPass(0f, 0f, 0.48f, 0.45f)
                }
                "blueprint_chalk" -> {
                    drawPass(0f, 0f, 1.04f, 0.56f)
                    drawPass(0f, 0f, 0.54f, 0.82f)
                }
                else -> {
                    drawPass(0f, 0f, 1.0f, 1.0f)
                }
            }
        }

        canvas.restore()

        // Inner recessed shadow frame + warm ochre hairline
        val innerFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(62, 35, 29, 25)
            strokeWidth = 2.5f
        }
        canvas.drawRect(artRect.left - 1f, artRect.top - 1f, artRect.right + 1f, artRect.bottom + 1f, innerFramePaint)
        val ochreHairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(88, 201, 142, 52)
            strokeWidth = 1.5f
        }
        canvas.drawRect(
            bevelRect.left - 4f,
            bevelRect.top - 4f,
            bevelRect.right + 4f,
            bevelRect.bottom + 4f,
            ochreHairlinePaint
        )

        // Bottom gallery museum placard
        val sx = WallSectorMath.sectorCoord(camera.centerX)
        val sy = WallSectorMath.sectorCoord(camera.centerY)
        val placardTop = artTop + artH + bevelPad + 22f
        val baselineY = placardTop + 42f

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C98E34")
        }
        canvas.drawRect(outerPad, placardTop + 14f, outerPad + 5f, placardTop + 50f, accentPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#231D19")
            textSize = 33f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8C7F72")
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rightTopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4A4038")
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rightBottomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8C7F72")
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val placardTitle = if (studioTitle.isNullOrBlank()) "PubWall" else studioTitle.take(36)
        val placardSub = if (studioTitle.isNullOrBlank()) "INFINITE SHARED WALL  ·  PUBWALL.ART" else "PRIVATE STUDIO  ·  PUBWALL.ART"
        canvas.drawText(placardTitle, outerPad + 20f, baselineY - 4f, titlePaint)
        canvas.drawText(placardSub, outerPad + 20f, baselineY + 19f, subPaint)

        val dateLabel = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date())
        val rightTop = "Sector ($sx, $sy)  ·  X ${camera.centerX.toInt()}, Y ${camera.centerY.toInt()}"
        val rightBottom = "Archival Postcard  ·  $dateLabel"
        val rightTopW = rightTopPaint.measureText(rightTop)
        val rightBottomW = rightBottomPaint.measureText(rightBottom)
        canvas.drawText(rightTop, cardW - outerPad - rightTopW, baselineY - 6f, rightTopPaint)
        canvas.drawText(rightBottom, cardW - outerPad - rightBottomW, baselineY + 18f, rightBottomPaint)

        return bitmap
        } catch (t: Throwable) {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
            throw t
        }
    }
}
