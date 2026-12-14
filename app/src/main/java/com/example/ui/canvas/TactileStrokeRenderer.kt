package com.example.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.AtelierPalette
import com.example.data.DrawingTool
import com.example.data.StencilMask
import com.example.data.StencilShape
import com.example.data.StrokeBlendMode
import com.example.data.StrokePoint
import com.example.data.StudioSurfaceTone
import com.example.data.WALL_SECTOR_SIZE
import com.example.data.WallStroke
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestoneGridMajor
import com.example.ui.theme.LimestoneGridMinor
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class WallGridStyle(val id: String, val displayName: String) {
    SQUARE("square", "Square grid"),
    DOTS("dots", "Dot grid"),
    TRIANGLES("triangles", "Triangle grid"),
    NONE("none", "No grid");

    fun next(): WallGridStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromId(id: String?): WallGridStyle = entries.firstOrNull { it.id == id } ?: SQUARE
    }
}

object TactileStrokeRenderer {

    private const val SQRT3 = 1.7320508f
    private const val HALF_SQRT3 = 0.8660254f
    private const val INV_SQRT3 = 0.57735027f

    private val sectorDashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
    private val stencilCutoutDashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
    private val stencilCardDashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

    private const val SPRAY_STAMP_SIZE = 72
    private const val SPRAY_STAMP_VARIANTS = 4
    private const val MAX_SPRAY_STAMP_KEYS = 36
    private const val MAX_WORLD_PATH_ENTRIES = 1500
    private const val GRAIN_TILE_WORLD = 320f
    private const val GRAIN_TILE_PX = 320

    private data class SprayStampKey(
        val tool: DrawingTool,
        val colorArgb: Long,
        val richDetail: Boolean
    )

    private data class WorldPathKey(
        val id: String,
        val pointCount: Int
    )

