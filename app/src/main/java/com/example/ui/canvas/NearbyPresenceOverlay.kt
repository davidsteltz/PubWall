package com.example.ui.canvas

import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.WallStroke
import com.example.viewmodel.CameraState
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.TerracottaPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Zero-cost stroke-driven nearby presence ("Floating Nibs") for PubWall Android.
 *
 * Piggybacks 100% on live remote strokes already delivered by the existing Firestore
 * delta listener — zero extra reads, zero extra writes, and zero main-canvas rebakes.
 * When [nibs] is empty, the overlay short-circuits immediately with zero active coroutines.
 */

private const val MAX_ACTIVE_NIBS = 8
private const val MAX_EDGE_HINTS = 3
private const val NIB_TTL_MS = 18_000L
private const val GLIDE_IN_MS = 160L
private const val FADE_IN_MS = 180L
private const val FADE_OUT_MS = 2_600L
private const val RIPPLE_MS = 1_150L
private const val MAX_PATH_SAMPLES = 16

enum class PresenceToolCategory {
    NIB,
    BRUSH,
    SPRAY;

    companion object {
        fun fromToolId(toolId: String): PresenceToolCategory = when {
            toolId.startsWith("spray_") -> SPRAY
            toolId == "gouache_paint" || toolId == "sumi_brush" || toolId == "chalk_pastel" || toolId == "stone_scratch" -> BRUSH
            else -> NIB
        }
    }
}

data class PresenceNib(
    val artistKey: String,
    val authorName: String,
    val colorArgb: Long,
    val category: PresenceToolCategory,
    val pointsX: FloatArray,
    val pointsY: FloatArray,
    val cumLens: FloatArray,
    val totalLen: Float,
    val fromX: Float,
    val fromY: Float,
    val endX: Float,
    val endY: Float,
    val startedAtMs: Long,
    val glideMs: Long,
    val traceDurationMs: Long
) {
    fun isAlive(nowMs: Long): Boolean = nowMs - startedAtMs < NIB_TTL_MS

    fun needsHighFps(nowMs: Long): Boolean {
        val age = nowMs - startedAtMs
        val activeWindow = glideMs + traceDurationMs + RIPPLE_MS
        return age <= activeWindow || age >= NIB_TTL_MS - FADE_OUT_MS
    }
}

private data class EvaluatedNib(
    val worldX: Float,
    val worldY: Float,
    val swayDeg: Float,
    val alpha: Float,
    val rippleProgress: Float,
    val bobYDp: Float
)

private data class OffscreenEdgeHint(
    val artistKey: String,
    val authorName: String,
    val colorArgb: Long,
    val edgeXPx: Float,
    val edgeYPx: Float,
    val angleDeg: Float,
    val alpha: Float,
    val targetX: Float,
    val targetY: Float,
    val startedAtMs: Long
)

object PresenceNibBatcher {
    fun ingest(
        existing: List<PresenceNib>,
        newStrokes: List<WallStroke>,
        nowMs: Long = System.currentTimeMillis()
    ): List<PresenceNib> {
        if (newStrokes.isEmpty()) return existing.filter { it.isAlive(nowMs) }

        val byArtist = LinkedHashMap<String, PresenceNib>(existing.size + newStrokes.size)
        for (nib in existing) {
            if (nib.isAlive(nowMs)) {
                byArtist[nib.artistKey] = nib
            }
        }

        for (stroke in newStrokes) {
            val artistKey = stroke.userId.ifBlank { stroke.authorName.ifBlank { stroke.id } }
            val cleanName = stroke.authorName.trim().ifBlank { "Artist" }.take(16)
            val sampled = samplePolyline(stroke)
            val startX = sampled.pointsX.first()
            val startY = sampled.pointsY.first()
            val endX = sampled.pointsX.last()
            val endY = sampled.pointsY.last()

            val prev = byArtist[artistKey]
            var fromX = startX
            var fromY = startY
            var glideMs = 0L
            if (prev != null) {
                val cur = evaluateNib(prev, nowMs)
                val jumpDist = hypot(startX - cur.worldX, startY - cur.worldY)
                if (jumpDist > 4f && jumpDist < 4200f) {
                    fromX = cur.worldX
                    fromY = cur.worldY
                    glideMs = GLIDE_IN_MS
                }
            }

            val traceDurationMs = (320f + sampled.totalLen * 0.42f).coerceIn(340f, 760f).toLong()
            byArtist[artistKey] = PresenceNib(
                artistKey = artistKey,
                authorName = cleanName,
                colorArgb = stroke.colorArgb,
                category = PresenceToolCategory.fromToolId(stroke.toolId),
                pointsX = sampled.pointsX,
                pointsY = sampled.pointsY,
                cumLens = sampled.cumLens,
                totalLen = sampled.totalLen,
                fromX = fromX,
                fromY = fromY,
                endX = endX,
                endY = endY,
                startedAtMs = nowMs,
                glideMs = glideMs,
                traceDurationMs = traceDurationMs
            )
        }

        return byArtist.values
            .sortedByDescending { it.startedAtMs }
            .take(MAX_ACTIVE_NIBS)
            .sortedBy { it.startedAtMs }
    }

