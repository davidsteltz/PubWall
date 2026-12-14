package com.example.ui.canvas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DraftingGuide
import com.example.data.DraftingGuideType
import com.example.data.DrawingTool
import com.example.data.SpatialStrokeIndex
import com.example.data.StencilMask
import com.example.data.StrokeBlendMode
import com.example.data.StrokeHitTester
import com.example.data.StrokePoint
import com.example.data.StudioSurfaceTone
import com.example.data.WALL_SECTOR_SIZE
import com.example.data.WallSectorMath
import com.example.data.WallStroke
import com.example.ui.canvas.DraftingGuideHelper.drawActiveDraftingGuideOverlay
import com.example.ui.canvas.TactileStrokeRenderer.drawActiveStencilOverlay
import com.example.ui.canvas.TactileStrokeRenderer.drawDraftOpaqueSegments
import com.example.ui.canvas.TactileStrokeRenderer.drawDraftSpraySlice
import com.example.ui.canvas.TactileStrokeRenderer.drawDraftStroke
import com.example.ui.canvas.TactileStrokeRenderer.drawInfiniteWallSurface
import com.example.ui.canvas.TactileStrokeRenderer.drawWallStroke
import com.example.ui.components.FrostedBackdropCache
import com.example.ui.components.FrostedSurfaceStyle
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import com.example.viewmodel.InteractionMode
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure proportional brush-size stepping helper shared with desktop mouse wheel / trackpad controls.
 */
internal fun computeProportionalBrushSizeStep(
    currentWidth: Float,
    direction: Int,
    minWidth: Float,
    maxWidth: Float
): Float {
    val minW = minWidth.coerceAtLeast(0.5f)
    val maxW = max(minW, maxWidth)
    val cur = currentWidth.coerceIn(minW, maxW)
    val dir = when {
        direction > 0 -> 1
        direction < 0 -> -1
        else -> 0
    }
    if (dir == 0) return cur
    val step = if (dir > 0) {
        when {
            cur < 4f -> 0.2f
            cur < 10f -> 0.5f
            cur < 20f -> 1f
            cur < 36f -> 2f
            else -> 3f
        }
    } else {
        when {
            cur <= 4f -> 0.2f
            cur <= 10f -> 0.5f
            cur <= 20f -> 1f
            cur <= 36f -> 2f
            else -> 3f
        }
    }
    val raw = cur + dir * step
    val snapped = if (step < 1f) {
        ((raw / step).roundToInt() * step)
    } else {
        raw.roundToInt().toFloat()
    }
    return ((snapped * 100f).roundToInt() / 100f).coerceIn(minW, maxW)
}

/**
 * Adjust brush opacity in clean 5% increments clamped to [15%, 100%].
 */
internal fun computeOpacityWheelStep(
    currentOpacity: Float,
    direction: Int,
    minOpacity: Float = 0.15f,
    maxOpacity: Float = 1.0f
): Float {
    val cur = currentOpacity.coerceIn(minOpacity, maxOpacity)
    val dir = when {
        direction > 0 -> 1
        direction < 0 -> -1
        else -> 0
    }
    if (dir == 0) return cur
    val currentPct = (cur * 100f).roundToInt()
    val targetPct = if (dir > 0) {
        val base = floor(currentPct / 5.0).toInt() * 5
        val next = base + 5
        if (next <= currentPct) currentPct + 5 else next
    } else {
        val base = ceil(currentPct / 5.0).toInt() * 5
        val next = base - 5
        if (next >= currentPct) currentPct - 5 else next
    }
    val minPct = (minOpacity * 100f).roundToInt()
    val maxPct = (maxOpacity * 100f).roundToInt()
    return targetPct.coerceIn(minPct, maxPct) / 100f
}

internal fun formatBrushSizeBadge(width: Float): String {
    return if (width >= 10f || abs(width - width.roundToInt()) < 0.05f) {
        "${width.roundToInt()} pt"
    } else {
        String.format(java.util.Locale.US, "%.1f pt", width)
    }
}

private data class WheelHudFeedback(
    val label: String,
    val positionPx: Offset,
    val token: Long
)

private class StaticWallSnapshotCache {
    var bitmap: ImageBitmap? = null
    val drawScope = CanvasDrawScope()
    var valid: Boolean = false
    var width: Int = 0
    var height: Int = 0
    var centerX: Float = Float.NaN
    var centerY: Float = Float.NaN
    var zoom: Float = Float.NaN
    var strokesRef: List<WallStroke>? = null
    var richSurfaceGrain: Boolean = true
    var gridStyle: WallGridStyle = WallGridStyle.SQUARE
    var surfaceTone: StudioSurfaceTone = StudioSurfaceTone.LIMESTONE
    var highlightIds: Set<String> = emptySet()
    var version: Int = 0

    fun matches(
        w: Int,
        h: Int,
        camera: CameraState,
        strokes: List<WallStroke>,
        richGrain: Boolean,
        grid: WallGridStyle,
        tone: StudioSurfaceTone,
        highlights: Set<String>
    ): Boolean = valid &&
        bitmap != null &&
        width == w &&
        height == h &&
        centerX == camera.centerX &&
        centerY == camera.centerY &&
        zoom == camera.zoom &&
        strokesRef === strokes &&
        richSurfaceGrain == richGrain &&
        gridStyle == grid &&
        surfaceTone == tone &&
        highlightIds == highlights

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

    fun invalidate() {
        valid = false
        strokesRef = null
        highlightIds = emptySet()
    }

    fun clear() {
        bitmap = null
        valid = false
        width = 0
        height = 0
        strokesRef = null
        highlightIds = emptySet()
    }
}

private data class SectorTileKey(
    val cx: Int,
    val cy: Int,
    val tilePx: Int,
    val richDetail: Boolean
)

private class SectorTileEntry(
    var bitmap: ImageBitmap?,
    var signature: Long,
    var isEmpty: Boolean,
    var hasSpecialBlend: Boolean
)

/**
 * LRU offscreen sector tile cache: rasterizes each 1200x1200 world sector into a transparent
 * offscreen ImageBitmap once per sector signature so panning/flinging dense murals blits 4-9
 * cached GPU textures per frame instead of re-tesselating hundreds of tactile brush strokes.
 */
