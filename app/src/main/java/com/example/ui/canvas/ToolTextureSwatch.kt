package com.example.ui.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AtelierPalette
import com.example.data.DrawingTool
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CharcoalPanelElevated
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.LimestoneSurface
import com.example.ui.theme.OchreGold

/**
 * Returns true when a pigment is light enough (e.g. Chalk White) that a live swatch needs
 * a dark charcoal mini-wall backing to preserve strong visual contrast.
 */
fun isLightPigmentArgb(argb: Long): Boolean {
    val r = ((argb ushr 16) and 0xFFL).toFloat() / 255f
    val g = ((argb ushr 8) and 0xFFL).toFloat() / 255f
    val b = (argb and 0xFFL).toFloat() / 255f
    val luminance = 0.299f * r + 0.587f * g + 0.114f * b
    return luminance > 0.72f
}

/**
 * Lightweight vector texture preview of each drawing medium's real mark, live-tinted in the
 * active pigment & opacity on a contrast-adaptive mini wall card.
 */
@Composable
fun ToolTextureSwatch(
    tool: DrawingTool,
    colorArgb: Long,
    opacity: Float,
    modifier: Modifier = Modifier,
    locked: Boolean = false
) {
    val lightPigment = isLightPigmentArgb(colorArgb)
    val baseColor = AtelierPalette.colorFromArgb(colorArgb)
    val effectiveAlpha = opacity.coerceIn(0.42f, 1f)
    val bgBrush = if (lightPigment) {
        Brush.verticalGradient(listOf(CharcoalPanelElevated, CharcoalPanel))
    } else {
        Brush.verticalGradient(listOf(LimestonePaperLight, LimestoneSurface))
    }
    val borderColor = if (lightPigment) {
        Color.White.copy(alpha = 0.22f)
    } else {
        EspressoInk.copy(alpha = 0.16f)
    }
    val grooveHighlight = if (lightPigment) {
        Color.White.copy(alpha = 0.34f)
    } else {
        Color.White.copy(alpha = 0.88f)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgBrush)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (locked) 0.42f else 1f)
        ) {
            val sx = size.width / 64f
            val sy = size.height / 26f
            val u = minOf(sx, sy)
            fun p(x: Float, y: Float) = Offset(x * sx, y * sy)
            fun c(a: Float) = baseColor.copy(alpha = (effectiveAlpha * a).coerceIn(0f, 1f))

            when (tool) {
                DrawingTool.STONE_SCRATCH -> {
                    val bevel = Path().apply {
                        moveTo(8.9f * sx, 20.1f * sy)
                        lineTo(21.9f * sx, 13.1f * sy)
                        lineTo(29.9f * sx, 17.1f * sy)
                        lineTo(43.9f * sx, 9.1f * sy)
                        lineTo(56.9f * sx, 13.1f * sy)
                    }
                    drawPath(
                        path = bevel,
                        color = grooveHighlight,
                        style = Stroke(width = 2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    val groove = Path().apply {
                        moveTo(8f * sx, 19f * sy)
                        lineTo(21f * sx, 12f * sy)
                        lineTo(29f * sx, 16f * sy)
                        lineTo(43f * sx, 8f * sy)
                        lineTo(56f * sx, 12f * sy)
                    }
                    drawPath(
                        path = groove,
                        color = c(0.95f),
                        style = Stroke(width = 1.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawLine(c(0.55f), p(16f, 20f), p(25f, 15.5f), strokeWidth = 0.9f * u, cap = StrokeCap.Round)
                    drawLine(c(0.55f), p(35f, 15f), p(47f, 10.5f), strokeWidth = 0.9f * u, cap = StrokeCap.Round)
                    drawCircle(c(0.6f), radius = 0.9f * u, center = p(24f, 9f))
                    drawCircle(c(0.55f), radius = 0.85f * u, center = p(48f, 15.5f))
                }

                DrawingTool.GRAPHITE_PENCIL -> {
                    val main = Path().apply {
                        moveTo(8f * sx, 17.5f * sy)
                        cubicTo(19f * sx, 9.5f * sy, 31f * sx, 19f * sy, 44f * sx, 11f * sy)
                        cubicTo(49f * sx, 8.5f * sy, 53f * sx, 9f * sy, 57f * sx, 10.5f * sy)
                    }
                    drawPath(main, c(0.84f), style = Stroke(width = 1.55f * u, cap = StrokeCap.Round))

                    val tooth = Path().apply {
                        moveTo(8.6f * sx, 18.2f * sy)
                        cubicTo(19.5f * sx, 10.4f * sy, 31.5f * sx, 19.7f * sy, 44.5f * sx, 11.7f * sy)
                        cubicTo(49.4f * sx, 9.2f * sy, 53.3f * sx, 9.6f * sy, 57f * sx, 11.1f * sy)
                    }
                    drawPath(
                        tooth,
                        c(0.36f),
                        style = Stroke(
                            width = 1.05f * u,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.5f * u, 2f * u))
                        )
                    )
                    drawLine(c(0.34f), p(17f, 16f), p(20.5f, 11.5f), strokeWidth = 0.9f * u, cap = StrokeCap.Round)
                    drawLine(c(0.34f), p(21.5f, 16.5f), p(25f, 12f), strokeWidth = 0.9f * u, cap = StrokeCap.Round)
                    drawLine(c(0.34f), p(37f, 16f), p(40.5f, 11.5f), strokeWidth = 0.9f * u, cap = StrokeCap.Round)
                    drawLine(c(0.34f), p(41.5f, 15f), p(44.5f, 10.5f), strokeWidth = 0.9f * u, cap = StrokeCap.Round)
                }

                DrawingTool.VINE_CHARCOAL -> {
                    val softWave = Path().apply {
                        moveTo(9f * sx, 17f * sy)
                        cubicTo(20f * sx, 9f * sy, 34f * sx, 20f * sy, 55f * sx, 10f * sy)
                    }
                    drawPath(softWave, c(0.34f), style = Stroke(width = 8.5f * u, cap = StrokeCap.Round))
                    drawPath(softWave, c(0.58f), style = Stroke(width = 4.8f * u, cap = StrokeCap.Round))
                    drawPath(
                        softWave,
                        c(0.45f),
                        style = Stroke(
                            width = 2.4f * u,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.2f * u, 2.4f * u))
                        )
                    )
                    drawCircle(c(0.48f), 1.2f * u, p(15f, 9.5f))
                    drawCircle(c(0.42f), 1.35f * u, p(24f, 19.5f))
                    drawCircle(c(0.44f), 1.05f * u, p(33f, 9f))
                    drawCircle(c(0.46f), 1.2f * u, p(42f, 19.5f))
                    drawCircle(c(0.38f), 1.1f * u, p(49f, 7.5f))
                    drawCircle(c(0.4f), 1.0f * u, p(56f, 15.5f))
                }

                DrawingTool.FELT_MARKER -> {
                    val ribbon = Path().apply {
                        moveTo(10f * sx, 17f * sy)
                        lineTo(24f * sx, 10f * sy)
                        lineTo(39f * sx, 16f * sy)
                        lineTo(54f * sx, 9.5f * sy)
                    }
                    drawPath(
                        ribbon,
                        c(0.92f),
                        style = Stroke(width = 6.4f * u, cap = StrokeCap.Square, join = StrokeJoin.Miter)
                    )
                }

                DrawingTool.SUMI_BRUSH -> {
                    val flourish = Path().apply {
                        moveTo(7f * sx, 18.5f * sy)
                        cubicTo(14f * sx, 14.5f * sy, 22f * sx, 6.5f * sy, 32f * sx, 10.5f * sy)
                        cubicTo(40f * sx, 13.8f * sy, 47f * sx, 16f * sy, 57f * sx, 9f * sy)
                        cubicTo(48f * sx, 19f * sy, 38f * sx, 19.5f * sy, 29f * sx, 14.5f * sy)
                        cubicTo(21f * sx, 10.5f * sy, 14f * sx, 17.5f * sy, 7f * sx, 18.5f * sy)
                        close()
                    }
                    drawPath(flourish, c(0.95f))
                    drawCircle(c(0.75f), 1.3f * u, p(55.5f, 16.5f))
                }

                DrawingTool.GOUACHE_PAINT -> {
                    val body = Path().apply {
                        moveTo(10f * sx, 16.5f * sy)
                        cubicTo(21f * sx, 8.5f * sy, 37f * sx, 19.5f * sy, 54f * sx, 11f * sy)
                    }
                    drawPath(body, c(0.98f), style = Stroke(width = 9.2f * u, cap = StrokeCap.Round))
                    val sheen = Path().apply {
                        moveTo(12.5f * sx, 14.2f * sy)
                        cubicTo(22.5f * sx, 7.4f * sy, 37.5f * sx, 16.8f * sy, 52f * sx, 9.4f * sy)
                    }
                    drawPath(
                        sheen,
                        Color.White.copy(alpha = 0.42f),
                        style = Stroke(width = 2.4f * u, cap = StrokeCap.Round)
                    )
                }

                DrawingTool.TECHNICAL_PEN -> {
                    drawLine(c(0.96f), p(8f, 15f), p(56f, 11f), strokeWidth = 1.6f * u, cap = StrokeCap.Round)
                    drawLine(c(0.55f), p(11f, 11.5f), p(11f, 18.5f), strokeWidth = 1.1f * u, cap = StrokeCap.Round)
                    drawLine(c(0.55f), p(53f, 7.5f), p(53f, 14.5f), strokeWidth = 1.1f * u, cap = StrokeCap.Round)
                    drawLine(c(0.45f), p(24f, 12.2f), p(24f, 15.2f), strokeWidth = 1.0f * u, cap = StrokeCap.Round)
                    drawLine(c(0.45f), p(38f, 11.1f), p(38f, 14.1f), strokeWidth = 1.0f * u, cap = StrokeCap.Round)
                }

                DrawingTool.BLUEPRINT_CHALK -> {
                    drawLine(c(0.46f), p(9f, 16f), p(55f, 10f), strokeWidth = 4.4f * u, cap = StrokeCap.Round)
                    drawLine(c(0.86f), p(9f, 16f), p(55f, 10f), strokeWidth = 2.1f * u, cap = StrokeCap.Round)
                    drawCircle(c(0.52f), 0.85f * u, p(17f, 11.5f))
                    drawCircle(c(0.48f), 0.85f * u, p(29f, 16.2f))
                    drawCircle(c(0.50f), 0.90f * u, p(41f, 9.2f))
                    drawCircle(c(0.46f), 0.80f * u, p(49f, 14.2f))
                }

                DrawingTool.SPRAY_FINE -> {
                    val jet = Path().apply {
                        moveTo(10f * sx, 15.5f * sy)
                        cubicTo(24f * sx, 10.5f * sy, 40f * sx, 16.5f * sy, 54f * sx, 11.5f * sy)
                    }
                    drawPath(jet, c(0.32f), style = Stroke(width = 5.2f * u, cap = StrokeCap.Round))
                    drawPath(jet, c(0.88f), style = Stroke(width = 1.9f * u, cap = StrokeCap.Round))
                    drawCircle(c(0.65f), 0.85f * u, p(17f, 10.5f))
                    drawCircle(c(0.65f), 0.85f * u, p(29f, 16.8f))
                    drawCircle(c(0.65f), 0.9f * u, p(41f, 10.2f))
                    drawCircle(c(0.6f), 0.85f * u, p(49f, 16.4f))
                }

                DrawingTool.SPRAY_MIST -> {
                    drawOval(
                        color = c(0.18f),
                        topLeft = p(10f, 4.5f),
                        size = Size(44f * sx, 17f * sy)
                    )
                    drawOval(
                        color = c(0.28f),
                        topLeft = p(18f, 7.5f),
                        size = Size(28f * sx, 11f * sy)
                    )
                    drawCircle(c(0.45f), 1.05f * u, p(14f, 10f))
                    drawCircle(c(0.55f), 1.15f * u, p(19f, 16.5f))
                    drawCircle(c(0.55f), 1.2f * u, p(24f, 8.5f))
                    drawCircle(c(0.68f), 1.35f * u, p(30f, 13.5f))
                    drawCircle(c(0.65f), 1.25f * u, p(36f, 11f))
                    drawCircle(c(0.52f), 1.15f * u, p(42f, 16.5f))
                    drawCircle(c(0.48f), 1.1f * u, p(47f, 9.5f))
                    drawCircle(c(0.42f), 1.0f * u, p(52f, 14.5f))
                }

                DrawingTool.SPRAY_FAT -> {
                    val blast = Path().apply {
                        moveTo(13f * sx, 13.5f * sy)
                        cubicTo(25f * sx, 9.5f * sy, 39f * sx, 16f * sy, 51f * sx, 11.5f * sy)
                    }
                    drawPath(blast, c(0.26f), style = Stroke(width = 14f * u, cap = StrokeCap.Round))
                    drawPath(blast, c(0.74f), style = Stroke(width = 7.5f * u, cap = StrokeCap.Round))
                    drawLine(c(0.84f), p(36f, 16.5f), p(36f, 22.2f), strokeWidth = 2.1f * u, cap = StrokeCap.Round)
                    drawCircle(c(0.65f), 1.25f * u, p(10.5f, 9f))
                    drawCircle(c(0.62f), 1.35f * u, p(21f, 20f))
                    drawCircle(c(0.62f), 1.3f * u, p(44f, 6.5f))
                    drawCircle(c(0.65f), 1.3f * u, p(54.5f, 16.5f))
                }
            }
        }

        if (locked) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(EspressoInk.copy(alpha = 0.84f))
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = OchreGold,
                    modifier = Modifier.size(10.dp)
                )
            }
        }
    }
}

