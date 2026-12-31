package com.example.ui.guest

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import com.example.ui.theme.PubWallIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.DeepLinkSpot
import com.example.R
import com.example.audio.StudioSoundEngine
import com.example.data.AtelierPalette
import com.example.data.DrawingTool
import com.example.data.LocalDeviceWallStore
import com.example.data.MAX_FRONTIER_SECTORS
import com.example.data.MAX_STROKES_PER_HOUR
import com.example.data.PendingTrialStroke
import com.example.data.PerformanceSettings
import com.example.data.QuotaClock
import com.example.data.SavedCorner
import com.example.data.SectorSummary
import com.example.data.SpatialStrokeIndex
import com.example.data.StrokeBlendMode
import com.example.data.StrokeHitTester
import com.example.data.StrokePoint
import com.example.data.StrokeSimplifier
import com.example.data.WallRepository
import com.example.data.WallSectorMath
import com.example.data.WallStroke
import com.example.data.WallStrokeCacheStore
import com.example.data.WallStrokeDeltaBatch
import com.example.data.WallStrokeMerger
import com.example.ui.auth.PubWallSignInSheet
import com.example.ui.auth.SignInContextReason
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
import com.example.ui.canvas.SvgStrokeExporter
import com.example.ui.canvas.SelectedAreaInspectorCard
import com.example.ui.canvas.SelectedWallArea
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
import com.example.ui.components.isServerQuotaExceededError
import com.example.ui.components.rememberHudFlowFadeController
import com.example.ui.sheets.ClearLocalDataConfirmDialog
import com.example.ui.sheets.CommunityGuidelinesDialog
import com.example.ui.sheets.KeyboardShortcutsSheet
import com.example.ui.sheets.LocalArtistStudioSheet
import com.example.ui.sheets.PostcardStudioSheet
import com.example.ui.sheets.PrivacyPolicySheet
import com.example.ui.sheets.WallArchiveSheet
import com.example.ui.sheets.WallAtlasSheet
import com.example.ui.sheets.toolIcon
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CharcoalPanelElevated
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import com.example.viewmodel.InteractionMode
import com.example.viewmodel.WallViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

enum class GuestWallMode {
    TRY_NOW,
    WALL_GAZER
}

/**
 * Full on-device PubWall canvas with persistent device-cookie stroke tracking
 * (30 strokes/hour quota, daily streaks, tool unlocks, persistent strokes & viewport).
 * Google Sign-In is completely optional and available anytime in 1 tap to sync with the
 * live shared cloud wall. Makes zero Firestore calls while signed out.
 */
