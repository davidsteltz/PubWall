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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import com.example.ui.theme.PubWallIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AtelierPalette
import com.example.data.WALL_SECTOR_SIZE
import com.example.data.WallStroke
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CharcoalPanelElevated
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestoneGridMajor
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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

    fun worldToMini(worldX: Float, worldY: Float, canvasWidth: Float, canvasHeight: Float): Offset {
        val scale = min(canvasWidth / width, canvasHeight / height)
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
        val scale = min(canvasWidth / width, canvasHeight / height).coerceAtLeast(0.0001f)
        val drawnW = width * scale
        val drawnH = height * scale
        val offsetX = (canvasWidth - drawnW) * 0.5f
        val offsetY = (canvasHeight - drawnH) * 0.5f
        val wx = minX + (miniX - offsetX) / scale
        val wy = minY + (miniY - offsetY) / scale
        return wx to wy
    }

    fun worldLengthToMini(length: Float, canvasWidth: Float, canvasHeight: Float): Float {
        val scale = min(canvasWidth / width, canvasHeight / height)
        return length * scale
    }

    companion object {
        private const val MIN_HALF_SPAN = 1350f
        private const val EDGE_PADDING = 360f

        fun compute(
            strokes: List<WallStroke>,
            camera: CameraState,
            viewportSizePx: IntSize
        ): MinimapBounds {
            val safeW = if (viewportSizePx.width > 0) viewportSizePx.width.toFloat() else 1080f
            val safeH = if (viewportSizePx.height > 0) viewportSizePx.height.toFloat() else 1920f
            val vpHalfW = (safeW / camera.zoom) * 0.5f
            val vpHalfH = (safeH / camera.zoom) * 0.5f

            var minX = min(0f, camera.centerX - vpHalfW)
            var maxX = max(0f, camera.centerX + vpHalfW)
            var minY = min(0f, camera.centerY - vpHalfH)
            var maxY = max(0f, camera.centerY + vpHalfH)

            for (s in strokes) {
                minX = min(minX, s.minX.toFloat())
                maxX = max(maxX, s.maxX.toFloat())
                minY = min(minY, s.minY.toFloat())
                maxY = max(maxY, s.maxY.toFloat())
            }

            minX -= EDGE_PADDING
            maxX += EDGE_PADDING
            minY -= EDGE_PADDING
            maxY += EDGE_PADDING

            // Keep a minimum comfortable atlas span so an empty or tiny wall still looks proportional
            val centerX = (minX + maxX) * 0.5f
            val centerY = (minY + maxY) * 0.5f
            val halfW = max((maxX - minX) * 0.5f, MIN_HALF_SPAN)
            val halfH = max((maxY - minY) * 0.5f, MIN_HALF_SPAN * 0.78f)

            return MinimapBounds(
                minX = centerX - halfW,
                minY = centerY - halfH,
                maxX = centerX + halfW,
                maxY = centerY + halfH
            )
        }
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
    freshInkPulses: List<FreshInkPulse> = emptyList()
) {
    var isExpanded by remember { mutableStateOf(false) }
    var pulseClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var cardOffsetX by remember { mutableFloatStateOf(0f) }
    var cardOffsetY by remember { mutableFloatStateOf(0f) }
    var cardSizePx by remember { mutableStateOf(IntSize.Zero) }
    var isMovingCard by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val horizontalMarginPx = with(density) { 12.dp.toPx() }
    val topBasePx = with(density) { 108.dp.toPx() }
    val bottomClearancePx = with(density) { 120.dp.toPx() }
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
            isExpanded && isWideScreen -> 276.dp
            isExpanded -> 238.dp
            isWideScreen -> 202.dp
            else -> 178.dp
        }
        val mapHeight = when {
            isExpanded && isWideScreen -> 182.dp
            isExpanded -> 156.dp
            isWideScreen -> 122.dp
            else -> 102.dp
        }

        // Keep stable bounds during an active drag so the map doesn't jitter under the user's finger
        var isDragging by remember { mutableStateOf(false) }
        val liveBounds = remember(strokes, camera, viewportSizePx) {
            MinimapBounds.compute(strokes, camera, viewportSizePx)
        }
        var frozenBounds by remember { mutableStateOf<MinimapBounds?>(null) }
        val activeBounds = if (isDragging && frozenBounds != null) frozenBounds!! else liveBounds

        val latestBounds by rememberUpdatedState(activeBounds)
        val latestOnNavigate by rememberUpdatedState(onNavigateToWorld)
        var miniCanvasSize by remember { mutableStateOf(IntSize.Zero) }

        Surface(
            color = CharcoalPanel.copy(alpha = 0.94f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(
                width = if (isMovingCard) 1.5.dp else 1.dp,
                color = if (isMovingCard) OchreGold else CharcoalPanelElevated
            ),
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

                    // Interactive Miniature Canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(mapHeight)
                            .clip(RoundedCornerShape(12.dp))
                            .onSizeChanged { miniCanvasSize = it }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    frozenBounds = latestBounds
                                    isDragging = true
                                    try {
                                        fun scrubTo(pos: Offset) {
                                            val w = miniCanvasSize.width.toFloat()
                                            val h = miniCanvasSize.height.toFloat()
                                            if (w <= 0f || h <= 0f) return
                                            val bounds = frozenBounds ?: latestBounds
                                            val (wx, wy) = bounds.miniToWorld(
                                                miniX = pos.x.coerceIn(0f, w),
                                                miniY = pos.y.coerceIn(0f, h),
                                                canvasWidth = w,
                                                canvasHeight = h
                                            )
                                            latestOnNavigate(wx, wy)
                                        }

                                        scrubTo(down.position)
                                        down.consume()

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val active = event.changes.firstOrNull { it.pressed }
                                                ?: break
                                            scrubTo(active.position)
                                            active.consume()
                                        }
                                    } finally {
                                        isDragging = false
                                        frozenBounds = null
                                    }
                                }
                            }
                            .testTag("wall_minimap_canvas")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Limestone parchment minimap backdrop
                            drawRect(color = LimestoneCanvas)

                            val b = activeBounds

                            // Faint sector boundaries (every 1200 world units)
                            val gridColor = LimestoneGridMajor.copy(alpha = 0.8f)
                            val startSx = floor(b.minX / WALL_SECTOR_SIZE) * WALL_SECTOR_SIZE
                            var wx = startSx
                            while (wx <= b.maxX) {
                                val topPt = b.worldToMini(wx, b.minY, size.width, size.height)
                                val botPt = b.worldToMini(wx, b.maxY, size.width, size.height)
                                drawLine(
                                    color = gridColor,
                                    start = Offset(topPt.x, 0f),
                                    end = Offset(botPt.x, size.height),
                                    strokeWidth = 0.8f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                                )
                                wx += WALL_SECTOR_SIZE
                            }
                            val startSy = floor(b.minY / WALL_SECTOR_SIZE) * WALL_SECTOR_SIZE
                            var wy = startSy
                            while (wy <= b.maxY) {
                                val leftPt = b.worldToMini(b.minX, wy, size.width, size.height)
                                val rightPt = b.worldToMini(b.maxX, wy, size.width, size.height)
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, leftPt.y),
                                    end = Offset(size.width, rightPt.y),
                                    strokeWidth = 0.8f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                                )
                                wy += WALL_SECTOR_SIZE
                            }

                            // Origin (0,0) brass crosshair
                            val origin = b.worldToMini(0f, 0f, size.width, size.height)
                            val originColor = TerracottaPrimary.copy(alpha = 0.45f)
                            drawLine(originColor, Offset(origin.x - 5f, origin.y), Offset(origin.x + 5f, origin.y), 1f)
                            drawLine(originColor, Offset(origin.x, origin.y - 5f), Offset(origin.x, origin.y + 5f), 1f)

                            // Live miniature shared strokes (decimated for silky 60fps)
                            for (stroke in strokes) {
                                val count = min(stroke.pointsX.size, stroke.pointsY.size)
                                if (count < 2) continue
                                val color = AtelierPalette.colorFromArgb(stroke.colorArgb)
                                    .copy(alpha = 0.85f)
                                val step = max(1, count / 18)
                                val path = Path()
                                val p0 = b.worldToMini(
                                    stroke.pointsX[0].toFloat(),
                                    stroke.pointsY[0].toFloat(),
                                    size.width,
                                    size.height
                                )
                                path.moveTo(p0.x, p0.y)
                                var idx = step
                                while (idx < count) {
                                    val pt = b.worldToMini(
                                        stroke.pointsX[idx].toFloat(),
                                        stroke.pointsY[idx].toFloat(),
                                        size.width,
                                        size.height
                                    )
                                    path.lineTo(pt.x, pt.y)
                                    idx += step
                                }
                                val pLast = b.worldToMini(
                                    stroke.pointsX[count - 1].toFloat(),
                                    stroke.pointsY[count - 1].toFloat(),
                                    size.width,
                                    size.height
                                )
                                path.lineTo(pLast.x, pLast.y)

                                val miniWidth = max(
                                    1.2f,
                                    b.worldLengthToMini(stroke.strokeWidth.toFloat(), size.width, size.height)
                                ).coerceAtMost(4.5f)
                                drawPath(
                                    path = path,
                                    color = color,
                                    style = Stroke(
                                        width = miniWidth,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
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

                            // Active Viewport Position Reticle
                            val safeW = if (viewportSizePx.width > 0) viewportSizePx.width.toFloat() else 1080f
                            val safeH = if (viewportSizePx.height > 0) viewportSizePx.height.toFloat() else 1920f
                            val vpWorldW = safeW / camera.zoom
                            val vpWorldH = safeH / camera.zoom

                            val topLeft = b.worldToMini(
                                camera.centerX - vpWorldW * 0.5f,
                                camera.centerY - vpWorldH * 0.5f,
                                size.width,
                                size.height
                            )
                            val vpMiniW = b.worldLengthToMini(vpWorldW, size.width, size.height)
                                .coerceAtLeast(10f)
                            val vpMiniH = b.worldLengthToMini(vpWorldH, size.width, size.height)
                                .coerceAtLeast(10f)
                            val centerMini = b.worldToMini(camera.centerX, camera.centerY, size.width, size.height)
                            val rectLeft = centerMini.x - vpMiniW * 0.5f
                            val rectTop = centerMini.y - vpMiniH * 0.5f

                            // Shaded viewport fill + crisp Terracotta frame
                            drawRect(
                                color = TerracottaPrimary.copy(alpha = 0.16f),
                                topLeft = Offset(rectLeft, rectTop),
                                size = Size(vpMiniW, vpMiniH)
                            )
                            drawRect(
                                color = TerracottaPrimary,
                                topLeft = Offset(rectLeft, rectTop),
                                size = Size(vpMiniW, vpMiniH),
                                style = Stroke(width = 1.8f)
                            )
                            // Center reticle dot
                            drawCircle(
                                color = EspressoInk,
                                radius = 2.4f,
                                center = centerMini
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 1.1f,
                                center = centerMini
                            )
                            // Keep topLeft referenced cleanly (unused warning guard)
                            if (topLeft.x.isNaN()) Unit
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
                                    width = if (isDragging) 1.5.dp else 1.dp,
                                    color = if (isDragging) TerracottaPrimary else LimestoneBorder.copy(alpha = 0.9f)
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
                            onClick = onJumpOrigin,
                            modifier = Modifier.weight(1f)
                        )
                        MiniFooterButton(
                            icon = PubWallIcons.MyLocation,
                            label = stringResource(R.string.minimap_center),
                            contentDescription = stringResource(R.string.minimap_center_desc),
                            testTag = "minimap_center_button",
                            onClick = onCenterArtwork,
                            modifier = Modifier.weight(1f)
                        )
                        MiniFooterButton(
                            icon = PubWallIcons.Shuffle,
                            label = stringResource(R.string.minimap_random),
                            contentDescription = stringResource(R.string.minimap_random_desc),
                            testTag = "minimap_random_button",
                            onClick = onRandomArtwork,
                            modifier = Modifier.weight(1f)
                        )
                    }
            }
        }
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
