package com.example.ui.canvas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AtelierPalette
import com.example.data.MAX_FRONTIER_SECTORS
import com.example.data.SpatialStrokeIndex
import com.example.data.WALL_SECTOR_SIZE
import com.example.data.WallSectorMath
import com.example.data.WallStroke
import com.example.ui.components.FrostedSurfaceStyle
import com.example.ui.components.LocalFrostedOverlaysEnabled
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CharcoalPanelElevated
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestoneGridMajor
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.PubWallIcons
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MINIMAP_ZOOM_MIN = 0.35f
private const val MINIMAP_DEFAULT_ZOOM = 14f
private const val MINIMAP_ZOOM_MAX = 28f
private const val WORLD_BOUND_LIMIT = 950_000f

data class FreshInkPulse(
    val id: String,
    val worldX: Float,
    val worldY: Float,
    val authorName: String,
    val createdAtMs: Long
)

data class MinimapBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
) {
    val width: Float get() = (maxX - minX).coerceAtLeast(1f)
    val height: Float get() = (maxY - minY).coerceAtLeast(1f)
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f
    val halfW: Float get() = width * 0.5f
    val halfH: Float get() = height * 0.5f

    fun scaleFor(canvasWidth: Float, canvasHeight: Float): Float =
        min(canvasWidth / width, canvasHeight / height).coerceAtLeast(0.00001f)

    fun worldToMini(worldX: Float, worldY: Float, canvasWidth: Float, canvasHeight: Float): Offset {
        val scale = scaleFor(canvasWidth, canvasHeight)
        val drawnW = width * scale
        val drawnH = height * scale
        val offsetX = (canvasWidth - drawnW) * 0.5f
        val offsetY = (canvasHeight - drawnH) * 0.5f
        return Offset(
            x = offsetX + (worldX - minX) * scale,
            y = offsetY + (worldY - minY) * scale
        )
    }

    fun miniToWorld(miniX: Float, miniY: Float, canvasWidth: Float, canvasHeight: Float): Pair<Float, Float> {
        val scale = scaleFor(canvasWidth, canvasHeight)
        val drawnW = width * scale
        val drawnH = height * scale
        val offsetX = (canvasWidth - drawnW) * 0.5f
        val offsetY = (canvasHeight - drawnH) * 0.5f
        val wx = minX + (miniX - offsetX) / scale
        val wy = minY + (miniY - offsetY) / scale
        return wx to wy
    }

    fun worldLengthToMini(length: Float, canvasWidth: Float, canvasHeight: Float): Float {
        return length * scaleFor(canvasWidth, canvasHeight)
    }

    fun visibleWorldBounds(canvasWidth: Float, canvasHeight: Float): MinimapBounds {
        val (left, top) = miniToWorld(0f, 0f, canvasWidth, canvasHeight)
        val (right, bottom) = miniToWorld(canvasWidth, canvasHeight, canvasWidth, canvasHeight)
        return MinimapBounds(left, top, right, bottom)
    }

    companion object {
        private const val MIN_HALF_SPAN = 1350f
        private const val EDGE_PADDING = 360f

        fun fromCenterAndHalfSpan(
            centerX: Float,
            centerY: Float,
            halfW: Float,
            halfH: Float
        ): MinimapBounds = MinimapBounds(
            minX = centerX - halfW,
            minY = centerY - halfH,
            maxX = centerX + halfW,
            maxY = centerY + halfH
        )

        fun compute(
            strokes: List<WallStroke>,
            camera: CameraState,
            viewportSizePx: IntSize
        ): MinimapBounds {
            val safeW = if (viewportSizePx.width > 0) viewportSizePx.width.toFloat() else 1080f
            val safeH = if (viewportSizePx.height > 0) viewportSizePx.height.toFloat() else 1920f
            val vpHalfW = (safeW / camera.zoom.coerceAtLeast(0.05f)) * 0.5f
            val vpHalfH = (safeH / camera.zoom.coerceAtLeast(0.05f)) * 0.5f

            val cx = camera.centerX
            val cy = camera.centerY
            var maxDistX = max(vpHalfW, abs(0f - cx))
            var maxDistY = max(vpHalfH, abs(0f - cy))

            for (s in strokes) {
                maxDistX = max(maxDistX, max(abs(s.minX.toFloat() - cx), abs(s.maxX.toFloat() - cx)))
                maxDistY = max(maxDistY, max(abs(s.minY.toFloat() - cy), abs(s.maxY.toFloat() - cy)))
            }

            val halfW = max(maxDistX + EDGE_PADDING, MIN_HALF_SPAN)
            val halfH = max(maxDistY + EDGE_PADDING, MIN_HALF_SPAN * 0.78f)

            return MinimapBounds(
                minX = cx - halfW,
                minY = cy - halfH,
                maxX = cx + halfW,
                maxY = cy + halfH
            )
        }
    }
}

private enum class MiniDragMode {
    NONE,
    VIEWPORT_GRAB,
    PENDING_OUTSIDE,
    VIEWPORT_SCRUB,
    PINCH_PAN
}

/**
 * 2x padded offscreen cache for the minimap's miniature stroke layer.
 * Uses SpatialStrokeIndex.queryVisible on cache miss and blits 1 GPU texture per pan frame
 * until the camera leaves the padded world window, zoom changes, or the stroke list updates.
 */
private class MinimapStrokeLayerCache {
    var bitmap: ImageBitmap? = null
    val drawScope = CanvasDrawScope()
    val scratchPath = Path()
    var valid: Boolean = false
    var strokesRef: List<WallStroke>? = null
    var strokeCount: Int = -1
    var firstId: String? = null
    var lastId: String? = null
    var scale: Float = Float.NaN
    var minX: Float = 0f
    var minY: Float = 0f
    var maxX: Float = 0f
    var maxY: Float = 0f