/**
 * 3-column grid of compact vertical tool tiles (3x2 for Atelier mediums, 3x1 for Street Kit cans)
 * so every tool is visible at once without horizontal scrolling or edge clipping.
 */
@Composable
fun ToolTextureGrid(
    tools: List<DrawingTool>,
    selectedTool: DrawingTool,
    selectedColorArgb: Long,
    strokeOpacity: Float,
    totalStrokes: Long,
    activeDays: Long,
    onSelectTool: (DrawingTool) -> Unit,
    modifier: Modifier = Modifier,
    allToolsUnlocked: Boolean = false
) {
    val columns = if (tools.size == 2) 2 else 3
    val rows = tools.chunked(columns)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        rows.forEach { rowTools ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowTools.forEach { tool ->
                    val unlocked = allToolsUnlocked || tool.isUnlocked(totalStrokes, activeDays)
                    val isSelected = selectedTool == tool
                    ToolTextureTile(
                        tool = tool,
                        colorArgb = selectedColorArgb,
                        opacity = strokeOpacity,
                        unlocked = unlocked,
                        selected = isSelected,
                        onClick = { onSelectTool(tool) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - rowTools.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ToolTextureTile(
    tool: DrawingTool,
    colorArgb: Long,
    opacity: Float,
    unlocked: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accessibilityText = if (unlocked) {
        tool.displayName
    } else {
        "${tool.displayName}, locked"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = when {
            selected -> LimestonePaperLight
            unlocked -> CharcoalPanelElevated
            else -> CharcoalPanelElevated.copy(alpha = 0.65f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = when {
                selected -> OchreGold
                unlocked -> LimestonePaperLight.copy(alpha = 0.14f)
                else -> LimestonePaperLight.copy(alpha = 0.08f)
            }
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics {
                contentDescription = accessibilityText
                role = Role.Button
                this.selected = selected
            }
            .testTag("tool_chip_${tool.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ToolTextureSwatch(
                tool = tool,
                colorArgb = colorArgb,
                opacity = opacity,
                locked = !unlocked,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            )
            Text(
                text = tool.shortName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = when {
                    selected -> EspressoInk
                    unlocked -> LimestonePaperLight.copy(alpha = 0.94f)
                    else -> LimestonePaperLight.copy(alpha = 0.56f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
