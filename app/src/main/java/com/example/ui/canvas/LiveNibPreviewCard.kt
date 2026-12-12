package com.example.ui.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DrawingTool
import com.example.data.StrokeBlendMode
import com.example.data.StrokePoint
import com.example.data.StudioSurfaceTone
import com.example.ui.canvas.TactileStrokeRenderer.drawDraftStroke
import com.example.ui.theme.CharcoalPanelElevated
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreContainer
import com.example.ui.theme.OchreGold
import com.example.ui.theme.SageSync
import com.example.viewmodel.CameraState
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive tactile Live Nib Preview rendered inside the Pigment Craft Drawer.
 * Draws a real pressure-tapered S-curve using TactileStrokeRenderer so artists can feel
 * the active brush texture, tip width, pigment, opacity, and blend mode before touching the wall.
 */
@Composable
fun LiveNibPreviewCard(
    selectedTool: DrawingTool,
    selectedColorArgb: Long,
    strokeWidth: Float,
    strokeOpacity: Float,
    selectedBlendMode: StrokeBlendMode,
    stylusDetected: Boolean,
    surfaceTone: StudioSurfaceTone = StudioSurfaceTone.LIMESTONE,
    modifier: Modifier = Modifier
) {
    val previewPoints = remember {
        val steps = 28
        List(steps) { i ->
            val t = i.toFloat() / (steps - 1)
            val x = -112f + t * 224f
            val y = sin(t * PI.toFloat() * 2f) * 10.5f
            val pressure = (0.24f + 0.72f * sin(t * PI.toFloat())).coerceIn(0.18f, 0.96f)
            StrokePoint(x = x, y = y, pressure = pressure)
        }
    }
    val previewSeed = remember(selectedTool) {
        (selectedTool.ordinal.toLong() + 1L) * 42_197L + 13_371L
    }
    val canvasBaseDesc = stringResource(R.string.nib_preview_canvas_desc)
    val stylusDesc = stringResource(
        if (stylusDetected) R.string.nib_preview_stylus_active else R.string.nib_preview_stylus_ready
    )
    val canvasDesc = "$canvasBaseDesc: ${selectedTool.displayName}, ${strokeWidth.roundToInt()} point, " +
        "${(strokeOpacity * 100f).roundToInt()} percent opacity, $stylusDesc"
    val surfaceBg = remember(surfaceTone) { Color(surfaceTone.backgroundArgb) }
    val subtleBorder = remember(surfaceTone) {
        if (surfaceTone.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f)
    }

    Surface(
        color = CharcoalPanelElevated.copy(alpha = 0.85f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_nib_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Tactile miniature surface swatch
            Surface(
                color = surfaceBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, subtleBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .semantics { contentDescription = canvasDesc }
                        .testTag("live_nib_preview_canvas")
                ) {
                    val zoom = (size.width / 276f).coerceIn(0.65f, 1.85f)
                    val displayWidth = strokeWidth.coerceAtMost(24f)
                    drawDraftStroke(
                        worldPoints = previewPoints,
                        tool = selectedTool,
                        colorArgb = selectedColorArgb,
                        worldWidth = displayWidth,
                        opacity = strokeOpacity,
                        seed = previewSeed,
                        camera = CameraState(centerX = 0f, centerY = 0f, zoom = zoom),
                        blendMode = selectedBlendMode,
                        richSurfaceGrain = true
                    )
                }
            }

            // Brush summary + Stylus readiness pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selectedTool.displayName} · ${strokeWidth.roundToInt()}pt · ${(strokeOpacity * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    ),
                    color = LimestonePaperLight.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Surface(
                    color = if (stylusDetected) {
                        SageSync.copy(alpha = 0.22f)
                    } else {
                        OchreGold.copy(alpha = 0.14f)
                    },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (stylusDetected) {
                            SageSync.copy(alpha = 0.65f)
                        } else {
                            OchreGold.copy(alpha = 0.35f)
                        }
                    ),
                    modifier = Modifier.testTag("nib_preview_stylus_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (stylusDetected) SageSync else OchreContainer)
                        )
                        Text(
                            text = stringResource(
                                if (stylusDetected) {
                                    R.string.nib_preview_stylus_active
                                } else {
                                    R.string.nib_preview_stylus_ready
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (stylusDetected) LimestonePaperLight else OchreContainer,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