    fun matches(
        strokes: List<WallStroke>,
        currentScale: Float,
        vis: MinimapBounds
    ): Boolean = valid &&
        bitmap != null &&
        strokesRef === strokes &&
        strokeCount == strokes.size &&
        firstId == strokes.firstOrNull()?.id &&
        lastId == strokes.lastOrNull()?.id &&
        abs(scale - currentScale) <= currentScale * 0.008f &&
        vis.minX >= minX &&
        vis.maxX <= maxX &&
        vis.minY >= minY &&
        vis.maxY <= maxY

    fun ensureBitmap(w: Int, h: Int): ImageBitmap? {
        val current = bitmap
        if (current != null && current.width == w && current.height == h) return current
        bitmap = null
        valid = false
        return try {
            ImageBitmap(w, h).also { bitmap = it }
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun clear() {
        bitmap = null
        valid = false
        strokesRef = null
        strokeCount = -1
        firstId = null
        lastId = null
    }
}

@Composable
fun WallMinimap(
    visible: Boolean,
    strokes: List<WallStroke>,
    camera: CameraState,
    viewportSizePx: IntSize,
    isWideScreen: Boolean,
    onNavigateToWorld: (worldX: Float, worldY: Float) -> Unit,
    onJumpOrigin: () -> Unit,
    onCenterArtwork: () -> Unit,
    onRandomArtwork: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    freshInkPulses: List<FreshInkPulse> = emptyList(),
    onGlideToWorld: ((worldX: Float, worldY: Float) -> Unit)? = null,
    spatialIndex: SpatialStrokeIndex? = null
) {
    var isExpanded by remember { mutableStateOf(false) }
    var pulseClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var cardOffsetX by remember { mutableFloatStateOf(0f) }
    var cardOffsetY by remember { mutableFloatStateOf(0f) }
    var cardSizePx by remember { mutableStateOf(IntSize.Zero) }
    var isMovingCard by remember { mutableStateOf(false) }

    // Independent minimap zoom & pan state (defaults to 14x centered on viewport; 0.35x .. 28x custom zoom)
    var isCustomView by remember { mutableStateOf(false) }
    var hasInitializedDefaultZoom by remember { mutableStateOf(false) }
    var minimapZoom by remember { mutableFloatStateOf(MINIMAP_DEFAULT_ZOOM) }
    var customCenterX by remember { mutableFloatStateOf(0f) }
    var customCenterY by remember { mutableFloatStateOf(0f) }
    var customBaseHalfW by remember { mutableFloatStateOf(1350f) }
    var customBaseHalfH by remember { mutableFloatStateOf(1053f) }

    val density = LocalDensity.current
    val horizontalMarginPx = with(density) { 12.dp.toPx() }
    val topBasePx = with(density) { 52.dp.toPx() }
    val bottomClearancePx = with(density) { 120.dp.toPx() }
    val touchSlopPx = with(density) { 6.dp.toPx() }
    val minVpHitPx = with(density) { 34.dp.toPx() }
    val edgePanMarginPx = with(density) { 16.dp.toPx() }
    val edgePanSpeedPxPerSec = with(density) { 120.dp.toPx() }

    val minOffsetX = if (viewportSizePx.width > 0 && cardSizePx.width > 0) {
        -(viewportSizePx.width - cardSizePx.width - horizontalMarginPx * 2f).coerceAtLeast(0f)
    } else {
        -1200f
    }
    val maxOffsetY = if (viewportSizePx.height > 0 && cardSizePx.height > 0) {
        (viewportSizePx.height - cardSizePx.height - topBasePx - bottomClearancePx).coerceAtLeast(0f)
    } else {
        1200f
    }

    LaunchedEffect(minOffsetX, maxOffsetY) {
        cardOffsetX = cardOffsetX.coerceIn(minOffsetX, 0f)
        cardOffsetY = cardOffsetY.coerceIn(0f, maxOffsetY)
    }

    val latestMinOffsetX by rememberUpdatedState(minOffsetX)
    val latestMaxOffsetY by rememberUpdatedState(maxOffsetY)

    LaunchedEffect(visible, freshInkPulses) {
        if (!visible || freshInkPulses.isEmpty()) return@LaunchedEffect
        while (true) {
            pulseClockMs = System.currentTimeMillis()
            val anyAlive = freshInkPulses.any { pulseClockMs - it.createdAtMs < 12_000L }
            if (!anyAlive) break
            delay(33L)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(
            initialScale = 0.9f,
            transformOrigin = TransformOrigin(1f, 0f)
        ),
        exit = fadeOut() + scaleOut(
            targetScale = 0.9f,
            transformOrigin = TransformOrigin(1f, 0f)
        ),
        modifier = modifier.offset {
            IntOffset(
                x = cardOffsetX.coerceIn(minOffsetX, 0f).roundToInt(),
                y = cardOffsetY.coerceIn(0f, maxOffsetY).roundToInt()
            )
        }
    ) {
        val cardWidth = when {
            isExpanded && isWideScreen -> 288.dp
            isExpanded -> 250.dp
            isWideScreen -> 212.dp
            else -> 192.dp
        }
        val mapHeight = when {
            isExpanded && isWideScreen -> 190.dp
            isExpanded -> 164.dp
            isWideScreen -> 128.dp
            else -> 112.dp
        }

        // Interaction & frozen drag bounds
        var dragMode by remember { mutableStateOf(MiniDragMode.NONE) }
        var frozenBounds by remember { mutableStateOf<MinimapBounds?>(null) }
        var dragPointerPos by remember { mutableStateOf(Offset.Zero) }
        var grabOffsetWorldX by remember { mutableFloatStateOf(0f) }
        var grabOffsetWorldY by remember { mutableFloatStateOf(0f) }
        var miniCanvasSize by remember { mutableStateOf(IntSize.Zero) }

        val minimapStrokeCache = remember { MinimapStrokeLayerCache() }
        DisposableEffect(minimapStrokeCache) {
            onDispose { minimapStrokeCache.clear() }
        }
        val minimapDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f) }

        val liveFitBounds = remember(strokes, camera, viewportSizePx) {
            MinimapBounds.compute(strokes, camera, viewportSizePx)
        }
        val isDraggingViewport =
            dragMode == MiniDragMode.VIEWPORT_GRAB || dragMode == MiniDragMode.VIEWPORT_SCRUB
        val isPinchingMap = dragMode == MiniDragMode.PINCH_PAN
        val customBounds = remember(
            isCustomView,
            isPinchingMap,
            minimapZoom,
            camera.centerX,
            camera.centerY,
            customCenterX,
            customCenterY,
            customBaseHalfW,
            customBaseHalfH
        ) {
            if (!isCustomView) null
            else {
                val z = minimapZoom.coerceIn(MINIMAP_ZOOM_MIN, MINIMAP_ZOOM_MAX)
                val cx = if (isPinchingMap) customCenterX else camera.centerX.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                val cy = if (isPinchingMap) customCenterY else camera.centerY.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                MinimapBounds.fromCenterAndHalfSpan(
                    centerX = cx,
                    centerY = cy,
                    halfW = customBaseHalfW / z,
                    halfH = customBaseHalfH / z
                )
            }
        }
        val activeBounds = when {
            isDraggingViewport && frozenBounds != null -> frozenBounds!!
            customBounds != null -> customBounds
            else -> liveFitBounds
        }

        val latestBounds by rememberUpdatedState(activeBounds)
        val latestCamera by rememberUpdatedState(camera)
        val latestViewportSize by rememberUpdatedState(viewportSizePx)
        val latestOnNavigate by rememberUpdatedState(onNavigateToWorld)
        val latestOnGlide by rememberUpdatedState(onGlideToWorld ?: onNavigateToWorld)

        fun initializeDefaultZoom(targetX: Float = latestCamera.centerX, targetY: Float = latestCamera.centerY) {
            val fit = MinimapBounds.compute(strokes, latestCamera, latestViewportSize)
            customBaseHalfW = fit.halfW.coerceAtLeast(300f)
            customBaseHalfH = fit.halfH.coerceAtLeast(220f)
            customCenterX = targetX.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
            customCenterY = targetY.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
            minimapZoom = MINIMAP_DEFAULT_ZOOM
            isCustomView = true
            hasInitializedDefaultZoom = true
            frozenBounds = null
        }

        LaunchedEffect(visible) {
            if (visible && !hasInitializedDefaultZoom) {
                initializeDefaultZoom(latestCamera.centerX, latestCamera.centerY)
            }
        }

        fun ensureCustomFrom(bounds: MinimapBounds) {
            if (!isCustomView) {
                customCenterX = latestCamera.centerX.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                customCenterY = latestCamera.centerY.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                customBaseHalfW = bounds.halfW.coerceAtLeast(300f)
                customBaseHalfH = bounds.halfH.coerceAtLeast(220f)
                minimapZoom = 1f
                isCustomView = true
                hasInitializedDefaultZoom = true
            }
        }

        fun currentCustomBounds(): MinimapBounds {
            val z = minimapZoom.coerceIn(MINIMAP_ZOOM_MIN, MINIMAP_ZOOM_MAX)
            return MinimapBounds.fromCenterAndHalfSpan(
                centerX = customCenterX,
                centerY = customCenterY,
                halfW = customBaseHalfW / z,
                halfH = customBaseHalfH / z
            )
        }

        fun zoomMinimapAround(
            factor: Float,
            focusX: Float,
            focusY: Float,
            canvasW: Float,
            canvasH: Float
        ) {
            if (canvasW <= 0f || canvasH <= 0f) return
            val beforeBounds = latestBounds
            ensureCustomFrom(beforeBounds)
            val oldZoom = minimapZoom
            val nextZoom = (oldZoom * factor).coerceIn(MINIMAP_ZOOM_MIN, MINIMAP_ZOOM_MAX)
            if (abs(nextZoom - oldZoom) < 0.0005f) return

            minimapZoom = nextZoom
            // Always keep the minimap centered on the live viewport location
            customCenterX = latestCamera.centerX.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
            customCenterY = latestCamera.centerY.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)

            if (isDraggingViewport) {
                frozenBounds = currentCustomBounds()
            }
        }

        fun panMinimapByPx(dxPx: Float, dyPx: Float, canvasW: Float, canvasH: Float) {
            if (canvasW <= 0f || canvasH <= 0f) return
            val beforeBounds = latestBounds
            ensureCustomFrom(beforeBounds)
            val b = currentCustomBounds()
            val scale = b.scaleFor(canvasW, canvasH)
            customCenterX = (customCenterX - dxPx / scale).coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
            customCenterY = (customCenterY - dyPx / scale).coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
        }

        fun resetMinimapView() {
            if (isCustomView) {
                isCustomView = false
                minimapZoom = 1f
                frozenBounds = null
            } else {
                initializeDefaultZoom(latestCamera.centerX, latestCamera.centerY)
            }
        }

        fun navigateFromMiniPointer(pos: Offset, bounds: MinimapBounds) {
            val w = miniCanvasSize.width.toFloat()
            val h = miniCanvasSize.height.toFloat()
            if (w <= 0f || h <= 0f) return
            val (wx, wy) = bounds.miniToWorld(
                miniX = pos.x.coerceIn(0f, w),
                miniY = pos.y.coerceIn(0f, h),
                canvasWidth = w,
                canvasHeight = h
            )
            latestOnNavigate(
                (wx + grabOffsetWorldX).coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT),
                (wy + grabOffsetWorldY).coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
            )
        }