    private data class SampledPolyline(
        val pointsX: FloatArray,
        val pointsY: FloatArray,
        val cumLens: FloatArray,
        val totalLen: Float
    )

    private fun samplePolyline(stroke: WallStroke): SampledPolyline {
        val count = min(stroke.pointsX.size, stroke.pointsY.size)
        if (count <= 0) {
            val cx = ((stroke.minX + stroke.maxX) * 0.5).toFloat()
            val cy = ((stroke.minY + stroke.maxY) * 0.5).toFloat()
            return SampledPolyline(floatArrayOf(cx), floatArrayOf(cy), floatArrayOf(0f), 0f)
        }
        val outCount = min(count, MAX_PATH_SAMPLES)
        val xs = FloatArray(outCount)
        val ys = FloatArray(outCount)
        if (count <= MAX_PATH_SAMPLES) {
            for (i in 0 until count) {
                xs[i] = stroke.pointsX[i].toFloat()
                ys[i] = stroke.pointsY[i].toFloat()
            }
        } else {
            val step = (count - 1).toFloat() / (MAX_PATH_SAMPLES - 1).toFloat()
            for (i in 0 until MAX_PATH_SAMPLES) {
                val idx = (i * step).roundToInt().coerceIn(0, count - 1)
                xs[i] = stroke.pointsX[idx].toFloat()
                ys[i] = stroke.pointsY[idx].toFloat()
            }
        }
        val cumLens = FloatArray(outCount)
        var total = 0f
        for (i in 1 until outCount) {
            total += hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
            cumLens[i] = total
        }
        return SampledPolyline(xs, ys, cumLens, total)
    }
}

