package com.example.ui.canvas

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AtelierPalette
import com.example.data.AtelierPigment
import com.example.data.DraftingGuide
import com.example.data.DraftingGuideType
import com.example.data.DrawingTool
import com.example.data.StencilMask
import com.example.data.StencilShape
import com.example.data.StrokeBlendMode
import com.example.data.StrokePoint
import com.example.data.StrokeSimplifier
import com.example.data.StudioSurfaceTone
import com.example.data.WallStroke
import com.example.ui.components.FrostedSurfaceStyle
import com.example.ui.components.LocalFrostedOverlaysEnabled
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CharcoalPanelElevated
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.LimestoneSurface
import com.example.ui.theme.OchreGold
import com.example.ui.theme.OnOchreContainer
import com.example.ui.theme.PubWallIcons
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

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
    onSelectTool: ((DrawingTool) -> Unit)? = null,
    activeStencil: StencilMask? = null,
    onSelectStencilShape: ((StencilShape?) -> Unit)? = null,
    activeGuide: DraftingGuide? = null,
    onSelectDraftingGuide: ((DraftingGuideType?) -> Unit)? = null,
    allToolsUnlocked: Boolean = false,
    stylusDetected: Boolean = false,
    surfaceTone: StudioSurfaceTone = StudioSurfaceTone.LIMESTONE,
    isCurrentMediumCustomized: Boolean = false,
    onResetMediumDefaults: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    val draftingKitUnlocked = allToolsUnlocked || DrawingTool.isDraftingKitUnlocked(totalStrokes)
    val streetKitUnlocked = allToolsUnlocked || DrawingTool.isStreetKitUnlocked(totalStrokes)
    val initialKitTab = when {
        streetKitUnlocked && (selectedTool.isSecretKit || activeStencil != null) -> "street"
        draftingKitUnlocked && (selectedTool.isDraftingKit || activeGuide != null) -> "drafting"
        else -> "atelier"
    }
    var activeKitTab by remember(
        draftingKitUnlocked,
        streetKitUnlocked,
        selectedTool.isDraftingKit,
        selectedTool.isSecretKit
    ) {
        mutableStateOf(initialKitTab)
    }
    val effectiveKitTab = when {
        activeKitTab == "street" && streetKitUnlocked -> "street"
        activeKitTab == "drafting" && draftingKitUnlocked -> "drafting"
        else -> "atelier"
    }
    val blueprintSlate = Color(0xFF2D4B73)
    val blueprintTint = Color(0xFF9AC2EE)
    val drawerScrollState = rememberScrollState()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 68.dp.toPx() }
    val fastDragMinPx = with(density) { 28.dp.toPx() }
    val fastVelocityPx = with(density) { 420.dp.toPx() }
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDraggingDismiss by remember { mutableStateOf(false) }
    val visualOffsetY by animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = if (isDraggingDismiss) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "pigment_drawer_swipe_y"
    )
    LaunchedEffect(drawerScrollState.isScrollInProgress) {
        if (!drawerScrollState.isScrollInProgress && dragOffsetY > 0f) {
            val shouldDismiss = dragOffsetY >= dismissThresholdPx
            isDraggingDismiss = false
            dragOffsetY = 0f
            if (shouldDismiss) latestOnDismiss?.invoke()
        }
    }
    val swipeDismissConnection = remember(drawerScrollState, dismissThresholdPx, fastDragMinPx, fastVelocityPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (latestOnDismiss != null && source == NestedScrollSource.UserInput && dragOffsetY > 0f && available.y < 0f) {
                    val next = (dragOffsetY + available.y).coerceAtLeast(0f)
                    val consumedY = next - dragOffsetY
                    dragOffsetY = next
                    if (next <= 0f) isDraggingDismiss = false
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (latestOnDismiss != null && source == NestedScrollSource.UserInput && available.y > 0f && drawerScrollState.value == 0) {
                    isDraggingDismiss = true
                    dragOffsetY = (dragOffsetY + available.y).coerceAtLeast(0f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (latestOnDismiss != null && dragOffsetY > 0f) {
                    val shouldDismiss = dragOffsetY >= dismissThresholdPx ||
                        (dragOffsetY >= fastDragMinPx && available.y >= fastVelocityPx)
                    isDraggingDismiss = false
                    dragOffsetY = 0f
                    if (shouldDismiss) latestOnDismiss?.invoke()
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val frosted = LocalFrostedOverlaysEnabled.current
    Surface(
        color = FrostedSurfaceStyle.darkContainer(frosted),
        shape = RoundedCornerShape(22.dp),
        border = FrostedSurfaceStyle.darkBorder(frosted),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = if (isWideScreen) 580.dp else 460.dp)
            .heightIn(max = if (isWideScreen) 560.dp else 500.dp)
            .graphicsLayer {
                translationY = visualOffsetY
                alpha = (1f - (visualOffsetY / 520f).coerceIn(0f, 0.22f))
            }
            .nestedScroll(swipeDismissConnection)
            .testTag("pigment_craft_drawer")
    ) {
        Box {
            Column(
                modifier = Modifier
                    .verticalScroll(drawerScrollState)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            if (onSelectTool != null) {
                if (draftingKitUnlocked || streetKitUnlocked) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isAtelier = effectiveKitTab == "atelier"
                        val atelierTint = Color(0xFFF0B7A8)
                        Surface(
                            onClick = { activeKitTab = "atelier" },
                            shape = RoundedCornerShape(50),
                            color = if (isAtelier) TerracottaPrimary else CharcoalPanelElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isAtelier) OchreGold else TerracottaPrimary.copy(alpha = 0.48f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .semantics {
                                    role = Role.Tab
                                    selected = isAtelier
                                }
                                .testTag("kit_tab_atelier")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.Brush,
                                    contentDescription = null,
                                    tint = if (isAtelier) Color.White else atelierTint,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.kit_tab_atelier),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isAtelier) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = if (isAtelier) Color.White else atelierTint,
                                    maxLines = 1
                                )
                            }
                        }
                        if (draftingKitUnlocked) {
                            val isDrafting = effectiveKitTab == "drafting"
                            Surface(
                                onClick = { activeKitTab = "drafting" },
                                shape = RoundedCornerShape(50),
                                color = if (isDrafting) blueprintSlate else CharcoalPanelElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (isDrafting) Color(0xFFD6E6FA) else blueprintTint.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .semantics {
                                        role = Role.Tab
                                        selected = isDrafting
                                    }
                                    .testTag("kit_tab_drafting")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = PubWallIcons.DraftingCompass,
                                        contentDescription = null,
                                        tint = if (isDrafting) Color(0xFFF3F8FF) else blueprintTint,
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.kit_tab_drafting),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isDrafting) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = if (isDrafting) Color(0xFFF3F8FF) else blueprintTint,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        if (streetKitUnlocked) {
                            val isStreet = effectiveKitTab == "street"
                            Surface(
                                onClick = { activeKitTab = "street" },
                                shape = RoundedCornerShape(50),
                                color = if (isStreet) OchreGold else CharcoalPanelElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (isStreet) LimestonePaperLight.copy(alpha = 0.6f) else OchreGold.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .semantics {
                                        role = Role.Tab
                                        selected = isStreet
                                    }
                                    .testTag("kit_tab_street")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = PubWallIcons.SprayCan,
                                        contentDescription = null,
                                        tint = if (isStreet) EspressoInk else OchreGold,
                                        modifier = Modifier
                                            .padding(end = 4.dp)
                                            .size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.kit_tab_street),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isStreet) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = if (isStreet) EspressoInk else OchreGold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                val toolsToShow = when (effectiveKitTab) {
                    "street" -> DrawingTool.streetKitTools
                    "drafting" -> DrawingTool.draftingKitTools
                    else -> DrawingTool.atelierTools
                }

                Text(
                    text = when (effectiveKitTab) {
                        "street" -> stringResource(R.string.street_kit_cans_label)
                        "drafting" -> stringResource(R.string.drafting_kit_nibs_label)
                        else -> stringResource(R.string.brushes_section_label)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = when (effectiveKitTab) {
                        "street" -> OchreGold
                        "drafting" -> blueprintTint
                        else -> LimestonePaperLight.copy(alpha = 0.72f)
                    }
                )
                ToolTextureGrid(
                    tools = toolsToShow,
                    selectedTool = selectedTool,
                    selectedColorArgb = selectedColorArgb,
                    strokeOpacity = strokeOpacity,
                    totalStrokes = totalStrokes,
                    activeDays = activeDays,
                    onSelectTool = onSelectTool,
                    allToolsUnlocked = allToolsUnlocked
                )

                // Drafting Guides Row (only shown in Drafting tab once unlocked at 300 strokes)
                if (effectiveKitTab == "drafting" && onSelectDraftingGuide != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.drafting_kit_guides_label),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LimestonePaperLight.copy(alpha = 0.72f)
                        )
                        Surface(
                            color = blueprintSlate.copy(alpha = 0.44f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, blueprintTint.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = stringResource(R.string.drafting_kit_guides_hint),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFFC2DCFA),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val noneSelected = activeGuide == null
                        Surface(
                            onClick = { onSelectDraftingGuide(null) },
                            shape = RoundedCornerShape(11.dp),
                            color = if (noneSelected) TerracottaPrimary else CharcoalPanelElevated,
                            border = BorderStroke(
                                1.dp,
                                if (noneSelected) OchreGold else LimestonePaperLight.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .semantics {
                                    role = Role.RadioButton
                                    selected = noneSelected
                                }
                                .testTag("guide_chip_none")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(width = 42.dp, height = 36.dp)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.StencilOff,
                                    contentDescription = stringResource(R.string.guide_none),
                                    tint = LimestonePaperLight,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DraftingGuideType.entries.forEach { guideType ->
                            val isActive = activeGuide?.guideType == guideType
                            Surface(
                                onClick = { onSelectDraftingGuide(guideType) },
                                shape = RoundedCornerShape(11.dp),
                                color = if (isActive) blueprintSlate else CharcoalPanelElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) Color(0xFFD6E6FA) else LimestonePaperLight.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .semantics {
                                        role = Role.RadioButton
                                        selected = isActive
                                    }
                                    .testTag("guide_chip_${guideType.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(width = 42.dp, height = 36.dp)
                                ) {
                                    Icon(
                                        imageVector = PubWallIcons.forDraftingGuide(guideType),
                                        contentDescription = "${guideType.displayName} guide",
                                        tint = if (isActive) Color(0xFFF3F8FF) else LimestonePaperLight,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Stencils Row (only shown in Street Kit tab once unlocked at 1,000 strokes)
                if (effectiveKitTab == "street" && onSelectStencilShape != null) {
                    Text(
                        text = stringResource(R.string.street_kit_stencils_label),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LimestonePaperLight.copy(alpha = 0.72f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val noneSelected = activeStencil == null
                        Surface(
                            onClick = { onSelectStencilShape(null) },
                            shape = RoundedCornerShape(11.dp),
                            color = if (noneSelected) TerracottaPrimary else CharcoalPanelElevated,
                            border = BorderStroke(
                                1.dp,
                                if (noneSelected) OchreGold else LimestonePaperLight.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .semantics {
                                    role = Role.RadioButton
                                    selected = noneSelected
                                }
                                .testTag("stencil_chip_none")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(width = 42.dp, height = 36.dp)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.StencilOff,
                                    contentDescription = stringResource(R.string.stencil_none),
                                    tint = LimestonePaperLight,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        StencilShape.entries.forEach { shape ->
                            val isActive = activeStencil?.stencilShape == shape
                            Surface(
                                onClick = { onSelectStencilShape(shape) },
                                shape = RoundedCornerShape(11.dp),
                                color = if (isActive) OchreGold else CharcoalPanelElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) LimestonePaperLight else LimestonePaperLight.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .semantics {
                                        role = Role.RadioButton
                                        selected = isActive
                                    }
                                    .testTag("stencil_chip_${shape.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(width = 42.dp, height = 36.dp)
                                ) {
                                    Icon(
                                        imageVector = PubWallIcons.forStencilShape(shape),
                                        contentDescription = "${shape.displayName} stencil",
                                        tint = if (isActive) EspressoInk else LimestonePaperLight,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = CharcoalPanelElevated)
            }

            // Row 1: Studio Starter Pigments + Active Pigment Readout
            val activePigment = remember(selectedColorArgb) {
                AtelierPalette.allPigments.firstOrNull { it.argb == selectedColorArgb }
            }
            val activePigmentColor = activePigment?.color ?: AtelierPalette.colorFromArgb(selectedColorArgb)
            val activePigmentName = activePigment?.name ?: stringResource(R.string.pigments_custom_name)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.pigments_starter_label),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LimestonePaperLight.copy(alpha = 0.72f)
                )
                Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.testTag("active_pigment_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(activePigmentColor)
                                .border(1.dp, LimestonePaperLight.copy(alpha = 0.8f), CircleShape)
                        )
                        Text(
                            text = activePigmentName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LimestonePaperLight.copy(alpha = 0.94f)
                        )
                    }
                }
            }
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

            // Live tactile nib & pressure preview
            LiveNibPreviewCard(
                selectedTool = selectedTool,
                selectedColorArgb = selectedColorArgb,
                strokeWidth = strokeWidth,
                strokeOpacity = strokeOpacity,
                selectedBlendMode = selectedBlendMode,
                stylusDetected = stylusDetected,
                surfaceTone = surfaceTone
            )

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
                        .semantics { contentDescription = "Brush tip size, ${strokeWidth.roundToInt()} points" }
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
                        .semantics { contentDescription = "Stroke opacity, ${(strokeOpacity * 100f).roundToInt()} percent" }
                        .testTag("stroke_opacity_slider")
                )
            }

            // Row 5: Blending Label + Blend Mode Selector Chips + Reset
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.pigments_blend_label),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LimestonePaperLight.copy(alpha = 0.78f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                                    .clickable(role = Role.RadioButton) { onSelectBlendMode(mode) }
                                    .minimumInteractiveComponentSize()
                                    .semantics { selected = active }
                                    .testTag("blend_mode_${mode.id}")
                            ) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (active) Color.White else LimestonePaperLight.copy(alpha = 0.9f),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                    if (onResetMediumDefaults != null) {
                        Surface(
                            color = if (isCurrentMediumCustomized) CharcoalPanelElevated else CharcoalPanelElevated.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isCurrentMediumCustomized) OchreGold.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.1f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = isCurrentMediumCustomized, onClick = onResetMediumDefaults)
                                .minimumInteractiveComponentSize()
                                .testTag("reset_medium_defaults_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.RestartAlt,
                                    contentDescription = stringResource(R.string.medium_reset_defaults_desc),
                                    tint = if (isCurrentMediumCustomized) OchreGold else LimestonePaperLight.copy(alpha = 0.35f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.medium_reset_defaults),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isCurrentMediumCustomized) LimestonePaperLight else LimestonePaperLight.copy(alpha = 0.38f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = CharcoalPanelElevated)

            SwatchPadSection(
                selectedTool = selectedTool,
                selectedColorArgb = selectedColorArgb,
                strokeWidth = strokeWidth,
                strokeOpacity = strokeOpacity,
                selectedBlendMode = selectedBlendMode,
                surfaceTone = surfaceTone
            )
            }
            if (drawerScrollState.canScrollForward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(22.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xFF120F0D).copy(alpha = 0.52f)
                                )
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun SwatchPadSection(
    selectedTool: DrawingTool,
    selectedColorArgb: Long,
    strokeWidth: Float,
    strokeOpacity: Float,
    selectedBlendMode: StrokeBlendMode,
    surfaceTone: StudioSurfaceTone
) {
    val swatchCamera = remember { CameraState(centerX = 0f, centerY = 0f, zoom = 1f) }
    val swatchStrokes = remember { mutableStateListOf<WallStroke>() }
    val draftPoints = remember { mutableStateListOf<StrokePoint>() }
    var draftSeed by remember { mutableLongStateOf(104729L) }
    var sprayHoldWorldPos by remember { mutableStateOf<StrokePoint?>(null) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }

    val latestTool by rememberUpdatedState(selectedTool)
    val latestColorArgb by rememberUpdatedState(selectedColorArgb)
    val latestWidth by rememberUpdatedState(strokeWidth)
    val latestOpacity by rememberUpdatedState(strokeOpacity)
    val latestBlendMode by rememberUpdatedState(selectedBlendMode)
    val latestPadSize by rememberUpdatedState(padSize)

    DisposableEffect(Unit) {
        onDispose {
            sprayHoldWorldPos = null
            draftPoints.clear()
            swatchStrokes.clear()
        }
    }

    LaunchedEffect(sprayHoldWorldPos != null && selectedTool.isSprayTool) {
        if (sprayHoldWorldPos == null || !selectedTool.isSprayTool) return@LaunchedEffect
        var tick = 0
        while (sprayHoldWorldPos != null && latestTool.isSprayTool) {
            delay(55L)
            val anchor = sprayHoldWorldPos ?: break
            tick += 1
            val sign = if (tick % 2 == 0) 1f else -1f
            val alt = if ((tick / 2) % 2 == 0) 1f else -1f
            draftPoints.add(StrokePoint(anchor.x + sign * 1.4f, anchor.y + alt * 1.1f, anchor.pressure))
        }
    }

    val hasInk = swatchStrokes.isNotEmpty() || draftPoints.isNotEmpty()
    val needsOffscreenBlend = selectedBlendMode != StrokeBlendMode.NORMAL ||
        swatchStrokes.any { it.strokeBlendMode != StrokeBlendMode.NORMAL }
    val borderColor = if (surfaceTone.isDark) Color.White.copy(alpha = 0.24f) else LimestoneBorder
    val swatchCanvasDesc = stringResource(R.string.swatch_pad_canvas_desc)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.swatch_pad_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = LimestonePaperLight.copy(alpha = 0.78f)
            )
            Text(
                text = stringResource(R.string.swatch_pad_hint),
                style = MaterialTheme.typography.labelSmall,
                color = LimestonePaperLight.copy(alpha = 0.56f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .testTag("pigment_swatch_pad")
        ) {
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
                    .semantics { contentDescription = swatchCanvasDesc }
                    .onSizeChanged { padSize = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            firstDown.consume()
                            val downPressure = readSwatchStylusPressure(firstDown)
                            val startPt = offsetToSwatchWorld(firstDown.position, latestPadSize, downPressure)
                            draftPoints.clear()
                            draftPoints.add(startPt)
                            draftSeed = Random.nextLong(1L, 999_999_999L)
                            sprayHoldWorldPos = if (latestTool.isSprayTool) startPt else null
                            val activePointerId = firstDown.id

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) {
                                    sprayHoldWorldPos = null
                                    val finalized = commitSwatchStroke(
                                        draft = draftPoints.toList(),
                                        tool = latestTool,
                                        colorArgb = latestColorArgb,
                                        width = latestWidth,
                                        opacity = latestOpacity,
                                        blendMode = latestBlendMode,
                                        seed = draftSeed
                                    )
                                    draftPoints.clear()
                                    if (finalized != null) {
                                        swatchStrokes.add(finalized)
                                        if (swatchStrokes.size > 60) {
                                            swatchStrokes.removeAt(0)
                                        }
                                    }
                                    break
                                }
                                event.changes.forEach { if (it.pressed) it.consume() }
                                val active = pressed.firstOrNull { it.id == activePointerId } ?: pressed.first()
                                if (active.positionChanged()) {
                                    val nextPt = offsetToSwatchWorld(
                                        active.position,
                                        latestPadSize,
                                        readSwatchStylusPressure(active)
                                    )
                                    val last = draftPoints.lastOrNull()
                                    if (last == null ||
                                        (nextPt.x - last.x) * (nextPt.x - last.x) +
                                        (nextPt.y - last.y) * (nextPt.y - last.y) >= 1.5f
                                    ) {
                                        draftPoints.add(nextPt)
                                        if (latestTool.isSprayTool) {
                                            sprayHoldWorldPos = nextPt
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                clipRect {
                    with(TactileStrokeRenderer) {
                        drawInfiniteWallSurface(
                            camera = swatchCamera,
                            richSurfaceGrain = true,
                            gridStyle = WallGridStyle.NONE,
                            surfaceTone = surfaceTone,
                            showOriginCrosshair = false
                        )
                        for (stroke in swatchStrokes) {
                            drawWallStroke(
                                stroke = stroke,
                                camera = swatchCamera,
                                richSurfaceGrain = true
                            )
                        }
                        if (draftPoints.isNotEmpty()) {
                            drawDraftStroke(
                                worldPoints = draftPoints,
                                tool = selectedTool,
                                colorArgb = selectedColorArgb,
                                worldWidth = strokeWidth,
                                opacity = strokeOpacity,
                                seed = draftSeed,
                                camera = swatchCamera,
                                blendMode = selectedBlendMode,
                                richSurfaceGrain = true
                            )
                        }
                    }
                }
            }

            if (!hasInk) {
                Text(
                    text = stringResource(R.string.swatch_pad_empty),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (surfaceTone.isDark) {
                        LimestonePaperLight.copy(alpha = 0.56f)
                    } else {
                        EspressoInk.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (hasInk) {
                Surface(
                    color = CharcoalPanel.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            sprayHoldWorldPos = null
                            draftPoints.clear()
                            swatchStrokes.clear()
                        }
                        .testTag("swatch_pad_clear_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = PubWallIcons.DeleteOutline,
                            contentDescription = stringResource(R.string.swatch_pad_clear),
                            tint = LimestonePaperLight.copy(alpha = 0.9f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.swatch_pad_clear),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LimestonePaperLight.copy(alpha = 0.92f)
                        )
                    }
                }
            }
        }
    }
}

private fun readSwatchStylusPressure(change: PointerInputChange): Float {
    if (change.type != PointerType.Stylus) return -1f
    val p = change.pressure
    return if (p.isFinite() && p > 0f) p.coerceIn(0.05f, 1f) else -1f
}

private fun offsetToSwatchWorld(offset: Offset, size: IntSize, pressure: Float): StrokePoint {
    val halfW = size.width * 0.5f
    val halfH = size.height * 0.5f
    return StrokePoint(
        x = offset.x - halfW,
        y = offset.y - halfH,
        pressure = pressure
    )
}

private fun commitSwatchStroke(
    draft: List<StrokePoint>,
    tool: DrawingTool,
    colorArgb: Long,
    width: Float,
    opacity: Float,
    blendMode: StrokeBlendMode,
    seed: Long
): WallStroke? {
    if (draft.isEmpty()) return null
    val rawPoints = if (draft.size == 1) {
        val first = draft.first()
        listOf(first, StrokePoint(first.x + 0.8f, first.y + 0.5f, first.pressure))
    } else {
        draft
    }
    val prepared = StrokeSimplifier.prepareForPersistence(rawPoints)
    if (prepared.size < 2) return null

    var minX = Double.POSITIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    val xs = ArrayList<Double>(prepared.size)
    val ys = ArrayList<Double>(prepared.size)
    val hasPressure = prepared.any { it.pressure >= 0f }
    val ps = if (hasPressure) ArrayList<Double>(prepared.size) else emptyList()
    for (p in prepared) {
        val px = p.x.toDouble()
        val py = p.y.toDouble()
        xs.add(px)
        ys.add(py)
        if (ps is ArrayList<Double>) {
            ps.add(if (p.pressure >= 0f) p.pressure.toDouble().coerceIn(0.05, 1.0) else 0.5)
        }
        if (px < minX) minX = px
        if (py < minY) minY = py
        if (px > maxX) maxX = px
        if (py > maxY) maxY = py
    }

    return WallStroke(
        id = "swatch_${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}",
        userId = "swatch_local",
        authorName = "Swatch",
        visibility = "local",
        toolId = tool.id,
        colorArgb = colorArgb,
        strokeWidth = width.toDouble(),
        opacity = opacity.toDouble(),
        blendMode = blendMode.id,
        seed = seed,
        chunkId = "c_0_0",
        pointsX = xs,
        pointsY = ys,
        pointsP = ps,
        minX = minX,
        minY = minY,
        maxX = maxX,
        maxY = maxY
    )
}

@Composable
private fun PigmentSwatchButton(
    pigment: AtelierPigment,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit
) {
    val perceivedLuminance = 0.299f * pigment.color.red + 0.587f * pigment.color.green + 0.114f * pigment.color.blue
    val checkTint = if (perceivedLuminance > 0.54f) EspressoInk else LimestonePaperLight
    val showSelected = selected && !locked

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                this.selected = showSelected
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
                .size(if (showSelected) 43.dp else 36.dp)
                .clip(CircleShape)
                .then(
                    if (showSelected) {
                        Modifier
                            .background(CharcoalPanel)
                            .border(width = 2.5.dp, color = LimestonePaperLight, shape = CircleShape)
                    } else {
                        Modifier
                    }
                )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(if (showSelected) 34.dp else 36.dp)
                    .clip(CircleShape)
                    .alpha(if (locked) 0.52f else 1f)
                    .background(pigment.color)
                    .then(
                        if (!showSelected) {
                            Modifier.border(
                                width = 1.5.dp,
                                color = Color.White.copy(alpha = 0.28f),
                                shape = CircleShape
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                if (locked) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                } else if (showSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = checkTint,
                        modifier = Modifier.size(17.dp)
                    )
                }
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

/**
 * Compact floating stencil control strip shown right above the bottom toolbox whenever a
 * hold-and-spray stencil is placed on the wall.
 */
@Composable
fun ActiveStencilControlBar(
    stencil: StencilMask,
    onToggleInvert: () -> Unit,
    onSmaller: () -> Unit,
    onLarger: () -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onCenter: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val frosted = LocalFrostedOverlaysEnabled.current
    Surface(
        color = FrostedSurfaceStyle.darkContainer(frosted),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, OchreGold.copy(alpha = if (frosted) 0.62f else 0.55f)),
        shadowElevation = 8.dp,
        modifier = modifier.testTag("active_stencil_control_bar")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = PubWallIcons.forStencilShape(stencil.stencilShape),
                    contentDescription = null,
                    tint = OchreGold,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stencil.stencilShape.displayName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LimestonePaperLight
                )
            }

            // Invert (Cutout vs. Shield)
            Surface(
                onClick = onToggleInvert,
                shape = RoundedCornerShape(50),
                color = if (stencil.invert) OchreGold else CharcoalPanelElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics { selected = stencil.invert }
                    .testTag("stencil_invert_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = PubWallIcons.FlipInvert,
                        contentDescription = null,
                        tint = if (stencil.invert) EspressoInk else LimestonePaperLight,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (stencil.invert) stringResource(R.string.stencil_inverted) else stringResource(R.string.stencil_invert),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (stencil.invert) EspressoInk else LimestonePaperLight
                    )
                }
            }

            // Size - / +
            Surface(
                onClick = onSmaller,
                shape = CircleShape,
                color = CharcoalPanelElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stencil_smaller_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = PubWallIcons.Remove,
                        contentDescription = "Smaller stencil",
                        tint = LimestonePaperLight,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Surface(
                onClick = onLarger,
                shape = CircleShape,
                color = CharcoalPanelElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stencil_larger_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Larger stencil",
                        tint = LimestonePaperLight,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // Rotate -15 / +15
            Surface(
                onClick = onRotateLeft,
                shape = CircleShape,
                color = CharcoalPanelElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stencil_rotate_left_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = PubWallIcons.RotateLeft,
                        contentDescription = "Rotate stencil left",
                        tint = LimestonePaperLight,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Surface(
                onClick = onRotateRight,
                shape = CircleShape,
                color = CharcoalPanelElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stencil_rotate_right_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = PubWallIcons.RotateRight,
                        contentDescription = "Rotate stencil right",
                        tint = LimestonePaperLight,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // Center in view
            Surface(
                onClick = onCenter,
                shape = RoundedCornerShape(50),
                color = CharcoalPanelElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stencil_center_button")
            ) {
                Text(
                    text = stringResource(R.string.stencil_center),
                    style = MaterialTheme.typography.labelSmall,
                    color = LimestonePaperLight,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                )
            }

            // Lift / Clear stencil
            Surface(
                onClick = onClear,
                shape = CircleShape,
                color = TerracottaPrimary.copy(alpha = 0.85f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("stencil_clear_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.stencil_lift),
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact floating drafting guide control strip shown above the bottom dock whenever a
 * Ruler, Protractor, or Compass is placed on the wall.
 */
@Composable
fun ActiveDraftingGuideControlBar(
    guide: DraftingGuide,
    onSmaller: () -> Unit,
    onLarger: () -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onResetRotation: () -> Unit,
    onCenter: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val guideType = guide.guideType
    val showRotate = guideType != DraftingGuideType.COMPASS
    val metricLabel = if (guideType == DraftingGuideType.COMPASS) {
        "R ${guide.size.roundToInt()}"
    } else {
        "${guide.rotation.roundToInt()}°"
    }
    val blueprintBorder = Color(0xFF6B97C9).copy(alpha = 0.68f)
    val blueprintTint = Color(0xFF9AC2EE)

    val frosted = LocalFrostedOverlaysEnabled.current
    Surface(
        color = FrostedSurfaceStyle.darkContainer(frosted),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, blueprintBorder),
        shadowElevation = 8.dp,
        modifier = modifier.testTag("active_guide_control_bar")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = PubWallIcons.forDraftingGuide(guideType),
                    contentDescription = null,
                    tint = blueprintTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${guideType.displayName} · $metricLabel",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LimestonePaperLight
                )
            }

            // Size - / +
            Surface(
                onClick = onSmaller,
                shape = CircleShape,
                color = CharcoalPanelElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("guide_smaller_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = PubWallIcons.Remove,
                        contentDescription = "Smaller guide",
                        tint = LimestonePaperLight,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Surface(
                onClick = onLarger,
                shape = CircleShape,
                color = CharcoalPanelElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("guide_larger_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Larger guide",
                        tint = LimestonePaperLight,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // Rotate -15 / +15 and Level to 0° (Ruler & Protractor only)
            if (showRotate) {
                Surface(
                    onClick = onRotateLeft,
                    shape = CircleShape,
                    color = CharcoalPanelElevated,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("guide_rotate_left_button")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = PubWallIcons.RotateLeft,
                            contentDescription = "Rotate guide left",
                            tint = LimestonePaperLight,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Surface(
                    onClick = onRotateRight,
                    shape = CircleShape,
                    color = CharcoalPanelElevated,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("guide_rotate_right_button")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = PubWallIcons.RotateRight,
                            contentDescription = "Rotate guide right",
                            tint = LimestonePaperLight,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Surface(
                    onClick = onResetRotation,
                    shape = RoundedCornerShape(50),
                    color = CharcoalPanelElevated,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("guide_level_button")
                ) {
                    Text(
                        text = stringResource(R.string.guide_level),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = blueprintTint,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }
            }

            // Center in view
            Surface(
                onClick = onCenter,
                shape = RoundedCornerShape(50),
                color = CharcoalPanelElevated,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("guide_center_button")
            ) {
                Text(
                    text = stringResource(R.string.stencil_center),
                    style = MaterialTheme.typography.labelSmall,
                    color = LimestonePaperLight,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                )
            }

            // Lift / Clear guide
            Surface(
                onClick = onClear,
                shape = CircleShape,
                color = TerracottaPrimary.copy(alpha = 0.85f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("guide_clear_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.guide_put_away),
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