        // Smooth Edge Auto-Pan while dragging the viewport reticle near any minimap border
        LaunchedEffect(isDraggingViewport) {
            if (!isDraggingViewport) return@LaunchedEffect
            var lastTickNs = System.nanoTime()
            while (true) {
                delay(16L)
                val nowNs = System.nanoTime()
                val dtSec = ((nowNs - lastTickNs) / 1_000_000_000f).coerceIn(0.008f, 0.05f)
                lastTickNs = nowNs

                val w = miniCanvasSize.width.toFloat()
                val h = miniCanvasSize.height.toFloat()
                if (w <= 0f || h <= 0f) continue
                val pos = dragPointerPos

                var edgeX = 0f
                var edgeY = 0f
                if (pos.x < edgePanMarginPx) {
                    edgeX = -((edgePanMarginPx - pos.x) / edgePanMarginPx).coerceAtMost(1.8f)
                } else if (pos.x > w - edgePanMarginPx) {
                    edgeX = ((pos.x - (w - edgePanMarginPx)) / edgePanMarginPx).coerceAtMost(1.8f)
                }
                if (pos.y < edgePanMarginPx) {
                    edgeY = -((edgePanMarginPx - pos.y) / edgePanMarginPx).coerceAtMost(1.8f)
                } else if (pos.y > h - edgePanMarginPx) {
                    edgeY = ((pos.y - (h - edgePanMarginPx)) / edgePanMarginPx).coerceAtMost(1.8f)
                }

                if (edgeX != 0f || edgeY != 0f) {
                    val base = frozenBounds ?: latestBounds
                    ensureCustomFrom(base)
                    customCenterX = base.centerX.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                    customCenterY = base.centerY.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                    val cur = currentCustomBounds()
                    val scale = cur.scaleFor(w, h)
                    val dWorldX = (edgeX * edgePanSpeedPxPerSec * dtSec) / scale
                    val dWorldY = (edgeY * edgePanSpeedPxPerSec * dtSec) / scale
                    customCenterX = (customCenterX + dWorldX).coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                    customCenterY = (customCenterY + dWorldY).coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                    val updated = currentCustomBounds()
                    frozenBounds = updated
                    navigateFromMiniPointer(pos, updated)
                }
            }
        }

