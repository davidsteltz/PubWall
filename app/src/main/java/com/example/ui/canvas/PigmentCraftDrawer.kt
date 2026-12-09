package com.example.ui.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AtelierPalette
import com.example.data.AtelierPigment
import com.example.data.DrawingTool
import com.example.data.StrokeBlendMode
import com.example.ui.sheets.toolIcon
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CharcoalPanelElevated
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.LimestoneSurface
import com.example.ui.theme.OchreGold
import com.example.ui.theme.OnOchreContainer
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.TerracottaPrimary
import kotlin.math.roundToInt

/**
 * Shared Pigment & Craft Drawer used by both Signed-In and On-Device Guest walls.
 * Features Starter Pigments, unlockable Master Pigments (once all 6 tools are unlocked),
 * Tip Size slider, Opacity slider (15%–100%), and Blend Mode selector (Normal/Multiply/Screen/Overlay).
 */
@Composable
fun PigmentCraftDrawer(
    selectedTool: DrawingTool,
    selectedColorArgb: Long,
    strokeWidth: Float,
    strokeOpacity: Float,
    selectedBlendMode: StrokeBlendMode,
    masterPigmentsUnlocked: Boolean,
    isWideScreen: Boolean,
    onSelectColor: (Long) -> Unit,
    onLockedMasterPigmentTap: () -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onStrokeOpacityChange: (Float) -> Unit,
    onSelectBlendMode: (StrokeBlendMode) -> Unit,
    modifier: Modifier = Modifier,
    totalStrokes: Long = 0L,
    activeDays: Long = 0L,
    onSelectTool: ((DrawingTool) -> Unit)? = null
) {
    Surface(
        color = CharcoalPanel.copy(alpha = 0.97f),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CharcoalPanelElevated),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = if (isWideScreen) 580.dp else 460.dp)
            .testTag("pigment_craft_drawer")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (onSelectTool != null) {
                Text(
                    text = stringResource(R.string.brushes_section_label),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LimestonePaperLight.copy(alpha = 0.72f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DrawingTool.entries.forEach { tool ->
                        val unlocked = tool.isUnlocked(totalStrokes, activeDays)
                        val selected = selectedTool == tool
                        Surface(
                            onClick = { onSelectTool(tool) },
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                selected -> TerracottaPrimary
                                unlocked -> CharcoalPanelElevated
                                else -> CharcoalPanelElevated.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = when {
                                    selected -> OchreGold
                                    unlocked -> LimestonePaperLight.copy(alpha = 0.14f)
                                    else -> LimestonePaperLight.copy(alpha = 0.08f)
                                }
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("tool_chip_${tool.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (unlocked) toolIcon(tool) else Icons.Filled.Lock,
                                    contentDescription = tool.displayName,
                                    tint = when {
                                        selected -> LimestonePaperLight
                                        unlocked -> LimestonePaperLight.copy(alpha = 0.9f)
                                        else -> LimestonePaperLight.copy(alpha = 0.45f)
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tool.shortName,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = when {
                                        selected -> LimestonePaperLight
                                        unlocked -> LimestonePaperLight.copy(alpha = 0.92f)
                                        else -> LimestonePaperLight.copy(alpha = 0.5f)
                                    }
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = CharcoalPanelElevated)
            }

            // Row 1: Studio Starter Pigments
            Text(
                text = stringResource(R.string.pigments_starter_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LimestonePaperLight.copy(alpha = 0.72f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AtelierPalette.pigments.forEach { pigment ->
                    PigmentSwatchButton(
                        pigment = pigment,
                        selected = selectedColorArgb == pigment.argb,
                        locked = false,
                        onClick = { onSelectColor(pigment.argb) }
                    )
                }
            }

            // Row 2: Master Pigments (unlocked once all 6 mediums are mastered)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.pigments_master_label),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (masterPigmentsUnlocked) OchreGold else LimestonePaperLight.copy(alpha = 0.65f)
                    )
                    if (!masterPigmentsUnlocked) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Locked",
                            tint = OchreGold.copy(alpha = 0.85f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Text(
                    text = if (masterPigmentsUnlocked) {
                        stringResource(R.string.pigments_master_unlocked_badge)
                    } else {
                        stringResource(R.string.pigments_master_locked_hint)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (masterPigmentsUnlocked) SageSync else LimestonePaperLight.copy(alpha = 0.62f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AtelierPalette.masterPigments.forEach { pigment ->
                    PigmentSwatchButton(
                        pigment = pigment,
                        selected = selectedColorArgb == pigment.argb,
                        locked = !masterPigmentsUnlocked,
                        onClick = {
                            if (masterPigmentsUnlocked) {
                                onSelectColor(pigment.argb)
                            } else {
                                onLockedMasterPigmentTap()
                            }
                        }
                    )
                }
            }

            HorizontalDivider(color = CharcoalPanelElevated)

            // Row 3: Tip Size Slider
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "TIP ${strokeWidth.roundToInt()}pt",
                    style = MaterialTheme.typography.labelSmall,
                    color = LimestonePaperLight.copy(alpha = 0.88f),
                    modifier = Modifier.widthIn(min = 78.dp)
                )
                Slider(
                    value = strokeWidth,
                    onValueChange = onStrokeWidthChange,
                    valueRange = selectedTool.minWidth..selectedTool.maxWidth,
                    colors = SliderDefaults.colors(
                        thumbColor = OchreGold,
                        activeTrackColor = TerracottaPrimary,
                        inactiveTrackColor = CharcoalPanelElevated
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stroke_width_slider")
                )
            }

            // Row 4: Opacity Slider (15%–100%)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.pigments_opacity_label, (strokeOpacity * 100f).roundToInt()),
                    style = MaterialTheme.typography.labelSmall,
                    color = LimestonePaperLight.copy(alpha = 0.88f),
                    modifier = Modifier.widthIn(min = 78.dp)
                )
                Slider(
                    value = strokeOpacity,
                    onValueChange = onStrokeOpacityChange,
                    valueRange = 0.15f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = OchreGold,
                        activeTrackColor = OchreGold,
                        inactiveTrackColor = CharcoalPanelElevated
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stroke_opacity_slider")
                )
            }

            // Row 5: Blend Mode Selector Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.pigments_blend_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = LimestonePaperLight.copy(alpha = 0.78f)
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StrokeBlendMode.entries.forEach { mode ->
                        val active = selectedBlendMode == mode
                        Surface(
                            color = if (active) TerracottaPrimary else CharcoalPanelElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (active) OchreGold else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectBlendMode(mode) }
                                .minimumInteractiveComponentSize()
                                .testTag("blend_mode_${mode.id}")
                        ) {
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) Color.White else LimestonePaperLight.copy(alpha = 0.9f),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PigmentSwatchButton(
    pigment: AtelierPigment,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = if (locked) {
                    "${pigment.name}, locked Master Pigment"
                } else {
                    pigment.name
                }
            }
            .testTag("pigment_${pigment.name.lowercase().replace(" ", "_")}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .alpha(if (locked) 0.52f else 1f)
                .background(pigment.color)
                .border(
                    width = if (selected) 3.dp else 1.5.dp,
                    color = if (selected) OchreGold else Color.White.copy(alpha = 0.32f),
                    shape = CircleShape
                )
        ) {
            if (locked) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Mastery roadmap card for Master Pigments displayed in both Cloud and Local Artist Studio sheets.
 */
@Composable
fun MasterPigmentsStudioCard(
    totalStrokes: Long,
    activeDays: Long,
    modifier: Modifier = Modifier
) {
    val unlocked = AtelierPalette.isMasterPaletteUnlocked(totalStrokes, activeDays)
    val progress = AtelierPalette.masterPaletteProgress(totalStrokes, activeDays)

    Surface(
        color = if (unlocked) TerracottaContainer.copy(alpha = 0.42f) else LimestoneSurface.copy(alpha = 0.72f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (unlocked) 1.5.dp else 1.dp,
            color = if (unlocked) OchreGold else LimestoneBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_master_pigments_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.studio_master_pigments_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = EspressoInk
                        )
                        Surface(
                            color = if (unlocked) SageSync else OchreGold.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = if (unlocked) stringResource(R.string.pigments_master_unlocked_badge) else "8 RARE COLORS",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (unlocked) Color.White else OnOchreContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (unlocked) {
                            stringResource(R.string.studio_master_pigments_ready)
                        } else {
                            stringResource(R.string.studio_master_pigments_locked)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (unlocked) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                    contentDescription = if (unlocked) "Unlocked" else "Locked",
                    tint = if (unlocked) SageSync else EspressoInk.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Preview strip of all 8 Master Pigments
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AtelierPalette.masterPigments.forEach { pigment ->
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .alpha(if (unlocked) 1f else 0.55f)
                            .background(pigment.color)
                            .border(1.dp, EspressoInk.copy(alpha = 0.25f), CircleShape)
                    )
                }
            }

            if (!unlocked) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        color = OchreGold,
                        trackColor = LimestoneBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Unlock: 85 strokes or 7 active days",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnOchreContainer
                        )
                    }
                }
            }
        }
    }
}