    private class RenderScratch {
        val screenPts = ArrayList<Offset>(256)
        val screenPressures = ArrayList<Float>(256)
        val spraySamples = ArrayList<Offset>(224)
        val spraySamplePressures = ArrayList<Float>(224)
        val basePath = Path()
        val auxPath = Path()
        val stencilPath = Path()
        val stencilCardPath = Path()
        val stampDrawScope = CanvasDrawScope()
        var gradWidth: Float = -1f
        var gradHeight: Float = -1f
        var gradTone: StudioSurfaceTone? = null
        var gradBrush: Brush? = null
        val worldPathCache = object : LinkedHashMap<WorldPathKey, Path>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<WorldPathKey, Path>?): Boolean {
                return size > MAX_WORLD_PATH_ENTRIES
            }
        }
        val sprayStampCache = object : LinkedHashMap<SprayStampKey, Array<ImageBitmap>>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<SprayStampKey, Array<ImageBitmap>>?): Boolean {
                return size > MAX_SPRAY_STAMP_KEYS
            }
        }
        val grainBrushCache = HashMap<StudioSurfaceTone, ShaderBrush>(4)
    }

    private val threadScratch = object : ThreadLocal<RenderScratch>() {
        override fun initialValue(): RenderScratch = RenderScratch()
    }

    private fun scratch(): RenderScratch = threadScratch.get() ?: RenderScratch().also { threadScratch.set(it) }

    private fun getOrBuildWorldPath(stroke: WallStroke, count: Int, sc: RenderScratch): Path {
        val key = WorldPathKey(stroke.id, count)
        sc.worldPathCache[key]?.let { return it }
        val path = Path()
        val x0 = stroke.pointsX[0].toFloat()
        val y0 = stroke.pointsY[0].toFloat()
        path.moveTo(x0, y0)
        if (count == 2) {
            path.lineTo(stroke.pointsX[1].toFloat(), stroke.pointsY[1].toFloat())
        } else {
            for (i in 1 until count - 1) {
                val cx = stroke.pointsX[i].toFloat()
                val cy = stroke.pointsY[i].toFloat()
                val nx = stroke.pointsX[i + 1].toFloat()
                val ny = stroke.pointsY[i + 1].toFloat()
                path.quadraticTo(cx, cy, (cx + nx) * 0.5f, (cy + ny) * 0.5f)
            }
            path.lineTo(stroke.pointsX[count - 1].toFloat(), stroke.pointsY[count - 1].toFloat())
        }
        sc.worldPathCache[key] = path
        return path
    }

    private fun getOrBuildSprayStamps(
        tool: DrawingTool,
        colorArgb: Long,
        color: Color,
        richDetail: Boolean,
        coreAlpha: Float,
        haloSpread: Float,
        dropletsPerSample: Int,
        spatterChance: Float,
        density: Density,
        layoutDirection: LayoutDirection,
        sc: RenderScratch
    ): Array<ImageBitmap> {
        val key = SprayStampKey(tool, colorArgb, richDetail)
        sc.sprayStampCache[key]?.let { return it }

        val half = SPRAY_STAMP_SIZE * 0.5f
        val outerPx = half * 0.88f
        val coreRadius = outerPx / max(1f, haloSpread)
        val outerAlpha = (coreAlpha * 0.34f).coerceIn(0.018f, 0.24f)
        val innerAlpha = (coreAlpha * 0.62f).coerceIn(0.04f, 0.38f)
        val mistBrush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to color.copy(alpha = (innerAlpha + outerAlpha).coerceAtMost(0.52f)),
                0.42f to color.copy(alpha = innerAlpha * 0.82f),
                0.76f to color.copy(alpha = outerAlpha * 0.55f),
                1.0f to color.copy(alpha = 0f)
            ),
            center = Offset(half, half),
            radius = outerPx
        )

        val variants = Array(SPRAY_STAMP_VARIANTS) { v ->
            val bmp = ImageBitmap(SPRAY_STAMP_SIZE, SPRAY_STAMP_SIZE)
            val canvas = ComposeCanvas(bmp)
            sc.stampDrawScope.draw(
                density = density,
                layoutDirection = layoutDirection,
                canvas = canvas,
                size = Size(SPRAY_STAMP_SIZE.toFloat(), SPRAY_STAMP_SIZE.toFloat())
            ) {
                drawCircle(brush = mistBrush, radius = outerPx, center = Offset(half, half))
                if (richDetail) {
                    var h = ((v + 1L) * 7919L) xor (colorArgb * 31L) xor 0x517CC1B727220A95L
                    val dotCount = (dropletsPerSample * 1.15f).roundToInt()
                    val baseDot = max(0.85f, coreRadius * 0.085f)
                    for (d in 0 until dotCount) {
                        h = nextHash(h)
                        val uAngle = ((h and 0xFFFFL).toFloat() / 65535f) * (2f * PI.toFloat())
                        h = nextHash(h)
                        val u1 = ((h and 0xFFFFL).toFloat() / 65535f)
                        h = nextHash(h)
                        val u2 = ((h and 0xFFFFL).toFloat() / 65535f)
                        val radial = (u1 * u2) * outerPx * 1.05f
                        val ox = half + cos(uAngle) * radial
                        val oy = half + sin(uAngle) * radial
                        val isSpatter = u1 > (1f - spatterChance) && u2 > 0.55f
                        val dotR = if (isSpatter) baseDot * 1.85f else baseDot * (0.55f + u2 * 0.75f)
                        val a = if (isSpatter) 0.62f else 0.50f * (1f - (radial / (outerPx * 1.15f)).coerceIn(0f, 0.75f))
                        drawCircle(color = color.copy(alpha = a), radius = dotR, center = Offset(ox, oy))
                    }
                }
            }
            bmp
        }
        sc.sprayStampCache[key] = variants
        return variants
    }

    private fun getOrBuildGrainBrush(
        tone: StudioSurfaceTone,
        grainDark: Color,
        grainLight: Color,
        density: Density,
        layoutDirection: LayoutDirection,
        sc: RenderScratch
    ): ShaderBrush {
        sc.grainBrushCache[tone]?.let { return it }
        val bmp = ImageBitmap(GRAIN_TILE_PX, GRAIN_TILE_PX)
        val canvas = ComposeCanvas(bmp)
        val subCell = GRAIN_TILE_PX / 2f
        sc.stampDrawScope.draw(
            density = density,
            layoutDirection = layoutDirection,
            canvas = canvas,
            size = Size(GRAIN_TILE_PX.toFloat(), GRAIN_TILE_PX.toFloat())
        ) {
            for (tx in 0..1) {
                for (ty in 0..1) {
                    var h = (tx * 73856093L) xor (ty * 19349663L) xor 0x5A17L
                    for (i in 0 until 5) {
                        h = nextHash(h)
                        val fx = ((h ushr 8) and 0xFFL) / 255f
                        h = nextHash(h)
                        val fy = ((h ushr 8) and 0xFFL) / 255f
                        val px = (tx + fx) * subCell
                        val py = (ty + fy) * subCell
                        val radius = 0.85f + (i % 2) * 0.55f
                        drawCircle(
                            color = if (i % 3 == 0) grainLight else grainDark,
                            radius = radius,
                            center = Offset(px, py)
                        )
                    }
                }
            }
        }
        val brush = ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated))
        sc.grainBrushCache[tone] = brush
        return brush
    }

    private data class SurfacePalette(
        val center: Color,
        val edge: Color,
        val minor: Color,
        val major: Color,
        val dot: Color,
        val grainDark: Color,
        val grainLight: Color
    )

    fun DrawScope.drawInfiniteWallSurface(
        camera: CameraState,
        richSurfaceGrain: Boolean = true,
        gridStyle: WallGridStyle = WallGridStyle.SQUARE,
        surfaceTone: StudioSurfaceTone = StudioSurfaceTone.LIMESTONE,
        showOriginCrosshair: Boolean = true
    ) {
        val (centerColor, edgeColor, minorBase, majorBase, dotBase, grainDarkBase, grainLightBase) = when (surfaceTone) {
            StudioSurfaceTone.LIMESTONE -> SurfacePalette(
                center = LimestonePaperLight,
                edge = LimestoneCanvas,
                minor = LimestoneGridMinor,
                major = LimestoneGridMajor,
                dot = Color(0xFF8C7E6B),
                grainDark = Color(0xFF9C907E).copy(alpha = 0.14f),
                grainLight = Color(0xFFFFFFFF).copy(alpha = 0.28f)
            )
            StudioSurfaceTone.PAPER -> SurfacePalette(
                center = Color(0xFFFFFDF8),
                edge = Color(0xFFF6F1E6),
                minor = Color(0x369C8F7C),
                major = Color(0x528A7A65),
                dot = Color(0xFF918472),
                grainDark = Color(0xFFA89C8A).copy(alpha = 0.10f),
                grainLight = Color(0xFFFFFFFF).copy(alpha = 0.32f)
            )
            StudioSurfaceTone.SLATE -> SurfacePalette(
                center = Color(0xFF262A30),
                edge = Color(0xFF1A1D21),
                minor = Color(0x28E8DFCE),
                major = Color(0x46E8DFCE),
                dot = Color(0xFFD6CEBF),
                grainDark = Color(0xFF000000).copy(alpha = 0.18f),
                grainLight = Color(0xFFFFFFFF).copy(alpha = 0.08f)
            )
            StudioSurfaceTone.BLUEPRINT -> SurfacePalette(
                center = Color(0xFF213C59),
                edge = Color(0xFF16293E),
                minor = Color(0x34CBE4FF),
                major = Color(0x5ACBE4FF),
                dot = Color(0xFFCCE6FF),
                grainDark = Color(0xFF0A1624).copy(alpha = 0.16f),
                grainLight = Color(0xFFE6F3FF).copy(alpha = 0.10f)
            )
        }

        // Tactile sunlit studio wall radial gradient (cached by viewport dimensions + tone)
        val sc = scratch()
        val surfaceBrush = if (
            sc.gradBrush != null &&
            sc.gradWidth == size.width &&
            sc.gradHeight == size.height &&
            sc.gradTone == surfaceTone
        ) {
            sc.gradBrush!!
        } else {
            Brush.radialGradient(
                colors = listOf(centerColor, edgeColor),
                center = Offset(size.width * 0.5f, size.height * 0.35f),
                radius = max(size.width, size.height) * 0.9f
            ).also {
                sc.gradWidth = size.width
                sc.gradHeight = size.height
                sc.gradTone = surfaceTone
                sc.gradBrush = it
            }
        }
        drawRect(brush = surfaceBrush)

        val zoom = camera.zoom
        val halfW = size.width * 0.5f
        val halfH = size.height * 0.5f

        val worldLeft = camera.centerX - halfW / zoom
        val worldRight = camera.centerX + halfW / zoom
        val worldTop = camera.centerY - halfH / zoom
        val worldBottom = camera.centerY + halfH / zoom

        // Adaptive grid spacing so pattern stays crisp and never crowds artwork when zoomed out
        val minorStep = when {
            zoom >= 0.42f -> 120f
            zoom >= 0.16f -> 360f
            else -> 1200f
        }
        val minorAlpha = when {
            zoom >= 0.42f -> (0.42f + ((zoom - 0.42f) / 0.58f).coerceIn(0f, 1f) * 0.38f)
            zoom >= 0.16f -> (0.36f + ((zoom - 0.16f) / 0.26f).coerceIn(0f, 1f) * 0.28f)
            else -> 0.45f
        }

        when (gridStyle) {
            WallGridStyle.SQUARE -> {
                val minorColor = minorBase.copy(alpha = (minorBase.alpha * minorAlpha / 0.65f).coerceIn(0.12f, 0.72f))
                val startX = floor(worldLeft / minorStep) * minorStep
                val startY = floor(worldTop / minorStep) * minorStep

                var wx = startX
                while (wx <= worldRight) {
                    val sx = (wx - camera.centerX) * zoom + halfW
                    drawLine(minorColor, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1.2f)
                    wx += minorStep
                }
                var wy = startY
                while (wy <= worldBottom) {
                    val sy = (wy - camera.centerY) * zoom + halfH
                    drawLine(minorColor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1.2f)
                    wy += minorStep
                }

                // Sector boundaries (every 1200 world units) — reinforces infinite expanding atlas
                val sectorStartX = floor(worldLeft / WALL_SECTOR_SIZE) * WALL_SECTOR_SIZE
                val sectorStartY = floor(worldTop / WALL_SECTOR_SIZE) * WALL_SECTOR_SIZE
                val sectorLineColor = majorBase.copy(alpha = (majorBase.alpha * 0.92f).coerceIn(0.24f, 0.92f))

                var sxWorld = sectorStartX
                while (sxWorld <= worldRight) {
                    val sx = (sxWorld - camera.centerX) * zoom + halfW
                    drawLine(
                        color = sectorLineColor,
                        start = Offset(sx, 0f),
                        end = Offset(sx, size.height),
                        strokeWidth = 1.5f,
                        pathEffect = sectorDashEffect
                    )
                    sxWorld += WALL_SECTOR_SIZE
                }
                var syWorld = sectorStartY
                while (syWorld <= worldBottom) {
                    val sy = (syWorld - camera.centerY) * zoom + halfH
                    drawLine(
                        color = sectorLineColor,
                        start = Offset(0f, sy),
                        end = Offset(size.width, sy),
                        strokeWidth = 1.5f,
                        pathEffect = sectorDashEffect
                    )
                    syWorld += WALL_SECTOR_SIZE
                }
            }

            WallGridStyle.DOTS -> {
                val dotColor = dotBase.copy(alpha = (minorAlpha * 0.58f).coerceIn(0.24f, 0.52f))
                val majorDotColor = if (surfaceTone.isDark) OchreGold.copy(alpha = 0.44f) else TerracottaPrimary.copy(alpha = 0.34f)
                val dotRadius = (1.55f * zoom.coerceIn(0.75f, 1.35f))
                val majorDotRadius = dotRadius * 1.45f
                val startX = floor(worldLeft / minorStep) * minorStep
                val startY = floor(worldTop / minorStep) * minorStep
                val maxDotsPerAxis = 70

                val countX = ((worldRight - startX) / minorStep).toInt()
                val countY = ((worldBottom - startY) / minorStep).toInt()
                if (countX <= maxDotsPerAxis && countY <= maxDotsPerAxis) {
                    var wx = startX
                    while (wx <= worldRight) {
                        val sx = (wx - camera.centerX) * zoom + halfW
                        val isMajorX = (wx % WALL_SECTOR_SIZE == 0f)
                        var wy = startY
                        while (wy <= worldBottom) {
                            val sy = (wy - camera.centerY) * zoom + halfH
                            val isMajor = isMajorX && (wy % WALL_SECTOR_SIZE == 0f)
                            drawCircle(
                                color = if (isMajor) majorDotColor else dotColor,
                                radius = if (isMajor) majorDotRadius else dotRadius,
                                center = Offset(sx, sy)
                            )
                            wy += minorStep
                        }
                        wx += minorStep
                    }
                }
            }

            WallGridStyle.TRIANGLES -> {
                val triColor = minorBase.copy(alpha = (minorBase.alpha * minorAlpha / 0.65f).coerceIn(0.14f, 0.72f))
                val side = minorStep
                val rowHeight = side * HALF_SQRT3

                // 1. Horizontal lines: y = k * rowHeight
                val startRow = floor(worldTop / rowHeight) * rowHeight
                var wy = startRow
                while (wy <= worldBottom) {
                    val sy = (wy - camera.centerY) * zoom + halfH
                    drawLine(triColor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1.15f)
                    wy += rowHeight
                }

                // 2. +60° diagonal lines: x = n * side + y / sqrt(3)
                val minN1 = floor((worldLeft - worldBottom * INV_SQRT3) / side).toInt()
                val maxN1 = ceil((worldRight - worldTop * INV_SQRT3) / side).toInt()
                if (maxN1 - minN1 <= 140) {
                    for (n in minN1..maxN1) {
                        val xTop = n * side + worldTop * INV_SQRT3
                        val xBot = n * side + worldBottom * INV_SQRT3
                        val sxTop = (xTop - camera.centerX) * zoom + halfW
                        val sxBot = (xBot - camera.centerX) * zoom + halfW
                        drawLine(triColor, Offset(sxTop, 0f), Offset(sxBot, size.height), strokeWidth = 1.15f)
                    }
                }

                // 3. -60° diagonal lines: x = n * side - y / sqrt(3)
                val minN2 = floor((worldLeft + worldTop * INV_SQRT3) / side).toInt()
                val maxN2 = ceil((worldRight + worldBottom * INV_SQRT3) / side).toInt()
                if (maxN2 - minN2 <= 140) {
                    for (n in minN2..maxN2) {
                        val xTop = n * side - worldTop * INV_SQRT3
                        val xBot = n * side - worldBottom * INV_SQRT3
                        val sxTop = (xTop - camera.centerX) * zoom + halfW
                        val sxBot = (xBot - camera.centerX) * zoom + halfW
                        drawLine(triColor, Offset(sxTop, 0f), Offset(sxBot, size.height), strokeWidth = 1.15f)
                    }
                }
            }

            WallGridStyle.NONE -> {
                // Clean sunlit limestone surface with no grid overlay
            }
        }

        // Tactile repeating limestone/cotton paper grain anchored to world coordinates via 1 GPU draw call
        if (richSurfaceGrain && zoom >= 0.35f) {
            val grainBrush = getOrBuildGrainBrush(
                tone = surfaceTone,
                grainDark = grainDarkBase,
                grainLight = grainLightBase,
                density = this,
                layoutDirection = layoutDirection,
                sc = sc
            )
            val modX = ((camera.centerX % GRAIN_TILE_WORLD) + GRAIN_TILE_WORLD) % GRAIN_TILE_WORLD
            val modY = ((camera.centerY % GRAIN_TILE_WORLD) + GRAIN_TILE_WORLD) % GRAIN_TILE_WORLD
            val localLeft = modX - halfW / zoom
            val localTop = modY - halfH / zoom
            withTransform({
                translate(left = halfW - modX * zoom, top = halfH - modY * zoom)
                scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
            }) {
                drawRect(
                    brush = grainBrush,
                    topLeft = Offset(localLeft, localTop),
                    size = Size(size.width / zoom, size.height / zoom)
                )
            }
        }

        // Origin (0, 0) subtle brass studio registration crosshair
        if (showOriginCrosshair) {
            val originX = (0f - camera.centerX) * zoom + halfW
            val originY = (0f - camera.centerY) * zoom + halfH
            if (originX in -40f..(size.width + 40f) && originY in -40f..(size.height + 40f)) {
                val cross = 14f * zoom.coerceIn(0.6f, 1.5f)
                val originColor = TerracottaPrimary.copy(alpha = 0.38f)
                drawLine(originColor, Offset(originX - cross, originY), Offset(originX + cross, originY), 1.5f)
                drawLine(originColor, Offset(originX, originY - cross), Offset(originX, originY + cross), 1.5f)
                drawCircle(originColor, radius = 3.5f, center = Offset(originX, originY), style = Stroke(1.3f))
            }
        }
    }

    fun DrawScope.drawWallStroke(
        stroke: WallStroke,
        camera: CameraState,
        richSurfaceGrain: Boolean = true
    ) {
        val count = min(stroke.pointsX.size, stroke.pointsY.size)
        if (count < 2) return

        val halfW = size.width * 0.5f
        val halfH = size.height * 0.5f
        val zoom = camera.zoom

        // Fast viewport culling using bounding box
        val screenMinX = (stroke.minX.toFloat() - camera.centerX) * zoom + halfW
        val screenMaxX = (stroke.maxX.toFloat() - camera.centerX) * zoom + halfW
        val screenMinY = (stroke.minY.toFloat() - camera.centerY) * zoom + halfH
        val screenMaxY = (stroke.maxY.toFloat() - camera.centerY) * zoom + halfH
        val pad = stroke.strokeWidth.toFloat() * zoom * 2f + 24f
        if (screenMaxX < -pad || screenMinX > size.width + pad ||
            screenMaxY < -pad || screenMinY > size.height + pad
        ) {
            return
        }

        val sc = scratch()
        val tool = stroke.tool
        val hasPressure = stroke.pointsP.size == count && count >= 2
        val richDetail = richSurfaceGrain && zoom >= 0.32f
        val canUseCachedWorldPath = !hasPressure &&
            stroke.id.isNotEmpty() &&
            !tool.isSprayTool &&
            (!richDetail || tool == DrawingTool.FELT_MARKER || tool == DrawingTool.GOUACHE_PAINT || tool == DrawingTool.GRAPHITE_PENCIL || tool == DrawingTool.VINE_CHARCOAL || tool == DrawingTool.TECHNICAL_PEN || tool == DrawingTool.BLUEPRINT_CHALK)

        val drawBody: DrawScope.() -> Unit = if (canUseCachedWorldPath) {
            val worldPath = getOrBuildWorldPath(stroke, count, sc)
            val color = AtelierPalette.colorFromArgb(stroke.colorArgb)
            val worldWidth = max(1.1f / zoom, stroke.strokeWidth.toFloat())
            val opacity = stroke.opacity.toFloat().coerceIn(0.1f, 1f)
            val bm = stroke.strokeBlendMode.composeBlendMode
            val phaseWorld = (((stroke.seed and 0xFFL).toFloat() / 255f) * 14f) / zoom
            val tx = halfW - camera.centerX * zoom
            val ty = halfH - camera.centerY * zoom
            {
                withTransform({
                    translate(tx, ty)
                    scale(zoom, zoom, Offset.Zero)
                }) {
                    drawCachedWorldTactilePath(
                        worldPath = worldPath,
                        stroke = stroke,
                        count = count,
                        tool = tool,
                        color = color,
                        worldWidth = worldWidth,
                        opacity = opacity,
                        zoom = zoom,
                        phaseWorld = phaseWorld,
                        bm = bm,
                        richDetail = richDetail
                    )
                }
            }
        } else {
            // Zoom-adaptive LOD decimation: skip sub-pixel vertices when zoomed out for 60fps scaling
            val minStepPx = when {
                zoom < 0.35f -> 2.8f
                zoom < 0.65f -> 1.6f
                else -> 0f
            }
            val minStepSq = minStepPx * minStepPx

            val screenPts = sc.screenPts
            val screenPressures = sc.screenPressures
            screenPts.clear()
            screenPressures.clear()
            screenPts.ensureCapacity(count)
            if (hasPressure) screenPressures.ensureCapacity(count)
            var lastAddedX = Float.NaN
            var lastAddedY = Float.NaN
            for (i in 0 until count) {
                val sx = (stroke.pointsX[i].toFloat() - camera.centerX) * zoom + halfW
                val sy = (stroke.pointsY[i].toFloat() - camera.centerY) * zoom + halfH
                val isEndpoint = i == 0 || i == count - 1
                if (isEndpoint || minStepSq <= 0f) {
                    screenPts.add(Offset(sx, sy))
                    if (hasPressure) screenPressures.add(stroke.pointsP[i].toFloat().coerceIn(0.05f, 1f))
                    lastAddedX = sx
                    lastAddedY = sy
                } else {
                    val dx = sx - lastAddedX
                    val dy = sy - lastAddedY
                    if (dx * dx + dy * dy >= minStepSq) {
                        screenPts.add(Offset(sx, sy))
                        if (hasPressure) screenPressures.add(stroke.pointsP[i].toFloat().coerceIn(0.05f, 1f))
                        lastAddedX = sx
                        lastAddedY = sy
                    }
                }
            }
            if (screenPts.size < 2) return
            val activePressures: List<Float>? = if (hasPressure && screenPressures.size == screenPts.size) screenPressures else null
            {
                drawTactilePath(
                    points = screenPts,
                    tool = tool,
                    colorArgb = stroke.colorArgb,
                    color = AtelierPalette.colorFromArgb(stroke.colorArgb),
                    screenWidth = (stroke.strokeWidth.toFloat() * zoom).coerceAtLeast(1.1f),
                    opacity = stroke.opacity.toFloat().coerceIn(0.1f, 1f),
                    seed = stroke.seed,
                    zoom = zoom,
                    blendMode = stroke.strokeBlendMode,
                    richDetail = richDetail,
                    scratch = sc,
                    pressures = activePressures
                )
            }
        }

        val stencil = stroke.stencil
        if (stencil != null) {
            val clip = buildStencilScreenPath(stencil, camera, halfW, halfH, sc.stencilPath)
            clipPath(
                path = clip,
                clipOp = if (stencil.invert) ClipOp.Difference else ClipOp.Intersect
            ) {
                drawBody()
            }
        } else {
            drawBody()
        }
    }

    private fun DrawScope.drawCachedWorldTactilePath(
        worldPath: Path,
        stroke: WallStroke,
        count: Int,
        tool: DrawingTool,
        color: Color,
        worldWidth: Float,
        opacity: Float,
        zoom: Float,
        phaseWorld: Float,
        bm: BlendMode,
        richDetail: Boolean
    ) {
        if (!richDetail) {
            drawPath(
                path = worldPath,
                color = color.copy(alpha = opacity),
                style = Stroke(
                    width = worldWidth,
                    cap = if (tool == DrawingTool.FELT_MARKER) StrokeCap.Square else StrokeCap.Round,
                    join = StrokeJoin.Round
                ),
                blendMode = bm
            )
            return
        }

        when (tool) {
            DrawingTool.FELT_MARKER -> {
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = 0.54f * opacity),
                    style = Stroke(width = worldWidth, cap = StrokeCap.Square, join = StrokeJoin.Round),
                    blendMode = bm
                )
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = 0.34f * opacity),
                    style = Stroke(width = worldWidth * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = bm
                )
            }

            DrawingTool.GOUACHE_PAINT -> {
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = opacity),
                    style = Stroke(width = worldWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = bm
                )
                withTransform({ translate(-worldWidth * 0.18f, -worldWidth * 0.18f) }) {
                    drawPath(
                        path = worldPath,
                        color = Color.White.copy(alpha = 0.24f * opacity),
                        style = Stroke(width = max(1.2f / zoom, worldWidth * 0.24f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        blendMode = bm
                    )
                }
                withTransform({ translate(worldWidth * 0.16f, worldWidth * 0.14f) }) {
                    drawPath(
                        path = worldPath,
                        color = Color.Black.copy(alpha = 0.12f * opacity),
                        style = Stroke(width = max(1.0f / zoom, worldWidth * 0.14f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        blendMode = bm
                    )
                }
            }

            DrawingTool.GRAPHITE_PENCIL -> {
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = 0.42f * opacity),
                    style = Stroke(width = worldWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = bm
                )
                val ox0 = -worldWidth * 0.24f
                val oy0 = worldWidth * 0.16f
                val ox1 = worldWidth * 0.22f
                val oy1 = -worldWidth * 0.18f
                val ox2 = 0f
                val oy2 = worldWidth * 0.08f
                val strandW = max(0.8f / zoom, worldWidth * 0.44f)
                withTransform({ translate(ox0, oy0) }) {
                    drawPath(
                        path = worldPath,
                        color = color.copy(alpha = 0.36f * opacity),
                        style = Stroke(
                            width = strandW,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(max(2f / zoom, 4.5f), max(1.2f / zoom, 2.2f)), phaseWorld)
                        ),
                        blendMode = bm
                    )
                }
                withTransform({ translate(ox1, oy1) }) {
                    drawPath(
                        path = worldPath,
                        color = color.copy(alpha = 0.46f * opacity),
                        style = Stroke(
                            width = strandW,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(max(1.5f / zoom, 3.0f), max(1.5f / zoom, 3.0f)), phaseWorld + 3.7f / zoom)
                        ),
                        blendMode = bm
                    )
                }
                withTransform({ translate(ox2, oy2) }) {
                    drawPath(
                        path = worldPath,
                        color = color.copy(alpha = 0.56f * opacity),
                        style = Stroke(
                            width = strandW,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(max(3f / zoom, 6.0f), max(1.0f / zoom, 1.8f)), phaseWorld + 7.4f / zoom)
                        ),
                        blendMode = bm
                    )
                }
            }

            DrawingTool.VINE_CHARCOAL -> {
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = 0.18f * opacity),
                    style = Stroke(width = worldWidth * 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = bm
                )
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = 0.48f * opacity),
                    style = Stroke(
                        width = worldWidth * 1.05f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(max(3f / zoom, 5f), max(1.5f / zoom, 2.4f)), phaseWorld)
                    ),
                    blendMode = bm
                )
                withTransform({ translate(worldWidth * 0.2f, -worldWidth * 0.15f) }) {
                    drawPath(
                        path = worldPath,
                        color = color.copy(alpha = 0.56f * opacity),
                        style = Stroke(
                            width = worldWidth * 0.62f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(max(2f / zoom, 3.2f), max(2f / zoom, 3.2f)), phaseWorld + 5f / zoom)
                        ),
                        blendMode = bm
                    )
                }
                // World-space charcoal dust speckles
                val dustColor = color.copy(alpha = 0.34f * opacity)
                var h = stroke.seed xor 0x9E3779B9L
                val step = max(1, count / 42)
                val r = max(0.8f / zoom, worldWidth * 0.14f)
                var i = 0
                while (i < count) {
                    h = nextHash(h)
                    val rx = (((h and 0xFFL) / 255f) - 0.5f) * worldWidth * 1.8f
                    h = nextHash(h)
                    val ry = (((h and 0xFFL) / 255f) - 0.5f) * worldWidth * 1.8f
                    drawCircle(
                        color = dustColor,
                        radius = r,
                        center = Offset(stroke.pointsX[i].toFloat() + rx, stroke.pointsY[i].toFloat() + ry),
                        blendMode = bm
                    )
                    i += step
                }
            }

            DrawingTool.TECHNICAL_PEN -> {
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = opacity),
                    style = Stroke(width = worldWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = bm
                )
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = (opacity * 0.45f).coerceAtMost(1f)),
                    style = Stroke(width = max(0.55f / zoom, worldWidth * 0.48f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = bm
                )
            }

            DrawingTool.BLUEPRINT_CHALK -> {
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = 0.56f * opacity),
                    style = Stroke(width = worldWidth * 1.04f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = bm
                )
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = 0.82f * opacity),
                    style = Stroke(width = worldWidth * 0.54f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = bm
                )
                val dustColor = color.copy(alpha = 0.34f * opacity)
                var h = stroke.seed xor 0x6B3A5519L
                val step = max(1, count / 48)
                val r = max(0.55f / zoom, worldWidth * 0.14f)
                var i = 0
                while (i < count) {
                    h = nextHash(h)
                    val rx = (((h and 0xFFL) / 255f) - 0.5f) * worldWidth * 0.92f
                    h = nextHash(h)
                    val ry = (((h and 0xFFL) / 255f) - 0.5f) * worldWidth * 0.92f
                    drawCircle(
                        color = dustColor,
                        radius = r,
                        center = Offset(stroke.pointsX[i].toFloat() + rx, stroke.pointsY[i].toFloat() + ry),
                        blendMode = bm
                    )
                    i += step
                }
            }

            else -> {
                drawPath(
                    path = worldPath,
                    color = color.copy(alpha = opacity),
                    style = Stroke(width = worldWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    blendMode = bm
                )
            }
        }
    }

    fun DrawScope.drawDraftStroke(
        worldPoints: List<StrokePoint>,
        tool: DrawingTool,
        colorArgb: Long,
        worldWidth: Float,
        opacity: Float,
        seed: Long,
        camera: CameraState,
        blendMode: StrokeBlendMode = StrokeBlendMode.NORMAL,
        richSurfaceGrain: Boolean = true,
        stencil: StencilMask? = null
    ) {
        if (worldPoints.isEmpty()) return
        val halfW = size.width * 0.5f
        val halfH = size.height * 0.5f
        val zoom = camera.zoom

        val sc = scratch()
        val hasPressure = worldPoints.any { it.pressure >= 0f }
        val screenPts = sc.screenPts
        val screenPressures = sc.screenPressures
        screenPts.clear()
        screenPressures.clear()
        screenPts.ensureCapacity(worldPoints.size + 1)
        if (hasPressure) screenPressures.ensureCapacity(worldPoints.size + 1)
        for (p in worldPoints) {
            screenPts.add(
                Offset(
                    (p.x - camera.centerX) * zoom + halfW,
                    (p.y - camera.centerY) * zoom + halfH
                )
            )
            if (hasPressure) {
                screenPressures.add(if (p.pressure >= 0f) p.pressure.coerceIn(0.05f, 1f) else 0.5f)
            }
        }
        if (screenPts.size == 1) {
            val p = screenPts.first()
            screenPts.add(Offset(p.x + 1.2f, p.y + 0.6f))
            if (hasPressure) screenPressures.add(screenPressures.first())
        }
        val activePressures: List<Float>? = if (hasPressure && screenPressures.size == screenPts.size) screenPressures else null

        val drawBody: DrawScope.() -> Unit = {
            drawTactilePath(
                points = screenPts,
                tool = tool,
                colorArgb = colorArgb,
                color = AtelierPalette.colorFromArgb(colorArgb),
                screenWidth = (worldWidth * zoom).coerceAtLeast(1.1f),
                opacity = opacity.coerceIn(0.1f, 1f),
                seed = seed,
                zoom = zoom,
                blendMode = blendMode,
                richDetail = richSurfaceGrain,
                scratch = sc,
                pressures = activePressures
            )
        }
        if (stencil != null) {
            val clip = buildStencilScreenPath(stencil, camera, halfW, halfH, sc.stencilPath)
            clipPath(
                path = clip,
                clipOp = if (stencil.invert) ClipOp.Difference else ClipOp.Intersect
            ) {
                drawBody()
            }
        } else {
            drawBody()
        }
    }

    /**
     * Stamps only a newly appended world-point slice [startIndex..endIndex] for incremental
     * live spray sketching so long drags and hold-and-spray dwell stay O(1) per sample.
     */
    fun DrawScope.drawDraftSpraySlice(
        worldPoints: List<StrokePoint>,
        startIndex: Int,
        endIndex: Int,
        tool: DrawingTool,
        colorArgb: Long,
        worldWidth: Float,
        opacity: Float,
        seed: Long,
        camera: CameraState,
        richSurfaceGrain: Boolean = true,
        stencil: StencilMask? = null
    ) {
        if (worldPoints.isEmpty() || startIndex < 0 || endIndex < startIndex || endIndex >= worldPoints.size) return
        val halfW = size.width * 0.5f
        val halfH = size.height * 0.5f
        val zoom = camera.zoom
        val sc = scratch()
        val hasPressure = (startIndex..endIndex).any { worldPoints[it].pressure >= 0f }
        val screenPts = sc.screenPts
        val screenPressures = sc.screenPressures
        screenPts.clear()
        screenPressures.clear()
        val count = endIndex - startIndex + 1
        screenPts.ensureCapacity(count + 1)
        if (hasPressure) screenPressures.ensureCapacity(count + 1)
        for (i in startIndex..endIndex) {
            val p = worldPoints[i]
            screenPts.add(
                Offset(
                    (p.x - camera.centerX) * zoom + halfW,
                    (p.y - camera.centerY) * zoom + halfH
                )
            )
            if (hasPressure) {
                screenPressures.add(if (p.pressure >= 0f) p.pressure.coerceIn(0.05f, 1f) else 0.5f)
            }
        }
        if (screenPts.size == 1) {
            val p = screenPts.first()
            screenPts.add(Offset(p.x + 1.2f, p.y + 0.6f))
            if (hasPressure) screenPressures.add(screenPressures.first())
        }
        val activePressures: List<Float>? = if (hasPressure && screenPressures.size == screenPts.size) screenPressures else null
        val sliceSeed = seed xor (startIndex.toLong() * 2654435761L)
        val drawBody: DrawScope.() -> Unit = {
            drawTactilePath(
                points = screenPts,
                tool = tool,
                colorArgb = colorArgb,
                color = AtelierPalette.colorFromArgb(colorArgb),
                screenWidth = (worldWidth * zoom).coerceAtLeast(1.1f),
                opacity = opacity.coerceIn(0.1f, 1f),
                seed = sliceSeed,
                zoom = zoom,
                blendMode = StrokeBlendMode.NORMAL,
                richDetail = richSurfaceGrain,
                scratch = sc,
                pressures = activePressures
            )
        }
        if (stencil != null) {
            val clip = buildStencilScreenPath(stencil, camera, halfW, halfH, sc.stencilPath)
            clipPath(
                path = clip,
                clipOp = if (stencil.invert) ClipOp.Difference else ClipOp.Intersect
            ) {
                drawBody()
            }
        } else {
            drawBody()
        }
    }

    /**
     * Draws finalized C1-continuous quadratic midpoint segments for opaque non-spray strokes
     * from [fromVertex]..[toVertex] (exclusive of the live unfinalized tip) onto an incremental buffer.
     */
    fun DrawScope.drawDraftOpaqueSegments(
        worldPoints: List<StrokePoint>,
        fromVertex: Int,
        toVertex: Int,
        includeTipToEnd: Boolean,
        tool: DrawingTool,
        colorArgb: Long,
        worldWidth: Float,
        opacity: Float,
        seed: Long,
        camera: CameraState,
        richSurfaceGrain: Boolean = true,
        stencil: StencilMask? = null
    ) {
        val n = worldPoints.size
        if (n < 2) return
        val halfW = size.width * 0.5f
        val halfH = size.height * 0.5f
        val zoom = camera.zoom
        val sc = scratch()
        val path = sc.basePath
        path.rewind()
        var hasSegments = false

        fun sx(i: Int): Float = (worldPoints[i].x - camera.centerX) * zoom + halfW
        fun sy(i: Int): Float = (worldPoints[i].y - camera.centerY) * zoom + halfH

        if (fromVertex == 0 && toVertex >= 1) {
            val x0 = sx(0)
            val y0 = sy(0)
            val x1 = sx(1)
            val y1 = sy(1)
            path.moveTo(x0, y0)
            path.lineTo((x0 + x1) * 0.5f, (y0 + y1) * 0.5f)
            hasSegments = true
        }
        val loopStart = max(1, fromVertex)
        val loopEnd = min(toVertex, n - 2)
        for (i in loopStart..loopEnd) {
            val px = sx(i - 1)
            val py = sy(i - 1)
            val cx = sx(i)
            val cy = sy(i)
            val nx = sx(i + 1)
            val ny = sy(i + 1)
            path.moveTo((px + cx) * 0.5f, (py + cy) * 0.5f)
            path.quadraticTo(cx, cy, (cx + nx) * 0.5f, (cy + ny) * 0.5f)
            hasSegments = true
        }
        if (includeTipToEnd) {
            val prevX = sx(n - 2)
            val prevY = sy(n - 2)
            val lastX = sx(n - 1)
            val lastY = sy(n - 1)
            path.moveTo((prevX + lastX) * 0.5f, (prevY + lastY) * 0.5f)
            path.lineTo(lastX, lastY)
            hasSegments = true
        }
        if (!hasSegments) return

        val screenWidth = (worldWidth * zoom).coerceAtLeast(1.1f)
        val baseColor = AtelierPalette.colorFromArgb(colorArgb)
        val alpha = opacity.coerceIn(0.1f, 1f)
        val drawBody: DrawScope.() -> Unit = {
            if (tool == DrawingTool.STONE_SCRATCH && richSurfaceGrain && zoom >= 0.32f) {
                val bevelShift = (screenWidth * 0.45f).coerceAtLeast(0.8f)
                withTransform({ translate(left = bevelShift, top = bevelShift) }) {
                    drawPath(
                        path = path,
                        color = LimestonePaperLight.copy(alpha = 0.72f * alpha),
                        style = Stroke(width = screenWidth * 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
            drawPath(
                path = path,
                color = baseColor.copy(alpha = alpha),
                style = Stroke(
                    width = screenWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
            if (tool == DrawingTool.GOUACHE_PAINT && richSurfaceGrain && zoom >= 0.32f) {
                val ridgeShift = -screenWidth * 0.14f
                withTransform({ translate(left = ridgeShift, top = ridgeShift) }) {
                    drawPath(
                        path = path,
                        color = Color(0xFFFFFCF5).copy(alpha = 0.22f * alpha),
                        style = Stroke(
                            width = (screenWidth * 0.34f).coerceAtLeast(0.9f),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
        if (stencil != null) {
            val clip = buildStencilScreenPath(stencil, camera, halfW, halfH, sc.stencilPath)
            clipPath(
                path = clip,
                clipOp = if (stencil.invert) ClipOp.Difference else ClipOp.Intersect
            ) {
                drawBody()
            }
        } else {
            drawBody()
        }
    }

    data class StencilScreenHandles(
        val center: Offset,
        val screenRadius: Float,
        val cardHalf: Float,
        val moveHandle: Offset,
        val rotateHandle: Offset,
        val resizeHandle: Offset
    )

    fun computeStencilScreenHandles(
        stencil: StencilMask,
        camera: CameraState,
        halfW: Float,
        halfH: Float
    ): StencilScreenHandles {
        val zoom = camera.zoom
        val scx = (stencil.cx.toFloat() - camera.centerX) * zoom + halfW
        val scy = (stencil.cy.toFloat() - camera.centerY) * zoom + halfH
        val r = (stencil.size.toFloat() * zoom).coerceAtLeast(12f)
        val cardHalf = max(r * 1.42f, r + 30f)
        val rad = Math.toRadians(stencil.rotation)
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        fun localToScreen(lx: Float, ly: Float): Offset = Offset(
            scx + lx * cosR - ly * sinR,
            scy + lx * sinR + ly * cosR
        )
        return StencilScreenHandles(
            center = Offset(scx, scy),
            screenRadius = r,
            cardHalf = cardHalf,
            moveHandle = localToScreen(-cardHalf, -cardHalf),
            rotateHandle = localToScreen(0f, -cardHalf - 34f),
            resizeHandle = localToScreen(cardHalf, cardHalf)
        )
    }

    fun buildStencilScreenPath(
        stencil: StencilMask,
        camera: CameraState,
        halfW: Float,
        halfH: Float,
        outPath: Path = Path()
    ): Path {
        val zoom = camera.zoom
        val scx = (stencil.cx.toFloat() - camera.centerX) * zoom + halfW
        val scy = (stencil.cy.toFloat() - camera.centerY) * zoom + halfH
        val r = (stencil.size.toFloat() * zoom).coerceAtLeast(4f)
        val rad = Math.toRadians(stencil.rotation)
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        fun pt(lx: Float, ly: Float): Offset = Offset(
            scx + lx * cosR - ly * sinR,
            scy + lx * sinR + ly * cosR
        )
        outPath.rewind()
        val path = outPath
        when (stencil.stencilShape) {
            StencilShape.CIRCLE -> {
                val segs = 48
                for (i in 0 until segs) {
                    val a = (2.0 * PI * i) / segs
                    val p = pt((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                path.close()
            }
            StencilShape.SQUARE -> {
                val s = r * 0.86f
                val corners = arrayOf(
                    pt(-s, -s), pt(s, -s), pt(s, s), pt(-s, s)
                )
                path.moveTo(corners[0].x, corners[0].y)
                for (i in 1 until corners.size) path.lineTo(corners[i].x, corners[i].y)
                path.close()
            }
            StencilShape.TRIANGLE -> {
                val tr = r * 1.12f
                val v0 = pt(0f, -tr)
                val v1 = pt(tr * 0.8660254f, tr * 0.5f)
                val v2 = pt(-tr * 0.8660254f, tr * 0.5f)
                path.moveTo(v0.x, v0.y)
                path.lineTo(v1.x, v1.y)
                path.lineTo(v2.x, v2.y)
                path.close()
            }
            StencilShape.DIAMOND -> {
                val v0 = pt(0f, -r * 1.06f)
                val v1 = pt(r * 0.74f, 0f)
                val v2 = pt(0f, r * 1.06f)
                val v3 = pt(-r * 0.74f, 0f)
                path.moveTo(v0.x, v0.y)
                path.lineTo(v1.x, v1.y)
                path.lineTo(v2.x, v2.y)
                path.lineTo(v3.x, v3.y)
                path.close()
            }
            StencilShape.ARCH -> {
                val w = r * 0.78f
                val domeCy = -r * 0.16f
                val bottomY = r * 0.90f
                val bl = pt(-w, bottomY)
                path.moveTo(bl.x, bl.y)
                val arcSteps = 24
                for (i in 0..arcSteps) {
                    val a = PI + (PI * i) / arcSteps
                    val p = pt((cos(a) * w).toFloat(), domeCy + (sin(a) * w).toFloat())
                    path.lineTo(p.x, p.y)
                }
                val br = pt(w, bottomY)
                path.lineTo(br.x, br.y)
                path.close()
            }
            StencilShape.STAR -> {
                val inner = r * 0.42f
                for (i in 0 until 10) {
                    val a = -PI * 0.5 + (PI * i) / 5.0
                    val radI = if (i % 2 == 0) r else inner
                    val p = pt((cos(a) * radI).toFloat(), (sin(a) * radI).toFloat())
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                path.close()
            }
        }
        return path
    }

    fun DrawScope.drawActiveStencilOverlay(
        stencil: StencilMask,
        camera: CameraState,
        frostedBackdrop: ImageBitmap? = null,
        frostedOverlays: Boolean = true
    ) {
        val sc = scratch()
        val halfW = size.width * 0.5f
        val halfH = size.height * 0.5f
        val handles = computeStencilScreenHandles(stencil, camera, halfW, halfH)
        val cutoutPath = buildStencilScreenPath(stencil, camera, halfW, halfH, sc.stencilPath)

        val rad = Math.toRadians(stencil.rotation)
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val ch = handles.cardHalf
        fun localToScreen(lx: Float, ly: Float): Offset = Offset(
            handles.center.x + lx * cosR - ly * sinR,
            handles.center.y + lx * sinR + ly * cosR
        )

        val c0 = localToScreen(-ch, -ch)
        val c1 = localToScreen(ch, -ch)
        val c2 = localToScreen(ch, ch)
        val c3 = localToScreen(-ch, ch)
        val cardPath = sc.stencilCardPath.apply {
            rewind()
            moveTo(c0.x, c0.y)
            lineTo(c1.x, c1.y)
            lineTo(c2.x, c2.y)
            lineTo(c3.x, c3.y)
            close()
        }

        val useBlur = frostedOverlays && frostedBackdrop != null
        val fullCanvasIntSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        val craftTint = Color(0xFFD6C3A8)
        val mylarSheen = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFFFFFCF6).copy(alpha = 0.22f),
                0.5f to craftTint.copy(alpha = 0.04f),
                1.0f to Color(0xFFB6A082).copy(alpha = 0.14f)
            ),
            start = c0,
            end = c2
        )
        if (!stencil.invert) {
            // Frosted craft-mylar sheet with crisp unblurred cutout window showing the wall beneath
            clipPath(path = cardPath) {
                clipPath(path = cutoutPath, clipOp = ClipOp.Difference) {
                    if (useBlur) {
                        drawImage(
                            image = frostedBackdrop!!,
                            dstOffset = IntOffset.Zero,
                            dstSize = fullCanvasIntSize,
                            filterQuality = FilterQuality.Medium
                        )
                    }
                    drawPath(path = cardPath, color = craftTint.copy(alpha = if (useBlur) 0.44f else 0.56f))
                    drawPath(path = cardPath, brush = mylarSheen)
                }
            }
            drawPath(
                path = cardPath,
                color = EspressoInk.copy(alpha = 0.34f),
                style = Stroke(width = 1.6f)
            )
            drawPath(
                path = cutoutPath,
                color = TerracottaPrimary.copy(alpha = 0.88f),
                style = Stroke(
                    width = 2.0f,
                    pathEffect = stencilCutoutDashEffect
                )
            )
        } else {
            // Inverted shield card: protects the interior shape so you spray a glowing halo outside
            drawPath(
                path = cardPath,
                color = EspressoInk.copy(alpha = 0.22f),
                style = Stroke(
                    width = 1.2f,
                    pathEffect = stencilCardDashEffect
                )
            )
            clipPath(path = cutoutPath) {
                if (useBlur) {
                    drawImage(
                        image = frostedBackdrop!!,
                        dstOffset = IntOffset.Zero,
                        dstSize = fullCanvasIntSize,
                        filterQuality = FilterQuality.Medium
                    )
                }
                drawPath(path = cutoutPath, color = craftTint.copy(alpha = if (useBlur) 0.48f else 0.62f))
                drawPath(path = cutoutPath, brush = mylarSheen)
            }
            drawPath(
                path = cutoutPath,
                color = TerracottaPrimary.copy(alpha = 0.92f),
                style = Stroke(width = 2.2f)
            )
        }

        // Rotate stem from top edge of card to rotate handle
        val topMid = localToScreen(0f, -ch)
        drawLine(
            color = TerracottaPrimary.copy(alpha = 0.72f),
            start = topMid,
            end = handles.rotateHandle,
            strokeWidth = 2f
        )

        val knobOuterR = 16.5f
        val knobInnerR = 13.5f

        // Move handle (top-left corner — EspressoInk knob with 4-directional arrow)
        val mh = handles.moveHandle
        drawCircle(color = LimestonePaperLight, radius = knobOuterR, center = mh)
        drawCircle(color = EspressoInk, radius = knobInnerR, center = mh)
        val mLen = 7.0f
        val mHead = 2.6f
        val movePath = sc.basePath.apply {
            rewind()
            // Shafts
            moveTo(mh.x - mLen, mh.y); lineTo(mh.x + mLen, mh.y)
            moveTo(mh.x, mh.y - mLen); lineTo(mh.x, mh.y + mLen)
            // North arrowhead
            moveTo(mh.x - mHead, mh.y - mLen + mHead); lineTo(mh.x, mh.y - mLen); lineTo(mh.x + mHead, mh.y - mLen + mHead)
            // South arrowhead
            moveTo(mh.x - mHead, mh.y + mLen - mHead); lineTo(mh.x, mh.y + mLen); lineTo(mh.x + mHead, mh.y + mLen - mHead)
            // West arrowhead
            moveTo(mh.x - mLen + mHead, mh.y - mHead); lineTo(mh.x - mLen, mh.y); lineTo(mh.x - mLen + mHead, mh.y + mHead)
            // East arrowhead
            moveTo(mh.x + mLen - mHead, mh.y - mHead); lineTo(mh.x + mLen, mh.y); lineTo(mh.x + mLen - mHead, mh.y + mHead)
        }
        drawPath(
            path = movePath,
            color = LimestonePaperLight,
            style = Stroke(width = 1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Rotate handle (top stem — Terracotta knob with curved circular rotation arrow)
        val rh = handles.rotateHandle
        drawCircle(color = LimestonePaperLight, radius = knobOuterR, center = rh)
        drawCircle(color = TerracottaPrimary, radius = knobInnerR, center = rh)
        val rotArcR = 5.6f
        val rotStroke = Stroke(width = 1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(
            color = LimestonePaperLight,
            startAngle = 65f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(rh.x - rotArcR, rh.y - rotArcR),
            size = Size(rotArcR * 2f, rotArcR * 2f),
            style = rotStroke
        )
        val rotEndRad = Math.toRadians(335.0)
        val tipX = rh.x + cos(rotEndRad).toFloat() * rotArcR
        val tipY = rh.y + sin(rotEndRad).toFloat() * rotArcR
        val backX = sin(rotEndRad).toFloat()
        val backY = -cos(rotEndRad).toFloat()
        val normX = cos(rotEndRad).toFloat()
        val normY = sin(rotEndRad).toFloat()
        val rotHeadPath = sc.basePath.apply {
            rewind()
            moveTo(tipX + backX * 3.3f + normX * 2.4f, tipY + backY * 3.3f + normY * 2.4f)
            lineTo(tipX, tipY)
            lineTo(tipX + backX * 3.3f - normX * 2.4f, tipY + backY * 3.3f - normY * 2.4f)
        }
        drawPath(path = rotHeadPath, color = LimestonePaperLight, style = rotStroke)

        // Resize handle (bottom-right corner — OchreGold knob with diagonal two-directional arrow)
        val sh = handles.resizeHandle
        drawCircle(color = LimestonePaperLight, radius = knobOuterR, center = sh)
        drawCircle(color = OchreGold, radius = knobInnerR, center = sh)
        val diagRad = rad + PI * 0.25
        val ux = cos(diagRad).toFloat()
        val uy = sin(diagRad).toFloat()
        val vx = -uy
        val vy = ux
        val rLen = 6.5f
        val rBack = 3.1f
        val rWing = 2.8f
        val p1x = sh.x - ux * rLen
        val p1y = sh.y - uy * rLen
        val p2x = sh.x + ux * rLen
        val p2y = sh.y + uy * rLen
        val resizePath = sc.basePath.apply {
            rewind()
            moveTo(p1x, p1y); lineTo(p2x, p2y)
            moveTo(p1x + ux * rBack + vx * rWing, p1y + uy * rBack + vy * rWing)
            lineTo(p1x, p1y)
            lineTo(p1x + ux * rBack - vx * rWing, p1y + uy * rBack - vy * rWing)
            moveTo(p2x - ux * rBack + vx * rWing, p2y - uy * rBack + vy * rWing)
            lineTo(p2x, p2y)
            lineTo(p2x - ux * rBack - vx * rWing, p2y - uy * rBack - vy * rWing)
        }
        drawPath(
            path = resizePath,
            color = EspressoInk,
            style = Stroke(width = 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    private fun pressureWidthScale(p: Float, tool: DrawingTool = DrawingTool.GRAPHITE_PENCIL): Float {
        val clamped = p.coerceIn(0.05f, 1f)
        return if (tool == DrawingTool.TECHNICAL_PEN) {
            0.88f + 0.22f * clamped
        } else {
            0.30f + 1.05f * clamped.pow(0.85f)
        }
    }

    private fun pressureAlphaScale(p: Float, tool: DrawingTool): Float {
        val clamped = p.coerceIn(0.05f, 1f)
        return when (tool) {
            DrawingTool.GRAPHITE_PENCIL, DrawingTool.VINE_CHARCOAL, DrawingTool.STONE_SCRATCH, DrawingTool.BLUEPRINT_CHALK ->
                0.56f + 0.44f * clamped
            DrawingTool.TECHNICAL_PEN ->
                0.92f + 0.08f * clamped
            else -> 0.78f + 0.22f * clamped
        }
    }

    private fun DrawScope.drawPressuredSegments(
        points: List<Offset>,
        pressures: List<Float>,
        offsetX: Float,
        offsetY: Float,
        widthMul: Float,
        baseScreenWidth: Float,
        baseColor: Color,
        baseAlpha: Float,
        tool: DrawingTool,
        cap: StrokeCap,
        bm: BlendMode,
        modulateAlpha: Boolean = true
    ) {
        val shift = Offset(offsetX, offsetY)
        for (i in 0 until points.lastIndex) {
            val avgP = (pressures[i] + pressures[i + 1]) * 0.5f
            val w = max(0.9f, baseScreenWidth * widthMul * pressureWidthScale(avgP, tool))
            val alpha = (baseAlpha * if (modulateAlpha) pressureAlphaScale(avgP, tool) else 1f).coerceIn(0.04f, 1f)
            drawLine(
                color = baseColor.copy(alpha = alpha),
                start = points[i] + shift,
                end = points[i + 1] + shift,
                strokeWidth = w,
                cap = cap,
                blendMode = bm
            )
        }
    }

    private fun DrawScope.drawTactilePath(
        points: List<Offset>,
        tool: DrawingTool,
        colorArgb: Long,
        color: Color,
        screenWidth: Float,
        opacity: Float,
        seed: Long,
        zoom: Float,
        blendMode: StrokeBlendMode = StrokeBlendMode.NORMAL,
        richDetail: Boolean = true,
        scratch: RenderScratch = scratch(),
        pressures: List<Float>? = null
    ) {
        val hasPressure = pressures != null && pressures.size == points.size && points.size >= 2
        val basePath = buildSmoothPath(points, 0f, 0f, scratch.basePath)
        val phase = ((seed and 0xFFL).toFloat() / 255f) * 14f
        val bm: BlendMode = blendMode.composeBlendMode

        when (tool) {
            DrawingTool.STONE_SCRATCH -> {
                val bevel = max(1.1f, screenWidth * 0.34f)
                if (hasPressure && pressures != null) {
                    if (richDetail) {
                        drawPressuredSegments(
                            points, pressures, bevel, bevel, 0.78f, screenWidth,
                            Color(0xFFFFFDF8), 0.78f * opacity, tool, StrokeCap.Round, bm, modulateAlpha = false
                        )
                    }
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 0.85f, screenWidth,
                        color, 0.76f * opacity, tool, StrokeCap.Round, bm
                    )
                } else {
                    if (richDetail) {
                        val highlightPath = buildSmoothPath(points, bevel, bevel, scratch.auxPath)
                        drawPath(
                            path = highlightPath,
                            color = Color(0xFFFFFDF8).copy(alpha = 0.78f * opacity),
                            style = Stroke(
                                width = screenWidth * 0.78f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            ),
                            blendMode = bm
                        )
                    }
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = 0.68f * opacity),
                        style = Stroke(
                            width = screenWidth * 0.85f,
                            cap = StrokeCap.Butt,
                            join = StrokeJoin.Bevel
                        ),
                        blendMode = bm
                    )
                    if (richDetail) {
                        val jitterPath = buildJitteredScratchPath(points, seed, screenWidth * 0.28f, scratch.auxPath)
                        drawPath(
                            path = jitterPath,
                            color = color.copy(alpha = 0.92f * opacity),
                            style = Stroke(
                                width = max(0.9f, screenWidth * 0.45f),
                                cap = StrokeCap.Square,
                                join = StrokeJoin.Miter,
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(max(3f, 7f * zoom), max(1.2f, 2.5f * zoom), max(2f, 4f * zoom), max(1f, 2f * zoom)),
                                    phase
                                )
                            ),
                            blendMode = bm
                        )
                    }
                }
            }

            DrawingTool.GRAPHITE_PENCIL -> {
                if (hasPressure && pressures != null) {
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 1.0f, screenWidth,
                        color, (if (richDetail) 0.48f else 0.76f) * opacity, tool, StrokeCap.Round, bm
                    )
                    if (richDetail) {
                        drawPressuredSegments(
                            points, pressures, -screenWidth * 0.22f, screenWidth * 0.14f, 0.54f, screenWidth,
                            color, 0.36f * opacity, tool, StrokeCap.Round, bm
                        )
                        drawPressuredSegments(
                            points, pressures, screenWidth * 0.20f, -screenWidth * 0.16f, 0.48f, screenWidth,
                            color, 0.44f * opacity, tool, StrokeCap.Round, bm
                        )
                    }
                } else {
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = (if (richDetail) 0.42f else 0.74f) * opacity),
                        style = Stroke(
                            width = screenWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        ),
                        blendMode = bm
                    )
                    if (richDetail) {
                        val offsets = arrayOf(
                            Offset(-screenWidth * 0.24f, screenWidth * 0.16f),
                            Offset(screenWidth * 0.22f, -screenWidth * 0.18f),
                            Offset(0f, screenWidth * 0.08f)
                        )
                        val dashes = arrayOf(
                            floatArrayOf(max(2f, 4.5f * zoom), max(1.2f, 2.2f * zoom)),
                            floatArrayOf(max(1.5f, 3.0f * zoom), max(1.5f, 3.0f * zoom)),
                            floatArrayOf(max(3f, 6.0f * zoom), max(1.0f, 1.8f * zoom))
                        )
                        for (idx in offsets.indices) {
                            val strand = buildSmoothPath(points, offsets[idx].x, offsets[idx].y, scratch.auxPath)
                            drawPath(
                                path = strand,
                                color = color.copy(alpha = (0.36f + idx * 0.1f) * opacity),
                                style = Stroke(
                                    width = max(0.8f, screenWidth * 0.44f),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                    pathEffect = PathEffect.dashPathEffect(dashes[idx], phase + idx * 3.7f)
                                ),
                                blendMode = bm
                            )
                        }
                    }
                }
            }

            DrawingTool.VINE_CHARCOAL -> {
                if (hasPressure && pressures != null) {
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 1.55f, screenWidth,
                        color, 0.20f * opacity, tool, StrokeCap.Round, bm
                    )
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 1.04f, screenWidth,
                        color, 0.56f * opacity, tool, StrokeCap.Round, bm
                    )
                    if (richDetail) {
                        drawPressuredSegments(
                            points, pressures, screenWidth * 0.18f, -screenWidth * 0.14f, 0.62f, screenWidth,
                            color, 0.48f * opacity, tool, StrokeCap.Round, bm
                        )
                        drawCharcoalDust(points, color.copy(alpha = 0.34f * opacity), screenWidth, seed, bm)
                    }
                } else {
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = 0.18f * opacity),
                        style = Stroke(
                            width = screenWidth * 1.65f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        ),
                        blendMode = bm
                    )
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = (if (richDetail) 0.48f else 0.72f) * opacity),
                        style = Stroke(
                            width = screenWidth * 1.05f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = if (richDetail) {
                                PathEffect.dashPathEffect(
                                    floatArrayOf(max(3f, 5f * zoom), max(1.5f, 2.4f * zoom)),
                                    phase
                                )
                            } else null
                        ),
                        blendMode = bm
                    )
                    if (richDetail) {
                        val fiber = buildSmoothPath(points, screenWidth * 0.2f, -screenWidth * 0.15f, scratch.auxPath)
                        drawPath(
                            path = fiber,
                            color = color.copy(alpha = 0.56f * opacity),
                            style = Stroke(
                                width = screenWidth * 0.62f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(max(2f, 3.2f * zoom), max(2f, 3.2f * zoom)),
                                    phase + 5f
                                )
                            ),
                            blendMode = bm
                        )
                        drawCharcoalDust(points, color.copy(alpha = 0.34f * opacity), screenWidth, seed, bm)
                    }
                }
            }

            DrawingTool.FELT_MARKER -> {
                if (hasPressure && pressures != null) {
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 1.0f, screenWidth,
                        color, 0.56f * opacity, tool, StrokeCap.Square, bm
                    )
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 0.72f, screenWidth,
                        color, 0.36f * opacity, tool, StrokeCap.Round, bm
                    )
                } else {
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = 0.54f * opacity),
                        style = Stroke(
                            width = screenWidth,
                            cap = StrokeCap.Square,
                            join = StrokeJoin.Round
                        ),
                        blendMode = bm
                    )
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = 0.34f * opacity),
                        style = Stroke(
                            width = screenWidth * 0.72f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        ),
                        blendMode = bm
                    )
                }
            }

            DrawingTool.SUMI_BRUSH -> {
                if (richDetail || hasPressure) {
                    for (i in 0 until points.lastIndex) {
                        val a = points[i]
                        val b = points[i + 1]
                        val dist = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
                        val velocityFactor = (1.32f - (dist / (32f * zoom.coerceAtLeast(0.5f)))).coerceIn(0.38f, 1.32f)
                        val endTaper = if (i == 0 || i == points.lastIndex - 1) 0.65f else 1f
                        val segWidth: Float
                        val segAlpha: Float
                        if (hasPressure && pressures != null) {
                            val avgP = (pressures[i] + pressures[i + 1]) * 0.5f
                            val pScale = pressureWidthScale(avgP)
                            val blended = pScale * 0.72f + (velocityFactor * endTaper) * 0.28f
                            segWidth = max(1.0f, screenWidth * blended)
                            segAlpha = (opacity * (0.76f + 0.24f * avgP)).coerceIn(0.08f, 1f)
                        } else {
                            segWidth = max(1.2f, screenWidth * velocityFactor * endTaper)
                            segAlpha = opacity
                        }
                        drawLine(
                            color = color.copy(alpha = segAlpha),
                            start = a,
                            end = b,
                            strokeWidth = segWidth,
                            cap = StrokeCap.Round,
                            blendMode = bm
                        )
                    }
                    if (richDetail) {
                        val bristle = buildSmoothPath(points, screenWidth * 0.28f, screenWidth * 0.2f, scratch.auxPath)
                        drawPath(
                            path = bristle,
                            color = color.copy(alpha = 0.32f * opacity),
                            style = Stroke(
                                width = max(0.8f, screenWidth * 0.22f),
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(max(4f, 9f * zoom), max(3f, 6f * zoom)),
                                    phase
                                )
                            ),
                            blendMode = bm
                        )
                    }
                } else {
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = opacity),
                        style = Stroke(
                            width = screenWidth * 0.92f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        ),
                        blendMode = bm
                    )
                }
            }

            DrawingTool.GOUACHE_PAINT -> {
                if (hasPressure && pressures != null) {
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 1.0f, screenWidth,
                        color, opacity, tool, StrokeCap.Round, bm
                    )
                    if (richDetail) {
                        drawPressuredSegments(
                            points, pressures, -screenWidth * 0.16f, -screenWidth * 0.16f, 0.26f, screenWidth,
                            Color.White, 0.24f * opacity, tool, StrokeCap.Round, bm, modulateAlpha = false
                        )
                        drawPressuredSegments(
                            points, pressures, screenWidth * 0.14f, screenWidth * 0.12f, 0.15f, screenWidth,
                            Color.Black, 0.12f * opacity, tool, StrokeCap.Round, bm, modulateAlpha = false
                        )
                    }
                } else {
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = opacity),
                        style = Stroke(
                            width = screenWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        ),
                        blendMode = bm
                    )
                    if (richDetail) {
                        val ridge = buildSmoothPath(points, -screenWidth * 0.18f, -screenWidth * 0.18f, scratch.auxPath)
                        drawPath(
                            path = ridge,
                            color = Color.White.copy(alpha = 0.24f * opacity),
                            style = Stroke(
                                width = max(1.2f, screenWidth * 0.24f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            ),
                            blendMode = bm
                        )
                        val groove = buildSmoothPath(points, screenWidth * 0.16f, screenWidth * 0.14f, scratch.auxPath)
                        drawPath(
                            path = groove,
                            color = Color.Black.copy(alpha = 0.12f * opacity),
                            style = Stroke(
                                width = max(1.0f, screenWidth * 0.14f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            ),
                            blendMode = bm
                        )
                    }
                }
            }

            DrawingTool.TECHNICAL_PEN -> {
                if (hasPressure && pressures != null) {
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 1.0f, screenWidth,
                        color, opacity, tool, StrokeCap.Round, bm
                    )
                } else {
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = opacity),
                        style = Stroke(width = screenWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        blendMode = bm
                    )
                    if (richDetail) {
                        drawPath(
                            path = basePath,
                            color = color.copy(alpha = (opacity * 0.45f).coerceAtMost(1f)),
                            style = Stroke(width = max(0.6f, screenWidth * 0.48f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            blendMode = bm
                        )
                    }
                }
            }

            DrawingTool.BLUEPRINT_CHALK -> {
                if (hasPressure && pressures != null) {
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 1.04f, screenWidth,
                        color, 0.56f * opacity, tool, StrokeCap.Round, bm
                    )
                    drawPressuredSegments(
                        points, pressures, 0f, 0f, 0.54f, screenWidth,
                        color, 0.82f * opacity, tool, StrokeCap.Round, bm
                    )
                } else {
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = 0.56f * opacity),
                        style = Stroke(width = screenWidth * 1.04f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        blendMode = bm
                    )
                    drawPath(
                        path = basePath,
                        color = color.copy(alpha = 0.82f * opacity),
                        style = Stroke(width = screenWidth * 0.54f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        blendMode = bm
                    )
                }
                if (richDetail) {
                    val dustColor = color.copy(alpha = 0.34f * opacity)
                    var h = seed xor 0x6B3A5519L
                    val step = max(1, points.size / 48)
                    val r = max(0.6f, screenWidth * 0.14f)
                    var i = 0
                    while (i < points.size) {
                        h = nextHash(h)
                        val rx = (((h and 0xFFL) / 255f) - 0.5f) * screenWidth * 0.92f
                        h = nextHash(h)
                        val ry = (((h and 0xFFL) / 255f) - 0.5f) * screenWidth * 0.92f
                        drawCircle(
                            color = dustColor,
                            radius = r,
                            center = Offset(points[i].x + rx, points[i].y + ry),
                            blendMode = bm
                        )
                        i += step
                    }
                }
            }

            DrawingTool.SPRAY_FINE -> {
                drawSprayAerosol(
                    points = points,
                    tool = tool,
                    colorArgb = colorArgb,
                    color = color,
                    screenWidth = screenWidth,
                    opacity = opacity,
                    seed = seed,
                    blendMode = bm,
                    richDetail = richDetail,
                    coreAlpha = 0.24f,
                    haloSpread = 1.15f,
                    dropletsPerSample = 11,
                    spatterChance = 0.06f,
                    scratch = scratch,
                    pressures = pressures
                )
            }

            DrawingTool.SPRAY_MIST -> {
                drawSprayAerosol(
                    points = points,
                    tool = tool,
                    colorArgb = colorArgb,
                    color = color,
                    screenWidth = screenWidth,
                    opacity = opacity,
                    seed = seed,
                    blendMode = bm,
                    richDetail = richDetail,
                    coreAlpha = 0.11f,
                    haloSpread = 1.65f,
                    dropletsPerSample = 14,
                    spatterChance = 0.02f,
                    scratch = scratch,
                    pressures = pressures
                )
            }

            DrawingTool.SPRAY_FAT -> {
                drawSprayAerosol(
                    points = points,
                    tool = tool,
                    colorArgb = colorArgb,
                    color = color,
                    screenWidth = screenWidth,
                    opacity = opacity,
                    seed = seed,
                    blendMode = bm,
                    richDetail = richDetail,
                    coreAlpha = 0.26f,
                    haloSpread = 1.48f,
                    dropletsPerSample = 16,
                    spatterChance = 0.14f,
                    scratch = scratch,
                    pressures = pressures
                )
            }
        }
    }

    private fun DrawScope.drawSprayAerosol(
        points: List<Offset>,
        tool: DrawingTool,
        colorArgb: Long,
        color: Color,
        screenWidth: Float,
        opacity: Float,
        seed: Long,
        blendMode: BlendMode,
        richDetail: Boolean,
        coreAlpha: Float,
        haloSpread: Float,
        dropletsPerSample: Int,
        spatterChance: Float,
        scratch: RenderScratch,
        pressures: List<Float>? = null
    ) {
        val radius = max(3f, screenWidth * 0.55f)
        val stepPx = max(3.0f, radius * 0.42f)
        val maxSamples = if (richDetail) 220 else 95
        val hasPressure = pressures != null && pressures.size == points.size
        val samples = scratch.spraySamples
        val samplePressures = scratch.spraySamplePressures
        samples.clear()
        samplePressures.clear()
        samples.add(points.first())
        if (hasPressure && pressures != null) samplePressures.add(pressures.first())
        var accum = 0f
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val pa = if (hasPressure && pressures != null) pressures[i - 1] else -1f
            val pb = if (hasPressure && pressures != null) pressures[i] else -1f
            val dx = b.x - a.x
            val dy = b.y - a.y
            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (dist < 0.8f) {
                if (samples.size < maxSamples) {
                    samples.add(b)
                    if (hasPressure) samplePressures.add(pb)
                }
                continue
            }
            var d = stepPx - accum
            while (d <= dist && samples.size < maxSamples) {
                val t = d / dist
                samples.add(Offset(a.x + dx * t, a.y + dy * t))
                if (hasPressure) samplePressures.add(pa + (pb - pa) * t)
                d += stepPx
            }
            accum = (dist - (d - stepPx)).coerceAtLeast(0f)
        }

        val variants = getOrBuildSprayStamps(
            tool = tool,
            colorArgb = colorArgb,
            color = color,
            richDetail = richDetail,
            coreAlpha = coreAlpha,
            haloSpread = haloSpread,
            dropletsPerSample = dropletsPerSample,
            spatterChance = spatterChance,
            density = this,
            layoutDirection = layoutDirection,
            sc = scratch
        )
        val drawR = (radius * haloSpread) / 0.88f
        val safeAlpha = opacity.coerceIn(0.12f, 1f)
        var h = seed xor 0x517CC1B727220A95L
        for (i in 0 until samples.size) {
            val s = samples[i]
            val p = if (hasPressure && i < samplePressures.size) samplePressures[i].coerceIn(0.05f, 1f) else -1f
            val pRadiusMul = if (p >= 0f) 0.48f + 0.72f * p else 1f
            val pAlphaMul = if (p >= 0f) 0.52f + 0.48f * p else 1f
            h = nextHash(h)
            val sprite = variants[((h ushr 8) and 0x7FFFFFFFL).toInt() % variants.size]
            h = nextHash(h)
            val jitterScale = (0.92f + ((h and 0xFFL).toFloat() / 255f) * 0.16f) * pRadiusMul
            val r = drawR * jitterScale
            val diam = (r * 2f).roundToInt().coerceAtLeast(2)
            drawImage(
                image = sprite,
                dstOffset = IntOffset((s.x - r).roundToInt(), (s.y - r).roundToInt()),
                dstSize = IntSize(diam, diam),
                alpha = (safeAlpha * pAlphaMul).coerceIn(0.06f, 1f),
                blendMode = blendMode
            )
        }
    }

    private fun DrawScope.drawCharcoalDust(
        points: List<Offset>,
        dustColor: Color,
        screenWidth: Float,
        seed: Long,
        blendMode: BlendMode
    ) {
        var h = seed xor 0x9E3779B9L
        val step = max(1, points.size / 42)
        var i = 0
        while (i < points.size) {
            val p = points[i]
            h = nextHash(h)
            val rx = (((h and 0xFFL) / 255f) - 0.5f) * screenWidth * 1.8f
            h = nextHash(h)
            val ry = (((h and 0xFFL) / 255f) - 0.5f) * screenWidth * 1.8f
            val r = max(0.8f, screenWidth * 0.14f)
            drawCircle(
                color = dustColor,
                radius = r,
                center = Offset(p.x + rx, p.y + ry),
                blendMode = blendMode
            )
            i += step
        }
    }

    private fun buildSmoothPath(points: List<Offset>, dx: Float, dy: Float, target: Path = Path()): Path {
        target.rewind()
        if (points.isEmpty()) return target
        val first = points.first()
        target.moveTo(first.x + dx, first.y + dy)
        if (points.size == 2) {
            target.lineTo(points[1].x + dx, points[1].y + dy)
            return target
        }
        for (i in 1 until points.lastIndex) {
            val curr = points[i]
            val next = points[i + 1]
            val midX = (curr.x + next.x) * 0.5f + dx
            val midY = (curr.y + next.y) * 0.5f + dy
            target.quadraticTo(curr.x + dx, curr.y + dy, midX, midY)
        }
        val last = points.last()
        target.lineTo(last.x + dx, last.y + dy)
        return target
    }

    private fun buildJitteredScratchPath(
        points: List<Offset>,
        seed: Long,
        jitterAmplitude: Float,
        target: Path = Path()
    ): Path {
        target.rewind()
        if (points.isEmpty()) return target
        var h = seed xor 0x3C6EF372L
        target.moveTo(points.first().x, points.first().y)
        for (i in 1 until points.size) {
            h = nextHash(h)
            val jx = (((h and 0xFFL) / 255f) - 0.5f) * 2f * jitterAmplitude
            h = nextHash(h)
            val jy = (((h and 0xFFL) / 255f) - 0.5f) * 2f * jitterAmplitude
            target.lineTo(points[i].x + jx, points[i].y + jy)
        }
        return target
    }

    private fun nextHash(x: Long): Long {
        var v = x - 0x61C8864680B583EBL
        v = (v xor (v ushr 30)) * -0x40a7b892e31b1a47L
        v = (v xor (v ushr 27)) * -0x6b2fb644ecceee15L
        return v xor (v ushr 31)
    }
}