        val zoomBadgeLabel = if (!isCustomView) {
            stringResource(R.string.minimap_zoom_fit)
        } else if (abs(minimapZoom - 1f) < 0.04f) {
            "1×"
        } else if (minimapZoom >= 10f) {
            "${minimapZoom.roundToInt()}×"
        } else {
            String.format(java.util.Locale.US, "%.1f×", minimapZoom)
        }

        val frosted = LocalFrostedOverlaysEnabled.current
        Surface(
            color = FrostedSurfaceStyle.darkContainer(frosted),
            shape = RoundedCornerShape(18.dp),
            border = if (isMovingCard) {
                BorderStroke(width = 1.5.dp, color = OchreGold)
            } else {
                FrostedSurfaceStyle.darkBorder(frosted)
            },
            shadowElevation = if (isMovingCard) 14.dp else 8.dp,
            modifier = Modifier
                .width(cardWidth)
                .onSizeChanged { cardSizePx = it }
                .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                .testTag("wall_minimap_card")
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Header row: Draggable grip handle + Label + Expand/Collapse + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { isMovingCard = true },
                                    onDragEnd = { isMovingCard = false },
                                    onDragCancel = { isMovingCard = false },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        cardOffsetX = (cardOffsetX + dragAmount.x)
                                            .coerceIn(latestMinOffsetX, 0f)
                                        cardOffsetY = (cardOffsetY + dragAmount.y)
                                            .coerceIn(0f, latestMaxOffsetY)
                                    }
                                )
                            }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("minimap_drag_handle")
                    ) {
                        Canvas(modifier = Modifier.size(width = 8.dp, height = 12.dp)) {
                            val dotColor = LimestonePaperLight.copy(alpha = if (isMovingCard) 0.95f else 0.5f)
                            val r = 1.1.dp.toPx()
                            val cols = listOf(size.width * 0.25f, size.width * 0.75f)
                            val rows = listOf(size.height * 0.18f, size.height * 0.5f, size.height * 0.82f)
                            for (cy in rows) {
                                for (cx in cols) {
                                    drawCircle(color = dotColor, radius = r, center = Offset(cx, cy))
                                }
                            }
                        }
                        Icon(
                            imageVector = PubWallIcons.MapOutlined,
                            contentDescription = null,
                            tint = OchreGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isExpanded) {
                                "MAP · ${camera.centerX.toInt()}, ${camera.centerY.toInt()}"
                            } else {
                                "MAP"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = LimestonePaperLight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        MiniActionIcon(
                            icon = if (isExpanded) PubWallIcons.CloseFullscreen else PubWallIcons.OpenInFull,
                            contentDescription = stringResource(
                                if (isExpanded) R.string.minimap_collapse else R.string.minimap_expand
                            ),
                            testTag = "minimap_resize_button",
                            onClick = { isExpanded = !isExpanded }
                        )
                        MiniActionIcon(
                            icon = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.minimap_toggle_hide),
                            testTag = "minimap_hide_button",
                            onClick = onDismiss
                        )
                    }
                }

                // Interactive Zoomable & Pannable Miniature Canvas
                val frontierOverlay = remember(
                    strokes,
                    strokes.size,
                    strokes.firstOrNull()?.id,
                    strokes.lastOrNull()?.id
                ) {
                    WallSectorMath.computeFrontierOverlay(strokes, MAX_FRONTIER_SECTORS)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(mapHeight)
                        .clip(RoundedCornerShape(12.dp))
                        .onSizeChanged { miniCanvasSize = it }
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            // Mouse scroll wheel / trackpad zoom (tablets, foldables, ChromeOS)
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Scroll) {
                                            val change = event.changes.firstOrNull() ?: continue
                                            val scrollY = change.scrollDelta.y
                                            if (scrollY != 0f) {
                                                val w = miniCanvasSize.width.toFloat()
                                                val h = miniCanvasSize.height.toFloat()
                                                val factor = exp((-scrollY * 0.24f).coerceIn(-0.9f, 0.9f))
                                                zoomMinimapAround(factor, change.position.x, change.position.y, w, h)
                                                change.consume()
                                            }
                                        }
                                    }
                                }
                            }
                            // Unified touch & mouse navigation: zero-jump viewport grab, tap-to-glide,
                            // drag-to-scrub with edge auto-pan, and two-finger pinch-zoom + map pan
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                val w = miniCanvasSize.width.toFloat()
                                val h = miniCanvasSize.height.toFloat()
                                if (w <= 0f || h <= 0f) return@awaitEachGesture

                                val startBounds = latestBounds
                                val startCam = latestCamera
                                val vpSize = latestViewportSize
                                val safeW = if (vpSize.width > 0) vpSize.width.toFloat() else 1080f
                                val safeH = if (vpSize.height > 0) vpSize.height.toFloat() else 1920f
                                val vpWorldW = safeW / startCam.zoom.coerceAtLeast(0.05f)
                                val vpWorldH = safeH / startCam.zoom.coerceAtLeast(0.05f)
                                val vpCenterMini = startBounds.worldToMini(startCam.centerX, startCam.centerY, w, h)
                                val vpHitW = max(startBounds.worldLengthToMini(vpWorldW, w, h) + 12f, minVpHitPx)
                                val vpHitH = max(startBounds.worldLengthToMini(vpWorldH, w, h) + 12f, minVpHitPx)
                                val insideViewport =
                                    abs(down.position.x - vpCenterMini.x) <= vpHitW * 0.5f &&
                                        abs(down.position.y - vpCenterMini.y) <= vpHitH * 0.5f

                                val (downWx, downWy) = startBounds.miniToWorld(
                                    miniX = down.position.x.coerceIn(0f, w),
                                    miniY = down.position.y.coerceIn(0f, h),
                                    canvasWidth = w,
                                    canvasHeight = h
                                )

                                dragPointerPos = down.position
                                frozenBounds = startBounds

                                var localMode = if (insideViewport) {
                                    grabOffsetWorldX = startCam.centerX - downWx
                                    grabOffsetWorldY = startCam.centerY - downWy
                                    MiniDragMode.VIEWPORT_GRAB
                                } else {
                                    grabOffsetWorldX = 0f
                                    grabOffsetWorldY = 0f
                                    MiniDragMode.PENDING_OUTSIDE
                                }
                                dragMode = localMode
                                down.consume()

                                var prevPinchDist = 0f
                                var prevPinchMid = Offset.Zero
                                var wasCancelled = false

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) {
                                            if (event.type == PointerEventType.Release && event.changes.all { !it.isConsumed }) {
                                                // Normal release
                                            }
                                            break
                                        }

                                        if (pressed.size >= 2) {
                                            val p0 = pressed[0].position
                                            val p1 = pressed[1].position
                                            val mid = Offset((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f)
                                            val dist = hypot(p1.x - p0.x, p1.y - p0.y).coerceAtLeast(10f)

                                            if (localMode != MiniDragMode.PINCH_PAN) {
                                                localMode = MiniDragMode.PINCH_PAN
                                                dragMode = localMode
                                                frozenBounds = null
                                                ensureCustomFrom(latestBounds)
                                                prevPinchMid = mid
                                                prevPinchDist = dist
                                            } else {
                                                val dx = mid.x - prevPinchMid.x
                                                val dy = mid.y - prevPinchMid.y
                                                if (abs(dx) > 0.1f || abs(dy) > 0.1f) {
                                                    val b = latestBounds
                                                    val scale = b.scaleFor(w, h)
                                                    val nextX = (latestCamera.centerX - dx / scale)
                                                        .coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                                                    val nextY = (latestCamera.centerY - dy / scale)
                                                        .coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                                                    customCenterX = nextX
                                                    customCenterY = nextY
                                                    latestOnNavigate(nextX, nextY)
                                                }
                                                val ratio = dist / prevPinchDist.coerceAtLeast(10f)
                                                if (abs(ratio - 1f) > 0.002f) {
                                                    zoomMinimapAround(ratio, w * 0.5f, h * 0.5f, w, h)
                                                }
                                                prevPinchMid = mid
                                                prevPinchDist = dist
                                            }
                                            pressed.forEach { it.consume() }
                                            continue
                                        }

                                        // Single finger active
                                        if (localMode == MiniDragMode.PINCH_PAN) {
                                            // Wait cleanly until all fingers lift after a pinch so we don't jump the camera
                                            pressed.forEach { it.consume() }
                                            continue
                                        }

                                        val active = pressed.first()
                                        dragPointerPos = active.position
                                        active.consume()

                                        if (localMode == MiniDragMode.PENDING_OUTSIDE) {
                                            val moved = hypot(
                                                active.position.x - down.position.x,
                                                active.position.y - down.position.y
                                            )
                                            if (moved >= touchSlopPx) {
                                                localMode = MiniDragMode.VIEWPORT_SCRUB
                                                dragMode = localMode
                                                navigateFromMiniPointer(active.position, frozenBounds ?: startBounds)
                                            }
                                        } else if (
                                            localMode == MiniDragMode.VIEWPORT_GRAB ||
                                            localMode == MiniDragMode.VIEWPORT_SCRUB
                                        ) {
                                            navigateFromMiniPointer(active.position, frozenBounds ?: startBounds)
                                        }
                                    }
                                } catch (_: Throwable) {
                                    wasCancelled = true
                                } finally {
                                    val endedMode = localMode
                                    dragMode = MiniDragMode.NONE
                                    frozenBounds = null
                                    grabOffsetWorldX = 0f
                                    grabOffsetWorldY = 0f
                                    customCenterX = latestCamera.centerX.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                                    customCenterY = latestCamera.centerY.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                                    if (!wasCancelled && endedMode == MiniDragMode.PENDING_OUTSIDE) {
                                        latestOnGlide(
                                            downWx.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT),
                                            downWy.coerceIn(-WORLD_BOUND_LIMIT, WORLD_BOUND_LIMIT)
                                        )
                                    }
                                }
                            }
                        }
                        .testTag("wall_minimap_canvas")
                    ) {
                        // Subtle uncharted limestone backdrop + buildable 3-sector frontier island
                        drawRect(color = Color(0xFFEAE2D4))

                        val b = activeBounds
                        val vis = b.visibleWorldBounds(size.width, size.height)

                        val sectorSizeMiniW = b.worldLengthToMini(WALL_SECTOR_SIZE, size.width, size.height)
                        for ((gx, gy) in frontierOverlay.cells) {
                            val wx0 = gx * WALL_SECTOR_SIZE
                            val wy0 = gy * WALL_SECTOR_SIZE
                            if (wx0 + WALL_SECTOR_SIZE < vis.minX || wx0 > vis.maxX ||
                                wy0 + WALL_SECTOR_SIZE < vis.minY || wy0 > vis.maxY
                            ) {
                                continue
                            }
                            val topLeft = b.worldToMini(wx0, wy0, size.width, size.height)
                            drawRect(
                                color = LimestoneCanvas,
                                topLeft = topLeft,
                                size = Size(sectorSizeMiniW + 0.6f, sectorSizeMiniW + 0.6f)
                            )
                        }

                        // Adaptive dashed sector boundaries (every 1200 world units, strided when zoomed out)
                        val gridColor = LimestoneGridMajor.copy(alpha = 0.8f)
                        val sectorPx = sectorSizeMiniW
                        val stride = max(1, ceil(22f / sectorPx.coerceAtLeast(0.001f)).toInt())
                        val gridStep = WALL_SECTOR_SIZE * stride

                        val startSx = floor(vis.minX / gridStep) * gridStep
                        var wx = startSx
                        while (wx <= vis.maxX) {
                            val pt = b.worldToMini(wx, vis.minY, size.width, size.height)
                            drawLine(
                                color = gridColor,
                                start = Offset(pt.x, 0f),
                                end = Offset(pt.x, size.height),
                                strokeWidth = 0.8f,
                                pathEffect = minimapDashEffect
                            )
                            wx += gridStep
                        }
                        val startSy = floor(vis.minY / gridStep) * gridStep
                        var wy = startSy
                        while (wy <= vis.maxY) {
                            val pt = b.worldToMini(vis.minX, wy, size.width, size.height)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, pt.y),
                                end = Offset(size.width, pt.y),
                                strokeWidth = 0.8f,
                                pathEffect = minimapDashEffect
                            )
                            wy += gridStep
                        }

                        // Origin (0,0) brass/terracotta crosshair
                        val origin = b.worldToMini(0f, 0f, size.width, size.height)
                        if (origin.x in -10f..(size.width + 10f) && origin.y in -10f..(size.height + 10f)) {
                            val originColor = TerracottaPrimary.copy(alpha = 0.48f)
                            drawLine(originColor, Offset(origin.x - 5f, origin.y), Offset(origin.x + 5f, origin.y), 1.1f)
                            drawLine(originColor, Offset(origin.x, origin.y - 5f), Offset(origin.x, origin.y + 5f), 1.1f)
                        }

                        // Live miniature shared strokes: 2x padded offscreen bitmap cache + spatial query
                        val currentScale = b.scaleFor(size.width, size.height)
                        val cacheW = (size.width * 2f).roundToInt().coerceIn(64, 1536)
                        val cacheH = (size.height * 2f).roundToInt().coerceIn(64, 1536)
                        if (!minimapStrokeCache.matches(strokes, currentScale, vis)) {
                            val padHalfW = vis.width
                            val padHalfH = vis.height
                            val cMinX = vis.centerX - padHalfW
                            val cMaxX = vis.centerX + padHalfW
                            val cMinY = vis.centerY - padHalfH
                            val cMaxY = vis.centerY + padHalfH
                            val bmp = minimapStrokeCache.ensureBitmap(cacheW, cacheH)
                            if (bmp != null) {
                                val targetCanvas = ComposeCanvas(bmp)
                                val scaleX = cacheW.toFloat() / (cMaxX - cMinX).coerceAtLeast(1f)
                                val scaleY = cacheH.toFloat() / (cMaxY - cMinY).coerceAtLeast(1f)
                                val strokeScale = min(scaleX, scaleY)
                                val candidates = spatialIndex?.queryVisible(cMinX, cMinY, cMaxX, cMaxY) ?: strokes
                                val cachePath = minimapStrokeCache.scratchPath

                                minimapStrokeCache.drawScope.draw(
                                    density = this,
                                    layoutDirection = layoutDirection,
                                    canvas = targetCanvas,
                                    size = Size(cacheW.toFloat(), cacheH.toFloat())
                                ) {
                                    drawRect(color = Color.Transparent, blendMode = BlendMode.Clear)
                                    for (stroke in candidates) {
                                        val count = min(stroke.pointsX.size, stroke.pointsY.size)
                                        if (count < 2) continue
                                        if (
                                            stroke.maxX.toFloat() < cMinX ||
                                            stroke.minX.toFloat() > cMaxX ||
                                            stroke.maxY.toFloat() < cMinY ||
                                            stroke.minY.toFloat() > cMaxY
                                        ) continue

                                        val color = AtelierPalette.colorFromArgb(stroke.colorArgb)
                                            .copy(alpha = 0.85f)
                                        val step = max(1, count / 18)
                                        cachePath.rewind()
                                        cachePath.moveTo(
                                            (stroke.pointsX[0].toFloat() - cMinX) * scaleX,
                                            (stroke.pointsY[0].toFloat() - cMinY) * scaleY
                                        )
                                        var idx = step
                                        while (idx < count) {
                                            cachePath.lineTo(
                                                (stroke.pointsX[idx].toFloat() - cMinX) * scaleX,
                                                (stroke.pointsY[idx].toFloat() - cMinY) * scaleY
                                            )
                                            idx += step
                                        }
                                        cachePath.lineTo(
                                            (stroke.pointsX[count - 1].toFloat() - cMinX) * scaleX,
                                            (stroke.pointsY[count - 1].toFloat() - cMinY) * scaleY
                                        )

                                        val miniWidth = max(
                                            1.2f,
                                            stroke.strokeWidth.toFloat() * strokeScale
                                        ).coerceAtMost(5.0f)
                                        drawPath(
                                            path = cachePath,
                                            color = color,
                                            style = Stroke(
                                                width = miniWidth,
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }
                                }
                                minimapStrokeCache.strokesRef = strokes
                                minimapStrokeCache.strokeCount = strokes.size
                                minimapStrokeCache.firstId = strokes.firstOrNull()?.id
                                minimapStrokeCache.lastId = strokes.lastOrNull()?.id
                                minimapStrokeCache.scale = currentScale
                                minimapStrokeCache.minX = cMinX
                                minimapStrokeCache.minY = cMinY
                                minimapStrokeCache.maxX = cMaxX
                                minimapStrokeCache.maxY = cMaxY
                                minimapStrokeCache.valid = true
                            }
                        }
                        minimapStrokeCache.bitmap?.takeIf { minimapStrokeCache.valid }?.let { cachedBmp ->
                            val topLeft = b.worldToMini(
                                minimapStrokeCache.minX,
                                minimapStrokeCache.minY,
                                size.width,
                                size.height
                            )
                            val bottomRight = b.worldToMini(
                                minimapStrokeCache.maxX,
                                minimapStrokeCache.maxY,
                                size.width,
                                size.height
                            )
                            val dstW = bottomRight.x - topLeft.x
                            val dstH = bottomRight.y - topLeft.y
                            if (dstW > 1f && dstH > 1f) {
                                withTransform({
                                    translate(left = topLeft.x, top = topLeft.y)
                                    scale(
                                        scaleX = dstW / cachedBmp.width.toFloat(),
                                        scaleY = dstH / cachedBmp.height.toFloat(),
                                        pivot = Offset.Zero
                                    )
                                }) {
                                    drawImage(
                                        image = cachedBmp,
                                        filterQuality = FilterQuality.Low
                                    )
                                }
                            }
                        }

                        // Dashed outer boundary of the 3-sector buildable frontier
                        val frontierBorderColor = TerracottaPrimary.copy(alpha = 0.44f)
                        for (edge in frontierOverlay.edges) {
                            val ex0 = edge[0]
                            val ey0 = edge[1]
                            val ex1 = edge[2]
                            val ey1 = edge[3]
                            if (maxOf(ex0, ex1) < vis.minX || minOf(ex0, ex1) > vis.maxX ||
                                maxOf(ey0, ey1) < vis.minY || minOf(ey0, ey1) > vis.maxY
                            ) {
                                continue
                            }
                            drawLine(
                                color = frontierBorderColor,
                                start = b.worldToMini(ex0, ey0, size.width, size.height),
                                end = b.worldToMini(ex1, ey1, size.width, size.height),
                                strokeWidth = 1.2f,
                                pathEffect = minimapDashEffect
                            )
                        }

                        // Live "Fresh Ink" golden pulse ripples for recent strokes from other artists
                        val nowMs = pulseClockMs
                        for (pulse in freshInkPulses) {
                            val ageMs = (nowMs - pulse.createdAtMs).coerceAtLeast(0L)
                            if (ageMs >= 12_000L) continue
                            val lifeAlpha = (1f - ageMs / 12_000f).coerceIn(0f, 1f)
                            val cycle = ((ageMs % 1500L) / 1500f)
                            val pt = b.worldToMini(pulse.worldX, pulse.worldY, size.width, size.height)
                            if (pt.x !in -24f..(size.width + 24f) || pt.y !in -24f..(size.height + 24f)) continue
                            drawCircle(
                                color = OchreGold.copy(alpha = (1f - cycle) * 0.72f * lifeAlpha),
                                radius = 4f + cycle * 15f,
                                center = pt,
                                style = Stroke(width = 1.8f)
                            )
                            drawCircle(
                                color = OchreGold.copy(alpha = 0.95f * lifeAlpha),
                                radius = 3.2f,
                                center = pt
                            )
                        }

                        // Active Viewport Position Reticle (with tactile grab highlight)
                        val safeW = if (viewportSizePx.width > 0) viewportSizePx.width.toFloat() else 1080f
                        val safeH = if (viewportSizePx.height > 0) viewportSizePx.height.toFloat() else 1920f
                        val vpWorldW = safeW / camera.zoom.coerceAtLeast(0.05f)
                        val vpWorldH = safeH / camera.zoom.coerceAtLeast(0.05f)

                        val vpMiniW = b.worldLengthToMini(vpWorldW, size.width, size.height)
                            .coerceAtLeast(10f)
                        val vpMiniH = b.worldLengthToMini(vpWorldH, size.width, size.height)
                            .coerceAtLeast(10f)
                        val centerMini = b.worldToMini(camera.centerX, camera.centerY, size.width, size.height)
                        val rectLeft = centerMini.x - vpMiniW * 0.5f
                        val rectTop = centerMini.y - vpMiniH * 0.5f

                        if (isDraggingViewport) {
                            drawRect(
                                color = TerracottaPrimary.copy(alpha = 0.28f),
                                topLeft = Offset(rectLeft, rectTop),
                                size = Size(vpMiniW, vpMiniH),
                                style = Stroke(width = 5f)
                            )
                        }
                        drawRect(
                            color = TerracottaPrimary.copy(alpha = if (isDraggingViewport) 0.24f else 0.15f),
                            topLeft = Offset(rectLeft, rectTop),
                            size = Size(vpMiniW, vpMiniH)
                        )
                        drawRect(
                            color = TerracottaPrimary,
                            topLeft = Offset(rectLeft, rectTop),
                            size = Size(vpMiniW, vpMiniH),
                            style = Stroke(width = if (isDraggingViewport) 2.2f else 1.8f)
                        )
                        drawCircle(
                            color = EspressoInk,
                            radius = if (isDraggingViewport) 2.8f else 2.4f,
                            center = centerMini
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 1.1f,
                            center = centerMini
                        )
                    }

                    // Floating Compact Minimap Zoom Pill (- / Fit or 2.4× / +)
                    Surface(
                        color = CharcoalPanel.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.75.dp, LimestonePaperLight.copy(alpha = 0.18f)),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier.padding(2.dp)
                        ) {
                            MiniZoomStepButton(
                                text = "−",
                                contentDescription = stringResource(R.string.minimap_zoom_out),
                                testTag = "minimap_zoom_out_button",
                                onClick = {
                                    zoomMinimapAround(
                                        factor = 1f / 1.5f,
                                        focusX = miniCanvasSize.width * 0.5f,
                                        focusY = miniCanvasSize.height * 0.5f,
                                        canvasW = miniCanvasSize.width.toFloat(),
                                        canvasH = miniCanvasSize.height.toFloat()
                                    )
                                }
                            )
                            val zoomResetDesc = stringResource(R.string.minimap_zoom_reset_desc)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(22.dp)
                                    .widthIn(min = 28.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isCustomView) OchreGold.copy(alpha = 0.28f) else Color.Transparent
                                    )
                                    .clickable(
                                        role = Role.Button,
                                        onClick = { resetMinimapView() }
                                    )
                                    .padding(horizontal = 5.dp)
                                    .semantics {
                                        contentDescription = zoomResetDesc
                                    }
                                    .testTag("minimap_zoom_reset_button")
                            ) {
                                Text(
                                    text = zoomBadgeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 11.sp
                                    ),
                                    color = if (isCustomView) Color(0xFFFDE7BC) else LimestonePaperLight.copy(alpha = 0.92f),
                                    maxLines = 1
                                )
                            }
                            MiniZoomStepButton(
                                text = "+",
                                contentDescription = stringResource(R.string.minimap_zoom_in),
                                testTag = "minimap_zoom_in_button",
                                onClick = {
                                    zoomMinimapAround(
                                        factor = 1.5f,
                                        focusX = miniCanvasSize.width * 0.5f,
                                        focusY = miniCanvasSize.height * 0.5f,
                                        canvasW = miniCanvasSize.width.toFloat(),
                                        canvasH = miniCanvasSize.height.toFloat()
                                    )
                                }
                            )
                        }
                    }

                    // Subtle inner border frame
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        Surface(
                            color = Color.Transparent,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (isDraggingViewport || isPinchingMap) 1.5.dp else 1.dp,
                                color = when {
                                    isDraggingViewport -> TerracottaPrimary
                                    isPinchingMap -> OchreGold
                                    else -> LimestoneBorder.copy(alpha = 0.9f)
                                }
                            ),
                            modifier = Modifier.fillMaxSize()
                        ) {}
                    }
                }

                // Compact Footer Controls: Origin, Center (on artwork), and Random
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniFooterButton(
                        icon = PubWallIcons.FilterCenterFocus,
                        label = stringResource(R.string.minimap_origin),
                        contentDescription = stringResource(R.string.explorer_jump_origin),
                        testTag = "minimap_origin_button",
                        onClick = {
                            frozenBounds = null
                            onJumpOrigin()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    MiniFooterButton(
                        icon = PubWallIcons.MyLocation,
                        label = stringResource(R.string.minimap_center),
                        contentDescription = stringResource(R.string.minimap_center_desc),
                        testTag = "minimap_center_button",
                        onClick = {
                            frozenBounds = null
                            onCenterArtwork()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    MiniFooterButton(
                        icon = PubWallIcons.Shuffle,
                        label = stringResource(R.string.minimap_random),
                        contentDescription = stringResource(R.string.minimap_random_desc),
                        testTag = "minimap_random_button",
                        onClick = {
                            frozenBounds = null
                            onRandomArtwork()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniZoomStepButton(
    text: String,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 12.sp
            ),
            color = LimestonePaperLight
        )
    }
}

@Composable
private fun MiniActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = LimestonePaperLight.copy(alpha = 0.88f),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun MiniFooterButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CharcoalPanelElevated,
        shape = RoundedCornerShape(9.dp),
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = LimestonePaperLight,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.sp),
                color = LimestonePaperLight.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}
