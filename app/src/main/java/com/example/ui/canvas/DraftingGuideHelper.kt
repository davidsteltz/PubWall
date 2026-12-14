package com.example.ui.canvas

import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.data.DraftingGuide
import com.example.data.DraftingGuideType
import com.example.data.StrokePoint
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class DraftingGuideHandle {
    MOVE,
    ROTATE,
    RESIZE
}

data class DraftingGuideScreenHandles(
    val center: Offset,
    val screenSize: Float,
    val halfThickScreen: Float,
    val halfThickWorld: Float,
    val moveHandle: Offset,
    val rotateHandle: Offset?,
    val resizeHandle: Offset,
    val resizeAxisRad: Float
)

enum class DraftingSnapMode {
    RULER_EDGE,
    PROTRACTOR_ARC,
    PROTRACTOR_BASE,
    COMPASS_ARC
}

class DraftingGuideSnapSession(
    val mode: DraftingSnapMode,
    val edgeSign: Int = 1,
    val halfThickWorld: Float = 24f,
    val startAngle: Float = 0f,
    var lastAngle: Float = 0f,
    var unwrappedAngle: Float = 0f,
    var sweptDeg: Int = 0,
    val startPoint: StrokePoint
)

object DraftingGuideHelper {

    private val compassDashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)
    private val blueprintAcrylicFrosted = Color(0x8AE8F0F8)
    private val blueprintAcrylicSolid = Color(0xC7E8F0F8)
    private val protractorAcrylicFrosted = Color(0x85E8F0F8)
    private val protractorAcrylicSolid = Color(0xC2E8F0F8)
    private val blueprintSlateStroke = Color(0xD6263F5E)
    private val blueprintSlateSoft = Color(0x9E263F5E)
    private val blueprintSlateKnob = Color(0xFF2D4B73)
    private val blueprintBadgeBgFrosted = Color(0xCC1F2937)
    private val blueprintBadgeBgSolid = Color(0xEB1F2937)
    private val brassHairline = Color(0x5EB88634)

    private val badgeTextPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#FBF8F2")
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = AndroidPaint.Align.CENTER
    }

    private val degreeTextPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(210, 38, 63, 94)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = AndroidPaint.Align.CENTER
    }

    fun snapAngleWithMagnet(angleDeg: Float, stepDeg: Float = 15f, magnetDeg: Float = 3.0f): Float {
        val norm = ((((angleDeg % 360f) + 540f) % 360f) - 180f)
        val nearest = (norm / stepDeg).roundToInt() * stepDeg
        if (abs(norm - nearest) <= magnetDeg) {
            return if (nearest <= -180f) 180f else nearest
        }
        return (norm * 10f).roundToInt() / 10f
    }

    fun computeHandles(
        guide: DraftingGuide,
        camera: CameraState,
        halfW: Float,
        halfH: Float
    ): DraftingGuideScreenHandles {
        val zoom = camera.zoom.coerceAtLeast(0.05f)
        val scx = (guide.cx - camera.centerX) * zoom + halfW
        val scy = (guide.cy - camera.centerY) * zoom + halfH
        val screenSize = max(28f, guide.size * zoom)
        val rad = Math.toRadians(guide.rotation.toDouble()).toFloat()
        val cosR = cos(rad)
        val sinR = sin(rad)
        fun localToScreen(lx: Float, ly: Float) = Offset(
            scx + lx * cosR - ly * sinR,
            scy + lx * sinR + ly * cosR
        )

        val halfThickScreen = (screenSize * 0.145f).coerceIn(26f, 42f)
        val halfThickWorld = halfThickScreen / zoom
        val stemGap = 44f

        return when (guide.guideType) {
            DraftingGuideType.RULER -> DraftingGuideScreenHandles(
                center = Offset(scx, scy),
                screenSize = screenSize,
                halfThickScreen = halfThickScreen,
                halfThickWorld = halfThickWorld,
                moveHandle = localToScreen(-screenSize, 0f),
                rotateHandle = localToScreen(0f, -halfThickScreen - stemGap),
                resizeHandle = localToScreen(screenSize, 0f),
                resizeAxisRad = rad
            )
            DraftingGuideType.PROTRACTOR -> DraftingGuideScreenHandles(
                center = Offset(scx, scy),
                screenSize = screenSize,
                halfThickScreen = halfThickScreen,
                halfThickWorld = halfThickWorld,
                moveHandle = Offset(scx, scy),
                rotateHandle = localToScreen(0f, -screenSize - stemGap),
                resizeHandle = localToScreen(screenSize, 0f),
                resizeAxisRad = rad
            )
            DraftingGuideType.COMPASS -> DraftingGuideScreenHandles(
                center = Offset(scx, scy),
                screenSize = screenSize,
                halfThickScreen = halfThickScreen,
                halfThickWorld = halfThickWorld,
                moveHandle = Offset(scx, scy),
                rotateHandle = null,
                resizeHandle = localToScreen(screenSize, 0f),
                resizeAxisRad = rad
            )
        }
    }

    fun hitTestHandle(
        guide: DraftingGuide,
        screenPoint: Offset,
        camera: CameraState,
        halfW: Float,
        halfH: Float,
        hitRadiusPx: Float = 44f
    ): DraftingGuideHandle? {
        val handles = computeHandles(guide, camera, halfW, halfH)
        if ((screenPoint - handles.moveHandle).getDistance() <= hitRadiusPx) {
            return DraftingGuideHandle.MOVE
        }
        val rh = handles.rotateHandle
        if (rh != null && (screenPoint - rh).getDistance() <= hitRadiusPx) {
            return DraftingGuideHandle.ROTATE
        }
        if ((screenPoint - handles.resizeHandle).getDistance() <= hitRadiusPx) {
            return DraftingGuideHandle.RESIZE
        }
        return null
    }

    fun beginSnap(
        guide: DraftingGuide,
        worldPt: StrokePoint,
        camera: CameraState,
        snapTolerancePx: Float = 42f
    ): DraftingGuideSnapSession? {
        val zoom = camera.zoom.coerceAtLeast(0.05f)
        val tolWorld = snapTolerancePx / zoom
        val rad = Math.toRadians(guide.rotation.toDouble()).toFloat()
        val cosR = cos(rad)
        val sinR = sin(rad)
        val dx = worldPt.x - guide.cx
        val dy = worldPt.y - guide.cy
        val lx = dx * cosR + dy * sinR
        val ly = -dx * sinR + dy * cosR
        val size = guide.size

        return when (guide.guideType) {
            DraftingGuideType.RULER -> {
                val screenSize = max(28f, size * zoom)
                val halfThickWorld = (screenSize * 0.145f).coerceIn(26f, 42f) / zoom
                if (abs(lx) <= size + tolWorld * 1.15f) {
                    val distTop = abs(ly + halfThickWorld)
                    val distBot = abs(ly - halfThickWorld)
                    if (min(distTop, distBot) <= tolWorld) {
                        val edgeSign = if (distTop <= distBot) -1 else 1
                        val snappedY = edgeSign * halfThickWorld
                        DraftingGuideSnapSession(
                            mode = DraftingSnapMode.RULER_EDGE,
                            edgeSign = edgeSign,
                            halfThickWorld = halfThickWorld,
                            startPoint = StrokePoint(
                                x = guide.cx + lx * cosR - snappedY * sinR,
                                y = guide.cy + lx * sinR + snappedY * cosR,
                                pressure = worldPt.pressure
                            )
                        )
                    } else null
                } else null
            }

            DraftingGuideType.PROTRACTOR -> {
                val distFromCenter = hypot(lx.toDouble(), ly.toDouble()).toFloat()
                val arcDist = if (ly <= tolWorld * 0.65f) abs(distFromCenter - size) else Float.POSITIVE_INFINITY
                val baseDist = if (abs(lx) <= size + tolWorld * 0.8f) abs(ly) else Float.POSITIVE_INFINITY
                if (min(arcDist, baseDist) > tolWorld) return null
                if (arcDist <= baseDist) {
                    var theta = atan2(ly, lx)
                    if (theta > 0f) theta = if (theta > PI.toFloat() * 0.5f) -PI.toFloat() else 0f
                    val sx = cos(theta) * size
                    val sy = sin(theta) * size
                    DraftingGuideSnapSession(
                        mode = DraftingSnapMode.PROTRACTOR_ARC,
                        startAngle = theta,
                        lastAngle = theta,
                        unwrappedAngle = theta,
                        sweptDeg = 0,
                        startPoint = StrokePoint(
                            x = guide.cx + sx * cosR - sy * sinR,
                            y = guide.cy + sx * sinR + sy * cosR,
                            pressure = worldPt.pressure
                        )
                    )
                } else {
                    DraftingGuideSnapSession(
                        mode = DraftingSnapMode.PROTRACTOR_BASE,
                        startPoint = StrokePoint(
                            x = guide.cx + lx * cosR,
                            y = guide.cy + lx * sinR,
                            pressure = worldPt.pressure
                        )
                    )
                }
            }

            DraftingGuideType.COMPASS -> {
                val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                if (abs(dist - size) <= tolWorld) {
                    val theta = atan2(dy, dx)
                    DraftingGuideSnapSession(
                        mode = DraftingSnapMode.COMPASS_ARC,
                        startAngle = theta,
                        lastAngle = theta,
                        unwrappedAngle = theta,
                        sweptDeg = 0,
                        startPoint = StrokePoint(
                            x = guide.cx + cos(theta) * size,
                            y = guide.cy + sin(theta) * size,
                            pressure = worldPt.pressure
                        )
                    )
                } else null
            }
        }
    }

    fun projectPoints(
        guide: DraftingGuide,
        session: DraftingGuideSnapSession,
        worldPt: StrokePoint
    ): List<StrokePoint> {
        val rad = Math.toRadians(guide.rotation.toDouble()).toFloat()
        val cosR = cos(rad)
        val sinR = sin(rad)
        val dx = worldPt.x - guide.cx
        val dy = worldPt.y - guide.cy
        val lx = dx * cosR + dy * sinR
        val ly = -dx * sinR + dy * cosR
        val size = guide.size

        return when (session.mode) {
            DraftingSnapMode.RULER_EDGE -> {
                val snappedY = session.edgeSign * session.halfThickWorld
                listOf(
                    StrokePoint(
                        x = guide.cx + lx * cosR - snappedY * sinR,
                        y = guide.cy + lx * sinR + snappedY * cosR,
                        pressure = worldPt.pressure
                    )
                )
            }

            DraftingSnapMode.PROTRACTOR_BASE -> {
                listOf(
                    StrokePoint(
                        x = guide.cx + lx * cosR,
                        y = guide.cy + lx * sinR,
                        pressure = worldPt.pressure
                    )
                )
            }

            DraftingSnapMode.PROTRACTOR_ARC -> {
                var targetTheta = atan2(ly, lx)
                if (targetTheta > 0f) targetTheta = if (targetTheta > PI.toFloat() * 0.5f) -PI.toFloat() else 0f
                val prevTheta = session.lastAngle
                val delta = targetTheta - prevTheta
                val stepRad = Math.toRadians(6.0).toFloat()
                val steps = ceil(abs(delta) / stepRad).toInt().coerceIn(1, 40)
                val out = ArrayList<StrokePoint>(steps)
                for (i in 1..steps) {
                    val a = prevTheta + delta * (i.toFloat() / steps)
                    val px = cos(a) * size
                    val py = sin(a) * size
                    out.add(
                        StrokePoint(
                            x = guide.cx + px * cosR - py * sinR,
                            y = guide.cy + px * sinR + py * cosR,
                            pressure = worldPt.pressure
                        )
                    )
                }
                session.lastAngle = targetTheta
                session.unwrappedAngle = targetTheta
                session.sweptDeg = (abs(targetTheta - session.startAngle) * 180f / PI.toFloat()).roundToInt().coerceAtMost(180)
                out
            }

            DraftingSnapMode.COMPASS_ARC -> {
                val rawTheta = atan2(dy, dx)
                var delta = rawTheta - session.lastAngle
                val twoPi = (PI * 2.0).toFloat()
                val piF = PI.toFloat()
                while (delta > piF) delta -= twoPi
                while (delta < -piF) delta += twoPi
                val stepRad = Math.toRadians(6.0).toFloat()
                val steps = ceil(abs(delta) / stepRad).toInt().coerceIn(1, 48)
                val out = ArrayList<StrokePoint>(steps)
                for (i in 1..steps) {
                    val a = session.lastAngle + delta * (i.toFloat() / steps)
                    out.add(
                        StrokePoint(
                            x = guide.cx + cos(a) * size,
                            y = guide.cy + sin(a) * size,
                            pressure = worldPt.pressure
                        )
                    )
                }
                session.lastAngle = rawTheta
                session.unwrappedAngle += delta
                session.sweptDeg = (abs(session.unwrappedAngle - session.startAngle) * 180f / PI.toFloat()).roundToInt().coerceAtMost(360)
                out
            }
        }
    }

    fun DrawScope.drawActiveDraftingGuideOverlay(
        guide: DraftingGuide,
        camera: CameraState,
        snapSession: DraftingGuideSnapSession? = null,
        frostedBackdrop: ImageBitmap? = null,
        frostedOverlays: Boolean = true
    ) {
        val halfW = size.width * 0.5f
        val halfH = size.height * 0.5f
        val handles = computeHandles(guide, camera, halfW, halfH)
        val center = handles.center
        val screenSize = handles.screenSize
        val halfThick = handles.halfThickScreen
        val rotDeg = guide.rotation
        val rad = Math.toRadians(rotDeg.toDouble()).toFloat()
        val cosR = cos(rad)
        val sinR = sin(rad)
        fun localToScreen(lx: Float, ly: Float) = Offset(
            center.x + lx * cosR - ly * sinR,
            center.y + lx * sinR + ly * cosR
        )

        val displayAngle = rotDeg.roundToInt()
        val isCardinal = abs(displayAngle % 15) == 0
        val useBlur = frostedOverlays && frostedBackdrop != null
        val fullCanvasIntSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))

        when (guide.guideType) {
            DraftingGuideType.RULER -> {
                withTransform({
                    translate(center.x, center.y)
                    rotate(rotDeg, Offset.Zero)
                }) {
                    val rulerCorner = CornerRadius(10f, 10f)
                    if (useBlur) {
                        val rulerClipPath = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = -screenSize,
                                    top = -halfThick,
                                    right = screenSize,
                                    bottom = halfThick,
                                    cornerRadius = rulerCorner
                                )
                            )
                        }
                        clipPath(rulerClipPath) {
                            withTransform({
                                rotate(-rotDeg, Offset.Zero)
                                translate(-center.x, -center.y)
                            }) {
                                drawImage(
                                    image = frostedBackdrop!!,
                                    dstOffset = IntOffset.Zero,
                                    dstSize = fullCanvasIntSize,
                                    filterQuality = FilterQuality.Medium
                                )
                            }
                        }
                    }
                    drawRoundRect(
                        color = if (useBlur) blueprintAcrylicFrosted else blueprintAcrylicSolid,
                        topLeft = Offset(-screenSize, -halfThick),
                        size = Size(screenSize * 2f, halfThick * 2f),
                        cornerRadius = rulerCorner
                    )
                    val rulerSheen = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.28f),
                            0.45f to Color(0xFFE8F0F8).copy(alpha = 0.06f),
                            1.0f to Color(0xFFD2E0F0).copy(alpha = 0.20f)
                        ),
                        startY = -halfThick,
                        endY = halfThick
                    )
                    drawRoundRect(
                        brush = rulerSheen,
                        topLeft = Offset(-screenSize, -halfThick),
                        size = Size(screenSize * 2f, halfThick * 2f),
                        cornerRadius = rulerCorner
                    )
                    drawRoundRect(
                        color = blueprintSlateStroke,
                        topLeft = Offset(-screenSize, -halfThick),
                        size = Size(screenSize * 2f, halfThick * 2f),
                        cornerRadius = rulerCorner,
                        style = Stroke(width = 2.2f)
                    )

                    if (snapSession?.mode == DraftingSnapMode.RULER_EDGE) {
                        val ey = snapSession.edgeSign * halfThick
                        drawLine(
                            color = TerracottaPrimary,
                            start = Offset(-screenSize, ey),
                            end = Offset(screenSize, ey),
                            strokeWidth = 4.2f,
                            cap = StrokeCap.Round
                        )
                    }

                    // Subtle brass center reference hairline
                    drawLine(
                        color = brassHairline,
                        start = Offset(-screenSize + 18f, 0f),
                        end = Offset(screenSize - 18f, 0f),
                        strokeWidth = 1.4f
                    )

                    // Graduated ticks along BOTH edges
                    val tickSpacing = 12f
                    val maxTick = floor((screenSize - 14f) / tickSpacing).toInt().coerceAtLeast(0)
                    for (i in -maxTick..maxTick) {
                        val tx = i * tickSpacing
                        val isMajor = i % 10 == 0
                        val isMid = !isMajor && i % 5 == 0
                        val tickLen = if (isMajor) 13f else if (isMid) 9f else 5.2f
                        drawLine(
                            color = blueprintSlateSoft,
                            start = Offset(tx, -halfThick),
                            end = Offset(tx, -halfThick + tickLen),
                            strokeWidth = if (isMajor) 1.6f else 1.2f
                        )
                        drawLine(
                            color = blueprintSlateSoft,
                            start = Offset(tx, halfThick),
                            end = Offset(tx, halfThick - tickLen),
                            strokeWidth = if (isMajor) 1.6f else 1.2f
                        )
                    }
                }

                // Rotate stem
                val topMid = localToScreen(0f, -halfThick)
                val rh = handles.rotateHandle!!
                drawLine(
                    color = blueprintSlateStroke.copy(alpha = 0.78f),
                    start = topMid,
                    end = rh,
                    strokeWidth = 2.2f
                )

                drawGuidePillBadge(center, "${displayAngle}°", accent = isCardinal, frostedBackdrop = frostedBackdrop, frostedOverlays = frostedOverlays)
                drawGuideHandleKnob(handles.moveHandle, EspressoInk, DraftingGuideHandle.MOVE)
                drawGuideHandleKnob(rh, blueprintSlateKnob, DraftingGuideHandle.ROTATE)
                drawGuideHandleKnob(handles.resizeHandle, OchreGold, DraftingGuideHandle.RESIZE, handles.resizeAxisRad)
            }

            DraftingGuideType.PROTRACTOR -> {
                val innerR = screenSize * 0.56f
                withTransform({
                    translate(center.x, center.y)
                    rotate(rotDeg, Offset.Zero)
                }) {
                    val outerPath = Path().apply {
                        moveTo(-screenSize, 0f)
                        arcTo(
                            rect = Rect(-screenSize, -screenSize, screenSize, screenSize),
                            startAngleDegrees = 180f,
                            sweepAngleDegrees = 180f,
                            forceMoveTo = false
                        )
                        lineTo(-screenSize, 0f)
                        close()
                    }
                    val innerCutout = Path().apply {
                        moveTo(-innerR, 0f)
                        arcTo(
                            rect = Rect(-innerR, -innerR, innerR, innerR),
                            startAngleDegrees = 180f,
                            sweepAngleDegrees = 180f,
                            forceMoveTo = false
                        )
                        lineTo(-innerR, 0f)
                        close()
                    }
                    val protSheen = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.26f),
                            0.55f to Color(0xFFE8F0F8).copy(alpha = 0.06f),
                            1.0f to Color(0xFFD2E0F0).copy(alpha = 0.20f)
                        ),
                        startY = -screenSize,
                        endY = 0f
                    )
                    clipPath(path = outerPath) {
                        clipPath(path = innerCutout, clipOp = ClipOp.Difference) {
                            if (useBlur) {
                                withTransform({
                                    rotate(-rotDeg, Offset.Zero)
                                    translate(-center.x, -center.y)
                                }) {
                                    drawImage(
                                        image = frostedBackdrop!!,
                                        dstOffset = IntOffset.Zero,
                                        dstSize = fullCanvasIntSize,
                                        filterQuality = FilterQuality.Medium
                                    )
                                }
                            }
                            drawPath(
                                path = outerPath,
                                color = if (useBlur) protractorAcrylicFrosted else protractorAcrylicSolid
                            )
                            drawPath(path = outerPath, brush = protSheen)
                        }
                    }
                    drawPath(path = outerPath, color = blueprintSlateStroke, style = Stroke(width = 2.2f))
                    drawArc(
                        color = blueprintSlateSoft.copy(alpha = 0.55f),
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(-innerR, -innerR),
                        size = Size(innerR * 2f, innerR * 2f),
                        style = Stroke(width = 1.4f)
                    )

                    if (snapSession?.mode == DraftingSnapMode.PROTRACTOR_ARC) {
                        drawArc(
                            color = TerracottaPrimary,
                            startAngle = 180f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = Offset(-screenSize, -screenSize),
                            size = Size(screenSize * 2f, screenSize * 2f),
                            style = Stroke(width = 3.8f)
                        )
                        if (snapSession.sweptDeg > 0) {
                            val a0 = Math.toDegrees(snapSession.startAngle.toDouble()).toFloat()
                            val a1 = Math.toDegrees(snapSession.lastAngle.toDouble()).toFloat()
                            val startD = min(a0, a1)
                            val sweepD = abs(a1 - a0)
                            drawArc(
                                color = TerracottaPrimary.copy(alpha = 0.16f),
                                startAngle = startD,
                                sweepAngle = sweepD,
                                useCenter = true,
                                topLeft = Offset(-screenSize, -screenSize),
                                size = Size(screenSize * 2f, screenSize * 2f)
                            )
                        }
                    } else if (snapSession?.mode == DraftingSnapMode.PROTRACTOR_BASE) {
                        drawLine(
                            color = TerracottaPrimary,
                            start = Offset(-screenSize, 0f),
                            end = Offset(screenSize, 0f),
                            strokeWidth = 3.8f,
                            cap = StrokeCap.Round
                        )
                    }

                    // Degree ticks (every 5°, medium every 15°, major every 45°)
                    for (deg in 0..180 step 5) {
                        val a = PI.toFloat() + Math.toRadians(deg.toDouble()).toFloat()
                        val isMajor = deg % 45 == 0
                        val isMid = !isMajor && deg % 15 == 0
                        val tickLen = if (isMajor) 15f else if (isMid) 10f else 5.5f
                        val r1 = max(innerR + 2f, screenSize - tickLen)
                        drawLine(
                            color = blueprintSlateSoft,
                            start = Offset(cos(a) * screenSize, sin(a) * screenSize),
                            end = Offset(cos(a) * r1, sin(a) * r1),
                            strokeWidth = if (isMajor) 1.7f else 1.2f
                        )
                    }

                    if (screenSize >= 105f) {
                        degreeTextPaint.textSize = (10.5f * density).coerceIn(20f, 30f)
                        val labelR = max(innerR + 14f, screenSize - 27f)
                        for (deg in listOf(30, 60, 90, 120, 150)) {
                            val a = PI.toFloat() + Math.toRadians(deg.toDouble()).toFloat()
                            drawContext.canvas.nativeCanvas.drawText(
                                "${deg}°",
                                cos(a) * labelR,
                                sin(a) * labelR + degreeTextPaint.textSize * 0.35f,
                                degreeTextPaint
                            )
                        }
                    }

                    // Center crosshair
                    drawLine(TerracottaPrimary.copy(alpha = 0.58f), Offset(-12f, 0f), Offset(12f, 0f), strokeWidth = 1.5f)
                    drawLine(TerracottaPrimary.copy(alpha = 0.58f), Offset(0f, -12f), Offset(0f, 8f), strokeWidth = 1.5f)
                }

                val apex = localToScreen(0f, -screenSize)
                val rh = handles.rotateHandle!!
                drawLine(
                    color = blueprintSlateStroke.copy(alpha = 0.78f),
                    start = apex,
                    end = rh,
                    strokeWidth = 2.2f
                )

                val badgePos = localToScreen(0f, -max(34f, innerR * 0.56f))
                val badgeText = if (snapSession?.mode == DraftingSnapMode.PROTRACTOR_ARC && snapSession.sweptDeg > 0) {
                    "∠ ${snapSession.sweptDeg}°"
                } else {
                    "${displayAngle}°"
                }
                drawGuidePillBadge(
                    badgePos,
                    badgeText,
                    accent = snapSession?.mode == DraftingSnapMode.PROTRACTOR_ARC || isCardinal,
                    frostedBackdrop = frostedBackdrop,
                    frostedOverlays = frostedOverlays
                )
                drawGuideHandleKnob(handles.moveHandle, EspressoInk, DraftingGuideHandle.MOVE)
                drawGuideHandleKnob(rh, blueprintSlateKnob, DraftingGuideHandle.ROTATE)
                drawGuideHandleKnob(handles.resizeHandle, OchreGold, DraftingGuideHandle.RESIZE, handles.resizeAxisRad)
            }

            DraftingGuideType.COMPASS -> {
                if (snapSession?.mode == DraftingSnapMode.COMPASS_ARC && snapSession.sweptDeg > 0) {
                    val startD = Math.toDegrees(snapSession.startAngle.toDouble()).toFloat()
                    val deltaD = Math.toDegrees((snapSession.unwrappedAngle - snapSession.startAngle).toDouble()).toFloat()
                        .coerceIn(-360f, 360f)
                    drawArc(
                        color = TerracottaPrimary.copy(alpha = 0.13f),
                        startAngle = startD,
                        sweepAngle = deltaD,
                        useCenter = true,
                        topLeft = Offset(center.x - screenSize, center.y - screenSize),
                        size = Size(screenSize * 2f, screenSize * 2f)
                    )
                }

                // Perimeter guide circle
                val isSnapping = snapSession?.mode == DraftingSnapMode.COMPASS_ARC
                drawCircle(
                    color = if (isSnapping) TerracottaPrimary else blueprintSlateStroke,
                    radius = screenSize,
                    center = center,
                    style = Stroke(
                        width = if (isSnapping) 3.2f else 2.2f,
                        pathEffect = if (isSnapping) null else compassDashEffect
                    )
                )

                // Cardinal rim ticks
                for (i in 0 until 8) {
                    val a = i * (PI.toFloat() * 0.25f)
                    val tick = if (i % 2 == 0) 10f else 6f
                    drawLine(
                        color = blueprintSlateSoft.copy(alpha = 0.55f),
                        start = Offset(center.x + cos(a) * (screenSize - tick), center.y + sin(a) * (screenSize - tick)),
                        end = Offset(center.x + cos(a) * (screenSize + 3f), center.y + sin(a) * (screenSize + 3f)),
                        strokeWidth = 1.5f
                    )
                }

                // Brass drafting radius arm
                drawLine(
                    color = OchreGold.copy(alpha = 0.90f),
                    start = center,
                    end = handles.resizeHandle,
                    strokeWidth = 3.5f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = blueprintSlateSoft.copy(alpha = 0.6f),
                    start = center,
                    end = handles.resizeHandle,
                    strokeWidth = 1.2f,
                    cap = StrokeCap.Round
                )

                val badgeText = if (isSnapping && (snapSession?.sweptDeg ?: 0) > 0) {
                    "${snapSession!!.sweptDeg}°"
                } else {
                    "R ${guide.size.roundToInt()}"
                }
                drawGuidePillBadge(
                    Offset(center.x, center.y - 38f),
                    badgeText,
                    accent = isSnapping,
                    frostedBackdrop = frostedBackdrop,
                    frostedOverlays = frostedOverlays
                )
                drawGuideHandleKnob(handles.moveHandle, EspressoInk, DraftingGuideHandle.MOVE)
                drawGuideHandleKnob(handles.resizeHandle, OchreGold, DraftingGuideHandle.RESIZE, handles.resizeAxisRad)
            }
        }
    }

    private fun DrawScope.drawGuidePillBadge(
        center: Offset,
        text: String,
        accent: Boolean,
        frostedBackdrop: ImageBitmap? = null,
        frostedOverlays: Boolean = true
    ) {
        badgeTextPaint.textSize = (11.5f * density).coerceIn(24f, 34f)
        val textW = badgeTextPaint.measureText(text)
        val padX = (10f * density).coerceIn(18f, 30f)
        val pillW = max(textW + padX * 2f, 44f * density)
        val pillH = (22f * density).coerceIn(40f, 64f)
        val topLeft = Offset(center.x - pillW * 0.5f, center.y - pillH * 0.5f)
        val pillRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f)
        val useBlur = frostedOverlays && frostedBackdrop != null
        if (useBlur) {
            val pillPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = topLeft.x,
                        top = topLeft.y,
                        right = topLeft.x + pillW,
                        bottom = topLeft.y + pillH,
                        cornerRadius = pillRadius
                    )
                )
            }
            clipPath(pillPath) {
                drawImage(
                    image = frostedBackdrop!!,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.Medium
                )
            }
        }
        drawRoundRect(
            color = if (useBlur) {
                if (accent) TerracottaPrimary.copy(alpha = 0.84f) else blueprintBadgeBgFrosted
            } else {
                if (accent) TerracottaPrimary.copy(alpha = 0.94f) else blueprintBadgeBgSolid
            },
            topLeft = topLeft,
            size = Size(pillW, pillH),
            cornerRadius = pillRadius
        )
        drawRoundRect(
            color = if (accent) LimestonePaperLight.copy(alpha = 0.72f) else OchreGold.copy(alpha = 0.65f),
            topLeft = topLeft,
            size = Size(pillW, pillH),
            cornerRadius = pillRadius,
            style = Stroke(width = 1.5f)
        )
        val fm = badgeTextPaint.fontMetrics
        val baseline = center.y - (fm.ascent + fm.descent) * 0.5f
        drawContext.canvas.nativeCanvas.drawText(text, center.x, baseline, badgeTextPaint)
    }

    private fun DrawScope.drawGuideHandleKnob(
        center: Offset,
        fillColor: Color,
        kind: DraftingGuideHandle,
        axisRad: Float = 0f
    ) {
        val knobOuterR = 17f
        val knobInnerR = 14f
        drawCircle(color = LimestonePaperLight, radius = knobOuterR, center = center)
        drawCircle(color = fillColor, radius = knobInnerR, center = center)

        when (kind) {
            DraftingGuideHandle.MOVE -> {
                val mLen = 7.0f
                val mHead = 2.6f
                val path = Path().apply {
                    moveTo(center.x - mLen, center.y); lineTo(center.x + mLen, center.y)
                    moveTo(center.x, center.y - mLen); lineTo(center.x, center.y + mLen)
                    moveTo(center.x - mHead, center.y - mLen + mHead); lineTo(center.x, center.y - mLen); lineTo(center.x + mHead, center.y - mLen + mHead)
                    moveTo(center.x - mHead, center.y + mLen - mHead); lineTo(center.x, center.y + mLen); lineTo(center.x + mHead, center.y + mLen - mHead)
                    moveTo(center.x - mLen + mHead, center.y - mHead); lineTo(center.x - mLen, center.y); lineTo(center.x - mLen + mHead, center.y + mHead)
                    moveTo(center.x + mLen - mHead, center.y - mHead); lineTo(center.x + mLen, center.y); lineTo(center.x + mLen - mHead, center.y + mHead)
                }
                drawPath(
                    path = path,
                    color = LimestonePaperLight,
                    style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            DraftingGuideHandle.ROTATE -> {
                val rotArcR = 5.6f
                val rotStroke = Stroke(width = 1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawArc(
                    color = LimestonePaperLight,
                    startAngle = 65f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(center.x - rotArcR, center.y - rotArcR),
                    size = Size(rotArcR * 2f, rotArcR * 2f),
                    style = rotStroke
                )
                val rotEndRad = Math.toRadians(335.0)
                val tipX = center.x + cos(rotEndRad).toFloat() * rotArcR
                val tipY = center.y + sin(rotEndRad).toFloat() * rotArcR
                val backX = sin(rotEndRad).toFloat()
                val backY = -cos(rotEndRad).toFloat()
                val normX = cos(rotEndRad).toFloat()
                val normY = sin(rotEndRad).toFloat()
                val headPath = Path().apply {
                    moveTo(tipX + backX * 3.3f + normX * 2.4f, tipY + backY * 3.3f + normY * 2.4f)
                    lineTo(tipX, tipY)
                    lineTo(tipX + backX * 3.3f - normX * 2.4f, tipY + backY * 3.3f - normY * 2.4f)
                }
                drawPath(path = headPath, color = LimestonePaperLight, style = rotStroke)
            }

            DraftingGuideHandle.RESIZE -> {
                val ux = cos(axisRad)
                val uy = sin(axisRad)
                val vx = -uy
                val vy = ux
                val rLen = 6.5f
                val rBack = 3.1f
                val rWing = 2.8f
                val p1x = center.x - ux * rLen
                val p1y = center.y - uy * rLen
                val p2x = center.x + ux * rLen
                val p2y = center.y + uy * rLen
                val path = Path().apply {
                    moveTo(p1x, p1y); lineTo(p2x, p2y)
                    moveTo(p1x + ux * rBack + vx * rWing, p1y + uy * rBack + vy * rWing)
                    lineTo(p1x, p1y)
                    lineTo(p1x + ux * rBack - vx * rWing, p1y + uy * rBack - vy * rWing)
                    moveTo(p2x - ux * rBack + vx * rWing, p2y - uy * rBack + vy * rWing)
                    lineTo(p2x, p2y)
                    lineTo(p2x - ux * rBack - vx * rWing, p2y - uy * rBack - vy * rWing)
                }
                drawPath(
                    path = path,
                    color = EspressoInk,
                    style = Stroke(width = 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}
