package com.example.ui.wall

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import com.example.ui.theme.PubWallIcons
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.DeepLinkSpot
import com.example.R
import com.example.audio.StudioSoundEngine
import com.example.data.PerformanceSettings
import com.example.data.PrivateStudioRepository
import com.example.data.WallStroke
import com.example.auth.deleteCurrentAuthAccount
import com.example.auth.isCurrentUserEmailPasswordAccount
import com.example.auth.reauthenticateEmailPasswordUser
import com.example.auth.signOutUser
import com.example.data.ArtistNameFormatter
import com.example.data.ArtistWallEntry
import com.example.data.AtelierPalette
import com.example.data.DrawingTool
import com.example.data.LocalDeviceWallStore
import com.example.data.MAX_STROKES_PER_HOUR
import com.example.data.PendingTrialStroke
import com.example.data.QuotaClock
import com.example.data.SpatialStrokeIndex
import com.example.data.StrokeHitTester
import com.example.data.WallRepository
import com.example.data.WallSectorMath
import com.example.data.WallStrokeCacheStore
import com.example.data.WallStrokeMerger
import com.example.ui.canvas.CameraBoundPresenceOverlay
import com.example.ui.canvas.FreshInkPulse
import com.example.ui.canvas.GalleryStrollHelper
import com.example.ui.canvas.InfiniteWallCanvas
import com.example.ui.canvas.ActiveDraftingGuideControlBar
import com.example.ui.canvas.ActiveStencilControlBar
import com.example.ui.canvas.ConfirmDeleteSelectedStrokesDialog
import com.example.ui.canvas.PresenceNib
import com.example.ui.canvas.PresenceNibBatcher
import com.example.ui.canvas.PigmentCraftDrawer
import com.example.ui.canvas.PostcardExporter
import com.example.ui.canvas.SelectedAreaInspectorCard
import com.example.ui.canvas.SelectedWallArea
import com.example.ui.canvas.SvgStrokeExporter
import com.example.ui.canvas.ToolTextureSwatch
import com.example.ui.canvas.WallGridStyle
import com.example.ui.canvas.WallMinimap
import com.example.ui.components.FrostedSurfaceStyle
import com.example.ui.components.HudZone
import com.example.ui.components.LocalFrostedOverlaysEnabled
import com.example.ui.components.PubWallTooltip
import com.example.ui.components.ServerQuotaBanner
import com.example.ui.components.animateZoneAlpha
import com.example.ui.components.hudZoneTracking
import com.example.ui.components.rememberHudFlowFadeController
import com.example.ui.sheets.AdminDashboardSheet
import com.example.ui.sheets.ArtistStudioSheet
import com.example.ui.sheets.CommunityGuidelinesDialog
import com.example.ui.sheets.ConfirmBlockArtistDialog
import com.example.ui.sheets.ConfirmModDeleteStrokeDialog
import com.example.ui.sheets.DeleteAccountConfirmDialog
import com.example.ui.sheets.KeyboardShortcutsSheet
import com.example.ui.sheets.PostcardStudioSheet
import com.example.ui.sheets.PrivacyPolicySheet
import com.example.ui.sheets.PrivateStudiosSheet
import com.example.ui.sheets.ReportArtworkDialog
import com.example.ui.sheets.WallArchiveSheet
import com.example.ui.sheets.WallAtlasSheet
import com.example.ui.sheets.WallSafetySheet
import com.example.ui.sheets.toolIcon
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CharcoalPanelElevated
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import com.example.viewmodel.InteractionMode
import com.example.viewmodel.WallFeedState
import com.example.viewmodel.WallUiState
import com.example.viewmodel.WallViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun WallScreen(
    currentUserId: String,
    initialDisplayName: String,
    sharedCredentialManager: CredentialManager? = null,
    initialWallGazerMode: Boolean = false,
    performanceSettings: PerformanceSettings = PerformanceSettings.Full,
    onUpdatePerformanceSettings: (PerformanceSettings) -> Unit = {},
    deepLinkSpot: DeepLinkSpot? = null,
    onConsumeDeepLinkSpot: (DeepLinkSpot) -> Unit = {},
    incomingStudioInviteCode: String? = null,
    onConsumeStudioInviteCode: () -> Unit = {},
    pendingTrialStrokes: List<PendingTrialStroke> = emptyList(),
    onTrialStrokesConsumed: (publishedLocalIds: List<String>) -> Unit = {},
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = sharedCredentialManager ?: remember(context) { CredentialManager.create(context) }

    val viewModel: WallViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                WallViewModel(
                    repository = WallRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName,
                    initialPerformanceSettings = performanceSettings,
                    strokeCacheStore = WallStrokeCacheStore(app),
                    privateStudioRepository = PrivateStudioRepository(db, Firebase.auth),
                    localStore = com.example.data.LocalDeviceWallStore(app)
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val feedState by viewModel.wallFeedState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val soundEngine = remember { StudioSoundEngine() }

    LaunchedEffect(performanceSettings) {
        viewModel.updatePerformanceSettings(performanceSettings)
    }

    LaunchedEffect(
        uiState.performanceSettings.studioSoundEnabled,
        uiState.performanceSettings.studioSoundVolume
    ) {
        soundEngine.setVolume(uiState.performanceSettings.studioSoundVolume)
        soundEngine.setEnabled(uiState.performanceSettings.studioSoundEnabled)
    }

    val hudFade = rememberHudFlowFadeController(animationsEnabled = uiState.performanceSettings.animationsEnabled)

    DisposableEffect(lifecycleOwner, soundEngine, viewModel, hudFade) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppInForeground(true)
                Lifecycle.Event.ON_PAUSE -> {
                    soundEngine.endStroke()
                    hudFade.wakeNow()
                }
                Lifecycle.Event.ON_STOP -> {
                    soundEngine.endStroke()
                    hudFade.wakeNow()
                    viewModel.setAppInForeground(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            soundEngine.release()
        }
    }

    LaunchedEffect(deepLinkSpot) {
        val spot = deepLinkSpot ?: return@LaunchedEffect
        viewModel.applyDeepLinkSpot(spot.x, spot.y, spot.zoom)
        onConsumeDeepLinkSpot(spot)
    }

    LaunchedEffect(initialWallGazerMode) {
        if (initialWallGazerMode) {
            viewModel.setWallGazerMode(true)
        }
    }

    LaunchedEffect(uiState.profileLoaded, uiState.profile.guidelinesAccepted, pendingTrialStrokes) {
        if (uiState.profileLoaded && uiState.profile.guidelinesAccepted && pendingTrialStrokes.isNotEmpty()) {
            viewModel.publishPendingTrialStrokes(pendingTrialStrokes, onTrialStrokesConsumed)
        }
    }

    BackHandler(enabled = uiState.wallGazerMode) {
        viewModel.setWallGazerMode(false)
    }

    var showStudioSheet by remember { mutableStateOf(false) }
    var showPrivateStudiosSheet by remember { mutableStateOf(false) }
    var prefillInviteCode by remember { mutableStateOf("") }
    LaunchedEffect(incomingStudioInviteCode, uiState.profile.guidelinesAccepted) {
        val code = incomingStudioInviteCode?.trim()
        if (!code.isNullOrBlank() && uiState.profile.guidelinesAccepted) {
            prefillInviteCode = code
            onConsumeStudioInviteCode()
            viewModel.joinStudioByInviteCode(
                rawCode = code,
                onError = {
                    showPrivateStudiosSheet = true
                },
                onJoined = { joined ->
                    prefillInviteCode = ""
                    showPrivateStudiosSheet = false
                    viewModel.showNotice("Stepped into Private Studio \"${joined.name}\"!")
                }
            )
        }
    }
    var showAtlasSheet by remember { mutableStateOf(false) }
    var showPostcardSheet by remember { mutableStateOf(false) }
    var showArchiveSheet by remember { mutableStateOf(false) }
    var showSafetySheet by remember { mutableStateOf(false) }
    var showAdminSheet by remember { mutableStateOf(false) }
    LaunchedEffect(showAdminSheet) {
        viewModel.setAdminConsoleOpen(showAdminSheet)
    }
    var showGuidelinesViewer by remember { mutableStateOf(false) }
    var showPrivacyPolicySheet by remember { mutableStateOf(false) }
    var showShortcutsSheet by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showPigmentDrawer by remember { mutableStateOf(false) }
    var showMinimap by remember { mutableStateOf(false) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var inspectedArtist by remember { mutableStateOf<ArtistWallEntry?>(null) }
    var inspectedStroke by remember { mutableStateOf<WallStroke?>(null) }
    var inspectedStrokeTool by remember { mutableStateOf<DrawingTool?>(null) }
    var inspectedIsSelf by remember { mutableStateOf(false) }
    LaunchedEffect(showStudioSheet) {
        if (showStudioSheet) {
            viewModel.ensureArtistAdmiresLoaded()
        }
    }
    LaunchedEffect(inspectedStroke?.id, uiState.activePrivateStudio) {
        val stroke = inspectedStroke
        if (stroke != null && uiState.activePrivateStudio == null) {
            viewModel.ensureStrokeAdmireLoaded(stroke)
        }
    }
    var selectedArea by remember { mutableStateOf<SelectedWallArea?>(null) }
    var pendingDeleteArea by remember { mutableStateOf<Pair<List<WallStroke>, String>?>(null) }
    var directReportTarget by remember { mutableStateOf<ArtistWallEntry?>(null) }
    var directBlockTarget by remember { mutableStateOf<ArtistWallEntry?>(null) }
    var directModDeleteStroke by remember { mutableStateOf<WallStroke?>(null) }
    val tipStore = remember(context) { LocalDeviceWallStore(context) }
    var showNavTip by remember(tipStore) { mutableStateOf(!tipStore.isNavTipDismissed()) }
    var stylusDetected by remember { mutableStateOf(false) }
    val recentMarksSpaceKey = uiState.activePrivateStudio?.id?.let { "studio:$it" } ?: "public"
    var recentMarks by remember(tipStore, recentMarksSpaceKey) {
        mutableStateOf<List<com.example.data.RecentMarkSpot>>(emptyList())
    }
    LaunchedEffect(tipStore, recentMarksSpaceKey) {
        withFrameNanos { }
        recentMarks = withContext(Dispatchers.IO) {
            tipStore.loadRecentMarks(recentMarksSpaceKey)
        }
    }
    var isStrolling by remember { mutableStateOf(false) }
    val strollVisitedSectors = remember(recentMarksSpaceKey) { mutableListOf<String>() }
    var lastStrollStopKey by remember(recentMarksSpaceKey) { mutableStateOf<String?>(null) }
    var hideGazerHud by remember { mutableStateOf(false) }
    var isStrollHudAutoHidden by remember { mutableStateOf(false) }
    var strollActivityTick by remember { mutableStateOf(0) }
    var showGazerHudHint by remember { mutableStateOf(false) }
    var lastHiddenGazerTapMs by remember { mutableStateOf(0L) }
    var lastHiddenGazerTapX by remember { mutableStateOf(0f) }
    var lastHiddenGazerTapY by remember { mutableStateOf(0f) }
    var gridStyle by remember(tipStore) {
        mutableStateOf(WallGridStyle.fromId(tipStore.loadGridStyleId()))
    }
    var gridNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(gridNotice) {
        if (gridNotice != null) {
            delay(1800L)
            gridNotice = null
        }
    }

    val strokes = when (val state = feedState) {
        is WallFeedState.Ready -> state.strokes
        else -> emptyList()
    }
    val spatialIndexRef = remember { arrayOfNulls<SpatialStrokeIndex>(1) }
    val spatialIndex = remember(strokes) {
        SpatialStrokeIndex.updateFrom(spatialIndexRef[0], strokes).also {
            spatialIndexRef[0] = it
        }
    }

    val animationsOn = uiState.performanceSettings.animationsEnabled
    val liveWallOn = uiState.performanceSettings.liveWallStream
    val floatingNibsOn = uiState.performanceSettings.floatingNibsEnabled

    // Live minimap ripples & zero-cost floating nib presence for new strokes arriving from other artists
    var hasInitializedStrokeIds by remember { mutableStateOf(false) }
    var knownStrokeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var freshInkPulses by remember { mutableStateOf<List<FreshInkPulse>>(emptyList()) }
    var presenceNibs by remember { mutableStateOf<List<PresenceNib>>(emptyList()) }

    LaunchedEffect(uiState.activeSpace) {
        hasInitializedStrokeIds = false
        knownStrokeIds = emptySet()
        freshInkPulses = emptyList()
        presenceNibs = emptyList()
    }

    LaunchedEffect(animationsOn, liveWallOn, floatingNibsOn) {
        if (!animationsOn || !liveWallOn) {
            freshInkPulses = emptyList()
            presenceNibs = emptyList()
        } else if (!floatingNibsOn) {
            presenceNibs = emptyList()
        }
    }

    LaunchedEffect(feedState, animationsOn, liveWallOn, floatingNibsOn) {
        if (feedState !is WallFeedState.Ready) return@LaunchedEffect
        val currentIds = strokes.map { it.id }.toSet()
        if (!hasInitializedStrokeIds || !animationsOn || !liveWallOn) {
            knownStrokeIds = currentIds
            hasInitializedStrokeIds = true
            return@LaunchedEffect
        }
        val now = System.currentTimeMillis()
        val newlyArrived = strokes.filter {
            it.id !in knownStrokeIds &&
                it.userId != currentUserId &&
                WallStrokeMerger.isFreshLiveStroke(it, now)
        }
        knownStrokeIds = currentIds
        if (newlyArrived.isNotEmpty()) {
            val added = newlyArrived.map { s ->
                FreshInkPulse(
                    id = s.id,
                    worldX = ((s.minX + s.maxX) * 0.5).toFloat(),
                    worldY = ((s.minY + s.maxY) * 0.5).toFloat(),
                    authorName = s.authorName.ifBlank { "Artist" },
                    createdAtMs = now
                )
            }
            freshInkPulses = (freshInkPulses.filter { now - it.createdAtMs < 12_000L } + added).takeLast(12)
            if (floatingNibsOn) {
                presenceNibs = PresenceNibBatcher.ingest(presenceNibs, newlyArrived, now)
            }
        }
    }

    // Clear inspector if the inspected artist gets blocked
    LaunchedEffect(uiState.profile.blockedUserIds, inspectedArtist) {
        val currentInspected = inspectedArtist
        if (currentInspected != null && currentInspected.userId in uiState.profile.blockedUserIds) {
            inspectedArtist = null
            inspectedStroke = null
        }
    }

    val topHudAlpha by hudFade.animateZoneAlpha(HudZone.TOP, animationsOn)
    val minimapHudAlpha by hudFade.animateZoneAlpha(HudZone.MINIMAP, animationsOn)
    val rightHudAlpha by hudFade.animateZoneAlpha(HudZone.RIGHT, animationsOn)
    val bottomHudAlpha by hudFade.animateZoneAlpha(HudZone.BOTTOM, animationsOn)

    LaunchedEffect(showMinimap) {
        if (!showMinimap) {
            hudFade.clearZoneBounds(HudZone.MINIMAP)
        }
    }

    val hasDraftPoints by viewModel.hasDraftPointsState

    val highlightedStrokeIds = remember(selectedArea, inspectedStroke?.id, strokes.size) {
        selectedArea?.strokeIds
            ?: inspectedStroke?.let { StrokeHitTester.findContiguousStrokeIds(it, strokes) }
            ?: emptySet()
    }
    var spaceReturnMode by remember { mutableStateOf<InteractionMode?>(null) }
    val anyOverlayOpen = showStudioSheet || showPrivateStudiosSheet || showAtlasSheet || showSafetySheet || showArchiveSheet ||
        showAdminSheet || showGuidelinesViewer || showPrivacyPolicySheet || showShortcutsSheet ||
        showDeleteAccountDialog || directReportTarget != null || directBlockTarget != null ||
        pendingDeleteArea != null || !uiState.profile.guidelinesAccepted

    BackHandler(enabled = uiState.wallGazerMode && (hideGazerHud || isStrollHudAutoHidden)) {
        hideGazerHud = false
        isStrollHudAutoHidden = false
        strollActivityTick += 1
    }

    LaunchedEffect(anyOverlayOpen, uiState.wallGazerMode) {
        if (anyOverlayOpen || uiState.wallGazerMode) {
            hudFade.wakeNow()
        }
        if (anyOverlayOpen || !uiState.wallGazerMode) {
            isStrolling = false
            hideGazerHud = false
            isStrollHudAutoHidden = false
            showGazerHudHint = false
        }
    }

    LaunchedEffect(isStrolling, uiState.wallGazerMode, anyOverlayOpen, strollActivityTick) {
        isStrollHudAutoHidden = false
        if (isStrolling && uiState.wallGazerMode && !anyOverlayOpen) {
            delay(4500L)
            isStrollHudAutoHidden = true
        }
    }

    LaunchedEffect(hideGazerHud, uiState.wallGazerMode) {
        if (uiState.wallGazerMode && hideGazerHud) {
            inspectedArtist = null
            inspectedStroke = null
            inspectedStrokeTool = null
            inspectedIsSelf = false
            selectedArea = null
            showGazerHudHint = true
            delay(2800L)
            showGazerHudHint = false
        } else {
            showGazerHudHint = false
        }
    }

    LaunchedEffect(isStrolling) {
        viewModel.setAmbientStrollActive(isStrolling)
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val strollLifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isStrolling = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(strollLifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(strollLifecycleObserver)
            viewModel.setAmbientStrollActive(false)
        }
    }

    val latestStrokesForStroll by rememberUpdatedState(strokes)
    LaunchedEffect(isStrolling, uiState.wallGazerMode, recentMarksSpaceKey) {
        if (!isStrolling || !uiState.wallGazerMode) return@LaunchedEffect
        while (isStrolling && uiState.wallGazerMode) {
            val cam = viewModel.cameraState.value
            val vpWidthPx = viewportSize.width.takeIf { it > 0 }?.toFloat() ?: 1080f
            val viewportWorldWidth = vpWidthPx / cam.zoom.coerceAtLeast(0.15f)
            val stop = GalleryStrollHelper.pickNextStop(
                strokes = latestStrokesForStroll,
                currentX = cam.centerX,
                currentY = cam.centerY,
                visitedSectorQueue = strollVisitedSectors,
                viewportWorldWidth = viewportWorldWidth,
                lastStopKey = lastStrollStopKey
            )
            if (stop == null) {
                isStrolling = false
                break
            }
            lastStrollStopKey = stop.key
            viewModel.jumpToWorldPoint(
                worldX = stop.worldX,
                worldY = stop.worldY,
                targetZoom = stop.zoom,
                animate = true,
                durationMs = 2200L,
                persistViewport = false
            )
            val stallMonitor = GalleryStrollHelper.GlideStallMonitor(stop.worldX, stop.worldY, stop.zoom)
            val glideStartMs = System.currentTimeMillis()
            var stalled = false
            while (isStrolling && uiState.wallGazerMode) {
                val elapsed = System.currentTimeMillis() - glideStartMs
                if (elapsed >= 2450L) break
                delay(150L)
                val cur = viewModel.cameraState.value
                if (stallMonitor.checkStalled(cur.centerX, cur.centerY, cur.zoom, elapsed + 150L)) {
                    stalled = true
                    viewModel.cancelCameraGlide()
                    break
                }
            }
            if (!stalled && isStrolling && uiState.wallGazerMode) {
                delay(5200L)
            }
        }
    }

    val rootFocusRequester = remember { FocusRequester() }
    LaunchedEffect(anyOverlayOpen) {
        if (!anyOverlayOpen) {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    val latestStrollHudWatchActive by rememberUpdatedState(isStrolling && uiState.wallGazerMode && !anyOverlayOpen)
    val latestStrollHudAutoHidden by rememberUpdatedState(isStrollHudAutoHidden)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var lastBumpMs = 0L
                var lastMovePos = androidx.compose.ui.geometry.Offset.Unspecified
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (!latestStrollHudWatchActive) continue
                        val activityDetected = when (event.type) {
                            PointerEventType.Press,
                            PointerEventType.Enter,
                            PointerEventType.Scroll -> true
                            PointerEventType.Move -> {
                                val pos = event.changes.firstOrNull()?.position
                                if (pos == null) {
                                    false
                                } else if (lastMovePos == androidx.compose.ui.geometry.Offset.Unspecified) {
                                    lastMovePos = pos
                                    true
                                } else {
                                    val moved = (pos - lastMovePos).getDistance() >= 1.5f
                                    if (moved) lastMovePos = pos
                                    moved
                                }
                            }
                            else -> false
                        }
                        if (activityDetected) {
                            val nowMs = System.currentTimeMillis()
                            if (latestStrollHudAutoHidden || nowMs - lastBumpMs >= 150L) {
                                lastBumpMs = nowMs
                                strollActivityTick += 1
                            }
                        }
                    }
                }
            }
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (anyOverlayOpen) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown &&
                    latestStrollHudWatchActive &&
                    event.key != Key.Escape &&
                    event.key != Key.H
                ) {
                    strollActivityTick += 1
                }
                when (event.key) {
                    Key.Escape -> if (event.type == KeyEventType.KeyDown) {
                        when {
                            uiState.wallGazerMode && (hideGazerHud || isStrollHudAutoHidden) -> {
                                hideGazerHud = false
                                isStrollHudAutoHidden = false
                                strollActivityTick += 1
                                true
                            }
                            showPigmentDrawer -> {
                                showPigmentDrawer = false
                                true
                            }
                            inspectedArtist != null || inspectedStroke != null || selectedArea != null -> {
                                inspectedArtist = null
                                inspectedStroke = null
                                inspectedStrokeTool = null
                                inspectedIsSelf = false
                                selectedArea = null
                                true
                            }
                            else -> false
                        }
                    } else false
                    Key.Spacebar -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (!uiState.wallGazerMode && viewModel.draftPointsState.isEmpty() && spaceReturnMode == null && uiState.interactionMode != InteractionMode.PAN) {
                                spaceReturnMode = uiState.interactionMode
                                viewModel.selectMode(InteractionMode.PAN)
                            }
                            true
                        } else if (event.type == KeyEventType.KeyUp) {
                            spaceReturnMode?.let { prev ->
                                spaceReturnMode = null
                                if (!uiState.wallGazerMode) viewModel.selectMode(prev)
                            }
                            true
                        } else false
                    }
                    Key.B -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        if (uiState.wallGazerMode) {
                            viewModel.setWallGazerMode(false)
                            viewModel.selectMode(InteractionMode.DRAW)
                            showPigmentDrawer = true
                        } else {
                            showPigmentDrawer = !showPigmentDrawer
                        }
                        true
                    } else false
                    Key.D -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        if (uiState.wallGazerMode) viewModel.setWallGazerMode(false)
                        viewModel.selectMode(InteractionMode.DRAW)
                        true
                    } else false
                    Key.H -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        if (uiState.wallGazerMode) {
                            if (isStrollHudAutoHidden && !hideGazerHud) {
                                isStrollHudAutoHidden = false
                                strollActivityTick += 1
                            } else {
                                hideGazerHud = !hideGazerHud
                            }
                        } else {
                            viewModel.selectMode(InteractionMode.PAN)
                        }
                        true
                    } else false
                    Key.S, Key.V -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        if (uiState.wallGazerMode) viewModel.setWallGazerMode(false)
                        viewModel.selectMode(InteractionMode.SELECT)
                        true
                    } else false
                    Key.Z -> if (event.type == KeyEventType.KeyDown) {
                        if ((event.isCtrlPressed || event.isMetaPressed) && event.isShiftPressed && !event.isAltPressed) {
                            if (!uiState.wallGazerMode && uiState.canRedo) viewModel.redoLastStroke()
                        } else if ((event.isCtrlPressed || event.isMetaPressed) && !event.isShiftPressed && !event.isAltPressed) {
                            if (!uiState.wallGazerMode && uiState.canUndo) viewModel.undoLastStroke()
                        } else if (!event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                            val next = if (uiState.interactionMode == InteractionMode.ZOOM_REGION) {
                                if (uiState.wallGazerMode) InteractionMode.PAN else InteractionMode.DRAW
                            } else {
                                InteractionMode.ZOOM_REGION
                            }
                            viewModel.selectMode(next)
                        }
                        true
                    } else false
                    Key.Y -> if (event.type == KeyEventType.KeyDown && (event.isCtrlPressed || event.isMetaPressed) && !event.isAltPressed) {
                        if (!uiState.wallGazerMode && uiState.canRedo) viewModel.redoLastStroke()
                        true
                    } else false
                    Key.G -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        showPigmentDrawer = false
                        viewModel.toggleWallGazerMode()
                        true
                    } else false
                    Key.Slash -> if (event.type == KeyEventType.KeyDown && event.isShiftPressed && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        showPigmentDrawer = false
                        showShortcutsSheet = true
                        true
                    } else false
                    else -> false
                }
            }
    ) {
        val isWideScreen = maxWidth >= 680.dp

        // Full-bleed infinite shared drawing canvas (camera & draft state isolated from WallScreen)
        CameraBoundWallCanvas(
            cameraState = viewModel.cameraState,
            strokes = strokes,
            draftPoints = if (uiState.wallGazerMode) emptyList() else viewModel.draftPointsState,
            draftSeed = uiState.activeDraftSeed,
            selectedTool = uiState.selectedTool,
            selectedColorArgb = uiState.selectedColorArgb,
            strokeWidth = uiState.strokeWidth,
            strokeOpacity = uiState.strokeOpacity,
            strokeBlendMode = uiState.selectedBlendMode,
            spatialIndex = spatialIndex,
            interactionMode = if (uiState.wallGazerMode && uiState.interactionMode == InteractionMode.DRAW) {
                InteractionMode.PAN
            } else {
                uiState.interactionMode
            },
            highlightedStrokeIds = highlightedStrokeIds,
            selectedAreaWorldBounds = selectedArea?.worldBoundsArray,
            allowInspectInPan = uiState.wallGazerMode,
            richSurfaceGrain = uiState.performanceSettings.richSurfaceGrain,
            frostedOverlays = uiState.performanceSettings.frostedOverlays,
            gridStyle = gridStyle,
            surfaceTone = uiState.activeSurfaceTone,
            activeStencil = if (uiState.wallGazerMode) null else uiState.activeStencil,
            onUpdateStencil = { viewModel.updateActiveStencil(it) },
            activeGuide = if (uiState.wallGazerMode) null else uiState.activeGuide,
            onUpdateGuide = { viewModel.updateActiveGuide(it) },
            onInspectTap = { worldPoint ->
                if (uiState.wallGazerMode && hideGazerHud) {
                    val nowMs = System.currentTimeMillis()
                    val zoom = viewModel.cameraState.value.zoom.coerceAtLeast(0.15f)
                    val dxPx = (worldPoint.x - lastHiddenGazerTapX) * zoom
                    val dyPx = (worldPoint.y - lastHiddenGazerTapY) * zoom
                    if (nowMs - lastHiddenGazerTapMs <= 360L &&
                        hypot(dxPx.toDouble(), dyPx.toDouble()) <= 56.0
                    ) {
                        hideGazerHud = false
                        lastHiddenGazerTapMs = 0L
                    } else {
                        lastHiddenGazerTapMs = nowMs
                        lastHiddenGazerTapX = worldPoint.x
                        lastHiddenGazerTapY = worldPoint.y
                    }
                    return@CameraBoundWallCanvas
                }
                selectedArea = null
                val hit = StrokeHitTester.findNearestStroke(
                    strokes = strokes,
                    worldPoint = worldPoint,
                    toleranceWorld = (26f / viewModel.cameraState.value.zoom).coerceIn(6f, 90f),
                    spatialIndex = spatialIndex
                )
                if (hit == null) {
                    inspectedArtist = null
                    inspectedStroke = null
                    inspectedStrokeTool = null
                    inspectedIsSelf = false
                } else {
                    val artistStrokes = strokes.filter { it.userId == hit.userId }
                    val formattedName = WallRepository.sanitizeArtistName(hit.authorName)
                    val cx = ((hit.minX + hit.maxX) * 0.5).toFloat()
                    val cy = ((hit.minY + hit.maxY) * 0.5).toFloat()
                    inspectedIsSelf = hit.userId == currentUserId
                    inspectedStroke = hit
                    inspectedStrokeTool = hit.tool
                    inspectedArtist = ArtistWallEntry(
                        userId = hit.userId,
                        authorName = formattedName,
                        latestStrokeId = hit.id,
                        latestChunkId = hit.chunkId,
                        strokeCount = artistStrokes.size,
                        isInCurrentSector = true,
                        previewStrokes = artistStrokes.takeLast(80),
                        focusCenterX = cx,
                        focusCenterY = cy
                    )
                }
            },
            onSelectWorldRect = { minX, minY, maxX, maxY ->
                val hits = StrokeHitTester.findStrokesInRect(
                    strokes = strokes,
                    minX = minX,
                    minY = minY,
                    maxX = maxX,
                    maxY = maxY,
                    spatialIndex = spatialIndex
                )
                if (hits.isEmpty()) {
                    selectedArea = null
                    inspectedArtist = null
                    inspectedStroke = null
                    inspectedStrokeTool = null
                    inspectedIsSelf = false
                    gridNotice = "No drawings in selected area."
                } else {
                    val area = SelectedWallArea(minX, minY, maxX, maxY, hits)
                    selectedArea = area
                    if (area.artistGroups.size == 1) {
                        val only = area.artistGroups.first()
                        val latest = only.strokes.last()
                        inspectedIsSelf = only.userId == currentUserId
                        inspectedStroke = latest
                        inspectedStrokeTool = latest.tool
                        inspectedArtist = ArtistWallEntry(
                            userId = only.userId,
                            authorName = only.authorName,
                            latestStrokeId = latest.id,
                            latestChunkId = latest.chunkId,
                            strokeCount = only.strokes.size,
                            isInCurrentSector = true,
                            previewStrokes = only.strokes.takeLast(80),
                            focusCenterX = (minX + maxX) * 0.5f,
                            focusCenterY = (minY + maxY) * 0.5f
                        )
                    } else {
                        inspectedArtist = null
                        inspectedStroke = null
                        inspectedStrokeTool = null
                        inspectedIsSelf = false
                    }
                }
            },
            onViewportSizeChanged = {
                viewportSize = it
                viewModel.updateViewportSize(it.width.toFloat(), it.height.toFloat())
            },
            onBeginStroke = {
                inspectedArtist = null
                inspectedStroke = null
                selectedArea = null
                viewModel.beginStroke(it)
            },
            onExtendStroke = { viewModel.extendStroke(it) },
            onFinishStroke = {
                hudFade.onStrokeEnd(cancelled = false)
                val draftSnapshot = viewModel.draftPointsState
                if (!uiState.wallGazerMode && !uiState.isCurrentSpaceReadOnly && draftSnapshot.size >= 2) {
                    var sumX = 0f
                    var sumY = 0f
                    for (p in draftSnapshot) {
                        sumX += p.x
                        sumY += p.y
                    }
                    val inv = 1f / draftSnapshot.size.toFloat()
                    recentMarks = tipStore.recordRecentMark(
                        spaceKey = recentMarksSpaceKey,
                        x = sumX * inv,
                        y = sumY * inv,
                        zoom = viewModel.cameraState.value.zoom,
                        toolId = uiState.selectedTool.id
                    )
                }
                viewModel.finishStroke()
            },
            onCancelDraft = {
                hudFade.onStrokeEnd(cancelled = true)
                viewModel.cancelDraftStroke()
            },
            onStrokeSoundBegin = { sx, sy, vw ->
                if (!uiState.wallGazerMode && !uiState.isQuotaExhausted && viewModel.draftPointsState.isNotEmpty()) {
                    hudFade.onStrokeBegin(sx, sy)
                    soundEngine.beginStroke(uiState.selectedTool, sx, sy, vw)
                    if (uiState.selectedTool == DrawingTool.STONE_SCRATCH) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            },
            onStrokeSoundMove = { sx, sy, vw ->
                if (!uiState.wallGazerMode && !uiState.isQuotaExhausted && viewModel.draftPointsState.isNotEmpty()) {
                    hudFade.onStrokeMove(sx, sy)
                    soundEngine.updateStroke(uiState.selectedTool, sx, sy, vw)
                }
            },
            onStrokeSoundEnd = { soundEngine.endStroke() },
            onPanDelta = { dx, dy -> viewModel.panCameraByScreenDelta(dx, dy) },
            onPanFling = { vx, vy -> viewModel.flingCamera(vx, vy) },
            onCancelCameraMotion = {
                if (isStrolling) isStrolling = false
                viewModel.cancelCameraGlide()
            },
            onZoomGesture = { factor, fx, fy -> viewModel.zoomCameraAroundPoint(factor, fx, fy) },
            onZoomToWorldRect = { minX, minY, maxX, maxY, vw, vh ->
                viewModel.zoomToWorldRect(minX, minY, maxX, maxY, vw, vh)
            },
            onStylusDetected = { stylusDetected = true },
            onAdjustBrushSize = { viewModel.setStrokeWidth(it) },
            onAdjustBrushOpacity = { viewModel.setStrokeOpacity(it) }
        )

        val isManualGazerHudHidden = uiState.wallGazerMode && hideGazerHud
        val isGazerHudHidden = isManualGazerHudHidden || (uiState.wallGazerMode && isStrolling && isStrollHudAutoHidden)

        // Zero-cost stroke-driven floating nibs & off-screen directional hints
        AnimatedVisibility(
            visible = !isGazerHudHidden,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                CameraBoundPresenceOverlay(
                    cameraState = viewModel.cameraState,
                    nibs = if (animationsOn && liveWallOn && floatingNibsOn) presenceNibs else emptyList(),
                    onNibsExpired = { presenceNibs = emptyList() },
                    onJumpToWorld = { wx, wy ->
                        viewModel.jumpToWorldPoint(wx, wy, maxOf(viewModel.cameraState.value.zoom, 1.05f))
                    }
                )

                // Subtle first-stroke onboarding whisper when wall is empty
                if (feedState is WallFeedState.Ready && strokes.isEmpty() && !hasDraftPoints) {
                    val activeStudio = uiState.activePrivateStudio
                    Surface(
                        color = LimestonePaperLight.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, LimestoneBorder),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 32.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = activeStudio?.name ?: "Blank Limestone Wall",
                                style = MaterialTheme.typography.titleLarge,
                                color = EspressoInk
                            )
                            Text(
                                text = if (activeStudio != null) {
                                    "A little space of your own. All mediums, pigments, and stencils are unlocked with unlimited ink."
                                } else {
                                    "Sketch directly with touch or mouse. Pinch or switch to Pan to explore infinitely."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Top Floating Studio HUD
        AnimatedVisibility(
            visible = !isGazerHudHidden,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .hudZoneTracking(hudFade, HudZone.TOP)
                    .graphicsLayer { alpha = topHudAlpha },
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            ServerQuotaBanner(
                visible = uiState.showServerQuotaBanner,
                onDismiss = { viewModel.dismissServerQuotaBanner() }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 900.dp)
            ) {
                // Top-Center Navigation: Space Switcher + Manual Refresh (when paused) + Live Atlas + Studio Pill
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val activeStudio = uiState.activePrivateStudio
                    val tone = uiState.activeSurfaceTone
                    val frostedHud = LocalFrostedOverlaysEnabled.current
                    Surface(
                        color = if (activeStudio != null) {
                            FrostedSurfaceStyle.darkContainer(frostedHud)
                        } else {
                            FrostedSurfaceStyle.lightContainer(frostedHud)
                        },
                        shape = RoundedCornerShape(50),
                        border = if (activeStudio != null) {
                            BorderStroke(1.dp, OchreGold.copy(alpha = 0.8f))
                        } else {
                            FrostedSurfaceStyle.lightBorder(frostedHud)
                        },
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button) { showPrivateStudiosSheet = true }
                            .minimumInteractiveComponentSize()
                            .semantics {
                                contentDescription = if (activeStudio != null) {
                                    "Switch wall space, currently in private studio ${activeStudio.name}"
                                } else {
                                    "Switch wall space, currently on Public Wall"
                                }
                            }
                            .testTag("space_switcher_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (activeStudio != null) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(Color(tone.backgroundArgb))
                                        .border(1.dp, OchreGold, CircleShape)
                                )
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = stringResource(R.string.space_switcher_desc),
                                    tint = OchreGold,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = PubWallIcons.Easel,
                                    contentDescription = stringResource(R.string.space_switcher_desc),
                                    tint = TerracottaPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = activeStudio?.name ?: stringResource(R.string.space_public_wall),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (activeStudio != null) LimestonePaperLight else EspressoInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = if (isWideScreen) 180.dp else 112.dp)
                            )
                        }
                    }

                    if (!liveWallOn) {
                        PubWallTooltip(text = stringResource(R.string.action_manual_refresh_wall)) {
                            Surface(
                                color = FrostedSurfaceStyle.lightContainer(frostedHud),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.7f)),
                                shadowElevation = 4.dp
                            ) {
                                IconButton(
                                    onClick = { viewModel.manualRefreshWall() },
                                    enabled = !uiState.isRefreshingWall,
                                    modifier = Modifier.testTag("manual_refresh_wall_button")
                                ) {
                                    if (uiState.isRefreshingWall) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = TerracottaPrimary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = PubWallIcons.Sync,
                                            contentDescription = stringResource(R.string.action_manual_refresh_wall),
                                            tint = EspressoInk,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PubWallTooltip(text = stringResource(R.string.action_open_compass)) {
                        Surface(
                            color = FrostedSurfaceStyle.lightContainer(frostedHud),
                            shape = RoundedCornerShape(50),
                            border = FrostedSurfaceStyle.lightBorder(frostedHud),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { showAtlasSheet = true }
                                .minimumInteractiveComponentSize()
                                .testTag("wall_atlas_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                !liveWallOn -> OchreGold
                                                feedState is WallFeedState.Error -> MaterialTheme.colorScheme.error
                                                feedState is WallFeedState.Loading -> OchreGold
                                                else -> SageSync
                                            }
                                        )
                                )
                                Icon(
                                    imageVector = PubWallIcons.Explore,
                                    contentDescription = stringResource(R.string.action_open_compass),
                                    tint = EspressoInk,
                                    modifier = Modifier.size(16.dp)
                                )
                                LiveSectorZoomText(cameraState = viewModel.cameraState)
                            }
                        }
                    }

                    // Artist Studio + Hourly Quota Pill (Walls · Atlas · Studio at top)
                    val openStudioDesc = stringResource(R.string.action_open_studio)
                    PubWallTooltip(text = openStudioDesc) {
                        Surface(
                            color = if (uiState.isQuotaExhausted) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                FrostedSurfaceStyle.darkContainer(frostedHud)
                            },
                            shape = RoundedCornerShape(50),
                            border = if (uiState.isQuotaExhausted) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                            } else {
                                FrostedSurfaceStyle.darkBorder(frostedHud)
                            },
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Button) {
                                    isStrolling = false
                                    showStudioSheet = true
                                }
                                .minimumInteractiveComponentSize()
                                .semantics(mergeDescendants = true) {
                                    contentDescription = openStudioDesc
                                }
                                .testTag("quota_status_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (uiState.isSyncingStroke || uiState.isRedoing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = OchreGold
                                    )
                                } else {
                                    Icon(
                                        imageVector = PubWallIcons.Easel,
                                        contentDescription = null,
                                        tint = if (uiState.isQuotaExhausted) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            OchreGold
                                        },
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                if (isWideScreen) {
                                    Text(
                                        text = stringResource(R.string.studio_pill_prefix),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = if (uiState.isQuotaExhausted) {
                                            MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.78f)
                                        } else {
                                            LimestonePaperLight.copy(alpha = 0.78f)
                                        },
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = when {
                                        uiState.isInPrivateStudio && uiState.isCurrentSpaceReadOnly -> "Read-Only"
                                        uiState.isInPrivateStudio -> stringResource(R.string.private_studios_unlimited_ink)
                                        else -> "${uiState.strokesRemainingThisHour}/${uiState.maxStrokesPerHour}"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (uiState.isQuotaExhausted) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else if (uiState.isInPrivateStudio) {
                                        OchreGold
                                    } else {
                                        LimestonePaperLight
                                    },
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = PubWallIcons.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = if (uiState.isQuotaExhausted) {
                                        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.78f)
                                    } else {
                                        LimestonePaperLight.copy(alpha = 0.74f)
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    if (uiState.staffRole.canModerate) {
                        val adminTooltip = if (uiState.adminReports.isNotEmpty()) {
                            "${stringResource(R.string.admin_console_action)} (${uiState.adminReports.size})"
                        } else {
                            stringResource(R.string.admin_console_action)
                        }
                        PubWallTooltip(text = adminTooltip) {
                            Box(contentAlignment = Alignment.Center) {
                                Surface(
                                    color = CharcoalPanel.copy(alpha = 0.94f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.55f)),
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) {
                                            isStrolling = false
                                            if (uiState.staffRole.isAdmin) viewModel.refreshArtistAlertStatus()
                                            showAdminSheet = true
                                        }
                                        .minimumInteractiveComponentSize()
                                        .testTag("top_admin_console_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = PubWallIcons.Gavel,
                                            contentDescription = stringResource(R.string.admin_console_action),
                                            tint = OchreGold,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                if (uiState.adminReports.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = (-1).dp, y = 1.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(TerracottaPrimary)
                                            .border(1.5.dp, CharcoalPanel, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Private Studio 90-Day Grace or Visitor Read-Only Banner
            val activeStudioForBanner = uiState.activePrivateStudio
            if (activeStudioForBanner != null && (activeStudioForBanner.isGracePeriod || !activeStudioForBanner.canDraw(currentUserId))) {
                Surface(
                    color = CharcoalPanel.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (activeStudioForBanner.isGracePeriod) OchreGold else LimestoneBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .testTag("studio_readonly_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = OchreGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (activeStudioForBanner.isGracePeriod) {
                                stringResource(
                                    R.string.private_studios_grace_banner,
                                    activeStudioForBanner.graceDaysRemaining() ?: 90
                                )
                            } else {
                                stringResource(R.string.private_studios_visitor_banner, activeStudioForBanner.name)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = LimestonePaperLight,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { showPostcardSheet = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("studio_banner_export_png")
                        ) {
                            Text(
                                text = stringResource(R.string.private_studios_export_png),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = OchreGold
                            )
                        }
                    }
                }
            }

            // Stream Error Banner (if Firestore throws an error)
            if (feedState is WallFeedState.Error) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Text(
                        text = (feedState as WallFeedState.Error).message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // New Medium & Master Pigments Unlocked Celebration Banner
            AnimatedVisibility(
                visible = uiState.newlyUnlockedTool != null || uiState.newlyUnlockedMasterPigments,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut()
            ) {
                val unlocked = uiState.newlyUnlockedTool
                val includesMasterPigments = uiState.newlyUnlockedMasterPigments ||
                    unlocked == DrawingTool.GOUACHE_PAINT
                if (unlocked != null || includesMasterPigments) {
                    Surface(
                        color = CharcoalPanel,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, OchreGold),
                        shadowElevation = 8.dp,
                        modifier = Modifier.widthIn(max = 520.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = PubWallIcons.AutoAwesome,
                                contentDescription = null,
                                tint = OchreGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = when {
                                        unlocked?.isSecretKit == true ->
                                            stringResource(R.string.street_kit_surprise_title)
                                        unlocked?.isDraftingKit == true ->
                                            stringResource(R.string.drafting_kit_unlock_title)
                                        includesMasterPigments && unlocked != null ->
                                            stringResource(R.string.unlock_master_pigments_with_gouache_title)
                                        includesMasterPigments ->
                                            stringResource(R.string.unlock_master_pigments_only_title)
                                        else ->
                                            stringResource(R.string.unlock_medium_title, unlocked!!.displayName)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LimestonePaperLight
                                )
                                Text(
                                    text = when {
                                        unlocked?.isSecretKit == true ->
                                            stringResource(R.string.street_kit_surprise_subtitle)
                                        unlocked?.isDraftingKit == true ->
                                            stringResource(R.string.drafting_kit_unlock_subtitle)
                                        includesMasterPigments && unlocked != null ->
                                            stringResource(R.string.unlock_master_pigments_subtitle)
                                        includesMasterPigments ->
                                            stringResource(R.string.unlock_master_pigments_only_subtitle)
                                        else -> unlocked!!.subtitle
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LimestonePaperLight.copy(alpha = 0.78f)
                                )
                                if (includesMasterPigments) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        AtelierPalette.masterPigments.forEach { pigment ->
                                            val swatchDesc = stringResource(
                                                R.string.unlock_master_pigments_swatch_desc,
                                                pigment.name
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .clip(CircleShape)
                                                    .background(pigment.color)
                                                    .border(
                                                        1.dp,
                                                        LimestonePaperLight.copy(alpha = 0.55f),
                                                        CircleShape
                                                    )
                                                    .semantics { contentDescription = swatchDesc }
                                            )
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    viewModel.equipUnlockedTool(unlocked)
                                    if (includesMasterPigments ||
                                        unlocked?.isSecretKit == true ||
                                        unlocked?.isDraftingKit == true
                                    ) {
                                        showPigmentDrawer = true
                                    }
                                },
                                modifier = Modifier.testTag("equip_unlocked_button")
                            ) {
                                Text(
                                    text = when {
                                        unlocked?.isSecretKit == true ->
                                            stringResource(R.string.street_kit_surprise_action)
                                        unlocked?.isDraftingKit == true ->
                                            stringResource(R.string.drafting_kit_unlock_action)
                                        includesMasterPigments ->
                                            stringResource(R.string.unlock_explore_palette_action)
                                        else ->
                                            stringResource(R.string.unlock_equip_action)
                                    },
                                    color = OchreGold
                                )
                            }
                            IconButton(
                                onClick = { viewModel.dismissUnlockCelebration() },
                                modifier = Modifier.testTag("dismiss_unlocked_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.unlock_dismiss_action),
                                    tint = LimestonePaperLight.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Transient Status Notice / Quota Info Banner
            val bannerText = gridNotice ?: uiState.statusNotice ?: if (uiState.isQuotaExhausted) {
                val maxHourly = uiState.maxStrokesPerHour
                "Hourly limit reached ($maxHourly/$maxHourly). Recharges in ${QuotaClock.formatCountdown(uiState.secondsUntilQuotaReset)}."
            } else {
                null
            }
            val bannerActionLabel = if (gridNotice == null && uiState.statusNotice != null) {
                uiState.statusNoticeActionLabel
            } else {
                null
            }
            AnimatedVisibility(
                visible = bannerText != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    color = CharcoalPanel.copy(alpha = 0.92f),
                    shape = if (bannerActionLabel != null) RoundedCornerShape(18.dp) else RoundedCornerShape(50),
                    border = if (bannerActionLabel != null) BorderStroke(1.dp, TerracottaPrimary.copy(alpha = 0.55f)) else null,
                    shadowElevation = 4.dp,
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = if (bannerActionLabel != null) 8.dp else 16.dp,
                            top = if (bannerActionLabel != null) 6.dp else 8.dp,
                            bottom = if (bannerActionLabel != null) 6.dp else 8.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = bannerText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = LimestonePaperLight,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (bannerActionLabel != null) {
                            TextButton(
                                onClick = { viewModel.jumpToFrontierNearestArt() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("frontier_notice_action_button")
                            ) {
                                Text(
                                    text = bannerActionLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = OchreGold
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        // Top-End Interactive Infinite Wall Minimap (isolated camera subscription, zero work when hidden)
        CameraBoundWallMinimap(
            cameraState = viewModel.cameraState,
            visible = showMinimap && !isGazerHudHidden,
            strokes = strokes,
            spatialIndex = spatialIndex,
            viewportSizePx = viewportSize,
            isWideScreen = isWideScreen,
            onNavigateToWorld = { wx, wy -> viewModel.panCameraToWorldPoint(wx, wy) },
            onGlideToWorld = { wx, wy -> viewModel.jumpToWorldPoint(wx, wy, viewModel.cameraState.value.zoom) },
            onJumpOrigin = { viewModel.jumpToWorldPoint(0f, 0f, 1f) },
            onCenterArtwork = { viewModel.centerOnArtwork(strokes) },
            onRandomArtwork = { viewModel.jumpToRandomArtwork(strokes) },
            onDismiss = { showMinimap = false },
            freshInkPulses = freshInkPulses,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 10.dp, end = 12.dp)
                .zIndex(2f)
                .hudZoneTracking(hudFade, HudZone.MINIMAP)
                .graphicsLayer { alpha = minimapHudAlpha }
        )

        // Right-Edge Navigation Rail: Wall Gazer, Zoom Box, Zoom +/-, & Minimap Toggle
        AnimatedVisibility(
            visible = !isGazerHudHidden,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .padding(end = 12.dp)
                    .hudZoneTracking(hudFade, HudZone.RIGHT)
                    .graphicsLayer { alpha = rightHudAlpha }
            ) {
            val rightFrosted = LocalFrostedOverlaysEnabled.current
            Surface(
                color = FrostedSurfaceStyle.lightContainer(rightFrosted),
                shape = RoundedCornerShape(24.dp),
                border = FrostedSurfaceStyle.lightBorder(rightFrosted),
                shadowElevation = 4.dp
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    // Wall Gazer Eye Toggle
                    PubWallTooltip(
                        text = if (uiState.wallGazerMode) "Exit Wall Gazer · G" else "Wall Gazer (read-only) · G"
                    ) {
                        IconButton(
                            onClick = {
                                showPigmentDrawer = false
                                viewModel.toggleWallGazerMode()
                            },
                            modifier = Modifier.testTag("wall_gazer_toggle_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (uiState.wallGazerMode) SageSync else Color.Transparent)
                            ) {
                                Icon(
                                    imageVector = if (uiState.wallGazerMode) PubWallIcons.VisibilityFilled else PubWallIcons.VisibilityOutlined,
                                    contentDescription = stringResource(R.string.gazer_mode_toggle),
                                    tint = if (uiState.wallGazerMode) LimestonePaperLight else EspressoInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Zoom Box Mode Toggle
                    val zoomBoxActive = uiState.interactionMode == InteractionMode.ZOOM_REGION
                    PubWallTooltip(text = "${stringResource(R.string.mode_zoom_box)} · Z") {
                        IconButton(
                            onClick = {
                                val next = if (zoomBoxActive) {
                                    if (uiState.wallGazerMode) InteractionMode.PAN else InteractionMode.DRAW
                                } else {
                                    InteractionMode.ZOOM_REGION
                                }
                                viewModel.selectMode(next)
                            },
                            modifier = Modifier.testTag("mode_zoom_box_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (zoomBoxActive) TerracottaPrimary else Color.Transparent)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.ZoomIn,
                                    contentDescription = stringResource(R.string.mode_zoom_box),
                                    tint = if (zoomBoxActive) LimestonePaperLight else EspressoInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier
                            .width(26.dp)
                            .padding(vertical = 2.dp),
                        thickness = 1.dp,
                        color = LimestoneBorder
                    )

                    PubWallTooltip(text = stringResource(R.string.action_zoom_in)) {
                        IconButton(
                            onClick = {
                                isStrolling = false
                                viewModel.stepZoom(1.35f)
                            },
                            modifier = Modifier.testTag("zoom_in_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.action_zoom_in),
                                tint = EspressoInk
                            )
                        }
                    }
                    PubWallTooltip(text = stringResource(R.string.action_reset_zoom)) {
                        LiveZoomPercentChip(
                            cameraState = viewModel.cameraState,
                            onClick = {
                                isStrolling = false
                                viewModel.resetZoomTo100()
                            }
                        )
                    }
                    PubWallTooltip(text = stringResource(R.string.action_zoom_out)) {
                        IconButton(
                            onClick = {
                                isStrolling = false
                                viewModel.stepZoom(0.74f)
                            },
                            modifier = Modifier.testTag("zoom_out_button")
                        ) {
                            Icon(
                                imageVector = PubWallIcons.Remove,
                                contentDescription = stringResource(R.string.action_zoom_out),
                                tint = EspressoInk
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier
                            .width(26.dp)
                            .padding(vertical = 2.dp),
                        thickness = 1.dp,
                        color = LimestoneBorder
                    )
                    PubWallTooltip(
                        text = stringResource(
                            if (showMinimap) R.string.minimap_toggle_hide else R.string.minimap_toggle_show
                        )
                    ) {
                        IconButton(
                            onClick = { showMinimap = !showMinimap },
                            modifier = Modifier.testTag("minimap_toggle_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (showMinimap) TerracottaPrimary else Color.Transparent)
                            ) {
                                Icon(
                                    imageVector = if (showMinimap) PubWallIcons.MapFilled else PubWallIcons.MapOutlined,
                                    contentDescription = stringResource(
                                        if (showMinimap) R.string.minimap_toggle_hide else R.string.minimap_toggle_show
                                    ),
                                    tint = if (showMinimap) LimestonePaperLight else EspressoInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    PubWallTooltip(text = stringResource(R.string.action_cycle_grid, gridStyle.displayName)) {
                        IconButton(
                            onClick = {
                                val next = gridStyle.next()
                                gridStyle = next
                                tipStore.saveGridStyleId(next.id)
                                gridNotice = "Grid: ${next.displayName}"
                            },
                            modifier = Modifier.testTag("grid_style_toggle_button")
                        ) {
                            val gridIcon = when (gridStyle) {
                                WallGridStyle.SQUARE -> PubWallIcons.GridSquare
                                WallGridStyle.DOTS -> PubWallIcons.GridDots
                                WallGridStyle.TRIANGLES -> PubWallIcons.GridTriangle
                                WallGridStyle.NONE -> PubWallIcons.GridOff
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.Transparent)
                            ) {
                                Icon(
                                    imageVector = gridIcon,
                                    contentDescription = stringResource(R.string.action_cycle_grid, gridStyle.displayName),
                                    tint = if (gridStyle == WallGridStyle.NONE) EspressoInk.copy(alpha = 0.45f) else EspressoInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    val soundOn = uiState.performanceSettings.studioSoundEnabled
                    PubWallTooltip(
                        text = stringResource(
                            if (soundOn) R.string.action_toggle_studio_sound_on else R.string.action_toggle_studio_sound_off
                        )
                    ) {
                        IconButton(
                            onClick = {
                                val nextEnabled = !soundOn
                                val nextPerf = uiState.performanceSettings.copy(studioSoundEnabled = nextEnabled)
                                onUpdatePerformanceSettings(nextPerf)
                                viewModel.updatePerformanceSettings(nextPerf)
                                soundEngine.setVolume(nextPerf.studioSoundVolume)
                                soundEngine.setEnabled(nextEnabled)
                                if (nextEnabled) {
                                    soundEngine.playStudioTick()
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                gridNotice = if (nextEnabled) "Studio Sound: On (Stereo ASMR)" else "Studio Sound: Muted"
                            },
                            modifier = Modifier.testTag("studio_sound_toggle_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (soundOn) OchreGold.copy(alpha = 0.92f) else Color.Transparent)
                            ) {
                                Icon(
                                    imageVector = if (soundOn) PubWallIcons.VolumeUp else PubWallIcons.VolumeOff,
                                    contentDescription = stringResource(
                                        if (soundOn) R.string.action_toggle_studio_sound_on else R.string.action_toggle_studio_sound_off
                                    ),
                                    tint = if (soundOn) EspressoInk else EspressoInk.copy(alpha = 0.45f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (isWideScreen) {
                PubWallTooltip(text = "Keyboard & Scroll Shortcuts · ?") {
                    Surface(
                        onClick = {
                            showPigmentDrawer = false
                            showShortcutsSheet = true
                        },
                        color = FrostedSurfaceStyle.lightContainer(rightFrosted),
                        shape = RoundedCornerShape(10.dp),
                        border = FrostedSurfaceStyle.lightBorder(rightFrosted),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = "Keyboard and mouse shortcuts" }
                            .testTag("shortcuts_kbd_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Text(
                                text = "?",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = EspressoInk
                            )
                        }
                    }
                }
            }
            }
        }

        // Bottom Floating Bar: Wall Gazer Read-Only Bar OR Full Atelier Tool Dock
        AnimatedVisibility(
            visible = !isGazerHudHidden,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .hudZoneTracking(hudFade, HudZone.BOTTOM)
                    .graphicsLayer { alpha = bottomHudAlpha },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            // First-Time Dismissible Navigation Tip (Draw vs. Pan / Wall Gazer)
            AnimatedVisibility(
                visible = showNavTip && inspectedArtist == null && !showPigmentDrawer && !uiState.wallGazerMode && uiState.profile.guidelinesAccepted,
                enter = slideInVertically { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut()
            ) {
                Surface(
                    color = CharcoalPanel.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.7f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 540.dp)
                        .testTag("navigation_tip_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = PubWallIcons.PanTool,
                            contentDescription = null,
                            tint = OchreGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.nav_tip_title),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = LimestonePaperLight
                            )
                            val config = LocalConfiguration.current
                            val hasHardwareKeyboard = config.keyboard != Configuration.KEYBOARD_NOKEYS &&
                                config.keyboard != Configuration.KEYBOARD_UNDEFINED
                            Text(
                                text = stringResource(
                                    if (hasHardwareKeyboard) R.string.nav_tip_body_keyboard else R.string.nav_tip_body
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = LimestonePaperLight.copy(alpha = 0.84f)
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    tipStore.dismissNavTip()
                                    showNavTip = false
                                    viewModel.selectMode(InteractionMode.SELECT)
                                },
                                modifier = Modifier.testTag("nav_tip_try_pan_button")
                            ) {
                                Text(stringResource(R.string.nav_tip_try_pan), color = OchreGold)
                            }
                            TextButton(
                                onClick = {
                                    tipStore.dismissNavTip()
                                    showNavTip = false
                                },
                                modifier = Modifier.testTag("nav_tip_dismiss_button")
                            ) {
                                Text(
                                    stringResource(R.string.nav_tip_got_it),
                                    color = LimestonePaperLight.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }
                }
            }

            // Floating On-Canvas Stroke / Artist Inspector Card
            AnimatedVisibility(
                visible = inspectedArtist != null,
                enter = slideInVertically { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut()
            ) {
                val target = inspectedArtist
                val areaForSingle = selectedArea
                if (target != null) {
                    val sectorPair = WallSectorMath.parseSector(target.latestChunkId)
                    val sectorText = if (sectorPair != null) {
                        "S(${sectorPair.first},${sectorPair.second})"
                    } else {
                        target.latestChunkId
                    }
                    val subtitleParts = buildList {
                        if (areaForSingle == null || areaForSingle.strokes.size <= 1) {
                            inspectedStrokeTool?.displayName?.let { add(it) }
                        }
                        if (areaForSingle != null) {
                            add("${areaForSingle.strokes.size} selected stroke${if (areaForSingle.strokes.size == 1) "" else "s"}")
                        } else {
                            add("${target.strokeCount} stroke${if (target.strokeCount == 1) "" else "s"}")
                        }
                        add(sectorText)
                    }.joinToString(" · ")

                    Surface(
                        color = LimestonePaperLight.copy(alpha = 0.97f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.5.dp, OchreGold),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 540.dp)
                            .testTag("stroke_inspector_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (inspectedIsSelf) {
                                            "Your Drawing (${target.authorName})"
                                        } else {
                                            "Artist: ${target.authorName}"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = EspressoInk
                                    )
                                    Text(
                                        text = subtitleParts,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        inspectedArtist = null
                                        inspectedStroke = null
                                        selectedArea = null
                                    },
                                    modifier = Modifier.testTag("close_stroke_inspector_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.inspector_close_desc),
                                        tint = EspressoInk
                                    )
                                }
                            }
                            val activeStudioForInspect = uiState.activePrivateStudio
                            val inPrivateStudio = activeStudioForInspect != null
                            fun canDeleteStrokeInCurrentSpace(stroke: WallStroke): Boolean {
                                return if (activeStudioForInspect != null) {
                                    !activeStudioForInspect.isGracePeriod && (
                                        activeStudioForInspect.isOwner(currentUserId) ||
                                            uiState.staffRole.isAdmin ||
                                            stroke.userId == currentUserId
                                        )
                                } else {
                                    uiState.staffRole.canModerate || stroke.userId == currentUserId
                                }
                            }
                            inspectedStroke?.let { tappedStroke ->
                                val admireCount = uiState.admireCountsByStroke[tappedStroke.id] ?: 0
                                val isAdmired = tappedStroke.id in uiState.myAdmiredStrokeIds
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!inPrivateStudio && !inspectedIsSelf) {
                                        FilledTonalButton(
                                            onClick = { viewModel.toggleAdmireStroke(tappedStroke) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = if (isAdmired) TerracottaPrimary else LimestoneCanvas,
                                                contentColor = if (isAdmired) LimestonePaperLight else EspressoInk
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("inspector_admire_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isAdmired) PubWallIcons.Favorite else PubWallIcons.FavoriteBorder,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val label = if (isAdmired) {
                                                stringResource(R.string.inspector_admired_action)
                                            } else {
                                                stringResource(R.string.inspector_admire_action)
                                            }
                                            Text(if (admireCount > 0) "$label · $admireCount" else label)
                                        }
                                    } else if (!inPrivateStudio && admireCount > 0) {
                                        Surface(
                                            color = TerracottaContainer.copy(alpha = 0.65f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = PubWallIcons.Favorite,
                                                    contentDescription = null,
                                                    tint = TerracottaPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.studio_admires_received_badge, admireCount),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = EspressoInk
                                                )
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.sampleStrokePigment(tappedStroke) },
                                        border = BorderStroke(1.dp, LimestoneBorder),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("inspector_sample_pigment_button")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(tappedStroke.colorArgb))
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = PubWallIcons.Colorize,
                                            contentDescription = null,
                                            tint = EspressoInk,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.inspector_sample_pigment),
                                            color = EspressoInk
                                        )
                                    }
                                }
                            }
                            val deletableSingleArea = areaForSingle?.strokes?.filter {
                                canDeleteStrokeInCurrentSpace(it)
                            } ?: if (inspectedStroke != null && canDeleteStrokeInCurrentSpace(inspectedStroke!!)) {
                                listOfNotNull(inspectedStroke)
                            } else {
                                emptyList()
                            }
                            val exportableSingleStrokes = areaForSingle?.strokes?.takeIf { it.isNotEmpty() }
                                ?: listOfNotNull(inspectedStroke).ifEmpty { target.previewStrokes }
                            val showSafetyActions = !inPrivateStudio && !inspectedIsSelf
                            if (showSafetyActions || deletableSingleArea.isNotEmpty() || areaForSingle != null || exportableSingleStrokes.isNotEmpty()) {
                                HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.7f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (exportableSingleStrokes.isNotEmpty()) {
                                            TextButton(
                                                onClick = {
                                                    val secStr = WallSectorMath.parseSector(target.latestChunkId)
                                                        ?.let { "S(${it.first},${it.second})" }
                                                        ?: target.latestChunkId
                                                    val ok = SvgStrokeExporter.shareSelectionSvg(
                                                        context = context,
                                                        strokes = exportableSingleStrokes,
                                                        title = "PubWall — ${target.authorName}",
                                                        sectorLabel = secStr,
                                                        slug = "pubwall-${target.authorName}-$secStr"
                                                    )
                                                    if (!ok) {
                                                        viewModel.showNotice("Could not export SVG for this selection")
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("inspector_export_svg_button")
                                            ) {
                                                Icon(
                                                    imageVector = PubWallIcons.Share,
                                                    contentDescription = null,
                                                    tint = EspressoInk,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = stringResource(R.string.selection_export_svg),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = EspressoInk
                                                )
                                            }
                                        }
                                        if (deletableSingleArea.isNotEmpty()) {
                                            TextButton(
                                                onClick = {
                                                    if (!inPrivateStudio && deletableSingleArea.size == 1 && !inspectedIsSelf && uiState.staffRole.canModerate) {
                                                        directModDeleteStroke = deletableSingleArea.first()
                                                    } else {
                                                        val desc = if (inspectedIsSelf) {
                                                            "your ${deletableSingleArea.size} selected stroke${if (deletableSingleArea.size == 1) "" else "s"}"
                                                        } else {
                                                            "${deletableSingleArea.size} selected stroke${if (deletableSingleArea.size == 1) "" else "s"} by ${target.authorName}"
                                                        }
                                                        pendingDeleteArea = deletableSingleArea to desc
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("inspector_mod_delete_stroke_button")
                                            ) {
                                                Icon(
                                                    imageVector = PubWallIcons.DeleteOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = if (deletableSingleArea.size > 1) {
                                                        stringResource(R.string.selected_area_delete_count, deletableSingleArea.size)
                                                    } else {
                                                        stringResource(R.string.admin_delete_stroke_action)
                                                    },
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        if (areaForSingle != null) {
                                            TextButton(
                                                onClick = {
                                                    viewModel.zoomToWorldRect(
                                                        areaForSingle.minX,
                                                        areaForSingle.minY,
                                                        areaForSingle.maxX,
                                                        areaForSingle.maxY,
                                                        viewportSize.width.toFloat().coerceAtLeast(400f),
                                                        viewportSize.height.toFloat().coerceAtLeast(400f)
                                                    )
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("inspector_zoom_selected_area_button")
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.selected_area_zoom_in_short),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = EspressoInk
                                                )
                                            }
                                        }
                                    }
                                    if (showSafetyActions) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(
                                                onClick = { directReportTarget = target },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("inspector_report_button")
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.safety_report_action),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = "·",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            TextButton(
                                                onClick = { directBlockTarget = target },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("inspector_block_button")
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.safety_block_action),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Multi-Artist Selected Area Inspector Card
            AnimatedVisibility(
                visible = inspectedArtist == null && selectedArea != null,
                enter = slideInVertically { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut()
            ) {
                val area = selectedArea
                if (area != null) {
                    val activeStudioForArea = uiState.activePrivateStudio
                    val canDeleteAllInArea = if (activeStudioForArea != null) {
                        !activeStudioForArea.isGracePeriod && (
                            activeStudioForArea.isOwner(currentUserId) || uiState.staffRole.isAdmin
                            )
                    } else {
                        uiState.staffRole.canModerate
                    }
                    val deletable = area.strokes.filter {
                        if (activeStudioForArea != null) {
                            !activeStudioForArea.isGracePeriod && (
                                canDeleteAllInArea || it.userId == currentUserId
                                )
                        } else {
                            canDeleteAllInArea || it.userId == currentUserId
                        }
                    }
                    SelectedAreaInspectorCard(
                        area = area,
                        deletableStrokes = deletable,
                        canModerate = canDeleteAllInArea,
                        onDismiss = { selectedArea = null },
                        onSelectArtistGroup = { group ->
                            val narrowed = SelectedWallArea(area.minX, area.minY, area.maxX, area.maxY, group.strokes)
                            selectedArea = narrowed
                            val latest = group.strokes.last()
                            inspectedIsSelf = group.userId == currentUserId
                            inspectedStroke = latest
                            inspectedStrokeTool = latest.tool
                            inspectedArtist = ArtistWallEntry(
                                userId = group.userId,
                                authorName = group.authorName,
                                latestStrokeId = latest.id,
                                latestChunkId = latest.chunkId,
                                strokeCount = group.strokes.size,
                                isInCurrentSector = true,
                                previewStrokes = group.strokes.takeLast(80),
                                focusCenterX = (area.minX + area.maxX) * 0.5f,
                                focusCenterY = (area.minY + area.maxY) * 0.5f
                            )
                        },
                        onZoomToArea = {
                            viewModel.zoomToWorldRect(
                                area.minX,
                                area.minY,
                                area.maxX,
                                area.maxY,
                                viewportSize.width.toFloat().coerceAtLeast(400f),
                                viewportSize.height.toFloat().coerceAtLeast(400f)
                            )
                        },
                        onExportSvg = {
                            val cx = (area.minX + area.maxX) * 0.5f
                            val cy = (area.minY + area.maxY) * 0.5f
                            val secStr = "S(${WallSectorMath.sectorCoord(cx)},${WallSectorMath.sectorCoord(cy)})"
                            val spaceTitle = activeStudioForArea?.name ?: "PubWall Selection"
                            val ok = SvgStrokeExporter.shareSelectionSvg(
                                context = context,
                                strokes = area.strokes,
                                title = "$spaceTitle ($secStr)",
                                sectorLabel = secStr,
                                slug = "pubwall-area-$secStr"
                            )
                            if (!ok) {
                                viewModel.showNotice("Could not export SVG for this selection")
                            }
                        },
                        onRequestDelete = { list ->
                            val desc = if (canDeleteAllInArea) {
                                "${list.size} selected strokes across ${area.artistGroups.size} artists"
                            } else {
                                "your ${list.size} stroke${if (list.size == 1) "" else "s"} in this area"
                            }
                            pendingDeleteArea = list to desc
                        }
                    )
                }
            }

            if (uiState.wallGazerMode) {
                Surface(
                    color = CharcoalPanel.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.dp, SageSync.copy(alpha = 0.7f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 580.dp)
                        .testTag("wall_gazer_bottom_bar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ModeChip(
                                label = stringResource(R.string.mode_pan),
                                icon = PubWallIcons.PanTool,
                                selected = !isStrolling && uiState.interactionMode == InteractionMode.PAN,
                                testTag = "gazer_mode_pan_button",
                                onClick = {
                                    isStrolling = false
                                    viewModel.selectMode(InteractionMode.PAN)
                                }
                            )
                            ModeChip(
                                label = stringResource(R.string.mode_zoom_box),
                                icon = PubWallIcons.ZoomIn,
                                selected = !isStrolling && uiState.interactionMode == InteractionMode.ZOOM_REGION,
                                testTag = "gazer_mode_zoom_box_button",
                                onClick = {
                                    isStrolling = false
                                    viewModel.selectMode(InteractionMode.ZOOM_REGION)
                                }
                            )
                            val strollContentDesc = stringResource(R.string.gazer_stroll_content_desc)
                            Surface(
                                color = if (isStrolling) SageSync else CharcoalPanelElevated,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isStrolling) LimestonePaperLight.copy(alpha = 0.5f) else SageSync.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Switch
                                        contentDescription = strollContentDesc
                                        stateDescription = if (isStrolling) "Active" else "Paused"
                                    }
                                    .clickable {
                                        if (isStrolling) {
                                            isStrolling = false
                                            viewModel.cancelCameraGlide()
                                        } else {
                                            if (strokes.isEmpty()) {
                                                gridNotice = "No artwork loaded to stroll through yet."
                                            } else {
                                                viewModel.selectMode(InteractionMode.PAN)
                                                isStrolling = true
                                            }
                                        }
                                    }
                                    .minimumInteractiveComponentSize()
                                    .testTag("gazer_stroll_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isStrolling) PubWallIcons.Pause else PubWallIcons.PlayArrow,
                                        contentDescription = null,
                                        tint = if (isStrolling) EspressoInk else LimestonePaperLight,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            if (isStrolling) R.string.gazer_stroll_pause else R.string.gazer_stroll_start
                                        ),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (isStrolling) EspressoInk else LimestonePaperLight,
                                        maxLines = 1
                                    )
                                }
                            }
                            ModeChip(
                                label = stringResource(R.string.gazer_hide_hud),
                                icon = PubWallIcons.VisibilityOff,
                                selected = false,
                                compact = !isWideScreen,
                                testTag = "wall_gazer_hide_hud_button",
                                onClick = { hideGazerHud = true }
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Surface(
                            color = TerracottaPrimary,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    isStrolling = false
                                    hideGazerHud = false
                                    viewModel.setWallGazerMode(false)
                                }
                                .minimumInteractiveComponentSize()
                                .testTag("exit_wall_gazer_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.Brush,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.gazer_mode_exit),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            } else {
            CameraBoundFrontierPill(
                cameraState = viewModel.cameraState,
                strokes = strokes,
                enabled = uiState.interactionMode == InteractionMode.DRAW &&
                    !uiState.wallGazerMode &&
                    !uiState.isCurrentSpaceReadOnly &&
                    !showPigmentDrawer,
                onJumpNearestArt = { tx, ty ->
                    val targetZoom = if (viewModel.cameraState.value.zoom < 0.75f) 1f else viewModel.cameraState.value.zoom
                    viewModel.jumpToWorldPoint(tx, ty, targetZoom = targetZoom, animate = true)
                }
            )
            // Unified Brushes, Pigments, Tip Size, Opacity & Blending Popover
            AnimatedVisibility(
                visible = showPigmentDrawer,
                enter = slideInVertically { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut()
            ) {
                val masterPigmentsUnlocked = uiState.allToolsUnlockedInCurrentSpace ||
                    AtelierPalette.isMasterPaletteUnlocked(
                        uiState.profile.totalStrokes,
                        uiState.profile.activeDays
                    )
                PigmentCraftDrawer(
                    selectedTool = uiState.selectedTool,
                    selectedColorArgb = uiState.selectedColorArgb,
                    strokeWidth = uiState.strokeWidth,
                    strokeOpacity = uiState.strokeOpacity,
                    selectedBlendMode = uiState.selectedBlendMode,
                    masterPigmentsUnlocked = masterPigmentsUnlocked,
                    isWideScreen = isWideScreen,
                    totalStrokes = uiState.profile.totalStrokes,
                    activeDays = uiState.profile.activeDays,
                    allToolsUnlocked = uiState.allToolsUnlockedInCurrentSpace,
                    stylusDetected = stylusDetected,
                    surfaceTone = uiState.activeSurfaceTone,
                    onSelectTool = { tool ->
                        val unlocked = uiState.allToolsUnlockedInCurrentSpace || tool.isUnlocked(
                            uiState.profile.totalStrokes,
                            uiState.profile.activeDays
                        )
                        viewModel.selectTool(tool)
                        if (unlocked) {
                            if (tool.isSprayTool) {
                                soundEngine.playCanRattle()
                            } else {
                                soundEngine.playStudioTick()
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else {
                            showStudioSheet = true
                        }
                    },
                    onSelectColor = { viewModel.selectColor(it) },
                    onLockedMasterPigmentTap = {
                        viewModel.selectColor(AtelierPalette.masterPigments.first().argb)
                        showStudioSheet = true
                    },
                    onStrokeWidthChange = { viewModel.setStrokeWidth(it) },
                    onStrokeOpacityChange = { viewModel.setStrokeOpacity(it) },
                    onSelectBlendMode = { viewModel.selectBlendMode(it) },
                    activeStencil = uiState.activeStencil,
                    onSelectStencilShape = { shape ->
                        viewModel.selectStencilShape(shape)
                        if (shape != null) {
                            soundEngine.playStencilTap()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    activeGuide = uiState.activeGuide,
                    onSelectDraftingGuide = { guideType ->
                        viewModel.selectDraftingGuide(guideType)
                        if (guideType != null) {
                            soundEngine.playStencilTap()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    isCurrentMediumCustomized = uiState.isCurrentMediumCustomized,
                    onResetMediumDefaults = {
                        viewModel.resetCurrentMediumToDefaults()
                        soundEngine.playStudioTick()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onDismiss = { showPigmentDrawer = false }
                )
            }

            // Floating Hold-and-Spray Stencil Quick Bar when a stencil is placed on the wall
            uiState.activeStencil?.let { placedStencil ->
                ActiveStencilControlBar(
                    stencil = placedStencil,
                    onToggleInvert = { viewModel.toggleStencilInvert() },
                    onSmaller = { viewModel.adjustStencilSize(0.84f) },
                    onLarger = { viewModel.adjustStencilSize(1.19f) },
                    onRotateLeft = { viewModel.adjustStencilRotation(-15f) },
                    onRotateRight = { viewModel.adjustStencilRotation(15f) },
                    onCenter = { viewModel.centerActiveStencil() },
                    onClear = { viewModel.clearActiveStencil() }
                )
            }

            // Floating Drafting Guide Quick Bar when a Ruler, Protractor, or Compass is placed
            uiState.activeGuide?.let { placedGuide ->
                ActiveDraftingGuideControlBar(
                    guide = placedGuide,
                    onSmaller = { viewModel.adjustGuideSize(0.84f) },
                    onLarger = { viewModel.adjustGuideSize(1.19f) },
                    onRotateLeft = { viewModel.adjustGuideRotation(-15f) },
                    onRotateRight = { viewModel.adjustGuideRotation(15f) },
                    onResetRotation = { viewModel.resetGuideRotation() },
                    onCenter = { viewModel.centerActiveGuide() },
                    onClear = { viewModel.clearActiveGuide() }
                )
            }

            // Streamlined Single-Line Bottom Toolbox
            val dockFrosted = LocalFrostedOverlaysEnabled.current
            Surface(
                color = FrostedSurfaceStyle.darkContainer(dockFrosted),
                shape = RoundedCornerShape(26.dp),
                border = FrostedSurfaceStyle.darkBorder(dockFrosted),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .widthIn(max = if (isWideScreen) 660.dp else 540.dp)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Undo Button
                    Surface(
                        color = CharcoalPanelElevated,
                        shape = CircleShape,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = uiState.canUndo) { viewModel.undoLastStroke() }
                            .minimumInteractiveComponentSize()
                            .testTag("undo_stroke_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Icon(
                                imageVector = PubWallIcons.Undo,
                                contentDescription = stringResource(R.string.action_undo),
                                tint = if (uiState.canUndo) LimestonePaperLight else LimestonePaperLight.copy(alpha = 0.28f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Redo Button
                    Surface(
                        color = CharcoalPanelElevated,
                        shape = CircleShape,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = uiState.canRedo) { viewModel.redoLastStroke() }
                            .minimumInteractiveComponentSize()
                            .testTag("redo_stroke_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Icon(
                                imageVector = PubWallIcons.Redo,
                                contentDescription = stringResource(R.string.action_redo),
                                tint = if (uiState.canRedo) LimestonePaperLight else LimestonePaperLight.copy(alpha = 0.28f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(LimestonePaperLight.copy(alpha = 0.16f))
                    )

                    // Interaction Modes: Draw / Pan / Select (compact icon-only inactive on narrow phones)
                    ModeChip(
                        label = stringResource(R.string.mode_draw),
                        icon = PubWallIcons.Brush,
                        selected = uiState.interactionMode == InteractionMode.DRAW,
                        compact = !isWideScreen,
                        testTag = "mode_draw_button",
                        onClick = { viewModel.selectMode(InteractionMode.DRAW) }
                    )
                    ModeChip(
                        label = stringResource(R.string.mode_pan),
                        icon = PubWallIcons.PanTool,
                        selected = uiState.interactionMode == InteractionMode.PAN,
                        compact = !isWideScreen,
                        testTag = "mode_pan_button",
                        onClick = { viewModel.selectMode(InteractionMode.PAN) }
                    )
                    ModeChip(
                        label = stringResource(R.string.mode_select),
                        icon = PubWallIcons.SelectPointer,
                        selected = uiState.interactionMode == InteractionMode.SELECT,
                        compact = !isWideScreen,
                        testTag = "mode_select_button",
                        onClick = { viewModel.selectMode(InteractionMode.SELECT) }
                    )

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(LimestonePaperLight.copy(alpha = 0.16f))
                    )

                    // Active Brush + Pigment Craft Drawer Trigger
                    Surface(
                        color = if (showPigmentDrawer) TerracottaPrimary else CharcoalPanelElevated,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(
                            1.dp,
                            if (showPigmentDrawer) OchreGold else Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { showPigmentDrawer = !showPigmentDrawer }
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_pigment_drawer_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ToolTextureSwatch(
                                tool = uiState.selectedTool,
                                colorArgb = uiState.selectedColorArgb,
                                opacity = uiState.strokeOpacity,
                                modifier = Modifier
                                    .size(width = 28.dp, height = 18.dp)
                                    .semantics { contentDescription = uiState.selectedTool.displayName }
                            )
                            if (isWideScreen) {
                                Text(
                                    text = uiState.selectedTool.shortName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LimestonePaperLight
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(17.dp)
                                    .clip(CircleShape)
                                    .background(
                                        AtelierPalette.colorFromArgb(uiState.selectedColorArgb)
                                            .copy(alpha = uiState.strokeOpacity.coerceIn(0.28f, 1f))
                                    )
                                    .border(1.5.dp, LimestonePaperLight, CircleShape)
                            )
                        }
                    }
                }
            }
            }
        }
        }

        // Auto-fading hint toast & subtle corner restore target while Gazer HUD is hidden
        AnimatedVisibility(
            visible = isGazerHudHidden && showGazerHudHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = CharcoalPanel.copy(alpha = 0.88f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, SageSync.copy(alpha = 0.5f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 18.dp, start = 20.dp, end = 20.dp)
                    .testTag("wall_gazer_hud_hint")
            ) {
                Text(
                    text = stringResource(R.string.gazer_hide_hud_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = LimestonePaperLight,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = isManualGazerHudHidden,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd)
        ) {
            val showHudDesc = stringResource(R.string.gazer_show_hud)
            Surface(
                color = CharcoalPanel.copy(alpha = 0.56f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, LimestonePaperLight.copy(alpha = 0.24f)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(end = 14.dp, bottom = 14.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button) { hideGazerHud = false }
                    .minimumInteractiveComponentSize()
                    .semantics { contentDescription = showHudDesc }
                    .testTag("wall_gazer_show_hud_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = PubWallIcons.VisibilityOutlined,
                        contentDescription = null,
                        tint = LimestonePaperLight.copy(alpha = 0.9f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = showHudDesc,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LimestonePaperLight.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }

    if (showStudioSheet) {
        ArtistStudioSheet(
            uiState = uiState,
            onDismiss = { showStudioSheet = false },
            onSelectTool = { tool ->
                viewModel.selectTool(tool)
                if (uiState.allToolsUnlockedInCurrentSpace || tool.isUnlocked(uiState.profile.totalStrokes, uiState.profile.activeDays)) {
                    if (tool.isSprayTool) soundEngine.playCanRattle() else soundEngine.playStudioTick()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
            onSaveArtistName = { viewModel.updateArtistName(it) },
            onUpdatePerformanceSettings = { next ->
                val turnedSoundOn = !uiState.performanceSettings.studioSoundEnabled && next.studioSoundEnabled
                onUpdatePerformanceSettings(next)
                viewModel.updatePerformanceSettings(next)
                soundEngine.setVolume(next.studioSoundVolume)
                soundEngine.setEnabled(next.studioSoundEnabled)
                if (turnedSoundOn) {
                    soundEngine.playStudioTick()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
            onOpenSafety = { showSafetySheet = true },
            onOpenArchive = { showArchiveSheet = true },
            onOpenGuidelines = { showGuidelinesViewer = true },
            onOpenPrivacyPolicy = { showPrivacyPolicySheet = true },
            onRequestDeleteAccount = { showDeleteAccountDialog = true },
            onOpenShortcuts = { showShortcutsSheet = true },
            onSignOut = {
                showStudioSheet = false
                signOutUser(
                    credentialManager = credentialManager,
                    scope = scope,
                    onSignOutComplete = onSignedOut
                )
            },
            credentialManager = credentialManager
        )
    }

    if (showAtlasSheet) {
        val atlasCamera by viewModel.cameraState.collectAsStateWithLifecycle()
        val atlasSector = WallSectorMath.sectorCoord(atlasCamera.centerX) to WallSectorMath.sectorCoord(atlasCamera.centerY)
        val atlasZoomPercent = (atlasCamera.zoom * 100f).roundToInt()
        WallAtlasSheet(
            currentSector = atlasSector,
            cameraX = atlasCamera.centerX,
            cameraY = atlasCamera.centerY,
            zoomPercent = atlasZoomPercent,
            totalWallStrokes = strokes.size,
            loadedSectorCount = uiState.loadedSectorCount,
            sectors = viewModel.computeActiveSectors(strokes),
            savedCorners = uiState.activeBookmarks,
            recentMarks = recentMarks,
            onDismiss = { showAtlasSheet = false },
            onJumpOrigin = { viewModel.jumpToWorldPoint(0f, 0f, 1f) },
            onCenterArtwork = { viewModel.centerOnArtwork(strokes) },
            onRandomArtwork = { viewModel.jumpToRandomArtwork(strokes) },
            onJumpSector = { cx, cy -> viewModel.jumpToSector(cx, cy) },
            onWarpToPoint = { wx, wy -> viewModel.warpToCoordinates(wx, wy) },
            onJumpRecentMark = { mark ->
                viewModel.jumpToWorldPoint(mark.x, mark.y, mark.zoom)
            },
            onPinRecentMark = if (!uiState.isInPrivateStudio || !uiState.isCurrentSpaceReadOnly) {
                { mark ->
                    val sec = WallSectorMath.parseSector(mark.chunkId)
                    val label = if (sec != null) "Sector (${sec.first}, ${sec.second})" else "Saved Sketch"
                    viewModel.pinCornerAt(label, mark.x, mark.y, mark.zoom)
                }
            } else {
                null
            },
            onPinCurrentCorner = if (!uiState.isInPrivateStudio || !uiState.isCurrentSpaceReadOnly) {
                { label -> viewModel.pinCurrentCorner(label) }
            } else {
                null
            },
            onJumpCorner = { corner ->
                viewModel.jumpToWorldPoint(corner.x.toFloat(), corner.y.toFloat(), corner.zoom.toFloat())
            },
            onDeleteCorner = if (!uiState.isInPrivateStudio || !uiState.isCurrentSpaceReadOnly) {
                { id -> viewModel.deleteSavedCorner(id) }
            } else {
                null
            },
            onShareSpot = if (!uiState.isInPrivateStudio) {
                { PostcardExporter.copyAndShareSpotLink(context, viewModel.cameraState.value) }
            } else {
                null
            },
            onExportPostcard = {
                showAtlasSheet = false
                showPostcardSheet = true
            },
            onOpenArchive = { showArchiveSheet = true }
        )
    }

    if (showShortcutsSheet) {
        KeyboardShortcutsSheet(onDismiss = { showShortcutsSheet = false })
    }

    if (showAdminSheet && uiState.staffRole.canModerate) {
        AdminDashboardSheet(
            currentUserId = currentUserId,
            staffRole = uiState.staffRole,
            currentHourBucket = uiState.currentHourBucket,
            reports = uiState.adminReports,
            artists = uiState.adminArtists,
            staffMembers = uiState.staffMembers,
            allStrokes = strokes,
            artistAlertStatus = uiState.artistAlertStatus,
            isBusy = uiState.isPerformingModAction,
            onDismiss = { showAdminSheet = false },
            onJumpToReport = { report ->
                val matching = strokes.firstOrNull { it.id == report.strokeId }
                if (matching != null) {
                    val cx = ((matching.minX + matching.maxX) * 0.5).toFloat()
                    val cy = ((matching.minY + matching.maxY) * 0.5).toFloat()
                    viewModel.selectMode(if (uiState.wallGazerMode) InteractionMode.PAN else InteractionMode.SELECT)
                    viewModel.jumpToWorldPoint(cx, cy, 1.3f)
                    inspectedIsSelf = matching.userId == currentUserId
                    inspectedStroke = matching
                    inspectedStrokeTool = matching.tool
                    inspectedArtist = ArtistWallEntry(
                        userId = matching.userId,
                        authorName = WallRepository.sanitizeArtistName(matching.authorName),
                        latestStrokeId = matching.id,
                        latestChunkId = matching.chunkId,
                        strokeCount = strokes.count { it.userId == matching.userId },
                        isInCurrentSector = true,
                        focusCenterX = cx,
                        focusCenterY = cy
                    )
                } else {
                    val sec = WallSectorMath.parseSector(report.chunkId)
                    if (sec != null) {
                        viewModel.jumpToSector(sec.first, sec.second)
                    }
                }
            },
            onResolveReport = { report, alsoDeleteStroke ->
                viewModel.moderatorResolveReport(report, alsoDeleteStroke)
            },
            onLocateArtist = { uid ->
                val latest = strokes.lastOrNull { it.userId == uid }
                if (latest != null) {
                    val cx = ((latest.minX + latest.maxX) * 0.5).toFloat()
                    val cy = ((latest.minY + latest.maxY) * 0.5).toFloat()
                    viewModel.selectMode(if (uiState.wallGazerMode) InteractionMode.PAN else InteractionMode.SELECT)
                    viewModel.jumpToWorldPoint(cx, cy, 1.25f)
                    inspectedIsSelf = latest.userId == currentUserId
                    inspectedStroke = latest
                    inspectedStrokeTool = latest.tool
                    inspectedArtist = ArtistWallEntry(
                        userId = latest.userId,
                        authorName = WallRepository.sanitizeArtistName(latest.authorName),
                        latestStrokeId = latest.id,
                        latestChunkId = latest.chunkId,
                        strokeCount = strokes.count { it.userId == latest.userId },
                        isInCurrentSector = true,
                        focusCenterX = cx,
                        focusCenterY = cy
                    )
                }
            },
            onPurgeArtistStrokes = { uid, name ->
                viewModel.moderatorPurgeArtistStrokes(uid, name)
            },
            onAdjustUserExtraQuota = { uid, newExtra, name ->
                viewModel.adminAdjustUserExtraQuota(uid, newExtra, name)
            },
            onRefillUserHour = { uid, name ->
                viewModel.adminRefillUserHour(uid, name)
            },
            onSetUserStaffRole = { uid, name, role ->
                viewModel.adminSetUserStaffRole(uid, name, role)
            },
            onRefreshAlertStatus = {
                viewModel.refreshArtistAlertStatus()
            },
            privateStudios = uiState.adminAllStudios,
            onSetUserLeaseSlots = { uid, slots, name ->
                viewModel.adminSetUserLeaseSlots(uid, slots, name)
            },
            onSetStudioLeaseStatus = { studio, status ->
                viewModel.adminSetStudioLeaseStatus(studio, status)
            }
        )
    }

    if (showPrivateStudiosSheet) {
        PrivateStudiosSheet(
            uiState = uiState,
            currentUserId = currentUserId,
            initialInviteCode = prefillInviteCode,
            onDismiss = {
                showPrivateStudiosSheet = false
                prefillInviteCode = ""
            },
            onSelectPublicWall = { viewModel.enterPublicWall() },
            onSelectStudio = { studioId -> viewModel.enterPrivateStudio(studioId) },
            onCreateStudio = { name, tone -> viewModel.createPrivateStudio(name, tone) },
            onJoinByInviteCode = { code -> viewModel.joinStudioByInviteCode(code) },
            onUpdateStudioSettings = { studio, name, tone, enabled, role, regen ->
                viewModel.updateActiveStudioSettings(studio, name, tone, enabled, role, regen)
            },
            onUpdateMemberRole = { studio, uid, role ->
                viewModel.updateStudioMemberRole(studio, uid, role)
            },
            onRemoveMember = { studio, uid ->
                viewModel.removeStudioMember(studio, uid)
            },
            onLeaveStudio = { studio -> viewModel.leaveStudio(studio) },
            onDeleteStudio = { studio -> viewModel.deleteStudio(studio) },
            onExportActivePng = {
                showPrivateStudiosSheet = false
                showPostcardSheet = true
            }
        )
    }

    if (showPostcardSheet) {
        PostcardStudioSheet(
            strokes = strokes,
            camera = viewModel.cameraState.value,
            viewportSizePx = viewportSize,
            surfaceTone = uiState.activeSurfaceTone,
            studioTitle = uiState.activePrivateStudio?.name,
            onDismiss = { showPostcardSheet = false },
            onExportPostcard = { postcardOpts ->
                val ok = PostcardExporter.shareViewportPostcard(
                    context = context,
                    strokes = strokes,
                    camera = viewModel.cameraState.value,
                    viewportSizePx = viewportSize,
                    surfaceTone = uiState.activeSurfaceTone,
                    studioTitle = uiState.activePrivateStudio?.name,
                    options = postcardOpts
                )
                if (!ok) viewModel.showNotice("Unable to export postcard right now.")
            }
        )
    }

    if (showArchiveSheet) {
        WallArchiveSheet(
            onDismiss = { showArchiveSheet = false },
            preloadThumbnails = uiState.performanceSettings.richSurfaceGrain && uiState.performanceSettings.liveWallStream
        )
    }

    if (showSafetySheet) {
        WallSafetySheet(
            artistsOnWall = viewModel.computeOtherWallArtists(strokes),
            blockedUserIds = uiState.profile.blockedUserIds,
            isSubmittingReport = uiState.isSubmittingReport,
            onDismiss = { showSafetySheet = false },
            onLocateArtist = { entry ->
                viewModel.selectMode(if (uiState.wallGazerMode) InteractionMode.PAN else InteractionMode.SELECT)
                viewModel.jumpToWorldPoint(entry.focusCenterX, entry.focusCenterY, 1.25f)
                inspectedIsSelf = false
                inspectedStroke = entry.previewStrokes.lastOrNull()
                inspectedStrokeTool = entry.previewStrokes.lastOrNull()?.tool
                inspectedArtist = entry
            },
            onBlockArtist = { uid, name -> viewModel.blockArtist(uid, name) },
            onUnblockArtist = { uid -> viewModel.unblockArtist(uid) },
            onSubmitReport = { entry, reason, details, alsoBlock ->
                viewModel.reportArtistStroke(entry, reason, details, alsoBlock)
            }
        )
    }

    directReportTarget?.let { target ->
        ReportArtworkDialog(
            entry = target,
            isSubmitting = uiState.isSubmittingReport,
            onDismiss = { directReportTarget = null },
            onSubmit = { reason, details, alsoBlock ->
                viewModel.reportArtistStroke(target, reason, details, alsoBlock)
                if (alsoBlock) {
                    inspectedArtist = null
                    inspectedStroke = null
                }
                directReportTarget = null
            }
        )
    }

    directBlockTarget?.let { target ->
        ConfirmBlockArtistDialog(
            artistName = target.authorName,
            onDismiss = { directBlockTarget = null },
            onConfirm = {
                viewModel.blockArtist(target.userId, target.authorName)
                inspectedArtist = null
                inspectedStroke = null
                directBlockTarget = null
            }
        )
    }

    directModDeleteStroke?.let { stroke ->
        ConfirmModDeleteStrokeDialog(
            authorName = stroke.authorName,
            isBusy = uiState.isPerformingModAction,
            onDismiss = { directModDeleteStroke = null },
            onConfirm = {
                viewModel.moderatorDeleteStroke(stroke.id, stroke.authorName)
                if (inspectedStroke?.id == stroke.id) {
                    inspectedArtist = null
                    inspectedStroke = null
                    selectedArea = null
                }
                directModDeleteStroke = null
            }
        )
    }

    pendingDeleteArea?.let { (strokesToDelete, description) ->
        ConfirmDeleteSelectedStrokesDialog(
            count = strokesToDelete.size,
            description = description,
            isLiveWall = true,
            onDismiss = { pendingDeleteArea = null },
            onConfirm = {
                viewModel.deleteSelectedStrokes(strokesToDelete.map { it.id })
                pendingDeleteArea = null
                selectedArea = null
                inspectedArtist = null
                inspectedStroke = null
            }
        )
    }

    val needsGuidelinesAcceptance = uiState.profileLoaded && !uiState.profile.guidelinesAccepted
    if (needsGuidelinesAcceptance || showGuidelinesViewer) {
        CommunityGuidelinesDialog(
            requireAcceptance = needsGuidelinesAcceptance,
            onAccept = { viewModel.acceptCommunityGuidelines() },
            onDismissOrSignOut = {
                if (needsGuidelinesAcceptance) {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = onSignedOut
                    )
                } else {
                    showGuidelinesViewer = false
                }
            }
        )
    }

    if (showPrivacyPolicySheet) {
        PrivacyPolicySheet(onDismiss = { showPrivacyPolicySheet = false })
    }

    if (showDeleteAccountDialog) {
        val needsPasswordReauth = remember { isCurrentUserEmailPasswordAccount() }
        var deleteDialogError by remember { mutableStateOf<String?>(null) }
        DeleteAccountConfirmDialog(
            isDeleting = uiState.isDeletingAccount,
            requiresPasswordReauth = needsPasswordReauth,
            errorMessage = deleteDialogError,
            onDismiss = {
                deleteDialogError = null
                showDeleteAccountDialog = false
            },
            onConfirmDelete = { password ->
                scope.launch {
                    deleteDialogError = null
                    if (needsPasswordReauth) {
                        viewModel.setDeletingAccount(deleting = true)
                        val reauth = reauthenticateEmailPasswordUser(password)
                        if (reauth.isFailure) {
                            viewModel.setDeletingAccount(deleting = false)
                            deleteDialogError = reauth.exceptionOrNull()?.localizedMessage
                                ?: "Incorrect password. Please try again."
                            return@launch
                        }
                    }
                    val dataDeleted = viewModel.deleteAllFirestoreDataForAccount()
                    if (dataDeleted.isSuccess) {
                        val authDeleted = deleteCurrentAuthAccount(
                            context = context,
                            credentialManager = credentialManager,
                            reauthPassword = password
                        )
                        if (authDeleted.isSuccess) {
                            showDeleteAccountDialog = false
                            onSignedOut()
                        } else {
                            viewModel.setDeletingAccount(
                                deleting = false,
                                errorMessage = authDeleted.exceptionOrNull()?.localizedMessage
                                    ?: "Could not finish deleting auth account."
                            )
                            showDeleteAccountDialog = false
                        }
                    } else {
                        showDeleteAccountDialog = false
                    }
                }
            }
        )
    }
}

@Composable
private fun ModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    compact: Boolean = false
) {
    val showLabel = !compact || selected
    Surface(
        color = if (selected) TerracottaPrimary else CharcoalPanelElevated,
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .minimumInteractiveComponentSize()
            .semantics {
                this.selected = selected
                if (!showLabel) this.contentDescription = label
            }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (showLabel) 10.dp else 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (showLabel) 5.dp else 0.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (showLabel) null else label,
                tint = LimestonePaperLight,
                modifier = Modifier.size(16.dp)
            )
            if (showLabel) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LimestonePaperLight,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ToolDockItem(
    tool: DrawingTool,
    unlocked: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = when {
            selected -> LimestonePaperLight
            unlocked -> CharcoalPanelElevated
            else -> CharcoalPanelElevated.copy(alpha = 0.45f)
        },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                selected -> OchreGold
                unlocked -> Color.White.copy(alpha = 0.08f)
                else -> Color.White.copy(alpha = 0.04f)
            }
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag("dock_tool_${tool.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (unlocked) toolIcon(tool) else Icons.Filled.Lock,
                contentDescription = tool.displayName,
                tint = when {
                    selected -> EspressoInk
                    unlocked -> LimestonePaperLight
                    else -> LimestonePaperLight.copy(alpha = 0.42f)
                },
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = tool.shortName,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = when {
                    selected -> EspressoInk
                    unlocked -> LimestonePaperLight
                    else -> LimestonePaperLight.copy(alpha = 0.45f)
                }
            )
        }
    }
}

@Composable
private fun LiveSectorZoomText(cameraState: StateFlow<CameraState>) {
    val labelFlow = remember(cameraState) {
        cameraState.map { cam ->
            val sx = WallSectorMath.sectorCoord(cam.centerX)
            val sy = WallSectorMath.sectorCoord(cam.centerY)
            "S($sx,$sy)"
        }.distinctUntilChanged()
    }
    val initialCam = remember(cameraState) { cameraState.value }
    val label by labelFlow.collectAsStateWithLifecycle(
        initialValue = "S(${WallSectorMath.sectorCoord(initialCam.centerX)},${WallSectorMath.sectorCoord(initialCam.centerY)})"
    )
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = EspressoInk
    )
}

@Composable
private fun LiveZoomPercentChip(
    cameraState: StateFlow<CameraState>,
    onClick: () -> Unit
) {
    val pctFlow = remember(cameraState) {
        cameraState.map { (it.zoom * 100f).roundToInt() }.distinctUntilChanged()
    }
    val zoomPercent by pctFlow.collectAsStateWithLifecycle(
        initialValue = (cameraState.value.zoom * 100f).roundToInt()
    )
    Text(
        text = "$zoomPercent%",
        style = MaterialTheme.typography.labelSmall,
        color = TerracottaPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = "Reset zoom to 100%, currently $zoomPercent%" }
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("zoom_reset_button")
    )
}

@Composable
private fun CameraBoundWallCanvas(
    cameraState: StateFlow<CameraState>,
    strokes: List<WallStroke>,
    draftPoints: List<com.example.data.StrokePoint>,
    draftSeed: Long,
    selectedTool: DrawingTool,
    selectedColorArgb: Long,
    strokeWidth: Float,
    strokeOpacity: Float,
    strokeBlendMode: com.example.data.StrokeBlendMode,
    spatialIndex: SpatialStrokeIndex,
    interactionMode: InteractionMode,
    highlightedStrokeIds: Set<String>,
    selectedAreaWorldBounds: FloatArray?,
    allowInspectInPan: Boolean,
    richSurfaceGrain: Boolean,
    frostedOverlays: Boolean,
    gridStyle: WallGridStyle,
    surfaceTone: com.example.data.StudioSurfaceTone,
    activeStencil: com.example.data.StencilMask?,
    onUpdateStencil: (com.example.data.StencilMask) -> Unit,
    activeGuide: com.example.data.DraftingGuide?,
    onUpdateGuide: (com.example.data.DraftingGuide) -> Unit,
    onInspectTap: (com.example.data.StrokePoint) -> Unit,
    onSelectWorldRect: (Float, Float, Float, Float) -> Unit,
    onViewportSizeChanged: (IntSize) -> Unit,
    onBeginStroke: (com.example.data.StrokePoint) -> Unit,
    onExtendStroke: (com.example.data.StrokePoint) -> Unit,
    onFinishStroke: () -> Unit,
    onCancelDraft: () -> Unit,
    onStrokeSoundBegin: (Float, Float, Float) -> Unit,
    onStrokeSoundMove: (Float, Float, Float) -> Unit,
    onStrokeSoundEnd: () -> Unit,
    onPanDelta: (Float, Float) -> Unit,
    onPanFling: (Float, Float) -> Unit,
    onCancelCameraMotion: () -> Unit,
    onZoomGesture: (Float, Float, Float) -> Unit,
    onZoomToWorldRect: (Float, Float, Float, Float, Float, Float) -> Unit,
    onStylusDetected: (() -> Unit)? = null,
    onAdjustBrushSize: ((Float) -> Unit)? = null,
    onAdjustBrushOpacity: ((Float) -> Unit)? = null
) {
    val camera by cameraState.collectAsStateWithLifecycle()
    InfiniteWallCanvas(
        strokes = strokes,
        draftPoints = draftPoints,
        draftSeed = draftSeed,
        selectedTool = selectedTool,
        selectedColorArgb = selectedColorArgb,
        strokeWidth = strokeWidth,
        strokeOpacity = strokeOpacity,
        strokeBlendMode = strokeBlendMode,
        spatialIndex = spatialIndex,
        camera = camera,
        interactionMode = interactionMode,
        highlightedStrokeIds = highlightedStrokeIds,
        selectedAreaWorldBounds = selectedAreaWorldBounds,
        allowInspectInPan = allowInspectInPan,
        richSurfaceGrain = richSurfaceGrain,
        frostedOverlays = frostedOverlays,
        gridStyle = gridStyle,
        surfaceTone = surfaceTone,
        activeStencil = activeStencil,
        onUpdateStencil = onUpdateStencil,
        activeGuide = activeGuide,
        onUpdateGuide = onUpdateGuide,
        onInspectTap = onInspectTap,
        onSelectWorldRect = onSelectWorldRect,
        onViewportSizeChanged = onViewportSizeChanged,
        onBeginStroke = onBeginStroke,
        onExtendStroke = onExtendStroke,
        onFinishStroke = onFinishStroke,
        onCancelDraft = onCancelDraft,
        onStrokeSoundBegin = onStrokeSoundBegin,
        onStrokeSoundMove = onStrokeSoundMove,
        onStrokeSoundEnd = onStrokeSoundEnd,
        onPanDelta = onPanDelta,
        onPanFling = onPanFling,
        onCancelCameraMotion = onCancelCameraMotion,
        onZoomGesture = onZoomGesture,
        onZoomToWorldRect = onZoomToWorldRect,
        onStylusDetected = onStylusDetected,
        onAdjustBrushSize = onAdjustBrushSize,
        onAdjustBrushOpacity = onAdjustBrushOpacity
    )
}

@Composable
private fun CameraBoundWallMinimap(
    cameraState: StateFlow<CameraState>,
    visible: Boolean,
    strokes: List<WallStroke>,
    spatialIndex: SpatialStrokeIndex,
    viewportSizePx: IntSize,
    isWideScreen: Boolean,
    onNavigateToWorld: (Float, Float) -> Unit,
    onGlideToWorld: (Float, Float) -> Unit,
    onJumpOrigin: () -> Unit,
    onCenterArtwork: () -> Unit,
    onRandomArtwork: () -> Unit,
    onDismiss: () -> Unit,
    freshInkPulses: List<FreshInkPulse>,
    modifier: Modifier = Modifier
) {
    var observedCamera by remember { mutableStateOf(cameraState.value) }
    LaunchedEffect(visible, cameraState) {
        if (visible) {
            cameraState.collect { observedCamera = it }
        }
    }
    WallMinimap(
        visible = visible,
        strokes = strokes,
        camera = observedCamera,
        viewportSizePx = viewportSizePx,
        isWideScreen = isWideScreen,
        onNavigateToWorld = onNavigateToWorld,
        onGlideToWorld = onGlideToWorld,
        onJumpOrigin = onJumpOrigin,
        onCenterArtwork = onCenterArtwork,
        onRandomArtwork = onRandomArtwork,
        onDismiss = onDismiss,
        freshInkPulses = freshInkPulses,
        spatialIndex = spatialIndex,
        modifier = modifier
    )
}

@Composable
private fun CameraBoundFrontierPill(
    cameraState: StateFlow<CameraState>,
    strokes: List<WallStroke>,
    enabled: Boolean,
    onJumpNearestArt: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val cam by cameraState.collectAsStateWithLifecycle()
    val check = remember(cam.centerX, cam.centerY, strokes) {
        WallSectorMath.checkStrokeFrontier(cam.centerX, cam.centerY, strokes)
    }
    AnimatedVisibility(
        visible = !check.allowed,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Surface(
            onClick = { onJumpNearestArt(check.nearestCenterX, check.nearestCenterY) },
            color = CharcoalPanel.copy(alpha = 0.94f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, TerracottaPrimary.copy(alpha = 0.6f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("frontier_boundary_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = PubWallIcons.Explore,
                    contentDescription = null,
                    tint = OchreGold,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.frontier_pill_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = LimestonePaperLight.copy(alpha = 0.88f)
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelSmall,
                    color = LimestonePaperLight.copy(alpha = 0.45f)
                )
                Text(
                    text = stringResource(R.string.frontier_pill_cta),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = OchreGold
                )
                Icon(
                    imageVector = PubWallIcons.ChevronRight,
                    contentDescription = null,
                    tint = OchreGold,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

