package com.example.ui.canvas

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.StrokeBlendMode
import com.example.data.WallRepository
import com.example.data.WallStroke
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object SvgStrokeExporter {

    private fun escapeXml(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun fmt(v: Float): String {
        if (!v.isFinite()) return "0"
        val r = (v * 100f).roundToInt() / 100f
        if (r == 0f) return "0"
        return if (r == r.toInt().toFloat()) r.toInt().toString()
        else String.format(Locale.US, "%.2f", r).trimEnd('0').trimEnd('.')
    }

    private fun argbToHex(argb: Long): String {
        val c = argb.toInt()
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        return String.format(Locale.US, "#%02x%02x%02x", r, g, b)
    }

    private fun sanitizeId(raw: String, fallback: String): String {
        val cleaned = raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .replace(Regex("-{2,}"), "-")
            .trim('-')
            .take(48)
        return cleaned.ifEmpty { fallback }
    }

    private fun pressureWidthScale(p: Float): Float {
        val clamped = p.coerceIn(0.05f, 1f)
        return 0.30f + 1.05f * clamped.pow(0.85f)
    }

    private data class VecPt(val x: Float, val y: Float, val p: Float?)

    private data class PreparedStroke(
        val stroke: WallStroke,
        val pts: List<VecPt>,
        val hasPressure: Boolean,
        val sw: Float,
        val toolId: String
    )

    private fun buildSmoothCenterlineD(pts: List<VecPt>, ox: Float, oy: Float): String {
        if (pts.isEmpty()) return ""
        if (pts.size == 1) {
            val x = fmt(pts[0].x - ox)
            val y = fmt(pts[0].y - oy)
            return "M $x $y L ${fmt(pts[0].x - ox + 0.01f)} $y"
        }
        if (pts.size == 2) {
            return "M ${fmt(pts[0].x - ox)} ${fmt(pts[0].y - oy)} L ${fmt(pts[1].x - ox)} ${fmt(pts[1].y - oy)}"
        }
        val sb = StringBuilder(pts.size * 18)
        sb.append("M ").append(fmt(pts[0].x - ox)).append(' ').append(fmt(pts[0].y - oy))
        for (i in 1 until pts.size - 1) {
            val cx = pts[i].x - ox
            val cy = pts[i].y - oy
            val mx = (pts[i].x + pts[i + 1].x) * 0.5f - ox
            val my = (pts[i].y + pts[i + 1].y) * 0.5f - oy
            sb.append(" Q ").append(fmt(cx)).append(' ').append(fmt(cy))
                .append(' ').append(fmt(mx)).append(' ').append(fmt(my))
        }
        val last = pts.last()
        sb.append(" L ").append(fmt(last.x - ox)).append(' ').append(fmt(last.y - oy))
        return sb.toString()
    }

    private fun buildTaperedRibbonD(
        pts: List<VecPt>,
        baseWidth: Float,
        isSumi: Boolean,
        hasPressure: Boolean,
        ox: Float,
        oy: Float
    ): String {
        val n = pts.size
        if (n < 2) return ""
        val leftX = FloatArray(n)
        val leftY = FloatArray(n)
        val rightX = FloatArray(n)
        val rightY = FloatArray(n)
        for (i in 0 until n) {
            val prev = pts[max(0, i - 1)]
            val next = pts[min(n - 1, i + 1)]
            var dx = next.x - prev.x
            var dy = next.y - prev.y
            var len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (len < 1e-4f) {
                dx = 1f
                dy = 0f
                len = 1f
            }
            val nx = -dy / len
            val ny = dx / len
            var halfW = baseWidth * 0.5f
            val ptP = pts[i].p
            if (hasPressure && ptP != null) {
                halfW *= pressureWidthScale(ptP)
            } else if (isSumi) {
                val t = i.toFloat() / (n - 1).toFloat()
                val edgeTaper = sin(t.coerceIn(0f, 1f) * PI).toFloat()
                val segDist = if (i > 0) {
                    hypot((pts[i].x - pts[i - 1].x).toDouble(), (pts[i].y - pts[i - 1].y).toDouble()).toFloat()
                } else {
                    0f
                }
                val velScale = (1.12f - segDist * 0.015f).coerceIn(0.45f, 1.18f)
                halfW *= (0.28f + 0.78f * edgeTaper.pow(0.45f)) * velScale
            }
            halfW = max(0.45f, halfW)
            leftX[i] = pts[i].x - ox + nx * halfW
            leftY[i] = pts[i].y - oy + ny * halfW
            rightX[i] = pts[i].x - ox - nx * halfW
            rightY[i] = pts[i].y - oy - ny * halfW
        }
        val sb = StringBuilder(n * 24)
        sb.append("M ").append(fmt(leftX[0])).append(' ').append(fmt(leftY[0]))
        for (i in 1 until n) {
            sb.append(" L ").append(fmt(leftX[i])).append(' ').append(fmt(leftY[i]))
        }
        for (i in n - 1 downTo 0) {
            sb.append(" L ").append(fmt(rightX[i])).append(' ').append(fmt(rightY[i]))
        }
        sb.append(" Z")
        return sb.toString()
    }

    fun buildSelectionSvg(
        strokes: List<WallStroke>,
        title: String = "PubWall Vector Selection",
        sectorLabel: String = "pubwall.art"
    ): String? {
        val valid = ArrayList<PreparedStroke>(strokes.size)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxSw = 8f
        var usesSprayFine = false
        var usesSpraySoft = false

        for (s in strokes) {
            val count = min(s.pointsX.size, s.pointsY.size)
            if (count <= 0) continue
            val hasP = s.pointsP.size == count
            val pts = ArrayList<VecPt>(count)
            for (i in 0 until count) {
                val x = s.pointsX[i].toFloat()
                val y = s.pointsY[i].toFloat()
                if (!x.isFinite() || !y.isFinite()) continue
                val p = if (hasP && s.pointsP[i].toFloat().isFinite()) s.pointsP[i].toFloat() else null
                pts.add(VecPt(x, y, p))
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
            }
            if (pts.isEmpty()) continue
            val sw = s.strokeWidth.toFloat().coerceIn(0.8f, 120f)
            if (sw > maxSw) maxSw = sw
            val toolId = s.toolId.ifBlank { "graphite_pencil" }
            if (toolId == "spray_fine") usesSprayFine = true
            if (toolId == "spray_mist" || toolId == "spray_fat") usesSpraySoft = true
            valid.add(PreparedStroke(s, pts, hasP, sw, toolId))
        }

        if (valid.isEmpty() || !minX.isFinite()) return null

        val pad = max(24f, ceil(maxSw * 1.6f))
        val originX = minX - pad
        val originY = minY - pad
        val width = max(16f, maxX - minX + pad * 2f)
        val height = max(16f, maxY - minY + pad * 2f)

        val sb = StringBuilder(valid.size * 220)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append(
            "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ${fmt(width)} ${fmt(height)}\" width=\"${fmt(width)}\" height=\"${fmt(height)}\">\n"
        )
        sb.append("  <title>${escapeXml(title)}</title>\n")
        sb.append(
            "  <desc>${escapeXml("Exported ${valid.size} stroke${if (valid.size == 1) "" else "s"} from PubWall ($sectorLabel)")}</desc>\n"
        )

        if (usesSprayFine || usesSpraySoft) {
            sb.append("  <defs>\n")
            if (usesSprayFine) {
                sb.append("    <filter id=\"pubwall-spray-fine\" x=\"-25%\" y=\"-25%\" width=\"150%\" height=\"150%\"><feGaussianBlur stdDeviation=\"2.2\"/></filter>\n")
            }
            if (usesSpraySoft) {
                sb.append("    <filter id=\"pubwall-spray-soft\" x=\"-35%\" y=\"-35%\" width=\"170%\" height=\"170%\"><feGaussianBlur stdDeviation=\"5.5\"/></filter>\n")
            }
            sb.append("  </defs>\n")
        }

        val groups = LinkedHashMap<String, MutableList<PreparedStroke>>()
        val groupNames = HashMap<String, String>()
        for (item in valid) {
            val uid = item.stroke.userId.ifBlank { "artist" }
            groups.getOrPut(uid) { ArrayList() }.add(item)
            groupNames[uid] = WallRepository.sanitizeArtistName(item.stroke.authorName)
        }

        var idx = 0
        for ((uid, items) in groups) {
            idx += 1
            val author = groupNames[uid] ?: "Wall Artist"
            val gid = "artist-$idx-${sanitizeId(author, "layer")}"
            sb.append("  <g id=\"${escapeXml(gid)}\" data-artist=\"${escapeXml(author)}\">\n")
            for (item in items) {
                val hex = argbToHex(item.stroke.colorArgb)
                val opacity = item.stroke.opacity.toFloat().coerceIn(0.05f, 1f)
                val blendCss = when (item.stroke.strokeBlendMode) {
                    StrokeBlendMode.MULTIPLY -> "multiply"
                    StrokeBlendMode.SCREEN -> "screen"
                    StrokeBlendMode.OVERLAY -> "overlay"
                    StrokeBlendMode.NORMAL -> null
                }
                val blendAttr = if (blendCss != null) " style=\"mix-blend-mode:$blendCss\"" else ""
                val toolAttr = " data-tool=\"${escapeXml(item.toolId)}\""
                val isSpray = item.toolId == "spray_fine" || item.toolId == "spray_mist" || item.toolId == "spray_fat"
                val isSumi = item.toolId == "sumi_brush"

                if (item.pts.size == 1) {
                    val r = max(0.8f, item.sw * 0.5f)
                    val filterAttr = if (isSpray) {
                        " filter=\"url(#${if (item.toolId == "spray_fine") "pubwall-spray-fine" else "pubwall-spray-soft"})\""
                    } else ""
                    sb.append(
                        "    <circle cx=\"${fmt(item.pts[0].x - originX)}\" cy=\"${fmt(item.pts[0].y - originY)}\" r=\"${fmt(r)}\" fill=\"$hex\" fill-opacity=\"${fmt(opacity)}\"$filterAttr$blendAttr$toolAttr/>\n"
                    )
                    continue
                }

                if (!isSpray && (item.hasPressure || isSumi)) {
                    val d = buildTaperedRibbonD(item.pts, item.sw, isSumi, item.hasPressure, originX, originY)
                    if (d.isNotEmpty()) {
                        sb.append(
                            "    <path d=\"$d\" fill=\"$hex\" fill-opacity=\"${fmt(opacity)}\" stroke=\"none\"$blendAttr$toolAttr/>\n"
                        )
                    }
                } else {
                    val d = buildSmoothCenterlineD(item.pts, originX, originY)
                    if (d.isNotEmpty()) {
                        val effW = if (isSpray) item.sw * (if (item.toolId == "spray_fine") 0.72f else 0.88f) else item.sw
                        val effOp = if (isSpray) min(opacity, if (item.toolId == "spray_mist") 0.55f else 0.78f) else opacity
                        val filterAttr = if (isSpray) {
                            " filter=\"url(#${if (item.toolId == "spray_fine") "pubwall-spray-fine" else "pubwall-spray-soft"})\""
                        } else ""
                        sb.append(
                            "    <path d=\"$d\" fill=\"none\" stroke=\"$hex\" stroke-width=\"${fmt(effW)}\" stroke-opacity=\"${fmt(effOp)}\" stroke-linecap=\"round\" stroke-linejoin=\"round\"$filterAttr$blendAttr$toolAttr/>\n"
                        )
                    }
                }
            }
            sb.append("  </g>\n")
        }
        sb.append("</svg>\n")
        return sb.toString()
    }

    fun shareSelectionSvg(
        context: Context,
        strokes: List<WallStroke>,
        title: String = "PubWall Vector Selection",
        sectorLabel: String = "pubwall.art",
        slug: String = "pubwall-selection"
    ): Boolean {
        return try {
            val svgXml = buildSelectionSvg(strokes, title, sectorLabel) ?: return false
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeSlug = sanitizeId(slug, "pubwall-selection")
            val outFile = File(dir, "${safeSlug}_${System.currentTimeMillis()}.svg")
            outFile.writeText(svgXml, Charsets.UTF_8)

            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach {
                runCatching { it.delete() }
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/svg+xml"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "$title (.svg)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Export Vector SVG").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
