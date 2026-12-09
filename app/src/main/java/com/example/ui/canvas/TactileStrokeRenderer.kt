package com.example.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.data.AtelierPalette
import com.example.data.DrawingTool
import com.example.data.StrokeBlendMode
import com.example.data.StrokePoint
import com.example.data.WALL_SECTOR_SIZE
import com.example.data.WallStroke
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestoneGridMajor
import com.example.ui.theme.LimestoneGridMinor
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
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

    fun DrawScope.drawInfiniteWallSurface(
        camera: CameraState,
        richSurfaceGrain: Boolean = true,
        gridStyle: WallGridStyle = WallGridStyle.SQUARE
    ) {
        // Warm gallery sunlit limestone gradient base
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(LimestonePaperLight, LimestoneCanvas),
                center = Offset(size.width * 0.5f, size.height * 0.35f),
                radius = max(size.width, size.height) * 0.9f
            )
        )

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
                val minorColor = LimestoneGridMinor.copy(alpha = minorAlpha)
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
                val sectorLineColor = LimestoneGridMajor.copy(alpha = 0.92f)

                var sxWorld = sectorStartX
                while (sxWorld <= worldRight) {
                    val sx = (sxWorld - camera.centerX) * zoom + halfW
                    drawLine(
                        color = sectorLineColor,
                        start = Offset(sx, 0f),
                        end = Offset(sx, size.height),
                        strokeWidth = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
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
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                    syWorld += WALL_SECTOR_SIZE
                }
            }

            WallGridStyle.DOTS -> {
                val dotColor = Color(0xFF8C7E6B).copy(alpha = (minorAlpha * 0.58f).coerceIn(0.24f, 0.48f))
                val majorDotColor = TerracottaPrimary.copy(alpha = 0.34f)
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
                val triColor = LimestoneGridMinor.copy(alpha = (minorAlpha * 0.96f).coerceIn(0.36f, 0.78f))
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

        // Tactile deterministic limestone/cotton paper grain specks anchored to world coordinates
        val grainTile = 160f
        if (richSurfaceGrain && zoom >= 0.35f) {
            val gStartX = floor(worldLeft / grainTile).toInt()
            val gEndX = floor(worldRight / grainTile).toInt()
            val gStartY = floor(worldTop / grainTile).toInt()
            val gEndY = floor(worldBottom / grainTile).toInt()
            val maxTiles = 22
            if ((gEndX - gStartX) <= maxTiles && (gEndY - gStartY) <= maxTiles) {
                val grainDark = Color(0xFF9C907E).copy(alpha = 0.14f)
                val grainLight = Color(0xFFFFFFFF).copy(alpha = 0.28f)
                for (tx in gStartX..gEndX) {
                    for (ty in gStartY..gEndY) {
                        var h = (tx * 73856093L) xor (ty * 19349663L) xor 0x5A17L
                        for (i in 0 until 5) {
                            h = nextHash(h)
                            val fx = ((h ushr 8) and 0xFFL) / 255f
                            h = nextHash(h)
                            val fy = ((h ushr 8) and 0xFFL) / 255f
                            val wx = (tx + fx) * grainTile
                            val wy = (ty + fy) * grainTile
                            val px = (wx - camera.centerX) * zoom + halfW
                            val py = (wy - camera.centerY) * zoom + halfH
                            val radius = (0.8f + (i % 2) * 0.55f) * zoom.coerceIn(0.6f, 1.8f)
                            drawCircle(
                                color = if (i % 3 == 0) grainLight else grainDark,
                                radius = radius,
                                center = Offset(px, py)
                            )
                        }
                    }
                }
            }
        }

        // Origin (0, 0) subtle brass studio registration crosshair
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

        // Zoom-adaptive LOD decimation: skip sub-pixel vertices when zoomed out for 60fps scaling
        val minStepPx = when {
            zoom < 0.35f -> 2.8f
            zoom < 0.65f -> 1.6f
            else -> 0f
        }
        val minStepSq = minStepPx * minStepPx

        val screenPts = ArrayList<Offset>(count)
        var lastAddedX = Float.NaN
        var lastAddedY = Float.NaN
        for (i in 0 until count) {
            val sx = (stroke.pointsX[i].toFloat() - camera.centerX) * zoom + halfW
            val sy = (stroke.pointsY[i].toFloat() - camera.centerY) * zoom + halfH
            val isEndpoint = i == 0 || i == count - 1
            if (isEndpoint || minStepSq <= 0f) {
                screenPts.add(Offset(sx, sy))
                lastAddedX = sx
                lastAddedY = sy
            } else {
                val dx = sx - lastAddedX
                val dy = sy - lastAddedY
                if (dx * dx + dy * dy >= minStepSq) {
                    screenPts.add(Offset(sx, sy))
                    lastAddedX = sx
                    lastAddedY = sy
                }
            }
        }
        if (screenPts.size < 2) return

        drawTactilePath(
            points = screenPts,
            tool = stroke.tool,
            color = AtelierPalette.colorFromArgb(stroke.colorArgb),
            screenWidth = (stroke.strokeWidth.toFloat() * zoom).coerceAtLeast(1.1f),
            opacity = stroke.opacity.toFloat().coerceIn(0.1f, 1f),
            seed = stroke.seed,
            zoom = zoom,
            blendMode = stroke.strokeBlendMode,
            richDetail = richSurfaceGrain && zoom >= 0.32f
        )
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
        richSurfaceGrain: Boolean = true
    ) {
        if (worldPoints.isEmpty()) return
        val halfW = size.width * 0.5f
        val halfH = size.height * 0.5f
        val zoom = camera.zoom

        val screenPts = ArrayList<Offset>(worldPoints.size + 1)
        for (p in worldPoints) {
            screenPts.add(
                Offset(
                    (p.x - camera.centerX) * zoom + halfW,
                    (p.y - camera.centerY) * zoom + halfH
                )
            )
        }
        if (screenPts.size == 1) {
            val p = screenPts.first()
            screenPts.add(Offset(p.x + 1.2f, p.y + 0.6f))
        }

        drawTactilePath(
            points = screenPts,
            tool = tool,
            color = AtelierPalette.colorFromArgb(colorArgb),
            screenWidth = (worldWidth * zoom).coerceAtLeast(1.1f),
            opacity = opacity.coerceIn(0.1f, 1f),
            seed = seed,
            zoom = zoom,
            blendMode = blendMode,
            richDetail = richSurfaceGrain
        )
    }

    private fun DrawScope.drawTactilePath(
        points: List<Offset>,
        tool: DrawingTool,
        color: Color,
        screenWidth: Float,
        opacity: Float,
        seed: Long,
        zoom: Float,
        blendMode: StrokeBlendMode = StrokeBlendMode.NORMAL,
        richDetail: Boolean = true
    ) {
        val basePath = buildSmoothPath(points, 0f, 0f)
        val phase = ((seed and 0xFFL).toFloat() / 255f) * 14f
        val bm: BlendMode = blendMode.composeBlendMode

        when (tool) {
            DrawingTool.STONE_SCRATCH -> {
                val bevel = max(1.1f, screenWidth * 0.34f)
                // Sunlit carved highlight lip
                if (richDetail) {
                    val highlightPath = buildSmoothPath(points, bevel, bevel)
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
                // Deep incised shadow groove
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
                // Micro-chatter scratched grain score line
                if (richDetail) {
                    val jitterPath = buildJitteredScratchPath(points, seed, screenWidth * 0.28f)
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

            DrawingTool.GRAPHITE_PENCIL -> {
                // Soft dry core catching paper tooth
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
                    // Three deterministic multi-grain graphite strands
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
                        val strand = buildSmoothPath(points, offsets[idx].x, offsets[idx].y)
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

            DrawingTool.VINE_CHARCOAL -> {
                // Dusty velvety halo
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
                // Broken grainy charcoal body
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
                    // Second offset textured fiber
                    val fiber = buildSmoothPath(points, screenWidth * 0.2f, -screenWidth * 0.15f)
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
                    // Scattered organic charcoal dust speckles
                    drawCharcoalDust(points, color.copy(alpha = 0.34f * opacity), screenWidth, seed, bm)
                }
            }

            DrawingTool.FELT_MARKER -> {
                // Translucent layered alcohol marker pass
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
                // Saturated center ink channel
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

            DrawingTool.SUMI_BRUSH -> {
                if (richDetail) {
                    // Expressive velocity-sensitive calligraphic segments
                    for (i in 0 until points.lastIndex) {
                        val a = points[i]
                        val b = points[i + 1]
                        val dist = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
                        val velocityFactor = (1.32f - (dist / (32f * zoom.coerceAtLeast(0.5f)))).coerceIn(0.38f, 1.32f)
                        val endTaper = if (i == 0 || i == points.lastIndex - 1) 0.65f else 1f
                        val segWidth = max(1.2f, screenWidth * velocityFactor * endTaper)
                        drawLine(
                            color = color.copy(alpha = opacity),
                            start = a,
                            end = b,
                            strokeWidth = segWidth,
                            cap = StrokeCap.Round,
                            blendMode = bm
                        )
                    }
                    // Delicate dry-brush outer bristle streak
                    val bristle = buildSmoothPath(points, screenWidth * 0.28f, screenWidth * 0.2f)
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
                // Opaque creamy matte gouache pigment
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
                    // Tactile impasto highlight ridge along upper left lip
                    val ridge = buildSmoothPath(points, -screenWidth * 0.18f, -screenWidth * 0.18f)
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
                    // Subtle paint bristle groove
                    val groove = buildSmoothPath(points, screenWidth * 0.16f, screenWidth * 0.14f)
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

    private fun buildSmoothPath(points: List<Offset>, dx: Float, dy: Float): Path {
        val path = Path()
        if (points.isEmpty()) return path
        val first = points.first()
        path.moveTo(first.x + dx, first.y + dy)
        if (points.size == 2) {
            path.lineTo(points[1].x + dx, points[1].y + dy)
            return path
        }
        for (i in 1 until points.lastIndex) {
            val curr = points[i]
            val next = points[i + 1]
            val midX = (curr.x + next.x) * 0.5f + dx
            val midY = (curr.y + next.y) * 0.5f + dy
            path.quadraticTo(curr.x + dx, curr.y + dy, midX, midY)
        }
        val last = points.last()
        path.lineTo(last.x + dx, last.y + dy)
        return path
    }

    private fun buildJitteredScratchPath(
        points: List<Offset>,
        seed: Long,
        jitterAmplitude: Float
    ): Path {
        val path = Path()
        if (points.isEmpty()) return path
        var h = seed xor 0x3C6EF372L
        path.moveTo(points.first().x, points.first().y)
        for (i in 1 until points.size) {
            h = nextHash(h)
            val jx = (((h and 0xFFL) / 255f) - 0.5f) * 2f * jitterAmplitude
            h = nextHash(h)
            val jy = (((h and 0xFFL) / 255f) - 0.5f) * 2f * jitterAmplitude
            path.lineTo(points[i].x + jx, points[i].y + jy)
        }
        return path
    }

    private fun nextHash(x: Long): Long {
        var v = x - 0x61C8864680B583EBL
        v = (v xor (v ushr 30)) * -0x40a7b892e31b1a47L
        v = (v xor (v ushr 27)) * -0x6b2fb644ecceee15L
        return v xor (v ushr 31)
    }
}