private class WallSectorTileCache(
    private val maxEntries: Int = 20,
    private val maxBytes: Long = 20L * 1024L * 1024L
) {
    private val tileDrawScope = CanvasDrawScope()
    private var totalBytes: Long = 0L
    private val cache = LinkedHashMap<SectorTileKey, SectorTileEntry>(maxEntries + 2, 0.75f, true)

    private fun entryBytes(entry: SectorTileEntry?): Long {
        val bmp = entry?.bitmap ?: return 0L
        return bmp.width.toLong() * bmp.height.toLong() * 4L
    }

    private fun putEntry(key: SectorTileKey, entry: SectorTileEntry) {
        val prev = cache.put(key, entry)
        if (prev != null) {
            totalBytes = (totalBytes - entryBytes(prev)).coerceAtLeast(0L)
        }
        totalBytes += entryBytes(entry)
        val iter = cache.entries.iterator()
        while (iter.hasNext() && (cache.size > maxEntries || totalBytes > maxBytes)) {
            val eldest = iter.next()
            if (eldest.key == key && cache.size == 1) break
            totalBytes = (totalBytes - entryBytes(eldest.value)).coerceAtLeast(0L)
            eldest.value.bitmap = null
            iter.remove()
        }
    }

    fun clear() {
        for (entry in cache.values) {
            entry.bitmap = null
        }
        cache.clear()
        totalBytes = 0L
    }

    fun quantizedTilePx(zoom: Float): Int {
        val target = WALL_SECTOR_SIZE * zoom
        return if (target <= 384f) 384 else 512
    }

    fun drawSector(
        scope: DrawScope,
        cx: Int,
        cy: Int,
        tilePx: Int,
        richDetail: Boolean,
        camera: CameraState,
        spatialIndex: SpatialStrokeIndex,
        frameStartNs: Long,
        bakedThisFrame: IntArray
    ) {
        val halfW = scope.size.width * 0.5f
        val halfH = scope.size.height * 0.5f
        val worldLeft = cx * WALL_SECTOR_SIZE
        val worldTop = cy * WALL_SECTOR_SIZE
        val sx0 = halfW + (worldLeft - camera.centerX) * camera.zoom
        val sy0 = halfH + (worldTop - camera.centerY) * camera.zoom
        val sx1 = halfW + (worldLeft + WALL_SECTOR_SIZE - camera.centerX) * camera.zoom
        val sy1 = halfH + (worldTop + WALL_SECTOR_SIZE - camera.centerY) * camera.zoom
        if (sx1 < -2f || sy1 < -2f || sx0 > scope.size.width + 2f || sy0 > scope.size.height + 2f) {
            return
        }

        val sig = spatialIndex.sectorSignature(cx, cy)
        val key = SectorTileKey(cx = cx, cy = cy, tilePx = tilePx, richDetail = richDetail)
        var entry = cache[key]
        if (entry == null || entry.signature != sig) {
            val sectorStrokes = spatialIndex.querySector(cx, cy)
            // Never stall a single UI draw frame (>1000ms SurfaceSyncGroup deadline) by baking
            // dense sectors or multiple uncached tiles synchronously inside Canvas.onDraw.
            val overBudget = bakedThisFrame[0] >= 1 ||
                (System.nanoTime() - frameStartNs) > 6_000_000L ||
                sectorStrokes.size > 160
            if (overBudget) {
                if (sectorStrokes.isNotEmpty()) {
                    scope.clipRect(left = sx0, top = sy0, right = sx1, bottom = sy1) {
                        for (stroke in sectorStrokes) {
                            drawWallStroke(stroke, camera, richSurfaceGrain = richDetail)
                        }
                    }
                }
                return
            }
            entry = bakeSectorTile(
                cx = cx,
                cy = cy,
                tilePx = tilePx,
                richDetail = richDetail,
                sig = sig,
                existing = entry,
                spatialIndex = spatialIndex,
                density = scope,
                layoutDirection = scope.layoutDirection
            )
            putEntry(key, entry)
            if (!entry.isEmpty && !entry.hasSpecialBlend) {
                bakedThisFrame[0] += 1
            }
        }

        if (entry.isEmpty) return

        if (entry.hasSpecialBlend || entry.bitmap == null) {
            val sectorStrokes = spatialIndex.querySector(cx, cy)
            if (sectorStrokes.isEmpty()) return
            scope.clipRect(left = sx0, top = sy0, right = sx1, bottom = sy1) {
                for (stroke in sectorStrokes) {
                    drawWallStroke(stroke, camera, richSurfaceGrain = richDetail)
                }
            }
            return
        }

        val bmp = entry.bitmap ?: return
        val drawW = sx1 - sx0
        val drawH = sy1 - sy0
        if (drawW <= 0.5f || drawH <= 0.5f) return
        scope.withTransform({
            translate(left = sx0, top = sy0)
            scale(
                scaleX = drawW / bmp.width.toFloat(),
                scaleY = drawH / bmp.height.toFloat(),
                pivot = Offset.Zero
            )
        }) {
            drawImage(
                image = bmp,
                filterQuality = FilterQuality.Low
            )
        }
    }

    /**
     * Pre-bakes a single off-screen neighbor sector when idle. Returns true if work was done.
     */
    fun prewarmSectorIfNeeded(
        cx: Int,
        cy: Int,
        tilePx: Int,
        richDetail: Boolean,
        spatialIndex: SpatialStrokeIndex,
        density: Density,
        layoutDirection: LayoutDirection
    ): Boolean {
        val sig = spatialIndex.sectorSignature(cx, cy)
        val key = SectorTileKey(cx = cx, cy = cy, tilePx = tilePx, richDetail = richDetail)
        val existing = cache[key]
        if (existing != null && existing.signature == sig) return false
        val baked = bakeSectorTile(
            cx = cx,
            cy = cy,
            tilePx = tilePx,
            richDetail = richDetail,
            sig = sig,
            existing = existing,
            spatialIndex = spatialIndex,
            density = density,
            layoutDirection = layoutDirection
        )
        putEntry(key, baked)
        return !baked.isEmpty && !baked.hasSpecialBlend
    }

    private fun bakeSectorTile(
        cx: Int,
        cy: Int,
        tilePx: Int,
        richDetail: Boolean,
        sig: Long,
        existing: SectorTileEntry?,
        spatialIndex: SpatialStrokeIndex,
        density: Density,
        layoutDirection: LayoutDirection
    ): SectorTileEntry {
        val sectorStrokes = spatialIndex.querySector(cx, cy)
        if (sectorStrokes.isEmpty()) {
            return SectorTileEntry(bitmap = null, signature = sig, isEmpty = true, hasSpecialBlend = false)
        }
        if (sectorStrokes.any { it.strokeBlendMode != StrokeBlendMode.NORMAL }) {
            return SectorTileEntry(bitmap = null, signature = sig, isEmpty = false, hasSpecialBlend = true)
        }
        val worldLeft = cx * WALL_SECTOR_SIZE
        val worldTop = cy * WALL_SECTOR_SIZE
        val bmp = existing?.bitmap?.takeIf { it.width == tilePx && it.height == tilePx }
            ?: try {
                ImageBitmap(tilePx, tilePx)
            } catch (_: OutOfMemoryError) {
                clear()
                return SectorTileEntry(bitmap = null, signature = sig, isEmpty = false, hasSpecialBlend = false)
            }
        val targetCanvas = ComposeCanvas(bmp)
        val tileCamera = CameraState(
            centerX = worldLeft + WALL_SECTOR_SIZE * 0.5f,
            centerY = worldTop + WALL_SECTOR_SIZE * 0.5f,
            zoom = tilePx.toFloat() / WALL_SECTOR_SIZE
        )
        tileDrawScope.draw(
            density = density,
            layoutDirection = layoutDirection,
            canvas = targetCanvas,
            size = Size(tilePx.toFloat(), tilePx.toFloat())
        ) {
            drawRect(color = Color.Transparent, blendMode = BlendMode.Clear)
            for (stroke in sectorStrokes) {
                drawWallStroke(stroke, tileCamera, richSurfaceGrain = richDetail)
            }
        }
        return SectorTileEntry(bitmap = bmp, signature = sig, isEmpty = false, hasSpecialBlend = false)
    }
}

/**
 * Incremental offscreen draft buffer for live sketching. Stamps only newly added spray points
 * or finalized opaque curve segments so marathon drags and hold-and-spray dwell stay O(1).
 */
private class IncrementalDraftBuffer {
    var bitmap: ImageBitmap? = null
    val drawScope = CanvasDrawScope()
    var width: Int = 0
    var height: Int = 0
    var seed: Long = Long.MIN_VALUE
    var tool: DrawingTool? = null
    var colorArgb: Long = 0L
    var strokeWidth: Float = -1f
    var strokeOpacity: Float = -1f
    var blendMode: StrokeBlendMode = StrokeBlendMode.NORMAL
    var camX: Float = Float.NaN
    var camY: Float = Float.NaN
    var camZoom: Float = Float.NaN
    var richGrain: Boolean = true
    var stencil: StencilMask? = null
    var bakedCount: Int = 0

    fun reset() {
        bakedCount = 0
        seed = Long.MIN_VALUE
    }

    fun matchesContext(
        w: Int,
        h: Int,
        draftSeed: Long,
        selectedTool: DrawingTool,
        selectedColorArgb: Long,
        widthWorld: Float,
        opacity: Float,
        mode: StrokeBlendMode,
        camera: CameraState,
        grain: Boolean,
        activeStencil: StencilMask?
    ): Boolean = bitmap != null &&
        width == w &&
        height == h &&
        seed == draftSeed &&
        tool == selectedTool &&
        colorArgb == selectedColorArgb &&
        strokeWidth == widthWorld &&
        strokeOpacity == opacity &&
        blendMode == mode &&
        camX == camera.centerX &&
        camY == camera.centerY &&
        camZoom == camera.zoom &&
        richGrain == grain &&
        stencil == activeStencil

    fun ensureBitmap(w: Int, h: Int): ImageBitmap? {
        val current = bitmap
        if (current != null && current.width == w && current.height == h) return current
        bitmap = null
        bakedCount = 0
        return try {
            ImageBitmap(w, h).also {
                bitmap = it
                width = w
                height = h
            }
        } catch (_: OutOfMemoryError) {
            width = 0
            height = 0
            null
        }
    }