@Composable
fun GuestWallScreen(
    localStore: LocalDeviceWallStore,
    sharedCredentialManager: CredentialManager? = null,
    initialMode: GuestWallMode = GuestWallMode.TRY_NOW,
    performanceSettings: PerformanceSettings = PerformanceSettings.Full,
    onUpdatePerformanceSettings: (PerformanceSettings) -> Unit = {},
    deepLinkSpot: DeepLinkSpot? = null,
    onConsumeDeepLinkSpot: (DeepLinkSpot) -> Unit = {},
    incomingStudioInviteCode: String? = null,
    onSignedInFromGuest: (startInGazerMode: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = sharedCredentialManager ?: remember(context) { CredentialManager.create(context) }
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val soundEngine = remember { StudioSoundEngine() }

    LaunchedEffect(performanceSettings.studioSoundEnabled, performanceSettings.studioSoundVolume) {
        soundEngine.setVolume(performanceSettings.studioSoundVolume)
        soundEngine.setEnabled(performanceSettings.studioSoundEnabled)
    }

    var isAppInForeground by remember { mutableStateOf(true) }
    var allowLiveCloudStreams by remember { mutableStateOf(true) }

    LaunchedEffect(isAppInForeground) {
        if (isAppInForeground) {
            allowLiveCloudStreams = true
        } else {
            delay(60_000L)
            allowLiveCloudStreams = false
        }
    }

    val hudFade = rememberHudFlowFadeController(animationsEnabled = performanceSettings.animationsEnabled)

    DisposableEffect(lifecycleOwner, soundEngine, hudFade) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isAppInForeground = true
                Lifecycle.Event.ON_PAUSE -> {
                    soundEngine.endStroke()
                    hudFade.wakeNow()
                }
                Lifecycle.Event.ON_STOP -> {
                    soundEngine.endStroke()
                    hudFade.wakeNow()
                    isAppInForeground = false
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

    var localState by remember(localStore) { mutableStateOf(localStore.loadProfileStateOnly()) }
    var savedCorners by remember(localStore) { mutableStateOf<List<SavedCorner>>(emptyList()) }
    var recentMarks by remember(localStore) { mutableStateOf<List<com.example.data.RecentMarkSpot>>(emptyList()) }
    var hasUserEditedMedium by remember(localStore) { mutableStateOf(false) }
    var stylusDetected by remember { mutableStateOf(false) }
    var isStrolling by remember { mutableStateOf(false) }
    val strollVisitedSectors = remember { mutableListOf<String>() }
    var lastStrollStopKey by remember { mutableStateOf<String?>(null) }
    var hideGazerHud by remember { mutableStateOf(false) }
    var isStrollHudAutoHidden by remember { mutableStateOf(false) }
    var strollActivityTick by remember { mutableIntStateOf(0) }
    var showGazerHudHint by remember { mutableStateOf(false) }
    var lastHiddenGazerTapMs by remember { mutableLongStateOf(0L) }
    var lastHiddenGazerTapX by remember { mutableFloatStateOf(0f) }
    var lastHiddenGazerTapY by remember { mutableFloatStateOf(0f) }
    var inspectedStroke by remember { mutableStateOf<WallStroke?>(null) }
    var isRefreshingWall by remember { mutableStateOf(false) }
    var guestMode by remember(initialMode) { mutableStateOf(initialMode) }
    var interactionMode by remember(initialMode) {
        mutableStateOf(
            if (initialMode == GuestWallMode.WALL_GAZER) InteractionMode.PAN else InteractionMode.DRAW
        )
    }

    val initialTool = remember(localState.profile.selectedTool) {
        val saved = DrawingTool.fromId(localState.profile.selectedTool)
        if (saved.isUnlocked(localState.profile.totalStrokes, localState.profile.activeDays)) {
            saved
        } else {
            DrawingTool.GRAPHITE_PENCIL
        }
    }
    val initialMediumSettings = remember(initialTool) {
        com.example.data.MediumBrushSettings.defaultFor(initialTool)
    }
    var selectedTool by remember { mutableStateOf(initialTool) }
    var selectedColorArgb by remember { mutableLongStateOf(localState.profile.selectedColor) }
    var strokeWidth by remember { mutableFloatStateOf(initialMediumSettings.width) }
    var strokeOpacity by remember { mutableFloatStateOf(initialMediumSettings.opacity) }
    var selectedBlendMode by remember { mutableStateOf(initialMediumSettings.blendMode) }

    LaunchedEffect(localStore) {
        withFrameNanos { }
        val (typedState, typedCorners) = withContext(Dispatchers.IO) {
            localStore.loadState() to localStore.loadLocalBookmarks()
        }
        val (typedMarks, typedMedium) = withContext(Dispatchers.IO) {
            localStore.loadRecentMarks("public") to localStore.loadMediumSettings(initialTool)
        }
        if (localState.strokes.isEmpty() && typedState.strokes.isNotEmpty()) {
            localState = typedState.copy(profile = localState.profile)
        }
        if (savedCorners.isEmpty() && typedCorners.isNotEmpty()) {
            savedCorners = typedCorners
        }
        if (recentMarks.isEmpty() && typedMarks.isNotEmpty()) {
            recentMarks = typedMarks
        }
        if (!hasUserEditedMedium && selectedTool == initialTool) {
            strokeWidth = typedMedium.width
            strokeOpacity = typedMedium.opacity
            selectedBlendMode = typedMedium.blendMode
        }
    }
    val redoStack = remember { mutableStateListOf<PendingTrialStroke>() }
    val cameraState = remember {
        MutableStateFlow(
            CameraState(
                centerX = localState.profile.lastViewportX.toFloat(),
                centerY = localState.profile.lastViewportY.toFloat(),
                zoom = localState.profile.lastViewportZoom.toFloat()
                    .coerceIn(WallViewModel.MIN_ZOOM, WallViewModel.MAX_ZOOM)
            )
        )
    }
    val draftPoints = remember { mutableStateListOf<StrokePoint>() }
    var draftSeed by remember { mutableLongStateOf(0L) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    var currentHourBucket by remember { mutableLongStateOf(QuotaClock.currentHourBucket()) }
    var showNavTip by remember(localStore) { mutableStateOf(!localStore.isNavTipDismissed()) }
    var secondsUntilQuotaReset by remember { mutableIntStateOf(QuotaClock.secondsUntilNextHour()) }

    var showPigmentDrawer by remember { mutableStateOf(false) }
    var showStudioSheet by remember { mutableStateOf(false) }
    var showAtlasSheet by remember { mutableStateOf(false) }
    var showArchiveSheet by remember { mutableStateOf(false) }
    var showGuidelinesViewer by remember { mutableStateOf(false) }
    var showPrivacyPolicySheet by remember { mutableStateOf(false) }
    var showShortcutsSheet by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showMinimap by remember { mutableStateOf(false) }
    var gridStyle by remember(localStore) {
        mutableStateOf(WallGridStyle.fromId(localStore.loadGridStyleId()))
    }
    var gridNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(gridNotice) {
        if (gridNotice != null) {
            delay(1800L)
            gridNotice = null
        }
    }
    var isSigningIn by remember { mutableStateOf(false) }
    var newlyUnlockedTool by remember { mutableStateOf<DrawingTool?>(null) }
    var newlyUnlockedMasterPigments by remember { mutableStateOf(false) }
    var activeStencil by remember { mutableStateOf<com.example.data.StencilMask?>(null) }
    var activeGuide by remember { mutableStateOf<com.example.data.DraftingGuide?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeActionLabel by remember { mutableStateOf<String?>(null) }
    var noticeActionTarget by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var sessionLocalStrokes by remember { mutableIntStateOf(0) }
    var signInNudgeDismissedAtMs by remember(localStore) {
        mutableStateOf(localStore.getSignInNudgeDismissedAtMs())
    }
    var showLocalNudgeDialog by remember { mutableStateOf(false) }
    var showSignInSheet by remember { mutableStateOf(false) }
    var showPostcardSheet by remember { mutableStateOf(false) }
    var signInSheetReason by remember { mutableStateOf(SignInContextReason.DEFAULT) }

    val isGazer = guestMode == GuestWallMode.WALL_GAZER

    // Restore hidden HUD first, or exit Wall Gazer on back press instead of leaving the app immediately
    BackHandler(enabled = isGazer) {
        if (hideGazerHud) {
            hideGazerHud = false
        } else {
            guestMode = GuestWallMode.TRY_NOW
            interactionMode = InteractionMode.DRAW
        }
    }

    // Live 1-second hourly quota clock ticker (paused while backgrounded)
    LaunchedEffect(isAppInForeground) {
        if (!isAppInForeground) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            currentHourBucket = QuotaClock.currentHourBucket(now)
            secondsUntilQuotaReset = QuotaClock.secondsUntilNextHour(now)
            delay(1000L)
        }
    }

    var hasUserMovedCamera by remember { mutableStateOf(false) }
    var hasAppliedFrontierSpawn by remember { mutableStateOf(false) }
    val initialWantsFrontierSpawn = remember(localStore, performanceSettings.frontierSpawnEveryVisit) {
        performanceSettings.frontierSpawnEveryVisit || !localStore.hasSavedViewport()
    }

    // Debounced camera persistence to device storage (only after user interaction or frontier landing)
    LaunchedEffect(hasUserMovedCamera, hasAppliedFrontierSpawn) {
        if (!hasUserMovedCamera && !hasAppliedFrontierSpawn) return@LaunchedEffect
        cameraState.collectLatest { cam ->
            delay(700L)
            localStore.markViewportSaved()
            localState = localStore.updatePreferences(
                viewportX = cam.centerX,
                viewportY = cam.centerY,
                viewportZoom = cam.zoom
            )
        }
    }

    // Auto-clear transient status notices
    LaunchedEffect(notice, noticeActionLabel) {
        if (notice != null) {
            delay(if (noticeActionLabel != null) 5600L else 3800L)
            notice = null
            noticeActionLabel = null
            noticeActionTarget = null
        }
    }

    val profile = localState.profile
    val strokesRemaining = profile.remainingStrokesInBucket(currentHourBucket)
    val isQuotaExhausted = strokesRemaining <= 0

    val publicWallRepository = remember(context) { WallRepository(context) }
    val strokeCacheStore = remember(context) { WallStrokeCacheStore(context) }
    var publicWallStrokes by remember { mutableStateOf<List<WallStroke>>(emptyList()) }
    var sectorStrokeCache by remember { mutableStateOf<Map<String, List<WallStroke>>>(emptyMap()) }
    var activeSectorStrokes by remember { mutableStateOf<List<WallStroke>>(emptyList()) }
    var strokeAdmireCache by remember { mutableStateOf<Map<String, Pair<Int, Long>>>(emptyMap()) }
    var wallWatermarkMs by remember { mutableLongStateOf(0L) }
    var wallSeedGeneratedAt by remember { mutableStateOf("") }
    var wallSeedStrokeCount by remember { mutableIntStateOf(0) }
    var wallSeedCheckedAtMs by remember { mutableLongStateOf(0L) }
    var needsSeedReconcile by remember { mutableStateOf(false) }
    var wallCacheHydrated by remember { mutableStateOf(false) }
    var isPublicWallCapped by remember { mutableStateOf(false) }
    var hasInitializedPublicIds by remember { mutableStateOf(false) }
    var knownPublicIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var freshInkPulses by remember { mutableStateOf<List<FreshInkPulse>>(emptyList()) }
    var presenceNibs by remember { mutableStateOf<List<PresenceNib>>(emptyList()) }
    var cameraGlideJob by remember { mutableStateOf<Job?>(null) }

    val animationsOn = performanceSettings.animationsEnabled
    val liveWallOn = performanceSettings.liveWallStream
    val floatingNibsOn = performanceSettings.floatingNibsEnabled
    val liveAdmiresOn = performanceSettings.liveAdmiresStream

    LaunchedEffect(animationsOn, liveWallOn, floatingNibsOn) {
        if (!animationsOn || !liveWallOn) {
            freshInkPulses = emptyList()
            presenceNibs = emptyList()
        } else if (!floatingNibsOn) {
            presenceNibs = emptyList()
        }
    }

    val latestAnimationsOn by rememberUpdatedState(animationsOn)
    val latestFloatingNibsOn by rememberUpdatedState(floatingNibsOn)
    var serverQuotaExceeded by remember { mutableStateOf(false) }
    var serverQuotaDismissed by remember { mutableStateOf(false) }
    var guestCacheSaveJob by remember { mutableStateOf<Job?>(null) }

    fun applyGuestDeltaBatch(batch: WallStrokeDeltaBatch, emitPulses: Boolean) {
        if (serverQuotaExceeded && (batch.addedOrModified.isNotEmpty() || batch.isBootstrap)) {
            serverQuotaExceeded = false
            serverQuotaDismissed = false
        }
        val prevKnown = knownPublicIds
        val nextList = if (batch.isBootstrap) {
            isPublicWallCapped = batch.addedOrModified.size >= WallRepository.WALL_GLOBAL_BOOTSTRAP_LIMIT.toInt()
            batch.addedOrModified
        } else {
            WallStrokeCacheStore.mergeDelta(
                existing = publicWallStrokes,
                addedOrModified = batch.addedOrModified,
                removedIds = batch.removedIds
            )
        }
        publicWallStrokes = nextList
        wallWatermarkMs = WallStrokeCacheStore.computeWatermarkMs(nextList, wallWatermarkMs)
        val currentIds = nextList.map { it.id }.toSet()
        if (!hasInitializedPublicIds || batch.isBootstrap || !emitPulses || !latestAnimationsOn) {
            knownPublicIds = currentIds
            hasInitializedPublicIds = true
        } else {
            val now = System.currentTimeMillis()
            val newlyArrived = batch.addedOrModified.filter {
                it.id !in prevKnown && WallStrokeMerger.isFreshLiveStroke(it, now)
            }
            knownPublicIds = currentIds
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
                if (latestFloatingNibsOn) {
                    presenceNibs = PresenceNibBatcher.ingest(presenceNibs, newlyArrived, now)
                }
            }
        }
        if (batch.addedOrModified.isNotEmpty() || batch.removedIds.isNotEmpty() || batch.isBootstrap) {
            val snapshot = nextList
            val wm = wallWatermarkMs
            val gen = wallSeedGeneratedAt
            val seedCount = wallSeedStrokeCount
            val chk = wallSeedCheckedAtMs
            guestCacheSaveJob?.cancel()
            guestCacheSaveJob = scope.launch {
                delay(1_200L)
                strokeCacheStore.saveCache(
                    seedGeneratedAt = gen,
                    seedCheckedAtMs = chk,
                    watermarkMs = wm,
                    strokes = snapshot,
                    seedStrokeCount = seedCount
                )
            }
        }
    }

    // Step 1 + 2: Hydrate from on-device cache & zero-read CDN archive index / wall-seed.json before opening Firestore
    LaunchedEffect(strokeCacheStore, publicWallRepository) {
        withFrameNanos { }
        delay(80L)
        strokeCacheStore.loadCache()?.let { cached ->
            if (cached.strokes.isNotEmpty()) {
                wallSeedGeneratedAt = cached.seedGeneratedAt
                wallSeedStrokeCount = cached.seedStrokeCount
                wallSeedCheckedAtMs = cached.seedCheckedAtMs
                needsSeedReconcile = cached.needsSeedReconcile
                wallWatermarkMs = cached.watermarkMs
                publicWallStrokes = cached.strokes
                knownPublicIds = cached.strokes.map { it.id }.toSet()
                hasInitializedPublicIds = true
                isPublicWallCapped = false
            }
        }

        val reconcilingLegacyCache = needsSeedReconcile
        strokeCacheStore.fetchCdnSeedIfNeeded(
            currentSeedGeneratedAt = wallSeedGeneratedAt,
            currentSeedCheckedAtMs = wallSeedCheckedAtMs,
            hasExistingStrokes = publicWallStrokes.isNotEmpty(),
            existingStrokeCount = publicWallStrokes.size,
            needsReconcile = reconcilingLegacyCache,
            force = false
        )?.let { seed ->
            wallSeedGeneratedAt = seed.seedGeneratedAt
            wallSeedStrokeCount = seed.seedStrokeCount
            wallSeedCheckedAtMs = seed.seedCheckedAtMs
            needsSeedReconcile = false
            if (seed.strokes.isNotEmpty()) {
                val merged = WallStrokeCacheStore.mergeSeedBaseline(
                    seedStrokes = seed.strokes,
                    seedWatermarkMs = seed.watermarkMs,
                    existingStrokes = publicWallStrokes
                )
                publicWallStrokes = merged
                wallWatermarkMs = if (reconcilingLegacyCache && seed.watermarkMs > 0L) {
                    seed.watermarkMs
                } else {
                    WallStrokeCacheStore.computeWatermarkMs(merged, seed.watermarkMs)
                }
                knownPublicIds = merged.map { it.id }.toSet()
                hasInitializedPublicIds = true
                isPublicWallCapped = false
                strokeCacheStore.saveCache(
                    seedGeneratedAt = wallSeedGeneratedAt,
                    seedCheckedAtMs = wallSeedCheckedAtMs,
                    watermarkMs = wallWatermarkMs,
                    strokes = merged,
                    seedStrokeCount = wallSeedStrokeCount
                )
            }
        }

        if (publicWallStrokes.isEmpty()) {
            val fetched = publicWallRepository.fetchPublicWallStrokesDeltaOnce(sinceMs = 0L)
            fetched.onSuccess { batch ->
                applyGuestDeltaBatch(batch, emitPulses = false)
            }.onFailure { err ->
                if (err.isServerQuotaExceededError()) {
                    serverQuotaExceeded = true
                    serverQuotaDismissed = false
                }
            }
        }
        wallCacheHydrated = true
    }

    // Step 3: Stream ONLY live deltas (`createdAt > wallWatermarkMs - 5s`) when liveWallOn & foreground
    LaunchedEffect(publicWallRepository, wallCacheHydrated, liveWallOn, allowLiveCloudStreams) {
        if (!wallCacheHydrated || !liveWallOn || !allowLiveCloudStreams) return@LaunchedEffect
        val sinceMs = wallWatermarkMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        publicWallRepository.observePublicWallStrokesDelta(
            sinceMs = sinceMs,
            onError = { err ->
                if (err.isServerQuotaExceededError()) {
                    serverQuotaExceeded = true
                    serverQuotaDismissed = false
                }
            }
        ).collect { batch ->
            applyGuestDeltaBatch(batch, emitPulses = true)
        }
    }

    // Debounced on-demand sector-chunked loader (only active if cold bootstrap hit 1,200 cap)
    LaunchedEffect(publicWallRepository, viewportSize, isPublicWallCapped, allowLiveCloudStreams, isStrolling) {
        if (!isPublicWallCapped || !allowLiveCloudStreams || isStrolling) return@LaunchedEffect
        cameraState.collectLatest { cam ->
            delay(550L)
            val visibleIds = WallSectorMath.visibleSectorIds(
                centerX = cam.centerX,
                centerY = cam.centerY,
                zoom = cam.zoom,
                viewportWidthPx = if (viewportSize.width > 0) viewportSize.width.toFloat() else 1080f,
                viewportHeightPx = if (viewportSize.height > 0) viewportSize.height.toFloat() else 2200f,
                maxSectors = 3
            )
            val missing = visibleIds.filter { it !in sectorStrokeCache }
            if (missing.isEmpty()) return@collectLatest
            val fetched = coroutineScope {
                missing.map { chunkId ->
                    async {
                        publicWallRepository.fetchSectorStrokes(chunkId = chunkId)
                            .getOrNull()
                            ?.let { chunkId to it }
                    }
                }.awaitAll().filterNotNull().toMap()
            }
            if (fetched.isNotEmpty()) {
                sectorStrokeCache = WallStrokeMerger.putLru(sectorStrokeCache, fetched)
            }
        }
    }

    // Frontier Spawn: land first-time visitors (or opt-in regulars) near an active neighborhood
    LaunchedEffect(
        publicWallStrokes,
        initialWantsFrontierSpawn,
        hasAppliedFrontierSpawn,
        hasUserMovedCamera,
        deepLinkSpot
    ) {
        if (!initialWantsFrontierSpawn || hasAppliedFrontierSpawn || hasUserMovedCamera || deepLinkSpot != null) {
            return@LaunchedEffect
        }
        if (publicWallStrokes.isEmpty()) return@LaunchedEffect
        val (fx, fy) = WallViewModel.pickFrontierSpawnPoint(publicWallStrokes)
        hasAppliedFrontierSpawn = true
        cameraState.value = CameraState(centerX = fx, centerY = fy, zoom = 1f)
        localStore.markViewportSaved()
        val sx = WallSectorMath.sectorCoord(fx)
        val sy = WallSectorMath.sectorCoord(fy)
        notice = "Landed on the frontier · Sector ($sx, $sy)"
    }

    // Scoped per-stroke admire loader (0 reads on startup/Studio; 1 COUNT() read per newly inspected public stroke)
    LaunchedEffect(publicWallRepository, liveAdmiresOn, inspectedStroke?.id) {
        if (!liveAdmiresOn) {
            strokeAdmireCache = emptyMap()
        } else {
            val stroke = inspectedStroke
            val strokeId = stroke?.id?.trim().orEmpty()
            if (strokeId.isNotBlank() && !strokeId.startsWith("loc_")) {
                val now = System.currentTimeMillis()
                val cached = strokeAdmireCache[strokeId]
                if (cached == null || (now - cached.second) >= 300_000L) {
                    publicWallRepository.fetchStrokeAdmireSummary(strokeId = strokeId)
                        .onSuccess { summary ->
                            strokeAdmireCache = strokeAdmireCache + (strokeId to (summary.count to System.currentTimeMillis()))
                        }
                        .onFailure { err ->
                            if (err.isServerQuotaExceededError()) {
                                serverQuotaExceeded = true
                                serverQuotaDismissed = false
                            }
                        }
                }
            }
        }
    }

    val admireCountByStroke = remember(strokeAdmireCache) {
        strokeAdmireCache.mapValues { it.value.first }
    }

    val mergedPublicCloudStrokes = remember(publicWallStrokes, sectorStrokeCache, activeSectorStrokes) {
        WallStrokeMerger.merge(
            globalStrokes = publicWallStrokes,
            sectorCache = sectorStrokeCache,
            focusedSectorStrokes = activeSectorStrokes
        )
    }

    val localWallStrokes = remember(localState.strokes, profile.artistName, localState.deviceId) {
        localState.strokes.map { stroke ->
            stroke.toLocalWallStroke().copy(
                userId = localState.deviceId,
                authorName = profile.artistName
            )
        }
    }
    val displayedWallStrokes = remember(isGazer, mergedPublicCloudStrokes, localWallStrokes) {
        if (isGazer) {
            mergedPublicCloudStrokes.ifEmpty { localWallStrokes }
        } else {
            mergedPublicCloudStrokes + localWallStrokes
        }
    }
    val spatialIndexRef = remember { arrayOfNulls<SpatialStrokeIndex>(1) }
    val spatialIndex = remember(displayedWallStrokes) {
        SpatialStrokeIndex.updateFrom(spatialIndexRef[0], displayedWallStrokes).also {
            spatialIndexRef[0] = it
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
    LaunchedEffect(isGazer, showStudioSheet, showAtlasSheet, showArchiveSheet, showGuidelinesViewer, showPrivacyPolicySheet, showShortcutsSheet, showClearDataDialog, showSignInSheet) {
        if (isGazer || showStudioSheet || showAtlasSheet || showArchiveSheet || showGuidelinesViewer || showPrivacyPolicySheet || showShortcutsSheet || showClearDataDialog || showSignInSheet) {
            hudFade.wakeNow()
        }
    }

    fun openSignInSheet(reason: SignInContextReason = SignInContextReason.DEFAULT) {
        if (isSigningIn) return
        isStrolling = false
        notice = null
        signInSheetReason = reason
        showSignInSheet = true
    }

    var promptedInviteCode by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(incomingStudioInviteCode) {
        val code = incomingStudioInviteCode?.trim()
        if (!code.isNullOrBlank() && promptedInviteCode != code) {
            promptedInviteCode = code
            openSignInSheet(SignInContextReason.PRIVATE_STUDIO_INVITE)
        }
    }

    fun persistCurrentMediumSettings(
        tool: DrawingTool = selectedTool,
        width: Float = strokeWidth,
        opacity: Float = strokeOpacity,
        blend: StrokeBlendMode = selectedBlendMode
    ) {
        hasUserEditedMedium = true
        localStore.saveMediumSettings(
            tool,
            com.example.data.MediumBrushSettings(width, opacity, blend)
        )
    }

    fun clearUnlockCelebrationIfUsed(
        tool: DrawingTool? = null,
        colorArgb: Long? = null,
        hasStencil: Boolean = false,
        hasGuide: Boolean = false
    ) {
        if (newlyUnlockedTool == null && !newlyUnlockedMasterPigments) return
        val unlocked = newlyUnlockedTool
        val includesMaster = newlyUnlockedMasterPigments || unlocked == DrawingTool.GOUACHE_PAINT
        val matched = (unlocked != null && (
            (unlocked.isSecretKit && (tool?.isSecretKit == true || hasStencil)) ||
                (unlocked.isDraftingKit && (tool?.isDraftingKit == true || hasGuide)) ||
                (tool != null && tool == unlocked)
            )) || (includesMaster && colorArgb != null && AtelierPalette.isMasterPigment(colorArgb))
        if (matched) {
            newlyUnlockedTool = null
            newlyUnlockedMasterPigments = false
        }
    }

    fun selectAndPersistTool(tool: DrawingTool) {
        if (!tool.isUnlocked(profile.totalStrokes, profile.activeDays)) {
            notice = "Unlock ${tool.displayName} with ${tool.unlockRequirementText()}."
            return
        }
        hasUserEditedMedium = true
        val remembered = localStore.loadMediumSettings(tool)
        selectedTool = tool
        strokeWidth = remembered.width
        strokeOpacity = remembered.opacity
        selectedBlendMode = remembered.blendMode
        interactionMode = InteractionMode.DRAW
        localState = localStore.updatePreferences(selectedTool = tool)
        clearUnlockCelebrationIfUsed(tool = tool)
        if (tool.isSprayTool) {
            soundEngine.playCanRattle()
        } else {
            soundEngine.playStudioTick()
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun resetCurrentMediumToDefaults() {
        hasUserEditedMedium = true
        val defaults = localStore.resetMediumSettings(selectedTool)
        strokeWidth = defaults.width
        strokeOpacity = defaults.opacity
        selectedBlendMode = defaults.blendMode
        notice = "Reset ${selectedTool.shortName} to default settings."
        soundEngine.playStudioTick()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun performLocalUndo() {
        if (localState.strokes.isEmpty() || isGazer) return
        val (updated, removed) = localStore.undoLastStrokeWithRemoved()
        localState = updated
        if (removed != null) {
            redoStack.add(removed)
            while (redoStack.size > 30) redoStack.removeAt(0)
        }
        notice = "Undid last stroke and refunded quota."
    }

    fun performLocalRedo() {
        if (redoStack.isEmpty() || isGazer) return
        if (isQuotaExhausted) {
            notice = "Hourly stroke quota reached. Wait for quota to recharge before redoing."
            return
        }
        val wasMasterUnlocked = AtelierPalette.isMasterPaletteUnlocked(
            profile.totalStrokes,
            profile.activeDays
        )
        val restored = redoStack.removeAt(redoStack.lastIndex)
        val (updated, unlocked) = localStore.recordStroke(restored)
        localState = updated
        if (unlocked != null) newlyUnlockedTool = unlocked
        if (!wasMasterUnlocked &&
            AtelierPalette.isMasterPaletteUnlocked(updated.profile.totalStrokes, updated.profile.activeDays)
        ) {
            newlyUnlockedMasterPigments = true
        }
        notice = "Redid stroke."
    }

    fun selectAndPersistColor(argb: Long) {
        if (AtelierPalette.isMasterPigment(argb) &&
            !AtelierPalette.isMasterPaletteUnlocked(profile.totalStrokes, profile.activeDays)
        ) {
            notice = "Master Pigments unlock once all 6 mediums are mastered (85 strokes or 7 active days)."
            return
        }
        selectedColorArgb = argb
        interactionMode = InteractionMode.DRAW
        localState = localStore.updatePreferences(selectedColor = argb)
        clearUnlockCelebrationIfUsed(colorArgb = argb)
    }

    fun cancelGlide() {
        cameraGlideJob?.cancel()
        cameraGlideJob = null
    }

    fun glideCameraTo(
        targetX: Float,
        targetY: Float,
        targetZoom: Float = 1f,
        durationMs: Long = 360L
    ) {
        hasUserMovedCamera = true
        val tx = targetX.coerceIn(-950_000f, 950_000f)
        val ty = targetY.coerceIn(-950_000f, 950_000f)
        val tz = targetZoom.coerceIn(WallViewModel.MIN_ZOOM, WallViewModel.MAX_ZOOM)
        cancelGlide()
        val start = cameraState.value
        val dist = hypot((tx - start.centerX).toDouble(), (ty - start.centerY).toDouble())
        if (!performanceSettings.animationsEnabled || (dist < 2.0 && abs(tz - start.zoom) < 0.01f)) {
            cameraState.value = CameraState(tx, ty, tz)
            return
        }
        cameraGlideJob = scope.launch {
            val useSmoothInOut = durationMs >= 1000L
            val startTime = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - startTime
                val t = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
                val eased = if (useSmoothInOut) {
                    if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f) * (-2f * t + 2f) * (-2f * t + 2f) / 2f
                } else {
                    1f - (1f - t) * (1f - t) * (1f - t)
                }
                cameraState.value = CameraState(
                    centerX = start.centerX + (tx - start.centerX) * eased,
                    centerY = start.centerY + (ty - start.centerY) * eased,
                    zoom = start.zoom + (tz - start.zoom) * eased
                )
                if (t >= 1f) break
                delay(16L)
            }
            cameraGlideJob = null
        }
    }

    fun flingCamera(vxScreenPxPerSec: Float, vyScreenPxPerSec: Float) {
        if (!performanceSettings.animationsEnabled) return
        val speed = hypot(vxScreenPxPerSec.toDouble(), vyScreenPxPerSec.toDouble()).toFloat()
        if (speed < 90f) return
        hasUserMovedCamera = true
        cancelGlide()
        var vx = vxScreenPxPerSec.coerceIn(-4500f, 4500f)
        var vy = vyScreenPxPerSec.coerceIn(-4500f, 4500f)
        cameraGlideJob = scope.launch {
            var lastNs = System.nanoTime()
            while (true) {
                delay(16L)
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.04f)
                lastNs = nowNs
                val cur = cameraState.value
                val nextX = (cur.centerX - (vx * dt) / cur.zoom).coerceIn(-950_000f, 950_000f)
                val nextY = (cur.centerY - (vy * dt) / cur.zoom).coerceIn(-950_000f, 950_000f)
                cameraState.value = cur.copy(centerX = nextX, centerY = nextY)
                val decay = exp(-5.4f * dt)
                vx *= decay
                vy *= decay
                if (hypot(vx.toDouble(), vy.toDouble()) < 28.0) break
            }
            cameraGlideJob = null
        }
    }

    // Handle incoming shared-spot deep links (?x=&y=&z=)
    LaunchedEffect(deepLinkSpot?.token) {
        val spot = deepLinkSpot ?: return@LaunchedEffect
        hasUserMovedCamera = true
        glideCameraTo(spot.x, spot.y, spot.zoom)
        val sx = WallSectorMath.sectorCoord(spot.x)
        val sy = WallSectorMath.sectorCoord(spot.y)
        notice = "Arrived at shared spot · Sector ($sx, $sy)"
        onConsumeDeepLinkSpot(spot)
    }

    fun manualRefreshPublicWall() {
        if (isRefreshingWall) return
        isRefreshingWall = true
        scope.launch {
            strokeCacheStore.fetchCdnSeedIfNeeded(
                currentSeedGeneratedAt = wallSeedGeneratedAt,
                currentSeedCheckedAtMs = wallSeedCheckedAtMs,
                hasExistingStrokes = publicWallStrokes.isNotEmpty(),
                existingStrokeCount = publicWallStrokes.size,
                needsReconcile = true,
                force = true
            )?.let { seed ->
                wallSeedGeneratedAt = seed.seedGeneratedAt
                wallSeedStrokeCount = seed.seedStrokeCount
                wallSeedCheckedAtMs = seed.seedCheckedAtMs
                needsSeedReconcile = false
                if (seed.strokes.isNotEmpty()) {
                    val merged = WallStrokeCacheStore.mergeSeedBaseline(
                        seedStrokes = seed.strokes,
                        seedWatermarkMs = seed.watermarkMs,
                        existingStrokes = publicWallStrokes
                    )
                    publicWallStrokes = merged
                    wallWatermarkMs = if (seed.watermarkMs > 0L) {
                        seed.watermarkMs
                    } else {
                        WallStrokeCacheStore.computeWatermarkMs(merged, wallWatermarkMs)
                    }
                    knownPublicIds = merged.map { it.id }.toSet()
                    hasInitializedPublicIds = true
                    isPublicWallCapped = false
                    strokeCacheStore.saveCache(
                        seedGeneratedAt = wallSeedGeneratedAt,
                        seedCheckedAtMs = wallSeedCheckedAtMs,
                        watermarkMs = wallWatermarkMs,
                        strokes = merged,
                        seedStrokeCount = wallSeedStrokeCount
                    )
                }
            }
            val result = publicWallRepository.fetchPublicWallStrokesDeltaOnce(sinceMs = wallWatermarkMs)
            result.onSuccess { batch ->
                applyGuestDeltaBatch(batch, emitPulses = false)
                val mergedCount = WallStrokeMerger.merge(publicWallStrokes, sectorStrokeCache, activeSectorStrokes).size
                notice = "Wall up to date · $mergedCount strokes"
            }.onFailure { err ->
                if (err.isServerQuotaExceededError()) {
                    serverQuotaExceeded = true
                    serverQuotaDismissed = false
                } else {
                    notice = "Unable to refresh wall right now."
                }
            }
            isRefreshingWall = false
        }
    }

    fun panByScreenDelta(dx: Float, dy: Float) {
        hasUserMovedCamera = true
        cancelGlide()
        val cur = cameraState.value
        val nextX = (cur.centerX - dx / cur.zoom).coerceIn(-950_000f, 950_000f)
        val nextY = (cur.centerY - dy / cur.zoom).coerceIn(-950_000f, 950_000f)
        cameraState.value = cur.copy(centerX = nextX, centerY = nextY)
    }

    fun zoomAround(factor: Float, focalX: Float, focalY: Float) {
        hasUserMovedCamera = true
        cancelGlide()
        val cur = cameraState.value
        val oldZoom = cur.zoom
        val newZoom = (oldZoom * factor).coerceIn(WallViewModel.MIN_ZOOM, WallViewModel.MAX_ZOOM)
        if (newZoom == oldZoom) return
        val worldAtFocalX = cur.centerX + focalX / oldZoom
        val worldAtFocalY = cur.centerY + focalY / oldZoom
        cameraState.value = CameraState(
            centerX = (worldAtFocalX - focalX / newZoom).coerceIn(-950_000f, 950_000f),
            centerY = (worldAtFocalY - focalY / newZoom).coerceIn(-950_000f, 950_000f),
            zoom = newZoom
        )
    }

    fun zoomToRect(minX: Float, minY: Float, maxX: Float, maxY: Float, vw: Float, vh: Float) {
        val rectW = (maxX - minX).coerceAtLeast(40f)
        val rectH = (maxY - minY).coerceAtLeast(40f)
        val targetZoom = minOf((vw * 0.85f) / rectW, (vh * 0.85f) / rectH)
            .coerceIn(WallViewModel.MIN_ZOOM, WallViewModel.MAX_ZOOM)
        interactionMode = if (isGazer) InteractionMode.PAN else InteractionMode.DRAW
        glideCameraTo((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, targetZoom)
    }

    fun fitLocalWall() {
        if (displayedWallStrokes.isEmpty()) {
            cameraState.value = CameraState(0f, 0f, 1f)
            return
        }
        val minX = displayedWallStrokes.minOf { it.minX.toFloat() } - 80f
        val minY = displayedWallStrokes.minOf { it.minY.toFloat() } - 80f
        val maxX = displayedWallStrokes.maxOf { it.maxX.toFloat() } + 80f
        val maxY = displayedWallStrokes.maxOf { it.maxY.toFloat() } + 80f
        zoomToRect(
            minX, minY, maxX, maxY,
            viewportSize.width.toFloat().coerceAtLeast(400f),
            viewportSize.height.toFloat().coerceAtLeast(400f)
        )
    }

    var selectedArea by remember { mutableStateOf<SelectedWallArea?>(null) }
    var pendingDeleteArea by remember { mutableStateOf<Pair<List<WallStroke>, String>?>(null) }

    val highlightedStrokeIds = remember(selectedArea, inspectedStroke?.id, displayedWallStrokes.size) {
        selectedArea?.strokeIds
            ?: inspectedStroke?.let { StrokeHitTester.findContiguousStrokeIds(it, displayedWallStrokes) }
            ?: emptySet()
    }
    var spaceReturnMode by remember { mutableStateOf<InteractionMode?>(null) }
    val anyOverlayOpen = showStudioSheet || showAtlasSheet || showArchiveSheet ||
        showGuidelinesViewer || showPrivacyPolicySheet || showShortcutsSheet || showClearDataDialog ||
        showLocalNudgeDialog || pendingDeleteArea != null

    val rootFocusRequester = remember { FocusRequester() }
    BackHandler(enabled = isGazer && (hideGazerHud || isStrollHudAutoHidden)) {
        hideGazerHud = false
        isStrollHudAutoHidden = false
        strollActivityTick += 1
    }

    LaunchedEffect(anyOverlayOpen) {
        if (!anyOverlayOpen) {
            runCatching { rootFocusRequester.requestFocus() }
        } else {
            isStrolling = false
            hideGazerHud = false
            isStrollHudAutoHidden = false
            showGazerHudHint = false
        }
    }

    LaunchedEffect(isGazer) {
        if (!isGazer) {
            isStrolling = false
            hideGazerHud = false
            isStrollHudAutoHidden = false
            showGazerHudHint = false
        }
    }

    LaunchedEffect(isStrolling, isGazer, anyOverlayOpen, strollActivityTick) {
        isStrollHudAutoHidden = false
        if (isStrolling && isGazer && !anyOverlayOpen) {
            delay(4500L)
            isStrollHudAutoHidden = true
        }
    }

    LaunchedEffect(hideGazerHud, isGazer) {
        if (isGazer && hideGazerHud) {
            inspectedStroke = null
            selectedArea = null
            showGazerHudHint = true
            delay(2800L)
            showGazerHudHint = false
        } else {
            showGazerHudHint = false
        }
    }

    DisposableEffect(lifecycleOwner) {
        val strollLifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isStrolling = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(strollLifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(strollLifecycleObserver)
        }
    }

    val latestGuestStrokesForStroll by rememberUpdatedState(displayedWallStrokes)
    LaunchedEffect(isStrolling, isGazer) {
        if (!isStrolling || !isGazer) return@LaunchedEffect
        while (isStrolling && isGazer) {
            val cam = cameraState.value
            val vpWidthPx = viewportSize.width.takeIf { it > 0 }?.toFloat() ?: 1080f
            val viewportWorldWidth = vpWidthPx / cam.zoom.coerceAtLeast(0.15f)
            val stop = GalleryStrollHelper.pickNextStop(
                strokes = latestGuestStrokesForStroll,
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
            glideCameraTo(
                targetX = stop.worldX,
                targetY = stop.worldY,
                targetZoom = stop.zoom,
                durationMs = 2200L
            )
            val stallMonitor = GalleryStrollHelper.GlideStallMonitor(stop.worldX, stop.worldY, stop.zoom)
            val glideStartMs = System.currentTimeMillis()
            var stalled = false
            while (isStrolling && isGazer) {
                val elapsed = System.currentTimeMillis() - glideStartMs
                if (elapsed >= 2450L) break
                delay(150L)
                val cur = cameraState.value
                if (stallMonitor.checkStalled(cur.centerX, cur.centerY, cur.zoom, elapsed + 150L)) {
                    stalled = true
                    cancelGlide()
                    break
                }
            }
            if (!stalled && isStrolling && isGazer) {
                delay(5200L)
            }
        }
    }

    val latestStrollHudWatchActive by rememberUpdatedState(isStrolling && isGazer && !anyOverlayOpen)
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
                            isGazer && (hideGazerHud || isStrollHudAutoHidden) -> {
                                hideGazerHud = false
                                isStrollHudAutoHidden = false
                                strollActivityTick += 1
                                true
                            }
                            showPigmentDrawer -> {
                                showPigmentDrawer = false
                                true
                            }
                            inspectedStroke != null || selectedArea != null -> {
                                inspectedStroke = null
                                selectedArea = null
                                true
                            }
                            else -> false
                        }
                    } else false
                    Key.Spacebar -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (!isGazer && draftPoints.isEmpty() && spaceReturnMode == null && interactionMode != InteractionMode.PAN) {
                                spaceReturnMode = interactionMode
                                interactionMode = InteractionMode.PAN
                            }
                            true
                        } else if (event.type == KeyEventType.KeyUp) {
                            spaceReturnMode?.let { prev ->
                                spaceReturnMode = null
                                if (!isGazer) interactionMode = prev
                            }
                            true
                        } else false
                    }
                    Key.B -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        if (isGazer) {
                            guestMode = GuestWallMode.TRY_NOW
                            interactionMode = InteractionMode.DRAW
                            showPigmentDrawer = true
                        } else {
                            showPigmentDrawer = !showPigmentDrawer
                        }
                        true
                    } else false
                    Key.D -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        if (isGazer) guestMode = GuestWallMode.TRY_NOW
                        interactionMode = InteractionMode.DRAW
                        true
                    } else false
                    Key.H -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        if (isGazer) {
                            if (isStrollHudAutoHidden && !hideGazerHud) {
                                isStrollHudAutoHidden = false
                                strollActivityTick += 1
                            } else {
                                hideGazerHud = !hideGazerHud
                            }
                        } else {
                            interactionMode = InteractionMode.PAN
                        }
                        true
                    } else false
                    Key.S, Key.V -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        if (isGazer) guestMode = GuestWallMode.TRY_NOW
                        interactionMode = InteractionMode.SELECT
                        true
                    } else false
                    Key.Z -> if (event.type == KeyEventType.KeyDown) {
                        if ((event.isCtrlPressed || event.isMetaPressed) && event.isShiftPressed && !event.isAltPressed) {
                            performLocalRedo()
                        } else if ((event.isCtrlPressed || event.isMetaPressed) && !event.isShiftPressed && !event.isAltPressed) {
                            performLocalUndo()
                        } else if (!event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                            interactionMode = if (interactionMode == InteractionMode.ZOOM_REGION) {
                                if (isGazer) InteractionMode.PAN else InteractionMode.DRAW
                            } else {
                                InteractionMode.ZOOM_REGION
                            }
                        }
                        true
                    } else false
                    Key.Y -> if (event.type == KeyEventType.KeyDown && (event.isCtrlPressed || event.isMetaPressed) && !event.isAltPressed) {
                        performLocalRedo()
                        true
                    } else false
                    Key.G -> if (event.type == KeyEventType.KeyDown && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed) {
                        if (isGazer) {
                            guestMode = GuestWallMode.TRY_NOW
                            interactionMode = InteractionMode.DRAW
                        } else {
                            draftPoints.clear()
                            showPigmentDrawer = false
                            guestMode = GuestWallMode.WALL_GAZER
                            interactionMode = InteractionMode.PAN
                        }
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

        GuestCameraBoundWallCanvas(
            cameraState = cameraState,
            strokes = displayedWallStrokes,
            draftPoints = if (isGazer) emptyList() else draftPoints,
            draftSeed = draftSeed,
            selectedTool = selectedTool,
            selectedColorArgb = selectedColorArgb,
            strokeWidth = strokeWidth,
            strokeOpacity = strokeOpacity,
            strokeBlendMode = selectedBlendMode,
            spatialIndex = spatialIndex,
            interactionMode = if (isGazer && interactionMode == InteractionMode.DRAW) {
                InteractionMode.PAN
            } else {
                interactionMode
            },
            highlightedStrokeIds = highlightedStrokeIds,
            selectedAreaWorldBounds = selectedArea?.worldBoundsArray,
            allowInspectInPan = isGazer,
            richSurfaceGrain = performanceSettings.richSurfaceGrain,
            frostedOverlays = performanceSettings.frostedOverlays,
            gridStyle = gridStyle,
            activeStencil = if (isGazer) null else activeStencil,
            onUpdateStencil = { activeStencil = it.sanitized() },
            activeGuide = if (isGazer) null else activeGuide,
            onUpdateGuide = { activeGuide = it.sanitized() },
            onInspectTap = { worldPoint ->
                if (isGazer && hideGazerHud) {
                    val nowMs = System.currentTimeMillis()
                    val zoom = cameraState.value.zoom.coerceAtLeast(0.15f)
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
                    return@GuestCameraBoundWallCanvas
                }
                selectedArea = null
                inspectedStroke = StrokeHitTester.findNearestStroke(
                    strokes = displayedWallStrokes,
                    worldPoint = worldPoint,
                    toleranceWorld = (26f / cameraState.value.zoom).coerceIn(6f, 90f),
                    spatialIndex = spatialIndex
                )
            },
            onSelectWorldRect = { minX, minY, maxX, maxY ->
                val hits = StrokeHitTester.findStrokesInRect(
                    strokes = displayedWallStrokes,
                    minX = minX,
                    minY = minY,
                    maxX = maxX,
                    maxY = maxY,
                    spatialIndex = spatialIndex
                )
                if (hits.isEmpty()) {
                    selectedArea = null
                    inspectedStroke = null
                    notice = "No drawings in selected area."
                } else {
                    val area = SelectedWallArea(minX, minY, maxX, maxY, hits)
                    selectedArea = area
                    inspectedStroke = if (area.artistGroups.size == 1 && area.strokes.size == 1) {
                        area.strokes.last()
                    } else {
                        null
                    }
                }
            },
            onViewportSizeChanged = { viewportSize = it },
            onBeginStroke = { pt ->
                if (isGazer) return@GuestCameraBoundWallCanvas
                hasUserMovedCamera = true
                inspectedStroke = null
                selectedArea = null
                if (isQuotaExhausted) {
                    noticeActionLabel = null
                    noticeActionTarget = null
                    notice = "Hourly limit reached ($MAX_STROKES_PER_HOUR/$MAX_STROKES_PER_HOUR). " +
                        "Resets in ${QuotaClock.formatCountdown(secondsUntilQuotaReset)}."
                    return@GuestCameraBoundWallCanvas
                }
                val frontier = WallSectorMath.checkStrokeFrontier(pt.x, pt.y, displayedWallStrokes)
                if (!frontier.allowed) {
                    notice = context.getString(R.string.frontier_blocked_notice, MAX_FRONTIER_SECTORS)
                    noticeActionLabel = context.getString(R.string.frontier_nearest_art_action)
                    noticeActionTarget = frontier.nearestCenterX to frontier.nearestCenterY
                    return@GuestCameraBoundWallCanvas
                }
                notice = null
                noticeActionLabel = null
                noticeActionTarget = null
                draftPoints.clear()
                draftPoints.add(pt)
                draftSeed = Random.nextLong(1L, 999_999_999L)
            },
            onExtendStroke = { pt ->
                if (isGazer || draftPoints.isEmpty()) return@GuestCameraBoundWallCanvas
                val last = draftPoints.last()
                val dx = pt.x - last.x
                val dy = pt.y - last.y
                if (dx * dx + dy * dy >= 1.5f) {
                    draftPoints.add(pt)
                }
            },
            onFinishStroke = {
                hudFade.onStrokeEnd(cancelled = false)
                if (isGazer || draftPoints.isEmpty()) return@GuestCameraBoundWallCanvas
                val prepared = StrokeSimplifier.prepareForPersistence(draftPoints.toList())
                draftPoints.clear()
                if (prepared.size >= 2) {
                    val created = PendingTrialStroke(
                        localId = "loc_${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}",
                        tool = selectedTool,
                        colorArgb = selectedColorArgb,
                        strokeWidth = strokeWidth,
                        opacity = strokeOpacity,
                        points = prepared,
                        seed = draftSeed,
                        blendMode = selectedBlendMode,
                        stencil = activeStencil
                    )
                    val wasMasterUnlocked = AtelierPalette.isMasterPaletteUnlocked(
                        profile.totalStrokes,
                        profile.activeDays
                    )
                    val (updated, unlocked) = localStore.recordStroke(created)
                    localState = updated
                    redoStack.clear()
                    var sumX = 0f
                    var sumY = 0f
                    for (p in prepared) {
                        sumX += p.x
                        sumY += p.y
                    }
                    val inv = 1f / prepared.size.toFloat()
                    recentMarks = localStore.recordRecentMark(
                        spaceKey = "public",
                        x = sumX * inv,
                        y = sumY * inv,
                        zoom = cameraState.value.zoom,
                        toolId = selectedTool.id
                    )
                    sessionLocalStrokes += 1
                    val nowMs = System.currentTimeMillis()
                    val nudgeCooldownElapsed = signInNudgeDismissedAtMs <= 0L ||
                        (nowMs - signInNudgeDismissedAtMs) >= 3_600_000L
                    if (sessionLocalStrokes >= 3 &&
                        updated.unpublishedStrokes.isNotEmpty() &&
                        nudgeCooldownElapsed &&
                        !isSigningIn &&
                        !showSignInSheet &&
                        !showLocalNudgeDialog
                    ) {
                        signInNudgeDismissedAtMs = nowMs
                        localStore.dismissSignInNudge(nowMs)
                        showLocalNudgeDialog = true
                    }
                    clearUnlockCelebrationIfUsed(
                        tool = selectedTool,
                        colorArgb = selectedColorArgb,
                        hasStencil = activeStencil != null,
                        hasGuide = activeGuide != null
                    )
                    if (unlocked != null) {
                        newlyUnlockedTool = unlocked
                    }
                    if (!wasMasterUnlocked &&
                        AtelierPalette.isMasterPaletteUnlocked(updated.profile.totalStrokes, updated.profile.activeDays)
                    ) {
                        newlyUnlockedMasterPigments = true
                    }
                }
            },
            onStrokeSoundBegin = { sx, sy, vw ->
                if (!isGazer && !isQuotaExhausted && draftPoints.isNotEmpty()) {
                    hudFade.onStrokeBegin(sx, sy)
                    soundEngine.beginStroke(selectedTool, sx, sy, vw)
                    if (selectedTool == DrawingTool.STONE_SCRATCH) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            },
            onStrokeSoundMove = { sx, sy, vw ->
                if (!isGazer && !isQuotaExhausted && draftPoints.isNotEmpty()) {
                    hudFade.onStrokeMove(sx, sy)
                    soundEngine.updateStroke(selectedTool, sx, sy, vw)
                }
            },
            onStrokeSoundEnd = { soundEngine.endStroke() },
            onCancelDraft = {
                hudFade.onStrokeEnd(cancelled = true)
                draftPoints.clear()
            },
            onPanDelta = { dx, dy -> panByScreenDelta(dx, dy) },
            onPanFling = { vx, vy -> flingCamera(vx, vy) },
            onCancelCameraMotion = {
                if (isStrolling) isStrolling = false
                cancelGlide()
            },
            onZoomGesture = { f, fx, fy -> zoomAround(f, fx, fy) },
            onZoomToWorldRect = { minX, minY, maxX, maxY, vw, vh ->
                zoomToRect(minX, minY, maxX, maxY, vw, vh)
            },
            onStylusDetected = { stylusDetected = true },
            onAdjustBrushSize = {
                val clamped = it.coerceIn(selectedTool.minWidth, selectedTool.maxWidth)
                strokeWidth = clamped
                persistCurrentMediumSettings(width = clamped)
            },
            onAdjustBrushOpacity = {
                val clamped = it.coerceIn(0.15f, 1.0f)
                strokeOpacity = clamped
                persistCurrentMediumSettings(opacity = clamped)
            }
        )

        val isManualGazerHudHidden = isGazer && hideGazerHud
        val isGazerHudHidden = isManualGazerHudHidden || (isGazer && isStrolling && isStrollHudAutoHidden)

        // Zero-cost stroke-driven floating nibs & off-screen directional hints
        AnimatedVisibility(
            visible = !isGazerHudHidden,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            CameraBoundPresenceOverlay(
                cameraState = cameraState,
                nibs = if (animationsOn && liveWallOn && floatingNibsOn) presenceNibs else emptyList(),
                onNibsExpired = { presenceNibs = emptyList() },
                onJumpToWorld = { wx, wy ->
                    glideCameraTo(wx, wy, maxOf(cameraState.value.zoom, 1.05f))
                }
            )
        }

        // Top Floating HUD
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
                visible = serverQuotaExceeded && !serverQuotaDismissed,
                onDismiss = { serverQuotaDismissed = true }
            )
            val unsyncedLocalCount = localState.strokes.size
            val topNavPills: @Composable () -> Unit = {
                if (!liveWallOn) {
                    Surface(
                        color = LimestonePaperLight.copy(alpha = 0.94f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.7f)),
                        shadowElevation = 4.dp
                    ) {
                        IconButton(
                            onClick = { manualRefreshPublicWall() },
                            enabled = !isRefreshingWall,
                            modifier = Modifier.testTag("guest_manual_refresh_wall_button")
                        ) {
                            if (isRefreshingWall) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = EspressoInk,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = PubWallIcons.Sync,
                                    contentDescription = stringResource(R.string.action_manual_refresh_wall),
                                    tint = EspressoInk
                                )
                            }
                        }
                    }
                }

                val frostedHud = LocalFrostedOverlaysEnabled.current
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
                            .testTag("guest_atlas_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = PubWallIcons.Explore,
                                contentDescription = stringResource(R.string.action_open_compass),
                                tint = EspressoInk,
                                modifier = Modifier.size(16.dp)
                            )
                            GuestLiveSectorZoomText(cameraState = cameraState)
                        }
                    }
                }

                // Artist Studio + Local Quota Pill (Atlas · Studio at top)
                val openStudioDesc = stringResource(R.string.action_open_studio)
                PubWallTooltip(text = openStudioDesc) {
                    Surface(
                        color = if (isQuotaExhausted) MaterialTheme.colorScheme.errorContainer else FrostedSurfaceStyle.darkContainer(frostedHud),
                        shape = RoundedCornerShape(50),
                        border = if (isQuotaExhausted) {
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
                            .testTag("local_quota_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = PubWallIcons.Easel,
                                contentDescription = null,
                                tint = if (isQuotaExhausted) MaterialTheme.colorScheme.onErrorContainer else OchreGold,
                                modifier = Modifier.size(15.dp)
                            )
                            if (isWideScreen) {
                                Text(
                                    text = stringResource(R.string.studio_pill_prefix),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = if (isQuotaExhausted) {
                                        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.78f)
                                    } else {
                                        LimestonePaperLight.copy(alpha = 0.78f)
                                    },
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = if (isQuotaExhausted) {
                                    "0/$MAX_STROKES_PER_HOUR"
                                } else {
                                    "$strokesRemaining/$MAX_STROKES_PER_HOUR"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isQuotaExhausted) MaterialTheme.colorScheme.onErrorContainer else LimestonePaperLight,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = PubWallIcons.KeyboardArrowDown,
                                contentDescription = null,
                                tint = if (isQuotaExhausted) {
                                    MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.78f)
                                } else {
                                    LimestonePaperLight.copy(alpha = 0.74f)
                                },
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
            val signInCta: @Composable (Modifier) -> Unit = { ctaModifier ->
                val pillDescription = if (unsyncedLocalCount > 0) {
                    stringResource(R.string.local_only_banner_text, unsyncedLocalCount)
                } else {
                    stringResource(R.string.local_mode_banner_text)
                }
                Button(
                    onClick = {
                        openSignInSheet(
                            if (unsyncedLocalCount > 0) SignInContextReason.PUBLISH else SignInContextReason.DEFAULT
                        )
                    },
                    enabled = !isSigningIn,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (unsyncedLocalCount > 0) TerracottaPrimary else EspressoInk,
                        contentColor = LimestonePaperLight
                    ),
                    modifier = ctaModifier
                        .semantics { contentDescription = pillDescription }
                        .testTag("guest_sign_in_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = LimestonePaperLight,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (unsyncedLocalCount > 0) LimestonePaperLight else OchreGold
                                    )
                            )
                            if (isWideScreen) {
                                Text(
                                    text = stringResource(R.string.local_pill_prefix),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = LimestonePaperLight.copy(alpha = 0.82f),
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = if (unsyncedLocalCount > 0) {
                                    stringResource(R.string.action_sign_in_with_count, unsyncedLocalCount)
                                } else {
                                    stringResource(R.string.action_sign_in_short)
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (isWideScreen) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 900.dp)
                ) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        topNavPills()
                    }
                    signInCta(Modifier.align(Alignment.CenterEnd))
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    topNavPills()
                    signInCta(Modifier)
                }
            }

            // Tool & Master Pigments Unlock Celebration Banner
            AnimatedVisibility(
                visible = newlyUnlockedTool != null || newlyUnlockedMasterPigments,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val unlocked = newlyUnlockedTool
                val includesMasterPigments = newlyUnlockedMasterPigments ||
                    unlocked == DrawingTool.GOUACHE_PAINT
                if (unlocked != null || includesMasterPigments) {
                    Surface(
                        color = EspressoInk,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, OchreGold),
                        shadowElevation = 8.dp,
                        modifier = Modifier.widthIn(max = 520.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = PubWallIcons.AutoAwesome,
                                contentDescription = null,
                                tint = OchreGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = when {
                                        unlocked?.isSecretKit == true ->
                                            stringResource(R.string.street_kit_surprise_title) + " " +
                                                stringResource(R.string.street_kit_surprise_subtitle)
                                        unlocked?.isDraftingKit == true ->
                                            stringResource(R.string.drafting_kit_unlock_title) + " " +
                                                stringResource(R.string.drafting_kit_unlock_subtitle)
                                        includesMasterPigments && unlocked != null ->
                                            stringResource(R.string.unlock_master_pigments_with_gouache_title)
                                        includesMasterPigments ->
                                            stringResource(R.string.unlock_master_pigments_only_title)
                                        else ->
                                            stringResource(R.string.unlock_medium_title, unlocked!!.displayName)
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LimestonePaperLight
                                )
                                if (includesMasterPigments) {
                                    Text(
                                        text = if (unlocked != null) {
                                            stringResource(R.string.unlock_master_pigments_subtitle)
                                        } else {
                                            stringResource(R.string.unlock_master_pigments_only_subtitle)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LimestonePaperLight.copy(alpha = 0.78f)
                                    )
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
                                    if (unlocked != null) {
                                        selectAndPersistTool(unlocked)
                                    }
                                    if (includesMasterPigments ||
                                        unlocked?.isSecretKit == true ||
                                        unlocked?.isDraftingKit == true
                                    ) {
                                        showPigmentDrawer = true
                                    }
                                    newlyUnlockedTool = null
                                    newlyUnlockedMasterPigments = false
                                },
                                modifier = Modifier.testTag("guest_equip_unlocked_button")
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
                            TextButton(
                                onClick = {
                                    newlyUnlockedTool = null
                                    newlyUnlockedMasterPigments = false
                                },
                                modifier = Modifier.testTag("guest_dismiss_unlocked_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.unlock_dismiss_action),
                                    color = LimestonePaperLight.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }

            // Contextual Banner for Wall Gazer / Hourly Quota / Transient Notice
            val bannerMessage = gridNotice ?: notice ?: when {
                isGazer -> stringResource(R.string.gazer_local_banner)
                isQuotaExhausted -> stringResource(R.string.quota_reached_banner)
                else -> null
            }
            val bannerActionLabel = if (gridNotice == null && notice != null) {
                noticeActionLabel
            } else {
                null
            }
            AnimatedVisibility(visible = bannerMessage != null, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    color = CharcoalPanel.copy(alpha = 0.93f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        when {
                            bannerActionLabel != null -> TerracottaPrimary.copy(alpha = 0.55f)
                            isQuotaExhausted -> OchreGold
                            else -> CharcoalPanelElevated
                        }
                    ),
                    shadowElevation = 6.dp,
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = 14.dp,
                            end = if (bannerActionLabel != null) 8.dp else 14.dp,
                            top = if (bannerActionLabel != null) 6.dp else 8.dp,
                            bottom = if (bannerActionLabel != null) 6.dp else 8.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = bannerMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = LimestonePaperLight,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (bannerActionLabel != null) {
                            TextButton(
                                onClick = {
                                    val target = noticeActionTarget ?: (0f to 0f)
                                    notice = null
                                    noticeActionLabel = null
                                    noticeActionTarget = null
                                    val targetZoom = if (cameraState.value.zoom < 0.75f) 1f else cameraState.value.zoom
                                    glideCameraTo(target.first, target.second, targetZoom)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("guest_frontier_notice_action_button")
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

        // Interactive Minimap (isolated camera subscription, zero work when hidden)
        GuestCameraBoundWallMinimap(
            cameraState = cameraState,
            visible = showMinimap && !isGazerHudHidden,
            strokes = displayedWallStrokes,
            spatialIndex = spatialIndex,
            viewportSizePx = viewportSize,
            isWideScreen = isWideScreen,
            onNavigateToWorld = { wx, wy ->
                hasUserMovedCamera = true
                cancelGlide()
                cameraState.value = cameraState.value.copy(
                    centerX = wx.coerceIn(-950_000f, 950_000f),
                    centerY = wy.coerceIn(-950_000f, 950_000f)
                )
            },
            onGlideToWorld = { wx, wy -> glideCameraTo(wx, wy, cameraState.value.zoom) },
            onJumpOrigin = { glideCameraTo(0f, 0f, 1f) },
            onCenterArtwork = {
                val (cx, cy) = WallViewModel.computeArtworkCenter(displayedWallStrokes)
                glideCameraTo(cx, cy, 1f)
            },
            onRandomArtwork = {
                val cur = cameraState.value
                val (rx, ry) = WallViewModel.pickRandomArtworkPoint(
                    displayedWallStrokes,
                    cur.centerX,
                    cur.centerY
                )
                glideCameraTo(rx, ry, 1f)
            },
            onDismiss = { showMinimap = false },
            freshInkPulses = if (animationsOn && liveWallOn) freshInkPulses else emptyList(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 56.dp, end = 12.dp)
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
                    // Wall Gazer Toggle
                    PubWallTooltip(
                        text = if (isGazer) "Exit Wall Gazer · G" else "Wall Gazer (read-only) · G"
                    ) {
                        IconButton(
                            onClick = {
                                if (isGazer) {
                                    guestMode = GuestWallMode.TRY_NOW
                                    interactionMode = InteractionMode.DRAW
                                } else {
                                    draftPoints.clear()
                                    showPigmentDrawer = false
                                    guestMode = GuestWallMode.WALL_GAZER
                                    interactionMode = InteractionMode.PAN
                                }
                            },
                            modifier = Modifier.testTag("guest_gazer_toggle_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isGazer) SageSync else Color.Transparent)
                            ) {
                                Icon(
                                    imageVector = if (isGazer) PubWallIcons.VisibilityFilled else PubWallIcons.VisibilityOutlined,
                                    contentDescription = stringResource(R.string.gazer_mode_toggle),
                                    tint = if (isGazer) LimestonePaperLight else EspressoInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Zoom Box Mode Toggle
                    val zoomBoxActive = interactionMode == InteractionMode.ZOOM_REGION
                    PubWallTooltip(text = "${stringResource(R.string.mode_zoom_box)} · Z") {
                        IconButton(
                            onClick = {
                                interactionMode = if (zoomBoxActive) {
                                    if (isGazer) InteractionMode.PAN else InteractionMode.DRAW
                                } else {
                                    InteractionMode.ZOOM_REGION
                                }
                            },
                            modifier = Modifier.testTag("guest_mode_zoom_box")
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
                                zoomAround(1.35f, 0f, 0f)
                            },
                            modifier = Modifier.testTag("guest_zoom_in_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_zoom_in), tint = EspressoInk)
                        }
                    }
                    PubWallTooltip(text = stringResource(R.string.action_reset_zoom)) {
                        GuestLiveZoomPercentChip(
                            cameraState = cameraState,
                            onClick = {
                                isStrolling = false
                                val c = cameraState.value
                                glideCameraTo(c.centerX, c.centerY, 1f)
                            }
                        )
                    }
                    PubWallTooltip(text = stringResource(R.string.action_zoom_out)) {
                        IconButton(
                            onClick = {
                                isStrolling = false
                                zoomAround(0.74f, 0f, 0f)
                            },
                            modifier = Modifier.testTag("guest_zoom_out_button")
                        ) {
                            Icon(PubWallIcons.Remove, contentDescription = stringResource(R.string.action_zoom_out), tint = EspressoInk)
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
                            modifier = Modifier.testTag("guest_minimap_toggle_button")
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
                                localStore.saveGridStyleId(next.id)
                                gridNotice = "Grid: ${next.displayName}"
                            },
                            modifier = Modifier.testTag("guest_grid_style_toggle_button")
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
                    val soundOn = performanceSettings.studioSoundEnabled
                    PubWallTooltip(
                        text = stringResource(
                            if (soundOn) R.string.action_toggle_studio_sound_on else R.string.action_toggle_studio_sound_off
                        )
                    ) {
                        IconButton(
                            onClick = {
                                val nextEnabled = !soundOn
                                val nextPerf = performanceSettings.copy(studioSoundEnabled = nextEnabled)
                                onUpdatePerformanceSettings(nextPerf)
                                soundEngine.setVolume(nextPerf.studioSoundVolume)
                                soundEngine.setEnabled(nextEnabled)
                                if (nextEnabled) {
                                    soundEngine.playStudioTick()
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                gridNotice = if (nextEnabled) "Studio Sound: On (Stereo ASMR)" else "Studio Sound: Muted"
                            },
                            modifier = Modifier.testTag("guest_studio_sound_toggle_button")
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
                            .testTag("guest_shortcuts_kbd_button")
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

        // Bottom Dock: Either Read-Only Wall Gazer Bar OR Full Local Atelier Dock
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
            // Selected Area Inspector Card (multi-artist or marquee area)
            AnimatedVisibility(
                visible = inspectedStroke == null && selectedArea != null,
                enter = slideInVertically { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut()
            ) {
                val area = selectedArea
                if (area != null) {
                    val deletable = area.strokes.filter { it.userId == localState.deviceId }
                    SelectedAreaInspectorCard(
                        area = area,
                        deletableStrokes = deletable,
                        canModerate = false,
                        onDismiss = { selectedArea = null },
                        onSelectArtistGroup = { group ->
                            selectedArea = SelectedWallArea(area.minX, area.minY, area.maxX, area.maxY, group.strokes)
                            inspectedStroke = group.strokes.last()
                        },
                        onZoomToArea = {
                            zoomToRect(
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
                            val ok = SvgStrokeExporter.shareSelectionSvg(
                                context = context,
                                strokes = area.strokes,
                                title = "PubWall Selection ($secStr)",
                                sectorLabel = secStr,
                                slug = "pubwall-area-$secStr"
                            )
                            if (!ok) {
                                notice = "Could not export SVG for this selection"
                            }
                        },
                        onRequestDelete = { list ->
                            pendingDeleteArea = list to "your ${list.size} local stroke${if (list.size == 1) "" else "s"} in this area"
                        }
                    )
                }
            }

            // Compact Stroke Inspector Card (Pigment Sampler + Admire Count)
            AnimatedVisibility(
                visible = inspectedStroke != null,
                enter = slideInVertically { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut()
            ) {
                val stroke = inspectedStroke
                if (stroke != null) {
                    val isSelf = stroke.userId == localState.deviceId
                    val admireCount = admireCountByStroke[stroke.id] ?: 0
                    val sectorText = WallSectorMath.parseSector(stroke.chunkId)?.let { "S(${it.first},${it.second})" }
                        ?: stroke.chunkId
                    val sampledPigment = AtelierPalette.allPigments.firstOrNull { it.argb == stroke.colorArgb }
                    Surface(
                        color = LimestonePaperLight.copy(alpha = 0.97f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.5.dp, OchreGold),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .testTag("guest_stroke_inspector_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (isSelf) {
                                            "Your Sketch (${profile.artistName})"
                                        } else {
                                            "Artist: ${WallRepository.sanitizeArtistName(stroke.authorName)}"
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = EspressoInk
                                    )
                                    Text(
                                        text = "${stroke.tool.displayName} • $sectorText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        inspectedStroke = null
                                        selectedArea = null
                                    },
                                    modifier = Modifier.testTag("guest_dismiss_inspector_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.action_close),
                                        tint = EspressoInk
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isSelf) {
                                    OutlinedButton(
                                        onClick = {
                                            openSignInSheet(SignInContextReason.ADMIRE)
                                        },
                                        border = BorderStroke(1.dp, LimestoneBorder),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("guest_inspector_admire_button")
                                    ) {
                                        Icon(
                                            imageVector = PubWallIcons.FavoriteBorder,
                                            contentDescription = null,
                                            tint = TerracottaPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (admireCount > 0) {
                                                "${stringResource(R.string.inspector_admire_action)} ($admireCount)"
                                            } else {
                                                stringResource(R.string.inspector_admire_action)
                                            },
                                            color = EspressoInk,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (!isGazer) {
                                    OutlinedButton(
                                        onClick = {
                                            selectAndPersistColor(stroke.colorArgb)
                                            inspectedStroke = null
                                            notice = if (sampledPigment != null) {
                                                "Picked ${sampledPigment.name} pigment"
                                            } else {
                                                "Picked color from wall"
                                            }
                                        },
                                        border = BorderStroke(1.dp, LimestoneBorder),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("guest_inspector_pick_color_button")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(AtelierPalette.colorFromArgb(stroke.colorArgb))
                                                .border(1.dp, EspressoInk.copy(alpha = 0.35f), CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.inspector_sample_pigment),
                                            color = EspressoInk,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.7f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val exportStrokes = selectedArea?.strokes?.takeIf { it.isNotEmpty() } ?: listOf(stroke)
                                TextButton(
                                    onClick = {
                                        val authorLabel = if (isSelf) profile.artistName else WallRepository.sanitizeArtistName(stroke.authorName)
                                        val ok = SvgStrokeExporter.shareSelectionSvg(
                                            context = context,
                                            strokes = exportStrokes,
                                            title = "PubWall — $authorLabel",
                                            sectorLabel = sectorText,
                                            slug = "pubwall-$authorLabel-$sectorText"
                                        )
                                        if (!ok) {
                                            notice = "Could not export SVG for this selection"
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("guest_inspector_export_svg_button")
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
                        }
                    }
                }
            }

            // First-Time Dismissible Navigation Tip (Draw vs. Pan / Wall Gazer)
            AnimatedVisibility(
                visible = showNavTip && !isGazer && !showPigmentDrawer && inspectedStroke == null,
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
                        .testTag("guest_navigation_tip_card")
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
                                    localStore.dismissNavTip()
                                    showNavTip = false
                                    interactionMode = InteractionMode.SELECT
                                    notice = "Select mode — tap any drawing to inspect it."
                                },
                                modifier = Modifier.testTag("guest_nav_tip_try_pan_button")
                            ) {
                                Text(stringResource(R.string.nav_tip_try_pan), color = OchreGold)
                            }
                            TextButton(
                                onClick = {
                                    localStore.dismissNavTip()
                                    showNavTip = false
                                },
                                modifier = Modifier.testTag("guest_nav_tip_dismiss_button")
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

            if (isGazer) {
                Surface(
                    color = CharcoalPanel.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.dp, SageSync.copy(alpha = 0.6f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .testTag("guest_gazer_bottom_bar")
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
                            GuestModeChip(
                                label = stringResource(R.string.mode_pan),
                                icon = PubWallIcons.PanTool,
                                selected = !isStrolling && interactionMode == InteractionMode.PAN,
                                testTag = "guest_gazer_pan",
                                onClick = {
                                    isStrolling = false
                                    interactionMode = InteractionMode.PAN
                                }
                            )
                            GuestModeChip(
                                label = stringResource(R.string.mode_zoom_box),
                                icon = PubWallIcons.ZoomIn,
                                selected = !isStrolling && interactionMode == InteractionMode.ZOOM_REGION,
                                testTag = "guest_gazer_zoom_box",
                                onClick = {
                                    isStrolling = false
                                    interactionMode = InteractionMode.ZOOM_REGION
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
                                            cancelGlide()
                                        } else {
                                            if (displayedWallStrokes.isEmpty()) {
                                                notice = "No artwork loaded to stroll through yet."
                                            } else {
                                                interactionMode = InteractionMode.PAN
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
                            GuestModeChip(
                                label = stringResource(R.string.gazer_hide_hud),
                                icon = PubWallIcons.VisibilityOff,
                                selected = false,
                                compact = !isWideScreen,
                                testTag = "guest_gazer_hide_hud_button",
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
                                    guestMode = GuestWallMode.TRY_NOW
                                    interactionMode = InteractionMode.DRAW
                                }
                                .minimumInteractiveComponentSize()
                                .testTag("guest_switch_to_try_now")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(PubWallIcons.Brush, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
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
                GuestCameraBoundFrontierPill(
                    cameraState = cameraState,
                    strokes = displayedWallStrokes,
                    enabled = interactionMode == InteractionMode.DRAW && !isGazer && !showPigmentDrawer,
                    onJumpNearestArt = { tx, ty ->
                        val targetZoom = if (cameraState.value.zoom < 0.75f) 1f else cameraState.value.zoom
                        glideCameraTo(tx, ty, targetZoom)
                    }
                )
                AnimatedVisibility(
                    visible = showPigmentDrawer,
                    enter = slideInVertically { it / 2 } + fadeIn(),
                    exit = slideOutVertically { it / 2 } + fadeOut()
                ) {
                    val masterPigmentsUnlocked = AtelierPalette.isMasterPaletteUnlocked(
                        profile.totalStrokes,
                        profile.activeDays
                    )
                    PigmentCraftDrawer(
                        selectedTool = selectedTool,
                        selectedColorArgb = selectedColorArgb,
                        strokeWidth = strokeWidth,
                        strokeOpacity = strokeOpacity,
                        selectedBlendMode = selectedBlendMode,
                        masterPigmentsUnlocked = masterPigmentsUnlocked,
                        isWideScreen = isWideScreen,
                        totalStrokes = profile.totalStrokes,
                        activeDays = profile.activeDays,
                        stylusDetected = stylusDetected,
                        onSelectTool = { selectAndPersistTool(it) },
                        onSelectColor = { selectAndPersistColor(it) },
                        onLockedMasterPigmentTap = {
                            notice = "Master Pigments unlock once all 6 mediums are mastered (85 strokes or 7 active days)."
                            showStudioSheet = true
                        },
                        onStrokeWidthChange = {
                            val clamped = it.coerceIn(selectedTool.minWidth, selectedTool.maxWidth)
                            strokeWidth = clamped
                            persistCurrentMediumSettings(width = clamped)
                        },
                        onStrokeOpacityChange = {
                            val clamped = it.coerceIn(0.15f, 1.0f)
                            strokeOpacity = clamped
                            persistCurrentMediumSettings(opacity = clamped)
                        },
                        onSelectBlendMode = {
                            selectedBlendMode = it
                            persistCurrentMediumSettings(blend = it)
                            interactionMode = InteractionMode.DRAW
                        },
                        activeStencil = activeStencil,
                        onSelectStencilShape = { shape ->
                            if (shape == null) {
                                activeStencil = null
                            } else if (profile.isStreetKitUnlocked) {
                                val cam = cameraState.value
                                val defaultRadius = (130.0 / cam.zoom.coerceIn(0.35f, 3.0f)).coerceIn(48.0, 320.0)
                                activeStencil = (activeStencil?.copy(shape = shape.id) ?: com.example.data.StencilMask(
                                    shape = shape.id,
                                    cx = cam.centerX.toDouble(),
                                    cy = cam.centerY.toDouble(),
                                    size = defaultRadius,
                                    rotation = 0.0,
                                    invert = false
                                )).sanitized()
                                activeGuide = null
                                interactionMode = InteractionMode.DRAW
                                clearUnlockCelebrationIfUsed(hasStencil = true)
                                soundEngine.playStencilTap()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        activeGuide = activeGuide,
                        onSelectDraftingGuide = { guideType ->
                            if (guideType == null) {
                                activeGuide = null
                            } else if (profile.isDraftingKitUnlocked) {
                                val cam = cameraState.value
                                val zoom = cam.zoom.coerceIn(0.35f, 3.0f)
                                val defaultSize = when (guideType) {
                                    com.example.data.DraftingGuideType.RULER -> (230f / zoom).coerceIn(96f, 440f)
                                    com.example.data.DraftingGuideType.PROTRACTOR -> (150f / zoom).coerceIn(72f, 320f)
                                    com.example.data.DraftingGuideType.COMPASS -> (140f / zoom).coerceIn(64f, 300f)
                                }
                                activeGuide = com.example.data.DraftingGuide(
                                    type = guideType,
                                    cx = activeGuide?.cx ?: cam.centerX,
                                    cy = activeGuide?.cy ?: cam.centerY,
                                    size = defaultSize,
                                    rotation = activeGuide?.rotation ?: 0f
                                ).sanitized()
                                activeStencil = null
                                interactionMode = InteractionMode.DRAW
                                clearUnlockCelebrationIfUsed(hasGuide = true)
                                soundEngine.playStencilTap()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        isCurrentMediumCustomized = !com.example.data.MediumBrushSettings(
                            strokeWidth,
                            strokeOpacity,
                            selectedBlendMode
                        ).isDefaultFor(selectedTool),
                        onResetMediumDefaults = { resetCurrentMediumToDefaults() },
                        onDismiss = { showPigmentDrawer = false }
                    )
                }

                // Floating Hold-and-Spray Stencil Quick Bar when a stencil is placed on the wall
                activeStencil?.let { placedStencil ->
                    ActiveStencilControlBar(
                        stencil = placedStencil,
                        onToggleInvert = { activeStencil = placedStencil.copy(invert = !placedStencil.invert) },
                        onSmaller = { activeStencil = placedStencil.copy(size = placedStencil.size * 0.84).sanitized() },
                        onLarger = { activeStencil = placedStencil.copy(size = placedStencil.size * 1.19).sanitized() },
                        onRotateLeft = { activeStencil = placedStencil.copy(rotation = placedStencil.rotation - 15.0).sanitized() },
                        onRotateRight = { activeStencil = placedStencil.copy(rotation = placedStencil.rotation + 15.0).sanitized() },
                        onCenter = {
                            val cam = cameraState.value
                            activeStencil = placedStencil.copy(
                                cx = cam.centerX.toDouble(),
                                cy = cam.centerY.toDouble()
                            ).sanitized()
                        },
                        onClear = { activeStencil = null }
                    )
                }

                // Floating Drafting Guide Quick Bar when a Ruler, Protractor, or Compass is placed
                activeGuide?.let { placedGuide ->
                    ActiveDraftingGuideControlBar(
                        guide = placedGuide,
                        onSmaller = { activeGuide = placedGuide.copy(size = placedGuide.size * 0.84f).sanitized() },
                        onLarger = { activeGuide = placedGuide.copy(size = placedGuide.size * 1.19f).sanitized() },
                        onRotateLeft = { activeGuide = placedGuide.copy(rotation = placedGuide.rotation - 15f).sanitized() },
                        onRotateRight = { activeGuide = placedGuide.copy(rotation = placedGuide.rotation + 15f).sanitized() },
                        onResetRotation = { activeGuide = placedGuide.copy(rotation = 0f).sanitized() },
                        onCenter = {
                            val cam = cameraState.value
                            activeGuide = placedGuide.copy(
                                cx = cam.centerX,
                                cy = cam.centerY
                            ).sanitized()
                        },
                        onClear = { activeGuide = null }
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
                                .clickable(enabled = localState.strokes.isNotEmpty()) { performLocalUndo() }
                                .minimumInteractiveComponentSize()
                                .testTag("guest_undo_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.Undo,
                                    contentDescription = stringResource(R.string.action_undo),
                                    tint = if (localState.strokes.isNotEmpty()) LimestonePaperLight else LimestonePaperLight.copy(alpha = 0.28f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Redo Button
                        val canRedoLocal = redoStack.isNotEmpty() && !isQuotaExhausted
                        Surface(
                            color = CharcoalPanelElevated,
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = canRedoLocal) { performLocalRedo() }
                                .minimumInteractiveComponentSize()
                                .testTag("guest_redo_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.Redo,
                                    contentDescription = stringResource(R.string.action_redo),
                                    tint = if (canRedoLocal) LimestonePaperLight else LimestonePaperLight.copy(alpha = 0.28f),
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
                        GuestModeChip(
                            label = stringResource(R.string.mode_draw),
                            icon = PubWallIcons.Brush,
                            selected = interactionMode == InteractionMode.DRAW,
                            compact = !isWideScreen,
                            testTag = "guest_mode_draw",
                            onClick = { interactionMode = InteractionMode.DRAW }
                        )
                        GuestModeChip(
                            label = stringResource(R.string.mode_pan),
                            icon = PubWallIcons.PanTool,
                            selected = interactionMode == InteractionMode.PAN,
                            compact = !isWideScreen,
                            testTag = "guest_mode_pan",
                            onClick = { interactionMode = InteractionMode.PAN }
                        )
                        GuestModeChip(
                            label = stringResource(R.string.mode_select),
                            icon = PubWallIcons.SelectPointer,
                            selected = interactionMode == InteractionMode.SELECT,
                            compact = !isWideScreen,
                            testTag = "guest_mode_select",
                            onClick = { interactionMode = InteractionMode.SELECT }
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
                                .testTag("guest_toggle_pigment_drawer_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ToolTextureSwatch(
                                    tool = selectedTool,
                                    colorArgb = selectedColorArgb,
                                    opacity = strokeOpacity,
                                    modifier = Modifier
                                        .size(width = 28.dp, height = 18.dp)
                                        .semantics { contentDescription = selectedTool.displayName }
                                )
                                if (isWideScreen) {
                                    Text(
                                        text = selectedTool.shortName,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = LimestonePaperLight
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(17.dp)
                                        .clip(CircleShape)
                                        .background(
                                            AtelierPalette.colorFromArgb(selectedColorArgb)
                                                .copy(alpha = strokeOpacity.coerceIn(0.28f, 1f))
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
                    .testTag("guest_gazer_hud_hint")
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
                    .testTag("guest_gazer_show_hud_button")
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
        LocalArtistStudioSheet(
            localState = localState,
            selectedTool = selectedTool,
            currentHourBucket = currentHourBucket,
            secondsUntilQuotaReset = secondsUntilQuotaReset,
            isSigningIn = isSigningIn,
            performanceSettings = performanceSettings,
            onUpdatePerformanceSettings = { next ->
                val turnedSoundOn = !performanceSettings.studioSoundEnabled && next.studioSoundEnabled
                onUpdatePerformanceSettings(next)
                soundEngine.setVolume(next.studioSoundVolume)
                soundEngine.setEnabled(next.studioSoundEnabled)
                if (turnedSoundOn) {
                    soundEngine.playStudioTick()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
            onDismiss = { showStudioSheet = false },
            onSelectTool = { selectAndPersistTool(it) },
            onSaveArtistName = { name ->
                localState = localStore.updatePreferences(artistName = name)
                notice = "Artist signature saved as \"${localState.profile.artistName}\"."
            },
            onSignInWithGoogle = { openSignInSheet(SignInContextReason.STUDIO) },
            onOpenArchive = { showArchiveSheet = true },
            onOpenGuidelines = { showGuidelinesViewer = true },
            onOpenPrivacyPolicy = { showPrivacyPolicySheet = true },
            onRequestClearDeviceData = { showClearDataDialog = true },
            onOpenShortcuts = { showShortcutsSheet = true }
        )
    }

    if (showAtlasSheet) {
        val atlasCamera by cameraState.collectAsStateWithLifecycle()
        val atlasSector = WallSectorMath.sectorCoord(atlasCamera.centerX) to WallSectorMath.sectorCoord(atlasCamera.centerY)
        val atlasZoomPercent = (atlasCamera.zoom * 100f).roundToInt()
        val sectors = remember(displayedWallStrokes) {
            displayedWallStrokes.groupBy { it.chunkId }.mapNotNull { (chunkId, list) ->
                val coords = WallSectorMath.parseSector(chunkId) ?: return@mapNotNull null
                val artistCount = list.map { it.userId }.toSet().size.coerceAtLeast(1)
                SectorSummary(chunkId, coords.first, coords.second, list.size, artistCount)
            }.sortedByDescending { it.strokeCount }
        }
        WallAtlasSheet(
            currentSector = atlasSector,
            cameraX = atlasCamera.centerX,
            cameraY = atlasCamera.centerY,
            zoomPercent = atlasZoomPercent,
            totalWallStrokes = displayedWallStrokes.size,
            loadedSectorCount = sectorStrokeCache.size,
            sectors = sectors,
            savedCorners = savedCorners,
            recentMarks = recentMarks,
            onDismiss = { showAtlasSheet = false },
            onJumpOrigin = { glideCameraTo(0f, 0f, 1f) },
            onCenterArtwork = {
                val (cx, cy) = WallViewModel.computeArtworkCenter(displayedWallStrokes)
                glideCameraTo(cx, cy, 1f)
            },
            onRandomArtwork = {
                val cur = cameraState.value
                val (rx, ry) = WallViewModel.pickRandomArtworkPoint(
                    displayedWallStrokes,
                    cur.centerX,
                    cur.centerY
                )
                glideCameraTo(rx, ry, 1f)
            },
            onJumpSector = { cx, cy ->
                val (wx, wy) = WallSectorMath.sectorCenterWorld(cx, cy)
                glideCameraTo(wx, wy, 0.85f)
            },
            onWarpToPoint = { wx, wy ->
                val curZoom = cameraState.value.zoom
                val targetZoom = if (curZoom < 0.75f) 1f else curZoom
                glideCameraTo(wx, wy, targetZoom)
                val clampedX = wx.coerceIn(-950_000f, 950_000f).toInt()
                val clampedY = wy.coerceIn(-950_000f, 950_000f).toInt()
                noticeActionLabel = null
                noticeActionTarget = null
                notice = "Warped to X $clampedX, Y $clampedY."
            },
            onJumpRecentMark = { mark ->
                glideCameraTo(mark.x, mark.y, mark.zoom)
            },
            onPinRecentMark = { mark ->
                val sec = WallSectorMath.parseSector(mark.chunkId)
                val label = if (sec != null) "Sector (${sec.first}, ${sec.second})" else "Saved Sketch"
                savedCorners = localStore.addLocalBookmark(label, mark.x, mark.y, mark.zoom)
                notice = "Pinned corner \"$label\""
            },
            onPinCurrentCorner = { label ->
                val cur = cameraState.value
                savedCorners = localStore.addLocalBookmark(label, cur.centerX, cur.centerY, cur.zoom)
                notice = "Pinned corner \"$label\""
            },
            onJumpCorner = { corner ->
                glideCameraTo(corner.x.toFloat(), corner.y.toFloat(), corner.zoom.toFloat())
                notice = "Jumped to \"${corner.label}\""
            },
            onDeleteCorner = { cornerId ->
                savedCorners = localStore.deleteLocalBookmark(cornerId)
            },
            onShareSpot = {
                PostcardExporter.copyAndShareSpotLink(context, cameraState.value)
                notice = "Spot link copied! Share to jump right here."
            },
            onExportPostcard = {
                showAtlasSheet = false
                showPostcardSheet = true
            },
            onOpenArchive = { showArchiveSheet = true }
        )
    }

    if (showPostcardSheet) {
        PostcardStudioSheet(
            strokes = displayedWallStrokes,
            camera = cameraState.value,
            viewportSizePx = viewportSize,
            onDismiss = { showPostcardSheet = false },
            onExportPostcard = { postcardOpts ->
                val ok = PostcardExporter.shareViewportPostcard(
                    context = context,
                    strokes = displayedWallStrokes,
                    camera = cameraState.value,
                    viewportSizePx = viewportSize,
                    options = postcardOpts
                )
                if (!ok) notice = "Unable to export postcard right now."
            }
        )
    }

    if (showShortcutsSheet) {
        KeyboardShortcutsSheet(onDismiss = { showShortcutsSheet = false })
    }

    if (showArchiveSheet) {
        WallArchiveSheet(
            onDismiss = { showArchiveSheet = false },
            preloadThumbnails = performanceSettings.richSurfaceGrain && performanceSettings.liveWallStream
        )
    }

    if (showGuidelinesViewer) {
        CommunityGuidelinesDialog(
            requireAcceptance = false,
            onAccept = { showGuidelinesViewer = false },
            onDismissOrSignOut = { showGuidelinesViewer = false }
        )
    }

    if (showPrivacyPolicySheet) {
        PrivacyPolicySheet(onDismiss = { showPrivacyPolicySheet = false })
    }

    if (showClearDataDialog) {
        ClearLocalDataConfirmDialog(
            onDismiss = { showClearDataDialog = false },
            onConfirmClear = {
                showClearDataDialog = false
                draftPoints.clear()
                newlyUnlockedTool = null
                newlyUnlockedMasterPigments = false
                inspectedStroke = null
                selectedArea = null
                localState = localStore.clearAllLocalData()
                redoStack.clear()
                sessionLocalStrokes = 0
                signInNudgeDismissedAtMs = 0L
                savedCorners = localStore.loadLocalBookmarks()
                selectedTool = DrawingTool.GRAPHITE_PENCIL
                selectedColorArgb = AtelierPalette.defaultColorArgb
                strokeWidth = DrawingTool.GRAPHITE_PENCIL.defaultWidth
                strokeOpacity = DrawingTool.GRAPHITE_PENCIL.defaultOpacity
                selectedBlendMode = StrokeBlendMode.NORMAL
                cameraState.value = CameraState(0f, 0f, 1f)
                notice = "Cleared local device cookie & saved strokes."
            }
        )
    }

    if (showLocalNudgeDialog && localState.strokes.isNotEmpty()) {
        LocalOnlySignInDialog(
            localStrokeCount = localState.strokes.size,
            isSigningIn = isSigningIn,
            onSignIn = {
                val nowMs = System.currentTimeMillis()
                signInNudgeDismissedAtMs = nowMs
                localStore.dismissSignInNudge(nowMs)
                showLocalNudgeDialog = false
                openSignInSheet(SignInContextReason.PUBLISH)
            },
            onKeepDrawingLocally = {
                val nowMs = System.currentTimeMillis()
                signInNudgeDismissedAtMs = nowMs
                localStore.dismissSignInNudge(nowMs)
                showLocalNudgeDialog = false
            }
        )
    }

    if (showSignInSheet) {
        PubWallSignInSheet(
            credentialManager = credentialManager,
            reason = signInSheetReason,
            unsyncedLocalCount = localState.unpublishedStrokes.size,
            initialArtistName = profile.artistName,
            inviteCode = incomingStudioInviteCode,
            onDismiss = { showSignInSheet = false },
            onAuthSuccess = { welcomeNotice ->
                showSignInSheet = false
                if (!welcomeNotice.isNullOrBlank()) {
                    notice = welcomeNotice
                }
                onSignedInFromGuest(isGazer)
            }
        )
    }

    pendingDeleteArea?.let { (strokesToDelete, description) ->
        ConfirmDeleteSelectedStrokesDialog(
            count = strokesToDelete.size,
            description = description,
            isLiveWall = false,
            onDismiss = { pendingDeleteArea = null },
            onConfirm = {
                val ids = strokesToDelete.map { it.id }.toSet()
                localState = localStore.removeStrokesByIds(ids)
                pendingDeleteArea = null
                selectedArea = null
                inspectedStroke = null
                notice = "Deleted ${ids.size} selected stroke${if (ids.size == 1) "" else "s"}."
            }
        )
    }
}

@Composable
private fun LocalOnlySignInDialog(
    localStrokeCount: Int,
    isSigningIn: Boolean,
    onSignIn: () -> Unit,
    onKeepDrawingLocally: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepDrawingLocally,
        containerColor = LimestonePaperLight,
        titleContentColor = EspressoInk,
        textContentColor = EspressoInk,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = TerracottaPrimary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, TerracottaPrimary.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = stringResource(R.string.local_nudge_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = TerracottaPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.local_nudge_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        text = {
            Text(
                text = stringResource(R.string.local_nudge_body, localStrokeCount),
                style = MaterialTheme.typography.bodyMedium,
                color = EspressoInk.copy(alpha = 0.86f)
            )
        },
        confirmButton = {
            Button(
                onClick = onSignIn,
                enabled = !isSigningIn,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TerracottaPrimary,
                    contentColor = LimestonePaperLight
                ),
                modifier = Modifier.testTag("local_nudge_sign_in_button")
            ) {
                Text(
                    text = stringResource(R.string.local_nudge_cta_sign_in),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onKeepDrawingLocally,
                modifier = Modifier.testTag("local_nudge_dismiss_button")
            ) {
                Text(
                    text = stringResource(R.string.local_nudge_cta_later),
                    color = EspressoInk.copy(alpha = 0.68f)
                )
            }
        }
    )
}

@Composable
private fun GuestModeChip(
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
            .clickable(onClick = onClick)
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
            Icon(icon, contentDescription = if (showLabel) null else label, tint = LimestonePaperLight, modifier = Modifier.size(16.dp))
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
private fun GuestLiveSectorZoomText(cameraState: StateFlow<CameraState>) {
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
private fun GuestLiveZoomPercentChip(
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
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    )
}

@Composable
private fun GuestCameraBoundWallCanvas(
    cameraState: StateFlow<CameraState>,
    strokes: List<WallStroke>,
    draftPoints: List<StrokePoint>,
    draftSeed: Long,
    selectedTool: DrawingTool,
    selectedColorArgb: Long,
    strokeWidth: Float,
    strokeOpacity: Float,
    strokeBlendMode: StrokeBlendMode,
    spatialIndex: SpatialStrokeIndex,
    interactionMode: InteractionMode,
    highlightedStrokeIds: Set<String>,
    selectedAreaWorldBounds: FloatArray?,
    allowInspectInPan: Boolean,
    richSurfaceGrain: Boolean,
    frostedOverlays: Boolean,
    gridStyle: WallGridStyle,
    activeStencil: com.example.data.StencilMask?,
    onUpdateStencil: (com.example.data.StencilMask) -> Unit,
    activeGuide: com.example.data.DraftingGuide?,
    onUpdateGuide: (com.example.data.DraftingGuide) -> Unit,
    onInspectTap: (StrokePoint) -> Unit,
    onSelectWorldRect: (Float, Float, Float, Float) -> Unit,
    onViewportSizeChanged: (IntSize) -> Unit,
    onBeginStroke: (StrokePoint) -> Unit,
    onExtendStroke: (StrokePoint) -> Unit,
    onFinishStroke: () -> Unit,
    onStrokeSoundBegin: (Float, Float, Float) -> Unit,
    onStrokeSoundMove: (Float, Float, Float) -> Unit,
    onStrokeSoundEnd: () -> Unit,
    onCancelDraft: () -> Unit,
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
        onStrokeSoundBegin = onStrokeSoundBegin,
        onStrokeSoundMove = onStrokeSoundMove,
        onStrokeSoundEnd = onStrokeSoundEnd,
        onCancelDraft = onCancelDraft,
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
private fun GuestCameraBoundWallMinimap(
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
private fun GuestCameraBoundFrontierPill(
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
                .testTag("guest_frontier_boundary_pill")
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

