package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class HudZone {
    TOP,
    MINIMAP,
    RIGHT,
    BOTTOM
}

/**
 * Coordinates sketching "flow" HUD dimming (brief fade-out delay so single taps don't flash,
 * plus adaptive 650ms / 1300ms post-lift hold during rapid sketching bursts) combined with
 * per-zone edge-proximity 0% fade whenever an active stroke approaches a toolbar.
 */
@Stable
class HudFlowFadeController(
    private val scope: CoroutineScope,
    private val enterPadPx: Float,
    private val exitPadPx: Float
) {
    var animationsEnabled: Boolean = true
    var isStrokeLive by mutableStateOf(false)
        private set
    var isFlowDimmed by mutableStateOf(false)
        private set

    var hideTop by mutableStateOf(false)
        private set
    var hideMinimap by mutableStateOf(false)
        private set
    var hideRight by mutableStateOf(false)
        private set
    var hideBottom by mutableStateOf(false)
        private set

    private val zoneBounds = HashMap<HudZone, Rect>(4)
    private var burstCount = 0
    private var lastStrokeEndMs = 0L
    private var fadeDelayJob: Job? = null
    private var wakeJob: Job? = null

    fun updateZoneBounds(zone: HudZone, rect: Rect) {
        if (rect.width > 1f && rect.height > 1f) {
            zoneBounds[zone] = rect
        } else {
            zoneBounds.remove(zone)
        }
    }

    fun clearZoneBounds(zone: HudZone) {
        zoneBounds.remove(zone)
        setZoneHidden(zone, false)
    }

    fun onStrokeBegin(screenX: Float, screenY: Float) {
        if (!animationsEnabled) {
            wakeNow()
            return
        }
        fadeDelayJob?.cancel()
        fadeDelayJob = null
        wakeJob?.cancel()
        wakeJob = null

        val now = System.currentTimeMillis()
        burstCount = if (lastStrokeEndMs > 0L && (now - lastStrokeEndMs) <= BURST_WINDOW_MS) {
            burstCount + 1
        } else {
            1
        }

        isStrokeLive = true
        updateProximity(screenX, screenY)

        if (isFlowDimmed || burstCount >= 2) {
            isFlowDimmed = true
        } else {
            fadeDelayJob = scope.launch {
                delay(FADE_OUT_DELAY_MS)
                if (isStrokeLive && animationsEnabled) {
                    isFlowDimmed = true
                }
            }
        }
    }

    fun onStrokeMove(screenX: Float, screenY: Float) {
        if (!isStrokeLive || !animationsEnabled) return
        updateProximity(screenX, screenY)
    }

    fun onStrokeEnd(cancelled: Boolean = false) {
        fadeDelayJob?.cancel()
        fadeDelayJob = null
        isStrokeLive = false
        clearAllEdgeHides()

        if (cancelled || !animationsEnabled) {
            wakeNow()
            return
        }
        lastStrokeEndMs = System.currentTimeMillis()
        if (!isFlowDimmed) return

        val holdMs = if (burstCount >= 2) BURST_HOLD_MS else SINGLE_HOLD_MS
        wakeJob?.cancel()
        wakeJob = scope.launch {
            delay(holdMs)
            isFlowDimmed = false
        }
    }

    fun wakeNow() {
        fadeDelayJob?.cancel()
        fadeDelayJob = null
        wakeJob?.cancel()
        wakeJob = null
        isStrokeLive = false
        isFlowDimmed = false
        clearAllEdgeHides()
    }

    fun isZoneEdgeHidden(zone: HudZone): Boolean = when (zone) {
        HudZone.TOP -> hideTop
        HudZone.MINIMAP -> hideMinimap
        HudZone.RIGHT -> hideRight
        HudZone.BOTTOM -> hideBottom
    }

    private fun clearAllEdgeHides() {
        if (hideTop) hideTop = false
        if (hideMinimap) hideMinimap = false
        if (hideRight) hideRight = false
        if (hideBottom) hideBottom = false
    }

    private fun setZoneHidden(zone: HudZone, hidden: Boolean) {
        when (zone) {
            HudZone.TOP -> if (hideTop != hidden) hideTop = hidden
            HudZone.MINIMAP -> if (hideMinimap != hidden) hideMinimap = hidden
            HudZone.RIGHT -> if (hideRight != hidden) hideRight = hidden
            HudZone.BOTTOM -> if (hideBottom != hidden) hideBottom = hidden
        }
    }

    private fun updateProximity(x: Float, y: Float) {
        for (zone in HudZone.entries) {
            val rect = zoneBounds[zone]
            if (rect == null) {
                setZoneHidden(zone, false)
                continue
            }
            val pad = if (isZoneEdgeHidden(zone)) exitPadPx else enterPadPx
            val near = x >= rect.left - pad &&
                x <= rect.right + pad &&
                y >= rect.top - pad &&
                y <= rect.bottom + pad
            setZoneHidden(zone, near)
        }
    }

    companion object {
        const val FLOW_DIM_ALPHA = 0.22f
        private const val FADE_OUT_DELAY_MS = 180L
        private const val BURST_WINDOW_MS = 1400L
        private const val SINGLE_HOLD_MS = 650L
        private const val BURST_HOLD_MS = 1300L
    }
}

@Composable
fun rememberHudFlowFadeController(animationsEnabled: Boolean): HudFlowFadeController {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val enterPadPx = with(density) { 48.dp.toPx() }
    val exitPadPx = with(density) { 68.dp.toPx() }
    val controller = remember(scope, enterPadPx, exitPadPx) {
        HudFlowFadeController(
            scope = scope,
            enterPadPx = enterPadPx,
            exitPadPx = exitPadPx
        )
    }
    LaunchedEffect(controller, animationsEnabled) {
        controller.animationsEnabled = animationsEnabled
        if (!animationsEnabled) {
            controller.wakeNow()
        }
    }
    return controller
}

@Composable
fun HudFlowFadeController.animateZoneAlpha(
    zone: HudZone,
    animationsEnabled: Boolean
): State<Float> {
    val edgeHidden = isStrokeLive && isZoneEdgeHidden(zone)
    val targetAlpha = when {
        !animationsEnabled -> 1f
        edgeHidden -> 0f
        isFlowDimmed -> HudFlowFadeController.FLOW_DIM_ALPHA
        else -> 1f
    }
    val durationMs = when {
        !animationsEnabled -> 0
        edgeHidden -> 120
        isFlowDimmed -> 180
        else -> 240
    }
    return animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = durationMs),
        label = "hud_zone_alpha_${zone.name.lowercase()}"
    )
}

/**
 * Tracks this HUD zone's screen bounds for edge-proximity 0% hiding and immediately wakes
 * the HUD when the user intentionally taps any control during a post-lift sketching hold.
 */
fun Modifier.hudZoneTracking(
    controller: HudFlowFadeController,
    zone: HudZone
): Modifier = this
    .onGloballyPositioned { coords ->
        controller.updateZoneBounds(zone, coords.boundsInParent())
    }
    .pointerInput(controller) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press && !controller.isStrokeLive && controller.isFlowDimmed) {
                    controller.wakeNow()
                }
            }
        }
    }