private fun easeOutCubic(t: Float): Float {
    val inv = 1f - t.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun evaluateNib(nib: PresenceNib, nowMs: Long): EvaluatedNib {
    val age = (nowMs - nib.startedAtMs).coerceAtLeast(0L)
    val fadeIn = (age.toFloat() / FADE_IN_MS.toFloat()).coerceIn(0f, 1f)
    val fadeOut = if (age > NIB_TTL_MS - FADE_OUT_MS) {
        ((NIB_TTL_MS - age).toFloat() / FADE_OUT_MS.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }
    val alpha = fadeIn * fadeOut

    var worldX = nib.endX
    var worldY = nib.endY
    var swayDeg = 0f
    var rippleProgress = -1f
    var bobYDp = 0f

    if (nib.glideMs > 0L && age < nib.glideMs) {
        val t = easeOutCubic(age.toFloat() / nib.glideMs.toFloat())
        val startX = nib.pointsX.first()
        val startY = nib.pointsY.first()
        worldX = nib.fromX + (startX - nib.fromX) * t
        worldY = nib.fromY + (startY - nib.fromY) * t
        swayDeg = sin(t * PI).toFloat() * 8f
    } else if (age < nib.glideMs + nib.traceDurationMs) {
        val t = easeOutCubic((age - nib.glideMs).toFloat() / nib.traceDurationMs.toFloat())
        val target = t * nib.totalLen
        val count = nib.pointsX.size
        if (count <= 1 || nib.totalLen <= 0.001f) {
            worldX = nib.endX
            worldY = nib.endY
        } else {
            for (i in 1 until count) {
                if (nib.cumLens[i] >= target || i == count - 1) {
                    val segLen = (nib.cumLens[i] - nib.cumLens[i - 1]).coerceAtLeast(0.0001f)
                    val localT = ((target - nib.cumLens[i - 1]) / segLen).coerceIn(0f, 1f)
                    val ax = nib.pointsX[i - 1]
                    val ay = nib.pointsY[i - 1]
                    val bx = nib.pointsX[i]
                    val by = nib.pointsY[i]
                    worldX = ax + (bx - ax) * localT
                    worldY = ay + (by - ay) * localT
                    swayDeg = ((bx - ax) * 0.45f).coerceIn(-10f, 10f)
                    break
                }
            }
        }
    } else {
        val restAge = age - (nib.glideMs + nib.traceDurationMs)
        if (restAge < RIPPLE_MS) {
            rippleProgress = restAge.toFloat() / RIPPLE_MS.toFloat()
        }
        bobYDp = sin(restAge * 0.0032).toFloat() * 1.8f
    }

    return EvaluatedNib(
        worldX = worldX,
        worldY = worldY,
        swayDeg = swayDeg,
        alpha = alpha,
        rippleProgress = rippleProgress,
        bobYDp = bobYDp
    )
}

@Composable
fun CameraBoundPresenceOverlay(
    cameraState: StateFlow<CameraState>,
    nibs: List<PresenceNib>,
    onNibsExpired: () -> Unit,
    onJumpToWorld: (worldX: Float, worldY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    // Zero-cost fast path: when no other artists have drawn recently, skip camera collection & animation completely.
    if (nibs.isEmpty()) return

    val camera by cameraState.collectAsStateWithLifecycle()
    var clockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(nibs) {
        while (true) {
            val now = System.currentTimeMillis()
            clockMs = now
            val anyAlive = nibs.any { it.isAlive(now) }
            if (!anyAlive) {
                onNibsExpired()
                break
            }
            val highFps = nibs.any { it.needsHighFps(now) }
            delay(if (highFps) 16L else 48L)
        }
    }

    val density = LocalDensity.current
    val pillFillPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.FILL
        }
    }
    val pillStrokePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
        }
    }
    val pillTextPaint = remember(density) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = EspressoInk.toArgb()
            textSize = with(density) { 11.dp.toPx() }
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }
    val pillRect = remember { RectF() }
    val nibPath = remember { Path() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewWPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewHPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val halfW = viewWPx * 0.5f
        val halfH = viewHPx * 0.5f

        val safeTopPx = with(density) { 92.dp.toPx() }
        val safeBottomPx = (viewHPx - with(density) { 132.dp.toPx() }).coerceAtLeast(safeTopPx + 40f)
        val safeLeftPx = with(density) { 16.dp.toPx() }
        val safeRightPx = (viewWPx - with(density) { 16.dp.toPx() }).coerceAtLeast(safeLeftPx + 40f)
        val edgePadXPx = with(density) { 54.dp.toPx() }
        val edgePadYPx = with(density) { 24.dp.toPx() }

        val evaluatedList = ArrayList<Pair<PresenceNib, EvaluatedNib>>(nibs.size)
        val offscreenHints = ArrayList<OffscreenEdgeHint>(nibs.size)

        for (nib in nibs) {
            if (!nib.isAlive(clockMs)) continue
            val ev = evaluateNib(nib, clockMs)
            if (ev.alpha <= 0.01f) continue
            evaluatedList.add(nib to ev)

            val sx = halfW + (ev.worldX - camera.centerX) * camera.zoom
            val sy = halfH + (ev.worldY - camera.centerY) * camera.zoom
            val onScreen = sx >= -24f && sx <= viewWPx + 24f && sy >= -24f && sy <= viewHPx + 24f
            if (!onScreen) {
                val dx = sx - halfW
                val dy = sy - halfH
                val angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                val maxDx = (safeRightPx - safeLeftPx) * 0.5f
                val maxDy = (safeBottomPx - safeTopPx) * 0.5f
                val cx = (safeLeftPx + safeRightPx) * 0.5f
                val cy = (safeTopPx + safeBottomPx) * 0.5f
                val scaleX = if (abs(dx) > 0.001f) maxDx / abs(dx) else Float.POSITIVE_INFINITY
                val scaleY = if (abs(dy) > 0.001f) maxDy / abs(dy) else Float.POSITIVE_INFINITY
                val scale = min(scaleX, scaleY)
                val edgeX = (cx + dx * scale).coerceIn(safeLeftPx + edgePadXPx, safeRightPx - edgePadXPx)
                val edgeY = (cy + dy * scale).coerceIn(safeTopPx + edgePadYPx, safeBottomPx - edgePadYPx)
                offscreenHints.add(
                    OffscreenEdgeHint(
                        artistKey = nib.artistKey,
                        authorName = nib.authorName,
                        colorArgb = nib.colorArgb,
                        edgeXPx = edgeX,
                        edgeYPx = edgeY,
                        angleDeg = angleDeg,
                        alpha = ev.alpha,
                        targetX = nib.endX,
                        targetY = nib.endY,
                        startedAtMs = nib.startedAtMs
                    )
                )
            }
        }

        // 1. On-screen floating nibs (touch-passthrough Canvas, zero impact on InfiniteWallCanvas)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("nearby_presence_canvas")
        ) {
            val d = this.density
            for ((nib, ev) in evaluatedList) {
                val sx = halfW + (ev.worldX - camera.centerX) * camera.zoom
                val sy = halfH + (ev.worldY - camera.centerY) * camera.zoom
                if (sx < -28f * d || sx > size.width + 28f * d || sy < -28f * d || sy > size.height + 28f * d) {
                    continue
                }
                val inkColor = Color(nib.colorArgb.toInt())

                // Expanding pigment ripple right as the nib finishes tracing
                if (ev.rippleProgress in 0f..0.999f) {
                    val r = (4f + easeOutCubic(ev.rippleProgress) * 18f) * d
                    val rAlpha = (1f - ev.rippleProgress) * 0.45f * ev.alpha
                    drawCircle(
                        color = inkColor.copy(alpha = rAlpha),
                        radius = r,
                        center = Offset(sx, sy),
                        style = Stroke(width = 1.6f * d)
                    )
                }

                drawFloatingNib(
                    sx = sx,
                    sy = sy + ev.bobYDp * d,
                    category = nib.category,
                    inkColor = inkColor,
                    swayDeg = ev.swayDeg,
                    alpha = ev.alpha,
                    d = d,
                    path = nibPath
                )

                drawArtistTag(
                    sx = sx,
                    sy = sy + ev.bobYDp * d,
                    authorName = nib.authorName,
                    inkColor = inkColor,
                    alpha = ev.alpha,
                    d = d,
                    fillPaint = pillFillPaint,
                    strokePaint = pillStrokePaint,
                    textPaint = pillTextPaint,
                    rect = pillRect
                )
            }
        }

        // 2. Quiet tappable off-screen directional hints (capped to 3 most recent artists)
        val topHints = offscreenHints
            .sortedByDescending { it.startedAtMs }
            .take(MAX_EDGE_HINTS)

        for (hint in topHints) {
            val hintWEstimate = with(density) { 104.dp.toPx() }
            val hintHEstimate = with(density) { 36.dp.toPx() }
            val leftPx = (hint.edgeXPx - hintWEstimate * 0.5f).coerceIn(safeLeftPx, (viewWPx - hintWEstimate - safeLeftPx).coerceAtLeast(safeLeftPx))
            val topPx = (hint.edgeYPx - hintHEstimate * 0.5f).coerceIn(safeTopPx, (safeBottomPx - hintHEstimate).coerceAtLeast(safeTopPx))

            Box(
                modifier = Modifier
                    .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                    .alpha(hint.alpha)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = LimestonePaperLight.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, EspressoInk.copy(alpha = 0.16f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(role = Role.Button) {
                            onJumpToWorld(hint.targetX, hint.targetY)
                        }
                        .semantics {
                            contentDescription = "Jump to ${hint.authorName} drawing nearby"
                        }
                        .testTag("presence_edge_hint_${hint.artistKey}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TerracottaPrimary,
                            modifier = Modifier
                                .size(14.dp)
                                .rotate(hint.angleDeg)
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(hint.colorArgb.toInt()))
                        )
                        Text(
                            text = hint.authorName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = EspressoInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 88.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawFloatingNib(
    sx: Float,
    sy: Float,
    category: PresenceToolCategory,
    inkColor: Color,
    swayDeg: Float,
    alpha: Float,
    d: Float,
    path: Path
) {
    val outlineColor = EspressoInk.copy(alpha = alpha)
    val bodyColor = LimestonePaperLight.copy(alpha = alpha)
    val brassColor = OchreGold.copy(alpha = alpha)
    val pigment = inkColor.copy(alpha = alpha)

    translate(left = sx, top = sy) {
        // Soft ground shadow under tip
        drawOval(
            color = EspressoInk.copy(alpha = 0.15f * alpha),
            topLeft = Offset(-3.5f * d, 0.8f * d),
            size = Size(11f * d, 4.8f * d)
        )

        // Pigment bead directly at contact tip
        drawCircle(
            color = pigment,
            radius = (if (category == PresenceToolCategory.SPRAY) 3.4f else 2.7f) * d,
            center = Offset.Zero
        )

        rotate(degrees = -36f + swayDeg, pivot = Offset.Zero) {
            when (category) {
                PresenceToolCategory.SPRAY -> {
                    drawCircle(
                        color = inkColor.copy(alpha = 0.24f * alpha),
                        radius = 8.2f * d,
                        center = Offset(0f, -1f * d)
                    )
                    drawRoundRect(
                        color = bodyColor,
                        topLeft = Offset(-4.4f * d, -16f * d),
                        size = Size(8.8f * d, 11.8f * d),
                        cornerRadius = CornerRadius(3f * d, 3f * d)
                    )
                    drawRoundRect(
                        color = outlineColor,
                        topLeft = Offset(-4.4f * d, -16f * d),
                        size = Size(8.8f * d, 11.8f * d),
                        cornerRadius = CornerRadius(3f * d, 3f * d),
                        style = Stroke(width = 1.35f * d)
                    )
                    drawCircle(
                        color = pigment,
                        radius = 2.2f * d,
                        center = Offset(0f, -10f * d)
                    )
                }

                PresenceToolCategory.BRUSH -> {
                    path.reset()
                    path.moveTo(0f, 0f)
                    path.quadraticTo(-4.8f * d, -5.5f * d, -3.5f * d, -10.5f * d)
                    path.lineTo(3.5f * d, -10.5f * d)
                    path.quadraticTo(4.8f * d, -5.5f * d, 0f, 0f)
                    path.close()
                    drawPath(path = path, color = pigment)
                    drawPath(path = path, color = outlineColor, style = Stroke(width = 1.25f * d))

                    drawRect(
                        color = brassColor,
                        topLeft = Offset(-3.5f * d, -15.5f * d),
                        size = Size(7f * d, 5.1f * d)
                    )
                    drawRect(
                        color = outlineColor,
                        topLeft = Offset(-3.5f * d, -15.5f * d),
                        size = Size(7f * d, 5.1f * d),
                        style = Stroke(width = 1.2f * d)
                    )
                    drawRoundRect(
                        color = EspressoInk.copy(alpha = 0.85f * alpha),
                        topLeft = Offset(-2.8f * d, -23.5f * d),
                        size = Size(5.6f * d, 8.4f * d),
                        cornerRadius = CornerRadius(2f * d, 2f * d)
                    )
                }

                PresenceToolCategory.NIB -> {
                    path.reset()
                    path.moveTo(0f, 0f)
                    path.lineTo(-5.1f * d, -10.5f * d)
                    path.lineTo(-3.1f * d, -19.2f * d)
                    path.lineTo(3.1f * d, -19.2f * d)
                    path.lineTo(5.1f * d, -10.5f * d)
                    path.close()
                    drawPath(path = path, color = bodyColor)
                    drawPath(path = path, color = outlineColor, style = Stroke(width = 1.35f * d))

                    // Center ink slit + breather hole in active pigment
                    drawLine(
                        color = pigment,
                        start = Offset(0f, -1.5f * d),
                        end = Offset(0f, -11.5f * d),
                        strokeWidth = 1.35f * d
                    )
                    drawCircle(
                        color = pigment,
                        radius = 1.8f * d,
                        center = Offset(0f, -12f * d)
                    )
                    drawRect(
                        color = brassColor,
                        topLeft = Offset(-3.4f * d, -21.4f * d),
                        size = Size(6.8f * d, 2.7f * d)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawArtistTag(
    sx: Float,
    sy: Float,
    authorName: String,
    inkColor: Color,
    alpha: Float,
    d: Float,
    fillPaint: AndroidPaint,
    strokePaint: AndroidPaint,
    textPaint: AndroidPaint,
    rect: RectF
) {
    val label = if (authorName.length > 16) "${authorName.take(15)}…" else authorName
    val textW = textPaint.measureText(label)
    val padL = 17f * d
    val padR = 8f * d
    val pillW = textW + padL + padR
    val pillH = 21f * d
    val px = sx + 12f * d
    val py = sy + 7f * d
    val corner = pillH * 0.5f

    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        rect.set(px, py, px + pillW, py + pillH)

        fillPaint.color = LimestonePaperLight.copy(alpha = 0.94f * alpha).toArgb()
        nc.drawRoundRect(rect, corner, corner, fillPaint)

        strokePaint.color = EspressoInk.copy(alpha = 0.16f * alpha).toArgb()
        strokePaint.strokeWidth = 1f * d
        nc.drawRoundRect(rect, corner, corner, strokePaint)

        fillPaint.color = inkColor.copy(alpha = alpha).toArgb()
        nc.drawCircle(px + 9f * d, py + pillH * 0.5f, 3.2f * d, fillPaint)

        textPaint.alpha = (255f * alpha).roundToInt().coerceIn(0, 255)
        val fm = textPaint.fontMetrics
        val baseline = py + pillH * 0.5f - (fm.ascent + fm.descent) * 0.5f
        nc.drawText(label, px + padL, baseline, textPaint)
    }
}