    fun clear() {
        bitmap = null
        width = 0
        height = 0
        bakedCount = 0
        seed = Long.MIN_VALUE
        stencil = null
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun InfiniteWallCanvas(
    strokes: List<WallStroke>,
    draftPoints: List<StrokePoint>,
    draftSeed: Long,
    selectedTool: DrawingTool,
    selectedColorArgb: Long,
    strokeWidth: Float,
    camera: CameraState,
    interactionMode: InteractionMode,
    onViewportSizeChanged: (IntSize) -> Unit,
    onBeginStroke: (StrokePoint) -> Unit,
    onExtendStroke: (StrokePoint) -> Unit,
    onFinishStroke: () -> Unit,
    onCancelDraft: () -> Unit,
    onPanDelta: (dxScreen: Float, dyScreen: Float) -> Unit,
    onZoomGesture: (zoomFactor: Float, focalFromCenterX: Float, focalFromCenterY: Float) -> Unit,
    onZoomToWorldRect: (minX: Float, minY: Float, maxX: Float, maxY: Float, vw: Float, vh: Float) -> Unit,
    modifier: Modifier = Modifier,
    strokeOpacity: Float = selectedTool.defaultOpacity,
    strokeBlendMode: StrokeBlendMode = StrokeBlendMode.NORMAL,
    spatialIndex: SpatialStrokeIndex? = null,
    highlightedStrokeIds: Set<String> = emptySet(),
    selectedAreaWorldBounds: FloatArray? = null,
    onInspectTap: ((StrokePoint) -> Unit)? = null,
    onSelectWorldRect: ((minX: Float, minY: Float, maxX: Float, maxY: Float) -> Unit)? = null,
    allowInspectInPan: Boolean = false,
    richSurfaceGrain: Boolean = true,
    frostedOverlays: Boolean = true,
    gridStyle: WallGridStyle = WallGridStyle.SQUARE,
    surfaceTone: StudioSurfaceTone = StudioSurfaceTone.LIMESTONE,
    activeStencil: StencilMask? = null,
    onUpdateStencil: ((StencilMask) -> Unit)? = null,
    activeGuide: DraftingGuide? = null,
    onUpdateGuide: ((DraftingGuide) -> Unit)? = null,
    onStrokeSoundBegin: ((screenX: Float, screenY: Float, viewportWidth: Float) -> Unit)? = null,
    onStrokeSoundMove: ((screenX: Float, screenY: Float, viewportWidth: Float) -> Unit)? = null,
    onStrokeSoundEnd: (() -> Unit)? = null,
    onPanFling: ((vxScreenPxPerSec: Float, vyScreenPxPerSec: Float) -> Unit)? = null,
    onCancelCameraMotion: (() -> Unit)? = null,
    onStylusDetected: (() -> Unit)? = null,
    onAdjustBrushSize: ((Float) -> Unit)? = null,
    onAdjustBrushOpacity: ((Float) -> Unit)? = null
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zoomBoxStart by remember { mutableStateOf<Offset?>(null) }
    var zoomBoxCurrent by remember { mutableStateOf<Offset?>(null) }
    var selectBoxStart by remember { mutableStateOf<Offset?>(null) }
    var selectBoxCurrent by remember { mutableStateOf<Offset?>(null) }
    var sprayHoldWorldPos by remember { mutableStateOf<StrokePoint?>(null) }
    var activeGuideSnapSession by remember { mutableStateOf<DraftingGuideSnapSession?>(null) }
    var isCanvasGestureActive by remember { mutableStateOf(false) }
    var desktopHoverPos by remember { mutableStateOf<Offset?>(null) }
    var wheelHudFeedback by remember { mutableStateOf<WheelHudFeedback?>(null) }
    var wheelHudToken by remember { mutableLongStateOf(0L) }
    val fallbackSpatialIndexRef = remember { arrayOfNulls<SpatialStrokeIndex>(1) }
    val resolvedSpatialIndex = spatialIndex ?: remember(strokes) {
        SpatialStrokeIndex.updateFrom(fallbackSpatialIndexRef[0], strokes).also {
            fallbackSpatialIndexRef[0] = it
        }
    }
    val staticCache = remember { StaticWallSnapshotCache() }
    val frostedBackdropCache = remember { FrostedBackdropCache() }
    val sectorTileCache = remember { WallSectorTileCache(maxEntries = 20) }
    val draftBuffer = remember { IncrementalDraftBuffer() }
    DisposableEffect(staticCache, frostedBackdropCache, sectorTileCache, draftBuffer) {
        onDispose {
            staticCache.clear()
            frostedBackdropCache.clear()
            sectorTileCache.clear()
            draftBuffer.clear()
        }
    }
    val density = LocalDensity.current
    val layoutDir = LocalLayoutDirection.current
    val scratchHaloPath = remember { Path() }
    val dashEffect10 = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val dashEffect12 = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }

    val hasDraftPoints by remember(draftPoints) { derivedStateOf { draftPoints.isNotEmpty() } }
    val needsOffscreenBlend = remember(strokes, strokeBlendMode, hasDraftPoints) {
        (hasDraftPoints && strokeBlendMode != StrokeBlendMode.NORMAL) ||
            strokes.any { it.strokeBlendMode != StrokeBlendMode.NORMAL }
    }

    var tileWarmRevision by remember { mutableIntStateOf(0) }

    // Paced pre-warming of uncached visible sectors first, then 1-sector perimeter ring after camera settles
    LaunchedEffect(camera, resolvedSpatialIndex, richSurfaceGrain, canvasSize, hasDraftPoints) {
        if (hasDraftPoints || strokes.size < 48 || camera.zoom !in 0.14f..1.85f) return@LaunchedEffect
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@LaunchedEffect
        delay(90L)
        val halfW = canvasSize.width * 0.5f
        val halfH = canvasSize.height * 0.5f
        val minCx = WallSectorMath.sectorCoord(camera.centerX - halfW / camera.zoom)
        val maxCx = WallSectorMath.sectorCoord(camera.centerX + halfW / camera.zoom)
        val minCy = WallSectorMath.sectorCoord(camera.centerY - halfH / camera.zoom)
        val maxCy = WallSectorMath.sectorCoord(camera.centerY + halfH / camera.zoom)
        val visibleCount = (maxCx - minCx + 1).coerceAtLeast(0) * (maxCy - minCy + 1).coerceAtLeast(0)
        if (visibleCount !in 1..20) return@LaunchedEffect
        val tilePx = sectorTileCache.quantizedTilePx(camera.zoom)
        var baked = 0
        for (cx in minCx..maxCx) {
            for (cy in minCy..maxCy) {
                val didBake = sectorTileCache.prewarmSectorIfNeeded(
                    cx = cx,
                    cy = cy,
                    tilePx = tilePx,
                    richDetail = richSurfaceGrain,
                    spatialIndex = resolvedSpatialIndex,
                    density = density,
                    layoutDirection = layoutDir
                )
                if (didBake) {
                    tileWarmRevision += 1
                    baked += 1
                    if (baked >= 6) return@LaunchedEffect
                    delay(20L)
                }
            }
        }
        delay(100L)
        for (cx in (minCx - 1)..(maxCx + 1)) {
            for (cy in (minCy - 1)..(maxCy + 1)) {
                if (cx in minCx..maxCx && cy in minCy..maxCy) continue
                val didBake = sectorTileCache.prewarmSectorIfNeeded(
                    cx = cx,
                    cy = cy,
                    tilePx = tilePx,
                    richDetail = richSurfaceGrain,
                    spatialIndex = resolvedSpatialIndex,
                    density = density,
                    layoutDirection = layoutDir
                )
                if (didBake) {
                    baked += 1
                    if (baked >= 6) return@LaunchedEffect
                    delay(20L)
                }
            }
        }
    }

    val latestCamera by rememberUpdatedState(camera)
    val latestMode by rememberUpdatedState(interactionMode)
    val latestTool by rememberUpdatedState(selectedTool)
    val latestSize by rememberUpdatedState(canvasSize)
    val latestOnInspectTap by rememberUpdatedState(onInspectTap)
    val latestOnSelectWorldRect by rememberUpdatedState(onSelectWorldRect)
    val latestAllowInspectInPan by rememberUpdatedState(allowInspectInPan)
    val latestActiveStencil by rememberUpdatedState(activeStencil)
    val latestOnUpdateStencil by rememberUpdatedState(onUpdateStencil)
    val latestActiveGuide by rememberUpdatedState(activeGuide)
    val latestOnUpdateGuide by rememberUpdatedState(onUpdateGuide)
    val latestOnBeginStroke by rememberUpdatedState(onBeginStroke)
    val latestOnExtendStroke by rememberUpdatedState(onExtendStroke)
    val latestOnFinishStroke by rememberUpdatedState(onFinishStroke)
    val latestOnCancelDraft by rememberUpdatedState(onCancelDraft)
    val latestOnPanDelta by rememberUpdatedState(onPanDelta)
    val latestOnZoomGesture by rememberUpdatedState(onZoomGesture)
    val latestOnZoomToWorldRect by rememberUpdatedState(onZoomToWorldRect)
    val latestOnStrokeSoundBegin by rememberUpdatedState(onStrokeSoundBegin)
    val latestOnStrokeSoundMove by rememberUpdatedState(onStrokeSoundMove)
    val latestOnStrokeSoundEnd by rememberUpdatedState(onStrokeSoundEnd)
    val latestOnPanFling by rememberUpdatedState(onPanFling)
    val latestOnCancelCameraMotion by rememberUpdatedState(onCancelCameraMotion)
    val latestOnStylusDetected by rememberUpdatedState(onStylusDetected)
    val latestStrokeWidth by rememberUpdatedState(strokeWidth)
    val latestStrokeOpacity by rememberUpdatedState(strokeOpacity)
    val latestDraftPoints by rememberUpdatedState(draftPoints)
    val latestOnAdjustBrushSize by rememberUpdatedState(onAdjustBrushSize)
    val latestOnAdjustBrushOpacity by rememberUpdatedState(onAdjustBrushOpacity)

    LaunchedEffect(wheelHudToken) {
        val activeToken = wheelHudToken
        if (activeToken == 0L) return@LaunchedEffect
        delay(750L)
        if (wheelHudToken == activeToken) {
            wheelHudFeedback = null
        }
    }

    // Hold-and-spray dwell accumulation: holding a spray can steadily builds up aerosol paint density
    LaunchedEffect(sprayHoldWorldPos != null && selectedTool.isSprayTool) {
        if (sprayHoldWorldPos == null || !selectedTool.isSprayTool) return@LaunchedEffect
        var tick = 0
        while (sprayHoldWorldPos != null && latestTool.isSprayTool) {
            delay(52L)
            val anchor = sprayHoldWorldPos ?: break
            tick += 1
            val sign = if (tick % 2 == 0) 1f else -1f
            val alt = if ((tick / 2) % 2 == 0) 1f else -1f
            latestOnExtendStroke(StrokePoint(anchor.x + sign * 1.45f, anchor.y + alt * 1.15f, anchor.pressure))
        }
    }

    fun readStylusPressure(change: PointerInputChange): Float {
        if (change.type != PointerType.Stylus) return -1f
        val p = change.pressure
        if (!p.isFinite() || p <= 0f) return -1f
        latestOnStylusDetected?.invoke()
        return p.coerceIn(0.05f, 1f)
    }

    fun screenToWorld(offset: Offset, pressure: Float = -1f): StrokePoint {
        val halfW = latestSize.width * 0.5f
        val halfH = latestSize.height * 0.5f
        val cam = latestCamera
        return StrokePoint(
            x = cam.centerX + (offset.x - halfW) / cam.zoom,
            y = cam.centerY + (offset.y - halfH) / cam.zoom,
            pressure = pressure
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer(
                compositingStrategy = if (needsOffscreenBlend) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            )
            .testTag("infinite_wall_canvas")
            .onSizeChanged { newSize ->
                canvasSize = newSize
                onViewportSizeChanged(newSize)
            }
            // Context-aware mouse wheel, trackpad, and desktop hover cursor for tablet / ChromeOS / desktop
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: continue
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move -> {
                                desktopHoverPos = if (change.type == PointerType.Touch) null else change.position
                            }
                            PointerEventType.Exit -> {
                                desktopHoverPos = null
                            }
                            PointerEventType.Scroll -> {
                                if (change.type != PointerType.Touch) {
                                    desktopHoverPos = change.position
                                }
                                // Safeguard: ignore wheel adjustments mid-stroke
                                if (latestDraftPoints.isNotEmpty()) {
                                    change.consume()
                                    continue
                                }
                                val scrollX = change.scrollDelta.x
                                val scrollY = change.scrollDelta.y
                                if (scrollX == 0f && scrollY == 0f) continue
                                val isShift = event.keyboardModifiers.isShiftPressed
                                val isCtrl = event.keyboardModifiers.isCtrlPressed
                                val canAdjustBrush = latestMode == InteractionMode.DRAW && !latestAllowInspectInPan

                                when {
                                    // Trackpad pinch-to-zoom (Ctrl+Scroll): always cursor-centered zoom
                                    isCtrl -> {
                                        latestOnCancelCameraMotion?.invoke()
                                        val factor = exp((-scrollY.coerceIn(-4f, 4f) * 0.22f).toDouble()).toFloat()
                                        val focalX = change.position.x - latestSize.width * 0.5f
                                        val focalY = change.position.y - latestSize.height * 0.5f
                                        latestOnZoomGesture(factor, focalX, focalY)
                                    }
                                    // Draw mode: Scroll = brush size, Shift+Scroll = 5% opacity (2D horizontal trackpad = pan)
                                    canAdjustBrush -> {
                                        if (isShift) {
                                            val primary = if (abs(scrollY) >= abs(scrollX)) scrollY else scrollX
                                            val dir = if (primary < 0f) 1 else if (primary > 0f) -1 else 0
                                            if (dir != 0 && latestOnAdjustBrushOpacity != null) {
                                                val nextOp = computeOpacityWheelStep(latestStrokeOpacity, dir)
                                                latestOnAdjustBrushOpacity?.invoke(nextOp)
                                                val tok = wheelHudToken + 1L
                                                wheelHudToken = tok
                                                wheelHudFeedback = WheelHudFeedback(
                                                    label = "${(nextOp * 100f).roundToInt()}%",
                                                    positionPx = change.position,
                                                    token = tok
                                                )
                                            }
                                        } else if (abs(scrollX) > abs(scrollY) * 0.75f && abs(scrollX) > 0.15f) {
                                            latestOnCancelCameraMotion?.invoke()
                                            latestOnPanDelta(
                                                (-scrollX * 56f).coerceIn(-220f, 220f),
                                                (-scrollY * 56f).coerceIn(-220f, 220f)
                                            )
                                        } else {
                                            val dir = if (scrollY < 0f) 1 else if (scrollY > 0f) -1 else 0
                                            if (dir != 0 && latestOnAdjustBrushSize != null) {
                                                val tool = latestTool
                                                val nextW = computeProportionalBrushSizeStep(
                                                    currentWidth = latestStrokeWidth,
                                                    direction = dir,
                                                    minWidth = tool.minWidth,
                                                    maxWidth = tool.maxWidth
                                                )
                                                latestOnAdjustBrushSize?.invoke(nextW)
                                                val tok = wheelHudToken + 1L
                                                wheelHudToken = tok
                                                wheelHudFeedback = WheelHudFeedback(
                                                    label = formatBrushSizeBadge(nextW),
                                                    positionPx = change.position,
                                                    token = tok
                                                )
                                            }
                                        }
                                    }
                                    // Pan / Select / Zoom / Gazer / Space-Pan: Shift+Scroll = Pan, Scroll = Cursor-Centered Zoom
                                    else -> {
                                        latestOnCancelCameraMotion?.invoke()
                                        if (isShift || (abs(scrollX) > 0.15f && abs(scrollX) >= abs(scrollY) * 0.75f)) {
                                            latestOnPanDelta(
                                                (-scrollX * 56f).coerceIn(-220f, 220f),
                                                (-scrollY * 56f).coerceIn(-220f, 220f)
                                            )
                                        } else if (scrollY != 0f) {
                                            val factor = exp((-scrollY.coerceIn(-4f, 4f) * 0.14f).toDouble()).toFloat()
                                            val focalX = change.position.x - latestSize.width * 0.5f
                                            val focalY = change.position.y - latestSize.height * 0.5f
                                            latestOnZoomGesture(factor, focalX, focalY)
                                        }
                                    }
                                }
                                change.consume()
                            }
                            else -> Unit
                        }
                    }
                }
            }
            // Unified multi-touch pinch/pan + single-pointer touch/stylus/mouse draw, pan & zoom-box
            .pointerInput(Unit) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val trackGestureMotion = latestActiveStencil != null || latestActiveGuide != null
                    if (trackGestureMotion) isCanvasGestureActive = true
                    try {
                    latestOnCancelCameraMotion?.invoke()
                    val modeAtStart = latestMode
                    val activeStylusId: PointerId? =
                        if (firstDown.type == PointerType.Stylus) firstDown.id else null
                    if (activeStylusId != null) {
                        latestOnStylusDetected?.invoke()
                    }
                    val multiTouchGuardMs = 60L
                    var inMultiTouch = false
                    var strokeStarted = false
                    var pendingTouchStroke = false
                    val pendingTouchPoints = ArrayList<StrokePoint>(8)
                    val pendingStartPos = firstDown.position
                    var lastSinglePos = firstDown.position
                    var totalSingleDrag = 0f

                    fun promotePendingTouchStroke() {
                        if (!pendingTouchStroke || inMultiTouch) return
                        pendingTouchStroke = false
                        val firstPt = pendingTouchPoints.firstOrNull() ?: return
                        latestOnBeginStroke(firstPt)
                        for (i in 1 until pendingTouchPoints.size) {
                            latestOnExtendStroke(pendingTouchPoints[i])
                        }
                        latestOnStrokeSoundBegin?.invoke(
                            pendingStartPos.x,
                            pendingStartPos.y,
                            latestSize.width.toFloat()
                        )
                        strokeStarted = true
                        if (latestTool.isSprayTool) {
                            sprayHoldWorldPos = pendingTouchPoints.lastOrNull() ?: firstPt
                        }
                        pendingTouchPoints.clear()
                    }
                    val panVelocityTracker = VelocityTracker()
                    if (modeAtStart == InteractionMode.PAN) {
                        panVelocityTracker.addPosition(firstDown.uptimeMillis, firstDown.position)
                    }

                    // Check direct-manipulation stencil handles before starting draw/pan
                    // 0 = none, 1 = move, 2 = rotate, 3 = resize
                    var activeStencilHandle = 0
                    var dragStencilOrigin: StencilMask? = null
                    val currentStencil = latestActiveStencil
                    if (currentStencil != null && latestOnUpdateStencil != null && latestSize.width > 0) {
                        val handles = TactileStrokeRenderer.computeStencilScreenHandles(
                            stencil = currentStencil,
                            camera = latestCamera,
                            halfW = latestSize.width * 0.5f,
                            halfH = latestSize.height * 0.5f
                        )
                        val hitRadius = 42f
                        activeStencilHandle = when {
                            hypot(
                                (firstDown.position.x - handles.moveHandle.x).toDouble(),
                                (firstDown.position.y - handles.moveHandle.y).toDouble()
                            ) <= hitRadius -> 1
                            hypot(
                                (firstDown.position.x - handles.rotateHandle.x).toDouble(),
                                (firstDown.position.y - handles.rotateHandle.y).toDouble()
                            ) <= hitRadius -> 2
                            hypot(
                                (firstDown.position.x - handles.resizeHandle.x).toDouble(),
                                (firstDown.position.y - handles.resizeHandle.y).toDouble()
                            ) <= hitRadius -> 3
                            else -> 0
                        }
                        if (activeStencilHandle != 0) {
                            dragStencilOrigin = currentStencil
                            firstDown.consume()
                        }
                    }

                    // Check direct-manipulation drafting guide handles before starting draw/pan
                    var activeGuideHandle: DraftingGuideHandle? = null
                    var dragGuideOrigin: DraftingGuide? = null
                    val currentGuide = latestActiveGuide
                    if (activeStencilHandle == 0 && currentGuide != null && latestOnUpdateGuide != null && latestSize.width > 0) {
                        val hitGuide = DraftingGuideHelper.hitTestHandle(
                            guide = currentGuide,
                            screenPoint = firstDown.position,
                            camera = latestCamera,
                            halfW = latestSize.width * 0.5f,
                            halfH = latestSize.height * 0.5f
                        )
                        if (hitGuide != null) {
                            activeGuideHandle = hitGuide
                            dragGuideOrigin = currentGuide
                            firstDown.consume()
                        }
                    }

                    if (activeStencilHandle == 0 && activeGuideHandle == null) {
                        when (modeAtStart) {
                            InteractionMode.DRAW -> {
                                val rawStart = screenToWorld(firstDown.position, readStylusPressure(firstDown))
                                val guide = latestActiveGuide
                                val snapSession = if (guide != null) {
                                    DraftingGuideHelper.beginSnap(guide, rawStart, latestCamera)
                                } else null
                                activeGuideSnapSession = snapSession
                                val worldStart = snapSession?.startPoint ?: rawStart
                                if (firstDown.type == PointerType.Touch) {
                                    // 60ms multi-touch gesture guard for touch input
                                    pendingTouchPoints.add(worldStart)
                                    pendingTouchStroke = true
                                } else {
                                    latestOnBeginStroke(worldStart)
                                    latestOnStrokeSoundBegin?.invoke(
                                        firstDown.position.x,
                                        firstDown.position.y,
                                        latestSize.width.toFloat()
                                    )
                                    strokeStarted = true
                                    if (latestTool.isSprayTool) {
                                        sprayHoldWorldPos = worldStart
                                    }
                                }
                            }
                            InteractionMode.ZOOM_REGION -> {
                                zoomBoxStart = firstDown.position
                                zoomBoxCurrent = firstDown.position
                            }
                            InteractionMode.SELECT -> {
                                selectBoxStart = firstDown.position
                                selectBoxCurrent = firstDown.position
                            }
                            InteractionMode.PAN -> Unit
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        // Smart palm rejection: while a hardware stylus is active, ignore incidental palm/finger contacts
                        val pressedChanges = if (activeStylusId != null) {
                            event.changes.filter { it.pressed && it.id == activeStylusId }
                        } else {
                            event.changes.filter { it.pressed }
                        }

                        if (pressedChanges.isEmpty()) {
                            sprayHoldWorldPos = null
                            activeGuideSnapSession = null
                            val wasNormalRelease =
                                event.type == PointerEventType.Release &&
                                event.changes.any { !it.pressed && it.previousPressed }
                            // Gesture finished
                            if (!inMultiTouch && activeStencilHandle == 0 && activeGuideHandle == null) {
                                when (modeAtStart) {
                                    InteractionMode.DRAW -> {
                                        if (pendingTouchStroke) {
                                            if (wasNormalRelease) {
                                                promotePendingTouchStroke()
                                                if (strokeStarted) {
                                                    latestOnStrokeSoundEnd?.invoke()
                                                    latestOnFinishStroke()
                                                }
                                            } else {
                                                pendingTouchStroke = false
                                                pendingTouchPoints.clear()
                                            }
                                        } else if (strokeStarted) {
                                            latestOnStrokeSoundEnd?.invoke()
                                            if (wasNormalRelease) {
                                                latestOnFinishStroke()
                                            } else {
                                                latestOnCancelDraft()
                                            }
                                        }
                                    }
                                    InteractionMode.ZOOM_REGION -> {
                                        val start = zoomBoxStart
                                        val end = zoomBoxCurrent
                                        zoomBoxStart = null
                                        zoomBoxCurrent = null
                                        if (start != null && end != null) {
                                            val dx = abs(end.x - start.x)
                                            val dy = abs(end.y - start.y)
                                            if (dx < 20f && dy < 20f) {
                                                val focalX = start.x - latestSize.width * 0.5f
                                                val focalY = start.y - latestSize.height * 0.5f
                                                latestOnZoomGesture(1.75f, focalX, focalY)
                                            } else {
                                                val wA = screenToWorld(Offset(min(start.x, end.x), min(start.y, end.y)))
                                                val wB = screenToWorld(Offset(max(start.x, end.x), max(start.y, end.y)))
                                                latestOnZoomToWorldRect(
                                                    wA.x, wA.y, wB.x, wB.y,
                                                    latestSize.width.toFloat(),
                                                    latestSize.height.toFloat()
                                                )
                                            }
                                        }
                                    }
                                    InteractionMode.PAN -> {
                                        if (latestAllowInspectInPan && totalSingleDrag < 14f) {
                                            latestOnInspectTap?.invoke(screenToWorld(firstDown.position))
                                        } else if (totalSingleDrag >= 14f) {
                                            val vel = panVelocityTracker.calculateVelocity()
                                            if (hypot(vel.x.toDouble(), vel.y.toDouble()) >= 90.0) {
                                                latestOnPanFling?.invoke(vel.x, vel.y)
                                            }
                                        }
                                    }
                                    InteractionMode.SELECT -> {
                                        val start = selectBoxStart
                                        val end = selectBoxCurrent
                                        selectBoxStart = null
                                        selectBoxCurrent = null
                                        if (start != null && end != null) {
                                            val dx = abs(end.x - start.x)
                                            val dy = abs(end.y - start.y)
                                            if (dx < 18f && dy < 18f) {
                                                latestOnInspectTap?.invoke(screenToWorld(start))
                                            } else {
                                                val wA = screenToWorld(Offset(min(start.x, end.x), min(start.y, end.y)))
                                                val wB = screenToWorld(Offset(max(start.x, end.x), max(start.y, end.y)))
                                                latestOnSelectWorldRect?.invoke(wA.x, wA.y, wB.x, wB.y)
                                            }
                                        } else if (totalSingleDrag < 20f) {
                                            latestOnInspectTap?.invoke(screenToWorld(firstDown.position))
                                        }
                                    }
                                }
                            }
                            break
                        }

                        if (pressedChanges.size >= 2) {
                            sprayHoldWorldPos = null
                            activeStencilHandle = 0
                            activeGuideHandle = null
                            activeGuideSnapSession = null
                            if (!inMultiTouch) {
                                inMultiTouch = true
                                if (pendingTouchStroke) {
                                    pendingTouchStroke = false
                                    pendingTouchPoints.clear()
                                }
                                if (strokeStarted) {
                                    latestOnStrokeSoundEnd?.invoke()
                                    latestOnCancelDraft()
                                    strokeStarted = false
                                }
                                zoomBoxStart = null
                                zoomBoxCurrent = null
                                selectBoxStart = null
                                selectBoxCurrent = null
                            }
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoomChange != 1f && centroid != Offset.Unspecified) {
                                latestOnZoomGesture(
                                    zoomChange,
                                    centroid.x - latestSize.width * 0.5f,
                                    centroid.y - latestSize.height * 0.5f
                                )
                            }
                            if (panChange != Offset.Zero) {
                                latestOnPanDelta(panChange.x, panChange.y)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (!inMultiTouch) {
                            val active = pressedChanges.first()
                            val pos = active.position
                            if (activeStencilHandle != 0) {
                                val base = latestActiveStencil ?: dragStencilOrigin
                                val updater = latestOnUpdateStencil
                                if (base != null && updater != null && active.positionChanged()) {
                                    val cam = latestCamera
                                    val halfW = latestSize.width * 0.5f
                                    val halfH = latestSize.height * 0.5f
                                    val scx = (base.cx.toFloat() - cam.centerX) * cam.zoom + halfW
                                    val scy = (base.cy.toFloat() - cam.centerY) * cam.zoom + halfH
                                    when (activeStencilHandle) {
                                        1 -> { // Move stencil in world space
                                            val dxWorld = (pos.x - lastSinglePos.x) / cam.zoom
                                            val dyWorld = (pos.y - lastSinglePos.y) / cam.zoom
                                            updater(base.copy(cx = base.cx + dxWorld, cy = base.cy + dyWorld).sanitized())
                                        }
                                        2 -> { // Rotate stencil around center
                                            val angleDeg = Math.toDegrees(
                                                atan2((pos.y - scy).toDouble(), (pos.x - scx).toDouble()) + PI * 0.5
                                            )
                                            updater(base.copy(rotation = angleDeg).sanitized())
                                        }
                                        3 -> { // Resize stencil radially from center
                                            val distPx = hypot((pos.x - scx).toDouble(), (pos.y - scy).toDouble())
                                            val nextRadiusWorld = (distPx / (cam.zoom * 1.42 * 1.414)).coerceIn(28.0, 560.0)
                                            updater(base.copy(size = nextRadiusWorld).sanitized())
                                        }
                                    }
                                    active.consume()
                                }
                            } else if (activeGuideHandle != null) {
                                val base = latestActiveGuide ?: dragGuideOrigin
                                val updater = latestOnUpdateGuide
                                if (base != null && updater != null && active.positionChanged()) {
                                    val cam = latestCamera
                                    val zoom = cam.zoom.coerceAtLeast(0.05f)
                                    val halfW = latestSize.width * 0.5f
                                    val halfH = latestSize.height * 0.5f
                                    val scx = (base.cx - cam.centerX) * zoom + halfW
                                    val scy = (base.cy - cam.centerY) * zoom + halfH
                                    when (activeGuideHandle) {
                                        DraftingGuideHandle.MOVE -> {
                                            val dxWorld = (pos.x - lastSinglePos.x) / zoom
                                            val dyWorld = (pos.y - lastSinglePos.y) / zoom
                                            updater(base.copy(cx = base.cx + dxWorld, cy = base.cy + dyWorld).sanitized())
                                        }
                                        DraftingGuideHandle.ROTATE -> {
                                            val rawDeg = Math.toDegrees(
                                                atan2((pos.y - scy).toDouble(), (pos.x - scx).toDouble()) + PI * 0.5
                                            ).toFloat()
                                            val snappedDeg = DraftingGuideHelper.snapAngleWithMagnet(rawDeg)
                                            updater(base.copy(rotation = snappedDeg).sanitized())
                                        }
                                        DraftingGuideHandle.RESIZE -> {
                                            val distPx = hypot((pos.x - scx).toDouble(), (pos.y - scy).toDouble()).toFloat()
                                            val nextSize = (distPx / zoom).coerceIn(48f, 640f)
                                            if (base.guideType == DraftingGuideType.COMPASS) {
                                                val armDeg = Math.toDegrees(
                                                    atan2((pos.y - scy).toDouble(), (pos.x - scx).toDouble())
                                                ).toFloat()
                                                updater(base.copy(size = nextSize, rotation = armDeg).sanitized())
                                            } else {
                                                updater(base.copy(size = nextSize).sanitized())
                                            }
                                        }
                                    }
                                    active.consume()
                                }
                            } else {
                                when (modeAtStart) {
                                    InteractionMode.DRAW -> {
                                        if (pendingTouchStroke) {
                                            if (active.positionChanged()) {
                                                val pressure = readStylusPressure(active)
                                                val guide = latestActiveGuide
                                                val snapSession = activeGuideSnapSession
                                                if (guide != null && snapSession != null) {
                                                    for (hist in active.historical) {
                                                        pendingTouchPoints.addAll(
                                                            DraftingGuideHelper.projectPoints(
                                                                guide = guide,
                                                                session = snapSession,
                                                                worldPt = screenToWorld(hist.position, pressure)
                                                            )
                                                        )
                                                    }
                                                    pendingTouchPoints.addAll(
                                                        DraftingGuideHelper.projectPoints(
                                                            guide = guide,
                                                            session = snapSession,
                                                            worldPt = screenToWorld(pos, pressure)
                                                        )
                                                    )
                                                } else {
                                                    for (hist in active.historical) {
                                                        pendingTouchPoints.add(screenToWorld(hist.position, pressure))
                                                    }
                                                    pendingTouchPoints.add(screenToWorld(pos, pressure))
                                                }
                                                active.consume()
                                            }
                                            if (active.uptimeMillis - firstDown.uptimeMillis >= multiTouchGuardMs) {
                                                promotePendingTouchStroke()
                                            }
                                        } else if (strokeStarted && active.positionChanged()) {
                                            val pressure = readStylusPressure(active)
                                            val guide = latestActiveGuide
                                            val snapSession = activeGuideSnapSession
                                            if (guide != null && snapSession != null) {
                                                for (hist in active.historical) {
                                                    val projectedHist = DraftingGuideHelper.projectPoints(
                                                        guide = guide,
                                                        session = snapSession,
                                                        worldPt = screenToWorld(hist.position, pressure)
                                                    )
                                                    for (pt in projectedHist) {
                                                        latestOnExtendStroke(pt)
                                                    }
                                                }
                                                val rawPos = screenToWorld(pos, pressure)
                                                val projected = DraftingGuideHelper.projectPoints(
                                                    guide = guide,
                                                    session = snapSession,
                                                    worldPt = rawPos
                                                )
                                                for (pt in projected) {
                                                    latestOnExtendStroke(pt)
                                                }
                                                if (latestTool.isSprayTool) {
                                                    sprayHoldWorldPos = projected.lastOrNull() ?: rawPos
                                                }
                                            } else {
                                                for (hist in active.historical) {
                                                    latestOnExtendStroke(screenToWorld(hist.position, pressure))
                                                }
                                                val worldPos = screenToWorld(pos, pressure)
                                                latestOnExtendStroke(worldPos)
                                                if (latestTool.isSprayTool) {
                                                    sprayHoldWorldPos = worldPos
                                                }
                                            }
                                            latestOnStrokeSoundMove?.invoke(
                                                pos.x,
                                                pos.y,
                                                latestSize.width.toFloat()
                                            )
                                            active.consume()
                                        }
                                    }
                                    InteractionMode.PAN -> {
                                        val dx = pos.x - lastSinglePos.x
                                        val dy = pos.y - lastSinglePos.y
                                        if (dx != 0f || dy != 0f) {
                                            panVelocityTracker.addPosition(active.uptimeMillis, pos)
                                            totalSingleDrag += hypot(dx.toDouble(), dy.toDouble()).toFloat()
                                            latestOnPanDelta(dx, dy)
                                            active.consume()
                                        }
                                    }
                                    InteractionMode.SELECT -> {
                                        val dx = pos.x - lastSinglePos.x
                                        val dy = pos.y - lastSinglePos.y
                                        if (dx != 0f || dy != 0f) {
                                            totalSingleDrag += hypot(dx.toDouble(), dy.toDouble()).toFloat()
                                            selectBoxCurrent = pos
                                            active.consume()
                                        }
                                    }
                                    InteractionMode.ZOOM_REGION -> {
                                        zoomBoxCurrent = pos
                                        active.consume()
                                    }
                                }
                            }
                            lastSinglePos = pos
                        }
                    }
                    } finally {
                        if (trackGestureMotion) isCanvasGestureActive = false
                    }
                }
            }
    ) {
        val halfW = size.width * 0.5f
        val halfH = size.height * 0.5f
        val sStart = selectBoxStart
        val sEnd = selectBoxCurrent
        val zStart = zoomBoxStart
        val zEnd = zoomBoxCurrent

        val effectiveHighlightIds = if (
            sStart != null && sEnd != null &&
            (abs(sEnd.x - sStart.x) > 8f || abs(sEnd.y - sStart.y) > 8f)
        ) {
            val wA = screenToWorld(Offset(min(sStart.x, sEnd.x), min(sStart.y, sEnd.y)))
            val wB = screenToWorld(Offset(max(sStart.x, sEnd.x), max(sStart.y, sEnd.y)))
            StrokeHitTester.findStrokesInRect(
                strokes = strokes,
                minX = wA.x,
                minY = wA.y,
                maxX = wB.x,
                maxY = wB.y,
                spatialIndex = resolvedSpatialIndex
            ).map { it.id }.toSet()
        } else {
            highlightedStrokeIds
        }

        val drawStaticScene: DrawScope.() -> Unit = {
            // 1. Infinite tactile studio wall surface & architectural sector grid
            drawInfiniteWallSurface(
                camera = camera,
                richSurfaceGrain = richSurfaceGrain,
                gridStyle = gridStyle,
                surfaceTone = surfaceTone
            )

            // Fast path: LRU offscreen sector tile blitting for dense walls when no strokes are highlighted
            val worldLeft = camera.centerX - halfW / camera.zoom
            val worldTop = camera.centerY - halfH / camera.zoom
            val worldRight = camera.centerX + halfW / camera.zoom
            val worldBottom = camera.centerY + halfH / camera.zoom
            val minCx = WallSectorMath.sectorCoord(worldLeft)
            val maxCx = WallSectorMath.sectorCoord(worldRight)
            val minCy = WallSectorMath.sectorCoord(worldTop)
            val maxCy = WallSectorMath.sectorCoord(worldBottom)
            val visibleSectorCount = (maxCx - minCx + 1).coerceAtLeast(0) * (maxCy - minCy + 1).coerceAtLeast(0)

            val canUseSectorTiles = strokes.size >= 48 &&
                effectiveHighlightIds.isEmpty() &&
                camera.zoom in 0.14f..1.85f &&
                visibleSectorCount in 1..20

            if (canUseSectorTiles) {
                @Suppress("UNUSED_VARIABLE")
                val warmTick = tileWarmRevision
                val tilePx = sectorTileCache.quantizedTilePx(camera.zoom)
                val frameStartNs = System.nanoTime()
                val bakedThisFrame = intArrayOf(0)
                for (cx in minCx..maxCx) {
                    for (cy in minCy..maxCy) {
                        sectorTileCache.drawSector(
                            scope = this,
                            cx = cx,
                            cy = cy,
                            tilePx = tilePx,
                            richDetail = richSurfaceGrain,
                            camera = camera,
                            spatialIndex = resolvedSpatialIndex,
                            frameStartNs = frameStartNs,
                            bakedThisFrame = bakedThisFrame
                        )
                    }
                }
            } else {
                // Direct vector fallback: small walls, extreme zoom, or active highlight overlays
                val worldPad = 140f / camera.zoom.coerceAtLeast(0.15f)
                val visibleStrokes = resolvedSpatialIndex.queryVisible(
                    worldLeft = worldLeft - worldPad,
                    worldTop = worldTop - worldPad,
                    worldRight = worldRight + worldPad,
                    worldBottom = worldBottom + worldPad
                )

                // 2. Highlight glow underlay for inspected stroke, selected area, or live drag marquee
                if (effectiveHighlightIds.isNotEmpty()) {
                    for (stroke in visibleStrokes) {
                        if (stroke.id !in effectiveHighlightIds) continue
                        val count = min(stroke.pointsX.size, stroke.pointsY.size)
                        if (count == 0) continue
                        val screenW = (stroke.strokeWidth.toFloat() * camera.zoom).coerceAtLeast(3f)
                        if (count == 1) {
                            val sx = halfW + (stroke.pointsX[0].toFloat() - camera.centerX) * camera.zoom
                            val sy = halfH + (stroke.pointsY[0].toFloat() - camera.centerY) * camera.zoom
                            drawCircle(
                                color = OchreGold.copy(alpha = 0.42f),
                                radius = screenW + 8f,
                                center = Offset(sx, sy)
                            )
                        } else {
                            scratchHaloPath.rewind()
                            for (i in 0 until count) {
                                val sx = halfW + (stroke.pointsX[i].toFloat() - camera.centerX) * camera.zoom
                                val sy = halfH + (stroke.pointsY[i].toFloat() - camera.centerY) * camera.zoom
                                if (i == 0) scratchHaloPath.moveTo(sx, sy) else scratchHaloPath.lineTo(sx, sy)
                            }
                            drawPath(
                                path = scratchHaloPath,
                                color = OchreGold.copy(alpha = 0.42f),
                                style = Stroke(
                                    width = screenW + 12f,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }

                // 3. Real-time shared strokes from visible sectors across the infinite wall
                for (stroke in visibleStrokes) {
                    drawWallStroke(stroke, camera, richSurfaceGrain = richSurfaceGrain)
                }
            }
        }

        // Static wall offscreen bitmap caching while sketching or dragging selection/zoom overlays:
        // turns every live brush sample into 1 bitmap blit + 1 draft stroke instead of redrawing the wall.
        val bmpW = size.width.toInt()
        val bmpH = size.height.toInt()
        val needsFrostedOverlayBackdrop = frostedOverlays && (activeStencil != null || activeGuide != null)
        val useStaticSnapshot = (draftPoints.isNotEmpty() || zStart != null || sStart != null || needsFrostedOverlayBackdrop) &&
            bmpW > 0 && bmpH > 0 && bmpW <= 4096 && bmpH <= 4096

        if (useStaticSnapshot) {
            if (!staticCache.matches(
                    w = bmpW,
                    h = bmpH,
                    camera = camera,
                    strokes = strokes,
                    richGrain = richSurfaceGrain,
                    grid = gridStyle,
                    tone = surfaceTone,
                    highlights = effectiveHighlightIds
                )
            ) {
                val bmp = staticCache.ensureBitmap(bmpW, bmpH)
                if (bmp != null) {
                    val targetCanvas = ComposeCanvas(bmp)
                    staticCache.drawScope.draw(
                        density = this,
                        layoutDirection = layoutDirection,
                        canvas = targetCanvas,
                        size = Size(bmpW.toFloat(), bmpH.toFloat())
                    ) {
                        drawStaticScene()
                    }
                    staticCache.width = bmpW
                    staticCache.height = bmpH
                    staticCache.centerX = camera.centerX
                    staticCache.centerY = camera.centerY
                    staticCache.zoom = camera.zoom
                    staticCache.strokesRef = strokes
                    staticCache.richSurfaceGrain = richSurfaceGrain
                    staticCache.gridStyle = gridStyle
                    staticCache.surfaceTone = surfaceTone
                    staticCache.highlightIds = effectiveHighlightIds
                    staticCache.version += 1
                    staticCache.valid = true
                }
            }
            staticCache.bitmap?.takeIf { staticCache.valid }?.let { cached ->
                drawImage(image = cached)
            } ?: drawStaticScene()
        } else {
            staticCache.invalidate()
            drawStaticScene()
        }

        val activeFrostedBackdrop: ImageBitmap? = if (needsFrostedOverlayBackdrop) {
            frostedBackdropCache.updateIfNeeded(
                source = staticCache.bitmap?.takeIf { staticCache.valid },
                sourceVersion = staticCache.version,
                fastMode = isCanvasGestureActive || draftPoints.isNotEmpty()
            )
        } else {
            null
        }

        // 4. Zero-latency active in-progress stroke with O(1) incremental buffer for Spray & opaque strokes
        val draftCount = draftPoints.size
        if (draftCount > 0) {
            val draftHasPressure = draftPoints.any { it.pressure >= 0f }
            val useIncrementalSpray = selectedTool.isSprayTool &&
                bmpW > 0 && bmpH > 0 && bmpW <= 4096 && bmpH <= 4096
            val useIncrementalOpaque = !selectedTool.isSprayTool &&
                !draftHasPressure &&
                (selectedTool == DrawingTool.GOUACHE_PAINT || selectedTool == DrawingTool.STONE_SCRATCH) &&
                strokeOpacity >= 0.88f &&
                strokeBlendMode == StrokeBlendMode.NORMAL &&
                draftCount >= 3 &&
                bmpW > 0 && bmpH > 0 && bmpW <= 4096 && bmpH <= 4096

            if (useIncrementalSpray) {
                val contextValid = draftBuffer.matchesContext(
                    w = bmpW,
                    h = bmpH,
                    draftSeed = draftSeed,
                    selectedTool = selectedTool,
                    selectedColorArgb = selectedColorArgb,
                    widthWorld = strokeWidth,
                    opacity = strokeOpacity,
                    mode = strokeBlendMode,
                    camera = camera,
                    grain = richSurfaceGrain,
                    activeStencil = activeStencil
                ) && draftCount >= draftBuffer.bakedCount

                val bmp = draftBuffer.ensureBitmap(bmpW, bmpH)
                if (bmp == null) {
                    drawDraftStroke(
                        worldPoints = draftPoints,
                        tool = selectedTool,
                        colorArgb = selectedColorArgb,
                        worldWidth = strokeWidth,
                        opacity = strokeOpacity,
                        seed = draftSeed,
                        camera = camera,
                        blendMode = strokeBlendMode,
                        richSurfaceGrain = richSurfaceGrain,
                        stencil = activeStencil
                    )
                } else {
                    val targetCanvas = ComposeCanvas(bmp)
                    val clearFirst = !contextValid || draftBuffer.bakedCount == 0
                    val startIdx = if (clearFirst) 0 else (draftBuffer.bakedCount - 1).coerceAtLeast(0)
                    if (clearFirst || draftCount > draftBuffer.bakedCount) {
                        draftBuffer.drawScope.draw(
                            density = this,
                            layoutDirection = layoutDirection,
                            canvas = targetCanvas,
                            size = Size(bmpW.toFloat(), bmpH.toFloat())
                        ) {
                            if (clearFirst) {
                                drawRect(color = Color.Transparent, blendMode = BlendMode.Clear)
                            }
                            drawDraftSpraySlice(
                                worldPoints = draftPoints,
                                startIndex = startIdx,
                                endIndex = draftCount - 1,
                                tool = selectedTool,
                                colorArgb = selectedColorArgb,
                                worldWidth = strokeWidth,
                                opacity = strokeOpacity,
                                seed = draftSeed,
                                camera = camera,
                                richSurfaceGrain = richSurfaceGrain,
                                stencil = activeStencil
                            )
                        }
                        draftBuffer.width = bmpW
                        draftBuffer.height = bmpH
                        draftBuffer.seed = draftSeed
                        draftBuffer.tool = selectedTool
                        draftBuffer.colorArgb = selectedColorArgb
                        draftBuffer.strokeWidth = strokeWidth
                        draftBuffer.strokeOpacity = strokeOpacity
                        draftBuffer.blendMode = strokeBlendMode
                        draftBuffer.camX = camera.centerX
                        draftBuffer.camY = camera.centerY
                        draftBuffer.camZoom = camera.zoom
                        draftBuffer.richGrain = richSurfaceGrain
                        draftBuffer.stencil = activeStencil
                        draftBuffer.bakedCount = draftCount
                    }
                    drawImage(image = bmp, blendMode = strokeBlendMode.composeBlendMode)
                }
            } else if (useIncrementalOpaque) {
                val contextValid = draftBuffer.matchesContext(
                    w = bmpW,
                    h = bmpH,
                    draftSeed = draftSeed,
                    selectedTool = selectedTool,
                    selectedColorArgb = selectedColorArgb,
                    widthWorld = strokeWidth,
                    opacity = strokeOpacity,
                    mode = strokeBlendMode,
                    camera = camera,
                    grain = richSurfaceGrain,
                    activeStencil = activeStencil
                ) && draftCount >= draftBuffer.bakedCount

                val bmp = draftBuffer.ensureBitmap(bmpW, bmpH)
                if (bmp == null) {
                    drawDraftStroke(
                        worldPoints = draftPoints,
                        tool = selectedTool,
                        colorArgb = selectedColorArgb,
                        worldWidth = strokeWidth,
                        opacity = strokeOpacity,
                        seed = draftSeed,
                        camera = camera,
                        blendMode = strokeBlendMode,
                        richSurfaceGrain = richSurfaceGrain,
                        stencil = activeStencil
                    )
                } else {
                    val targetCanvas = ComposeCanvas(bmp)
                    val clearFirst = !contextValid || draftBuffer.bakedCount == 0
                    val fromVertex = if (clearFirst) 0 else draftBuffer.bakedCount
                    val toVertex = draftCount - 2
                    if (clearFirst || toVertex >= fromVertex) {
                        draftBuffer.drawScope.draw(
                            density = this,
                            layoutDirection = layoutDirection,
                            canvas = targetCanvas,
                            size = Size(bmpW.toFloat(), bmpH.toFloat())
                        ) {
                            if (clearFirst) {
                                drawRect(color = Color.Transparent, blendMode = BlendMode.Clear)
                            }
                            drawDraftOpaqueSegments(
                                worldPoints = draftPoints,
                                fromVertex = fromVertex,
                                toVertex = toVertex,
                                includeTipToEnd = false,
                                tool = selectedTool,
                                colorArgb = selectedColorArgb,
                                worldWidth = strokeWidth,
                                opacity = strokeOpacity,
                                seed = draftSeed,
                                camera = camera,
                                richSurfaceGrain = richSurfaceGrain,
                                stencil = activeStencil
                            )
                        }
                        draftBuffer.width = bmpW
                        draftBuffer.height = bmpH
                        draftBuffer.seed = draftSeed
                        draftBuffer.tool = selectedTool
                        draftBuffer.colorArgb = selectedColorArgb
                        draftBuffer.strokeWidth = strokeWidth
                        draftBuffer.strokeOpacity = strokeOpacity
                        draftBuffer.blendMode = strokeBlendMode
                        draftBuffer.camX = camera.centerX
                        draftBuffer.camY = camera.centerY
                        draftBuffer.camZoom = camera.zoom
                        draftBuffer.richGrain = richSurfaceGrain
                        draftBuffer.stencil = activeStencil
                        draftBuffer.bakedCount = (toVertex + 1).coerceAtLeast(1)
                    }
                    drawImage(image = bmp)
                    // Draw only the live 1-segment tip from the last midpoint to the current pointer
                    drawDraftOpaqueSegments(
                        worldPoints = draftPoints,
                        fromVertex = draftCount,
                        toVertex = draftCount - 2,
                        includeTipToEnd = true,
                        tool = selectedTool,
                        colorArgb = selectedColorArgb,
                        worldWidth = strokeWidth,
                        opacity = strokeOpacity,
                        seed = draftSeed,
                        camera = camera,
                        richSurfaceGrain = richSurfaceGrain,
                        stencil = activeStencil
                    )
                }
            } else {
                draftBuffer.reset()
                drawDraftStroke(
                    worldPoints = draftPoints,
                    tool = selectedTool,
                    colorArgb = selectedColorArgb,
                    worldWidth = strokeWidth,
                    opacity = strokeOpacity,
                    seed = draftSeed,
                    camera = camera,
                    blendMode = strokeBlendMode,
                    richSurfaceGrain = richSurfaceGrain,
                    stencil = activeStencil
                )
            }
        } else {
            draftBuffer.reset()
        }

        // 4b. Frosted translucent hold-and-spray stencil sheet + direct-manipulation handles
        activeStencil?.let { stencil ->
            drawActiveStencilOverlay(
                stencil = stencil,
                camera = camera,
                frostedBackdrop = activeFrostedBackdrop,
                frostedOverlays = frostedOverlays
            )
        }

        // 4c. Interactive Drafting Guide (Ruler, Protractor, Compass) + snap readout
        activeGuide?.let { guide ->
            drawActiveDraftingGuideOverlay(
                guide = guide,
                camera = camera,
                snapSession = activeGuideSnapSession,
                frostedBackdrop = activeFrostedBackdrop,
                frostedOverlays = frostedOverlays
            )
        }

        // 5. Persistent selected world-space area box (when marquee selection is active)
        if (selectedAreaWorldBounds != null && selectedAreaWorldBounds.size == 4 && sStart == null) {
            val sx0 = halfW + (selectedAreaWorldBounds[0] - camera.centerX) * camera.zoom
            val sy0 = halfH + (selectedAreaWorldBounds[1] - camera.centerY) * camera.zoom
            val sx1 = halfW + (selectedAreaWorldBounds[2] - camera.centerX) * camera.zoom
            val sy1 = halfH + (selectedAreaWorldBounds[3] - camera.centerY) * camera.zoom
            val rw = sx1 - sx0
            val rh = sy1 - sy0
            if (rw > 2f && rh > 2f) {
                drawRect(
                    color = OchreGold.copy(alpha = 0.08f),
                    topLeft = Offset(sx0, sy0),
                    size = Size(rw, rh)
                )
                drawRect(
                    color = OchreGold,
                    topLeft = Offset(sx0, sy0),
                    size = Size(rw, rh),
                    style = Stroke(
                        width = 2f,
                        pathEffect = dashEffect10
                    )
                )
            }
        }

        // 5b. Active rectangular drag selection marquee (Select mode)
        if (sStart != null && sEnd != null) {
            val left = min(sStart.x, sEnd.x)
            val top = min(sStart.y, sEnd.y)
            val width = abs(sEnd.x - sStart.x)
            val height = abs(sEnd.y - sStart.y)
            if (width > 6f || height > 6f) {
                drawRect(
                    color = OchreGold.copy(alpha = 0.14f),
                    topLeft = Offset(left, top),
                    size = Size(width, height)
                )
                drawRect(
                    color = OchreGold,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    style = Stroke(
                        width = 2.2f,
                        pathEffect = dashEffect10
                    )
                )
                val tick = 7f
                drawRect(color = OchreGold, topLeft = Offset(left - 1f, top - 1f), size = Size(tick, tick))
                drawRect(color = OchreGold, topLeft = Offset(left + width - tick + 1f, top - 1f), size = Size(tick, tick))
                drawRect(color = OchreGold, topLeft = Offset(left - 1f, top + height - tick + 1f), size = Size(tick, tick))
                drawRect(color = OchreGold, topLeft = Offset(left + width - tick + 1f, top + height - tick + 1f), size = Size(tick, tick))
            }
        }

        // 6. Zoom-to-Section Loupe Selection Overlay
        if (zStart != null && zEnd != null) {
            val left = min(zStart.x, zEnd.x)
            val top = min(zStart.y, zEnd.y)
            val width = abs(zEnd.x - zStart.x)
            val height = abs(zEnd.y - zStart.y)
            if (width > 4f || height > 4f) {
                drawRect(
                    color = TerracottaPrimary.copy(alpha = 0.14f),
                    topLeft = Offset(left, top),
                    size = Size(width, height)
                )
                drawRect(
                    color = TerracottaPrimary,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    style = Stroke(
                        width = 2.4f,
                        pathEffect = dashEffect12
                    )
                )
            }
        }

        // 7. Desktop live brush cursor outline (mouse/pen hover in Draw mode only; never part of artwork)
        val hover = desktopHoverPos
        if (hover != null && interactionMode == InteractionMode.DRAW && !allowInspectInPan) {
            val radiusPx = ((strokeWidth * camera.zoom) * 0.5f).coerceIn(2f, 160f)
            val op = strokeOpacity.coerceIn(0.15f, 1f)
            val pigment = Color(selectedColorArgb)
            drawCircle(
                color = pigment.copy(alpha = 0.05f + op * 0.25f),
                radius = radiusPx,
                center = hover
            )
            drawCircle(
                color = LimestonePaperLight.copy(alpha = 0.82f),
                radius = radiusPx + 1f,
                center = hover,
                style = Stroke(width = 1.4f)
            )
            val ringAccent = if (wheelHudFeedback != null) TerracottaPrimary else EspressoInk
            drawCircle(
                color = ringAccent.copy(alpha = 0.45f + op * 0.5f),
                radius = radiusPx,
                center = hover,
                style = Stroke(width = 1.4f)
            )
        }
    }

    // Floating brush value pill near cursor (auto-fades after 750ms of inactivity)
    val feedback = wheelHudFeedback
    AnimatedVisibility(
        visible = feedback != null,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        if (feedback != null) {
            val ringRadiusPx = ((strokeWidth * camera.zoom) * 0.5f).coerceIn(8f, 120f)
            val rawX = (feedback.positionPx.x + ringRadiusPx + 14f).roundToInt()
            val rawY = (feedback.positionPx.y - ringRadiusPx - 36f).roundToInt()
            val maxX = (canvasSize.width - 140).coerceAtLeast(16)
            val clampedX = rawX.coerceIn(16, maxX)
            val clampedY = if (rawY < 20) (feedback.positionPx.y + ringRadiusPx + 16f).roundToInt() else rawY
            Surface(
                color = FrostedSurfaceStyle.darkContainer(frostedOverlays),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, LimestonePaperLight.copy(alpha = 0.18f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset { IntOffset(clampedX, clampedY.coerceIn(16, (canvasSize.height - 48).coerceAtLeast(16))) }
                    .testTag("brush_wheel_hud_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(selectedColorArgb).copy(alpha = strokeOpacity.coerceIn(0.15f, 1f)))
                            .border(1.dp, LimestonePaperLight.copy(alpha = 0.8f), CircleShape)
                    )
                    Text(
                        text = feedback.label,
                        color = LimestonePaperLight,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp
                    )
                }
            }
        }
    }
    }
}
