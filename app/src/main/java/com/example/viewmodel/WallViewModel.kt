package com.example.viewmodel

import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveWallSpace
import com.example.data.ArtistAlertStatus
import com.example.data.ArtistWallEntry
import com.example.data.AtelierPalette
import com.example.data.DrawingTool
import com.example.data.MAX_EXTRA_HOURLY_QUOTA
import com.example.data.MAX_FRONTIER_SECTORS
import com.example.data.MAX_STUDIO_LEASE_SLOTS
import com.example.data.MAX_STROKES_PER_HOUR
import com.example.data.PendingTrialStroke
import com.example.data.PerformanceSettings
import com.example.data.PrivateStudio
import com.example.data.PrivateStudioRepository
import com.example.data.QuotaClock
import com.example.data.ReportReason
import com.example.data.SavedCorner
import com.example.data.SectorSummary
import com.example.data.StaffMember
import com.example.data.StaffRole
import com.example.data.StrokeBlendMode
import com.example.data.StrokePoint
import com.example.data.StudioLeaseStatus
import com.example.data.StudioRole
import com.example.data.StudioSurfaceTone
import com.example.data.UserProfile
import com.example.data.WallReportItem
import com.example.data.WallRepository
import com.example.data.WallSectorMath
import com.example.data.WallStroke
import com.example.data.WallStrokeCacheStore
import com.example.data.WallStrokeDeltaBatch
import com.example.data.WallStrokeMerger
import com.example.ui.components.isServerQuotaExceededError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

enum class InteractionMode {
    DRAW,
    PAN,
    SELECT,
    ZOOM_REGION
}

sealed interface WallFeedState {
    data object Loading : WallFeedState
    data class Ready(val strokes: List<WallStroke>) : WallFeedState
    data class Error(val message: String) : WallFeedState
}

data class CameraState(
    val centerX: Float = 0f,
    val centerY: Float = 0f,
    val zoom: Float = 1f
)

data class WallUiState(
    val profile: UserProfile = UserProfile(),
    val profileLoaded: Boolean = false,
    val selectedTool: DrawingTool = DrawingTool.GRAPHITE_PENCIL,
    val selectedColorArgb: Long = AtelierPalette.defaultColorArgb,
    val strokeWidth: Float = DrawingTool.GRAPHITE_PENCIL.defaultWidth,
    val strokeOpacity: Float = DrawingTool.GRAPHITE_PENCIL.defaultOpacity,
    val selectedBlendMode: StrokeBlendMode = StrokeBlendMode.NORMAL,
    val activeStencil: com.example.data.StencilMask? = null,
    val activeGuide: com.example.data.DraftingGuide? = null,
    val interactionMode: InteractionMode = InteractionMode.DRAW,
    val wallGazerMode: Boolean = false,
    val camera: CameraState = CameraState(),
    val activeDraftPoints: List<StrokePoint> = emptyList(),
    val activeDraftSeed: Long = 0L,
    val undoStackIds: List<String> = emptyList(),
    val redoStack: List<WallStroke> = emptyList(),
    val currentHourBucket: Long = QuotaClock.currentHourBucket(),
    val secondsUntilQuotaReset: Int = QuotaClock.secondsUntilNextHour(),
    val isSyncingStroke: Boolean = false,
    val isUndoing: Boolean = false,
    val isRedoing: Boolean = false,
    val isSubmittingReport: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val isRefreshingWall: Boolean = false,
    val loadedSectorCount: Int = 0,
    val performanceSettings: PerformanceSettings = PerformanceSettings.Full,
    val savedCorners: List<SavedCorner> = emptyList(),
    val admireCountsByStroke: Map<String, Int> = emptyMap(),
    val myAdmiredStrokeIds: Set<String> = emptySet(),
    val totalAdmiresReceived: Int = 0,
    val newlyUnlockedTool: DrawingTool? = null,
    val newlyUnlockedMasterPigments: Boolean = false,
    val staffRole: StaffRole = StaffRole.NONE,
    val adminReports: List<WallReportItem> = emptyList(),
    val adminArtists: List<UserProfile> = emptyList(),
    val staffMembers: List<StaffMember> = emptyList(),
    val artistAlertStatus: ArtistAlertStatus? = null,
    val isPerformingModAction: Boolean = false,
    val isServerQuotaExceeded: Boolean = false,
    val isServerQuotaDismissed: Boolean = false,
    val activeSpace: ActiveWallSpace = ActiveWallSpace.PublicWall,
    val myStudios: List<PrivateStudio> = emptyList(),
    val adminAllStudios: List<PrivateStudio> = emptyList(),
    val studioBookmarks: List<SavedCorner> = emptyList(),
    val isStudioActionBusy: Boolean = false,
    val statusNotice: String? = null,
    val statusNoticeActionLabel: String? = null,
    val statusNoticeTarget: Pair<Float, Float>? = null
) {
    val activePrivateStudio: PrivateStudio?
        get() = (activeSpace as? ActiveWallSpace.PrivateStudioSpace)?.let { space ->
            myStudios.firstOrNull { it.id == space.studioId }
        }

    val isInPrivateStudio: Boolean
        get() = activeSpace is ActiveWallSpace.PrivateStudioSpace

    val activeSurfaceTone: StudioSurfaceTone
        get() = activePrivateStudio?.tone ?: StudioSurfaceTone.LIMESTONE

    val allToolsUnlockedInCurrentSpace: Boolean
        get() = isInPrivateStudio && !isCurrentSpaceReadOnly

    val isCurrentSpaceReadOnly: Boolean
        get() {
            if (wallGazerMode) return true
            val studio = activePrivateStudio ?: return false
            val uid = profile.userId
            return !studio.canDraw(uid)
        }

    val activeBookmarks: List<SavedCorner>
        get() = if (isInPrivateStudio) studioBookmarks else savedCorners

    val ownedStudioCount: Int
        get() = myStudios.count { it.ownerId == profile.userId && it.ownerId.isNotBlank() }

    val remainingLeaseSlots: Int
        get() = (profile.studioLeaseSlots.toInt() - ownedStudioCount).coerceAtLeast(0)

    val canCreateNewStudio: Boolean
        get() = staffRole.isAdmin || remainingLeaseSlots > 0

    val showServerQuotaBanner: Boolean
        get() = isServerQuotaExceeded && !isServerQuotaDismissed

    val maxStrokesPerHour: Int
        get() = profile.maxStrokesPerHour

    val strokesUsedThisHour: Int
        get() = profile.effectiveStrokesInBucket(currentHourBucket)

    val strokesRemainingThisHour: Int
        get() = profile.remainingStrokesInBucket(currentHourBucket)

    val isQuotaExhausted: Boolean
        get() = if (isInPrivateStudio) false else strokesRemainingThisHour <= 0

    val canUndo: Boolean
        get() = !wallGazerMode && !isCurrentSpaceReadOnly && undoStackIds.isNotEmpty() && !isUndoing && !isRedoing

    val canRedo: Boolean
        get() = !wallGazerMode && !isCurrentSpaceReadOnly && !isQuotaExhausted &&
            redoStack.isNotEmpty() && !isUndoing && !isRedoing && !isSyncingStroke

    val isCurrentMediumCustomized: Boolean
        get() = !com.example.data.MediumBrushSettings(
            width = strokeWidth,
            opacity = strokeOpacity,
            blendMode = selectedBlendMode
        ).isDefaultFor(selectedTool)

    val currentSector: Pair<Int, Int>
        get() = WallSectorMath.sectorCoord(camera.centerX) to WallSectorMath.sectorCoord(camera.centerY)
}

@OptIn(ExperimentalCoroutinesApi::class)
class WallViewModel(
    private val repository: WallRepository,
    val currentUserId: String,
    initialDisplayName: String,
    initialPerformanceSettings: PerformanceSettings = PerformanceSettings.Full,
    private val strokeCacheStore: WallStrokeCacheStore? = null,
    private val privateStudioRepository: PrivateStudioRepository? = null,
    private val localStore: com.example.data.LocalDeviceWallStore? = null
) : ViewModel() {

    private val mediumSettingsCache: MutableMap<String, com.example.data.MediumBrushSettings> =
        mutableMapOf()
    private val locallyModifiedTools = mutableSetOf<String>()

    private fun settingsForTool(tool: DrawingTool): com.example.data.MediumBrushSettings {
        return mediumSettingsCache[tool.id]?.clampedFor(tool)
            ?: com.example.data.MediumBrushSettings.defaultFor(tool)
    }

    private fun persistToolSettings(tool: DrawingTool, settings: com.example.data.MediumBrushSettings) {
        locallyModifiedTools.add(tool.id)
        val clamped = settings.clampedFor(tool)
        if (clamped.isDefaultFor(tool)) {
            mediumSettingsCache.remove(tool.id)
        } else {
            mediumSettingsCache[tool.id] = clamped
        }
        localStore?.saveMediumSettings(tool, clamped)
    }

    private data class WallSyncMeta(
        val loaded: Boolean = false,
        val errorMessage: String? = null
    )

    private val _uiState = MutableStateFlow(
        run {
            val initialMedium = settingsForTool(DrawingTool.GRAPHITE_PENCIL)
            WallUiState(
                strokeWidth = initialMedium.width,
                strokeOpacity = initialMedium.opacity,
                selectedBlendMode = initialMedium.blendMode,
                performanceSettings = initialPerformanceSettings
            )
        }
    )
    val uiState: StateFlow<WallUiState> = _uiState.asStateFlow()

    // Dedicated high-frequency camera & draft channels so panning, flinging, and sketching
    // never trigger full-screen WallUiState recompositions.
    private val _cameraState = MutableStateFlow(CameraState())
    val cameraState: StateFlow<CameraState> = _cameraState.asStateFlow()

    val draftPointsState: SnapshotStateList<StrokePoint> = mutableStateListOf()
    val hasDraftPointsState: State<Boolean> = derivedStateOf { draftPointsState.isNotEmpty() }

    private val manualWallStrokes = MutableStateFlow<List<WallStroke>>(emptyList())
    private val wallSyncMetaFlow = MutableStateFlow(WallSyncMeta())
    private val studioStrokesFlow = MutableStateFlow<List<WallStroke>>(emptyList())
    private val studioSyncMetaFlow = MutableStateFlow(WallSyncMeta(loaded = true))
    private val sectorCacheFlow = MutableStateFlow<Map<String, List<WallStroke>>>(emptyMap())
    private val deletedStrokeIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    private val viewportSizeFlow = MutableStateFlow(1080f to 2200f)
    private val isGlobalWallCappedFlow = MutableStateFlow(false)
    private val adminConsoleOpenFlow = MutableStateFlow(false)
    private val appInForegroundFlow = MutableStateFlow(true)
    private val ambientStrollActiveFlow = MutableStateFlow(false)

    private val activeSpaceFlow = _uiState
        .map { it.activeSpace }
        .distinctUntilChanged()

    private val blockedIdsFlow = _uiState
        .map { it.profile.blockedUserIds.toSet() }
        .distinctUntilChanged()

    private val liveWallStreamFlow = _uiState
        .map { it.performanceSettings.liveWallStream }
        .distinctUntilChanged()

    private val liveAdmiresStreamFlow = _uiState
        .map { it.performanceSettings.liveAdmiresStream }
        .distinctUntilChanged()

    private val publicWallFeedFlow = combine(
        manualWallStrokes,
        wallSyncMetaFlow,
        sectorCacheFlow,
        deletedStrokeIdsFlow,
        blockedIdsFlow
    ) { globalStrokes, syncMeta, sectorCache, deletedIds, blockedIds ->
        if (!syncMeta.loaded && globalStrokes.isEmpty()) {
            val err = syncMeta.errorMessage
            if (err != null) {
                WallFeedState.Error(err)
            } else {
                WallFeedState.Loading
            }
        } else {
            val merged = WallStrokeMerger.merge(
                globalStrokes = globalStrokes,
                sectorCache = sectorCache,
                focusedSectorStrokes = emptyList(),
                deletedIds = deletedIds
            )
            if (!_uiState.value.isInPrivateStudio) {
                syncUndoStackWithServerStrokes(merged)
            }
            val filtered = if (blockedIds.isEmpty()) {
                merged
            } else {
                merged.filter { it.userId !in blockedIds }
            }
            if (_uiState.value.isServerQuotaExceeded && globalStrokes.isNotEmpty()) {
                _uiState.update { it.copy(isServerQuotaExceeded = false, isServerQuotaDismissed = false) }
            }
            WallFeedState.Ready(filtered)
        }
    }

    private val privateStudioFeedFlow = combine(
        studioStrokesFlow,
        studioSyncMetaFlow,
        deletedStrokeIdsFlow
    ) { strokes, syncMeta, deletedIds ->
        if (!syncMeta.loaded && strokes.isEmpty()) {
            val err = syncMeta.errorMessage
            if (err != null) WallFeedState.Error(err) else WallFeedState.Loading
        } else {
            val filtered = if (deletedIds.isEmpty()) strokes else strokes.filterNot { it.id in deletedIds }
            if (_uiState.value.isInPrivateStudio) {
                syncUndoStackWithServerStrokes(filtered)
            }
            WallFeedState.Ready(filtered)
        }
    }

    val wallFeedState: StateFlow<WallFeedState> = activeSpaceFlow
        .flatMapLatest { space ->
            when (space) {
                ActiveWallSpace.PublicWall -> publicWallFeedFlow
                is ActiveWallSpace.PrivateStudioSpace -> privateStudioFeedFlow
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = WallFeedState.Loading
        )

    private var hasHydratedFromCloud = false
    private var hasExternalDeepLinkCamera = false
    private var hasUserMovedCamera = false
    private var hasAppliedFrontierSpawn = false
    private var pendingFrontierSpawn = initialPerformanceSettings.frontierSpawnEveryVisit
    private var viewportSyncJob: Job? = null
    private var hasPendingViewportSync = false
    private var lastSyncedViewportX: Float? = null
    private var lastSyncedViewportY: Float? = null
    private var lastSyncedViewportZoom: Float? = null
    private var lastSyncedTool: DrawingTool? = null
    private var lastSyncedColorArgb: Long? = null
    private var backgroundGraceJob: Job? = null
    private var noticeClearJob: Job? = null
    private var cameraGlideJob: Job? = null
    private var staffCollectionsJob: Job? = null
    private var cacheSaveJob: Job? = null
    private var studioCacheSaveJob: Job? = null

    private var wallSeedGeneratedAt: String = ""
    private var wallSeedStrokeCount: Int = 0
    private var wallSeedCheckedAtMs: Long = 0L
    private var needsSeedReconcile: Boolean = false
    private var wallWatermarkMs: Long = 0L
    private var studioWatermarkMs: Long = 0L
    private data class CachedStrokeAdmire(
        val count: Int,
        val admiredByMe: Boolean,
        val fetchedAtMs: Long
    )

    private val strokeAdmireCache = HashMap<String, CachedStrokeAdmire>()
    private val strokeAdmireInFlight = HashSet<String>()
    private var artistAdmiresLoadedAtMs: Long = 0L
    private var artistAdmiresLoading: Boolean = false
    private var savedPublicCamera: CameraState? = null
    private val savedStudioCameras = HashMap<String, CameraState>()

    init {
        hydrateMediumSettingsAsync()
        initializeArtistSession(initialDisplayName)
        observeArtistProfile()
        observeStaffRoleAndConsole()
        observeSavedCorners()
        observeWallAdmiresSetting()
        startCacheSeedAndDeltaWallSync()
        observeMyPrivateStudios()
        observeActiveStudioData()
        observeFrontierSpawnReadiness()
        observeVisibleSectorChunks()
        startQuotaClockTicker()
    }

    private fun hydrateMediumSettingsAsync() {
        val store = localStore ?: return
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { store.loadAllMediumSettings() }
            if (loaded.isEmpty()) return@launch
            for ((toolId, settings) in loaded) {
                if (toolId !in locallyModifiedTools) {
                    mediumSettingsCache[toolId] = settings
                }
            }
            val currentTool = _uiState.value.selectedTool
            if (currentTool.id !in locallyModifiedTools) {
                val remembered = settingsForTool(currentTool)
                _uiState.update {
                    it.copy(
                        strokeWidth = remembered.width,
                        strokeOpacity = remembered.opacity,
                        selectedBlendMode = remembered.blendMode
                    )
                }
            }
        }
    }

    private fun schedulePersistStrokeCache() {
        val store = strokeCacheStore ?: return
        cacheSaveJob?.cancel()
        cacheSaveJob = viewModelScope.launch {
            delay(1_200L)
            val snapshot = manualWallStrokes.value
            if (snapshot.isNotEmpty()) {
                store.saveCache(
                    seedGeneratedAt = wallSeedGeneratedAt,
                    seedCheckedAtMs = wallSeedCheckedAtMs,
                    watermarkMs = wallWatermarkMs,
                    strokes = snapshot,
                    seedStrokeCount = wallSeedStrokeCount
                )
            }
        }
    }

    private fun ingestDeltaBatch(batch: WallStrokeDeltaBatch) {
        if (batch.removedIds.isNotEmpty()) {
            deletedStrokeIdsFlow.update { it + batch.removedIds }
        }
        val nextList = if (batch.isBootstrap) {
            isGlobalWallCappedFlow.value = batch.addedOrModified.size >= WallRepository.WALL_GLOBAL_BOOTSTRAP_LIMIT.toInt()
            batch.addedOrModified.filterNot { it.id in deletedStrokeIdsFlow.value }
        } else {
            WallStrokeCacheStore.mergeDelta(
                existing = manualWallStrokes.value,
                addedOrModified = batch.addedOrModified,
                removedIds = batch.removedIds,
                deletedIds = deletedStrokeIdsFlow.value
            )
        }
        manualWallStrokes.value = nextList
        wallWatermarkMs = WallStrokeCacheStore.computeWatermarkMs(nextList, wallWatermarkMs)
        wallSyncMetaFlow.value = WallSyncMeta(loaded = true, errorMessage = null)
        if (_uiState.value.isServerQuotaExceeded) {
            _uiState.update { it.copy(isServerQuotaExceeded = false, isServerQuotaDismissed = false) }
        }
        if (batch.addedOrModified.isNotEmpty() || batch.removedIds.isNotEmpty() || batch.isBootstrap) {
            schedulePersistStrokeCache()
        }
    }

    private fun startCacheSeedAndDeltaWallSync() {
        viewModelScope.launch {
            // Yield past the first window frame before hydrating thousands of cached strokes
            delay(80L)
            // 1. Instant 0-read hydration from on-device cache
            strokeCacheStore?.loadCache()?.let { cached ->
                if (cached.strokes.isNotEmpty()) {
                    wallSeedGeneratedAt = cached.seedGeneratedAt
                    wallSeedStrokeCount = cached.seedStrokeCount
                    wallSeedCheckedAtMs = cached.seedCheckedAtMs
                    needsSeedReconcile = cached.needsSeedReconcile
                    wallWatermarkMs = cached.watermarkMs
                    isGlobalWallCappedFlow.value = false
                    manualWallStrokes.value = cached.strokes
                    wallSyncMetaFlow.value = WallSyncMeta(loaded = true, errorMessage = null)
                }
            }

            // 2. Refresh historical baseline from zero-read CDN archive index / wall-seed.json
            val reconcilingLegacyCache = needsSeedReconcile
            strokeCacheStore?.fetchCdnSeedIfNeeded(
                currentSeedGeneratedAt = wallSeedGeneratedAt,
                currentSeedCheckedAtMs = wallSeedCheckedAtMs,
                hasExistingStrokes = manualWallStrokes.value.isNotEmpty(),
                existingStrokeCount = manualWallStrokes.value.size,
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
                        existingStrokes = manualWallStrokes.value,
                        deletedIds = deletedStrokeIdsFlow.value
                    )
                    manualWallStrokes.value = merged
                    wallWatermarkMs = if (reconcilingLegacyCache && seed.watermarkMs > 0L) {
                        seed.watermarkMs
                    } else {
                        WallStrokeCacheStore.computeWatermarkMs(merged, seed.watermarkMs)
                    }
                    isGlobalWallCappedFlow.value = false
                    wallSyncMetaFlow.value = WallSyncMeta(loaded = true, errorMessage = null)
                    schedulePersistStrokeCache()
                } else {
                    schedulePersistStrokeCache()
                }
            }

            // 3. Cold first-run fallback if neither local cache nor CDN wall-seed.json exists yet
            if (manualWallStrokes.value.isEmpty()) {
                val bootstrap = repository.fetchPublicWallStrokesDeltaOnce(
                    sinceMs = 0L,
                    forUserId = currentUserId
                )
                bootstrap.onSuccess { batch ->
                    ingestDeltaBatch(batch)
                }.onFailure { err ->
                    Log.w(TAG, "Error bootstrapping public wall strokes", err)
                    if (err.isServerQuotaExceededError()) {
                        _uiState.update { it.copy(isServerQuotaExceeded = true, isServerQuotaDismissed = false) }
                    }
                    wallSyncMetaFlow.value = WallSyncMeta(
                        loaded = false,
                        errorMessage = err.localizedMessage ?: "Unable to sync public wall"
                    )
                }
            }

            // 4. Stream ONLY live deltas (`createdAt > wallWatermarkMs - 5s`) while live sync + foreground
            combine(liveWallStreamFlow, appInForegroundFlow) { liveEnabled, inForeground ->
                liveEnabled && inForeground
            }
                .distinctUntilChanged()
                .collectLatest { shouldStream ->
                    if (!shouldStream) return@collectLatest
                    val sinceMs = wallWatermarkMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                    repository.observePublicWallStrokesDelta(
                        sinceMs = sinceMs,
                        forUserId = currentUserId,
                        onError = { err ->
                            Log.w(TAG, "Error observing live wall delta", err)
                            if (err.isServerQuotaExceededError()) {
                                _uiState.update {
                                    it.copy(isServerQuotaExceeded = true, isServerQuotaDismissed = false)
                                }
                            }
                            if (manualWallStrokes.value.isEmpty()) {
                                wallSyncMetaFlow.value = WallSyncMeta(
                                    loaded = false,
                                    errorMessage = err.localizedMessage ?: "Unable to sync public wall"
                                )
                            }
                        }
                    ).collect { batch ->
                        ingestDeltaBatch(batch)
                    }
                }
        }
    }

    fun setAdminConsoleOpen(isOpen: Boolean) {
        adminConsoleOpenFlow.value = isOpen
    }

    /**
     * Pauses background Firestore listeners after a 60-second grace period when the app leaves the
     * foreground (while immediately flushing any pending viewport/tool preference change), preventing
     * idle backgrounded sessions from consuming daily Firestore reads.
     */
    fun setAppInForeground(inForeground: Boolean) {
        if (inForeground) {
            backgroundGraceJob?.cancel()
            backgroundGraceJob = null
            if (!appInForegroundFlow.value) {
                appInForegroundFlow.value = true
            }
        } else {
            flushPendingViewportAndPreferenceSync()
            if (backgroundGraceJob == null && appInForegroundFlow.value) {
                backgroundGraceJob = viewModelScope.launch {
                    delay(STOP_TIMEOUT_MILLIS)
                    appInForegroundFlow.value = false
                    backgroundGraceJob = null
                }
            }
        }
    }

    private fun observeStaffRoleAndConsole() {
        viewModelScope.launch {
            appInForegroundFlow.flatMapLatest { inForeground ->
                if (!inForeground) {
                    staffCollectionsJob?.cancel()
                    staffCollectionsJob = null
                    emptyFlow()
                } else {
                    combine(
                        repository.observeMyStaffRole(currentUserId).distinctUntilChanged(),
                        adminConsoleOpenFlow
                    ) { role, isOpen ->
                        role to isOpen
                    }.distinctUntilChanged()
                }
            }.collect { (role, isOpen) ->
                    _uiState.update { it.copy(staffRole = role) }
                    staffCollectionsJob?.cancel()
                    staffCollectionsJob = null
                    if (role.canModerate && isOpen) {
                        staffCollectionsJob = viewModelScope.launch {
                            launch {
                                repository.observeAllWallReports().collect { reports ->
                                    _uiState.update { it.copy(adminReports = reports) }
                                }
                            }
                            launch {
                                repository.observeAllArtistProfiles().collect { artists ->
                                    _uiState.update { it.copy(adminArtists = artists) }
                                }
                            }
                            launch {
                                repository.observeStaffRoles().collect { staff ->
                                    _uiState.update { it.copy(staffMembers = staff) }
                                }
                            }
                            if (role.isAdmin) {
                                refreshArtistAlertStatus()
                                val studioRepo = privateStudioRepository
                                if (studioRepo != null) {
                                    launch {
                                        studioRepo.observeAllStudiosForAdmin().collect { studios ->
                                            _uiState.update { it.copy(adminAllStudios = studios) }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!role.canModerate) {
                        _uiState.update {
                            it.copy(
                                adminReports = emptyList(),
                                adminArtists = emptyList(),
                                staffMembers = emptyList(),
                                adminAllStudios = emptyList(),
                                artistAlertStatus = null
                            )
                        }
                    }
                }
        }
    }

    fun updateViewportSize(widthPx: Float, heightPx: Float) {
        if (widthPx > 0f && heightPx > 0f) {
            viewportSizeFlow.value = widthPx to heightPx
        }
    }

    fun setAmbientStrollActive(active: Boolean) {
        ambientStrollActiveFlow.value = active
    }

    private fun observeVisibleSectorChunks() {
        viewModelScope.launch {
            val allowPublicSectorLoadingFlow = combine(
                isGlobalWallCappedFlow,
                ambientStrollActiveFlow,
                activeSpaceFlow,
                appInForegroundFlow
            ) { isCapped, isStrolling, space, inForeground ->
                isCapped && !isStrolling && space is ActiveWallSpace.PublicWall && inForeground
            }.distinctUntilChanged()

            combine(
                _cameraState,
                viewportSizeFlow,
                allowPublicSectorLoadingFlow
            ) { cam, size, allowed ->
                if (!allowed) {
                    emptyList()
                } else {
                    WallSectorMath.visibleSectorIds(
                        centerX = cam.centerX,
                        centerY = cam.centerY,
                        zoom = cam.zoom,
                        viewportWidthPx = size.first,
                        viewportHeightPx = size.second,
                        maxSectors = 4
                    )
                }
            }
                .distinctUntilChanged()
                .collectLatest { sectorIds ->
                    if (sectorIds.isEmpty()) return@collectLatest
                    delay(450L)
                    val cachedKeys = sectorCacheFlow.value.keys
                    val missing = sectorIds.filter { it !in cachedKeys }
                    if (missing.isEmpty()) return@collectLatest
                    fetchAndCacheSectors(missing)
                }
        }
    }

    private suspend fun fetchAndCacheSectors(sectorIds: List<String>) {
        if (sectorIds.isEmpty()) return
        val fetched = coroutineScope {
            sectorIds.map { chunkId ->
                async {
                    val res = repository.fetchSectorStrokes(chunkId = chunkId, forUserId = currentUserId)
                    res.getOrNull()?.let { chunkId to it }
                }
            }.awaitAll().filterNotNull().toMap()
        }
        if (fetched.isNotEmpty()) {
            sectorCacheFlow.update { current ->
                WallStrokeMerger.putLru(current, fetched)
            }
            _uiState.update { it.copy(loadedSectorCount = sectorCacheFlow.value.size) }
        }
    }

    private fun observeFrontierSpawnReadiness() {
        viewModelScope.launch {
            wallFeedState.collect { feed ->
                if (feed is WallFeedState.Ready && feed.strokes.isNotEmpty()) {
                    tryApplyPendingFrontierSpawn(feed.strokes)
                }
            }
        }
    }

    private fun tryApplyPendingFrontierSpawn(strokes: List<WallStroke>) {
        if (!pendingFrontierSpawn || hasAppliedFrontierSpawn || hasExternalDeepLinkCamera || hasUserMovedCamera) {
            return
        }
        if (strokes.isEmpty()) return
        hasAppliedFrontierSpawn = true
        pendingFrontierSpawn = false
        val (fx, fy) = pickFrontierSpawnPoint(strokes)
        _cameraState.value = CameraState(centerX = fx, centerY = fy, zoom = 1f)
        scheduleViewportAndPreferenceSync()
        val sx = WallSectorMath.sectorCoord(fx)
        val sy = WallSectorMath.sectorCoord(fy)
        showNotice("Landed on the frontier · Sector ($sx, $sy)")
    }

    fun dismissServerQuotaBanner() {
        _uiState.update { it.copy(isServerQuotaDismissed = true) }
    }

    private fun reportCloudError(error: Throwable, fallbackMessage: String, showToastIfNotQuota: Boolean = true) {
        if (error.isServerQuotaExceededError()) {
            _uiState.update { it.copy(isServerQuotaExceeded = true, isServerQuotaDismissed = false) }
        } else if (showToastIfNotQuota) {
            showNotice(error.localizedMessage ?: fallbackMessage)
        }
    }

    private fun initializeArtistSession(initialDisplayName: String) {
        viewModelScope.launch {
            val result = repository.ensureUserProfile(currentUserId, initialDisplayName)
            result.onFailure { err ->
                reportCloudError(err, "Could not initialize artist profile.")
            }
        }
    }

    private fun observeArtistProfile() {
        viewModelScope.launch {
            appInForegroundFlow.flatMapLatest { inForeground ->
                if (inForeground) {
                    repository.observeUserProfile(currentUserId)
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            Log.w(TAG, "Error observing artist profile", firestoreError ?: error)
                            reportCloudError(firestoreError ?: error, "Profile sync interrupted.")
                        }
                } else {
                    emptyFlow()
                }
            }.collect { profile ->
                    if (profile == null) return@collect
                    if (_uiState.value.isServerQuotaExceeded) {
                        _uiState.update { it.copy(isServerQuotaExceeded = false, isServerQuotaDismissed = false) }
                    }
                    var triggerSpawnFromHydration = false
                    _uiState.update { state ->
                        if (!hasHydratedFromCloud) {
                            hasHydratedFromCloud = true
                            val cloudTool = DrawingTool.fromId(profile.selectedTool)
                            val safeTool = if (cloudTool.isUnlocked(profile.totalStrokes, profile.activeDays)) {
                                cloudTool
                            } else {
                                DrawingTool.GRAPHITE_PENCIL
                            }
                            val isFreshProfile = profile.totalStrokes == 0L &&
                                kotlin.math.abs(profile.lastViewportX) < 1.0 &&
                                kotlin.math.abs(profile.lastViewportY) < 1.0 &&
                                kotlin.math.abs(profile.lastViewportZoom - 1.0) < 0.01
                            val wantsFrontier = !hasExternalDeepLinkCamera &&
                                !hasUserMovedCamera &&
                                !hasAppliedFrontierSpawn &&
                                (isFreshProfile || state.performanceSettings.frontierSpawnEveryVisit)
                            if (wantsFrontier) {
                                pendingFrontierSpawn = true
                                triggerSpawnFromHydration = true
                            }
                            val hydratedCamera = if (hasExternalDeepLinkCamera || hasAppliedFrontierSpawn || wantsFrontier) {
                                _cameraState.value
                            } else {
                                CameraState(
                                    centerX = profile.lastViewportX.toFloat(),
                                    centerY = profile.lastViewportY.toFloat(),
                                    zoom = profile.lastViewportZoom.toFloat().coerceIn(MIN_ZOOM, MAX_ZOOM)
                                )
                            }
                            _cameraState.value = hydratedCamera
                            lastSyncedViewportX = hydratedCamera.centerX
                            lastSyncedViewportY = hydratedCamera.centerY
                            lastSyncedViewportZoom = hydratedCamera.zoom
                            lastSyncedTool = safeTool
                            lastSyncedColorArgb = profile.selectedColor
                            val remembered = settingsForTool(safeTool)
                            state.copy(
                                profile = profile,
                                profileLoaded = true,
                                selectedTool = safeTool,
                                strokeWidth = remembered.width,
                                strokeOpacity = remembered.opacity,
                                selectedBlendMode = remembered.blendMode,
                                selectedColorArgb = profile.selectedColor
                            )
                        } else {
                            state.copy(
                                profile = profile,
                                profileLoaded = true
                            )
                        }
                    }
                    if (triggerSpawnFromHydration) {
                        val readyStrokes = (wallFeedState.value as? WallFeedState.Ready)?.strokes
                        if (!readyStrokes.isNullOrEmpty()) {
                            tryApplyPendingFrontierSpawn(readyStrokes)
                        }
                    }
                }
        }
    }

    private fun observeSavedCorners() {
        viewModelScope.launch {
            appInForegroundFlow.flatMapLatest { inForeground ->
                if (inForeground) {
                    repository.observeSavedCorners(currentUserId)
                } else {
                    emptyFlow()
                }
            }.collect { corners ->
                    _uiState.update { it.copy(savedCorners = corners) }
                }
        }
    }

    private fun observeWallAdmiresSetting() {
        viewModelScope.launch {
            liveAdmiresStreamFlow.collect { enabled ->
                if (!enabled) {
                    strokeAdmireCache.clear()
                    strokeAdmireInFlight.clear()
                    artistAdmiresLoadedAtMs = 0L
                    _uiState.update {
                        it.copy(
                            admireCountsByStroke = emptyMap(),
                            myAdmiredStrokeIds = emptySet(),
                            totalAdmiresReceived = 0
                        )
                    }
                }
            }
        }
    }

    /**
     * Scoped, per-stroke 5-minute-cached admire loader (P2 optimization, mirrors Web).
     * Consumes 1 read (own stroke) or 2 reads (another artist's stroke) per newly inspected
     * public stroke instead of scanning 250 global admire records.
     */
    fun ensureStrokeAdmireLoaded(stroke: WallStroke?, force: Boolean = false) {
        if (!_uiState.value.performanceSettings.liveAdmiresStream) return
        if (_uiState.value.activePrivateStudio != null) return
        val strokeId = stroke?.id?.trim().orEmpty()
        if (strokeId.isBlank() || strokeId.startsWith("loc_")) return

        val now = System.currentTimeMillis()
        val cached = strokeAdmireCache[strokeId]
        if (!force && cached != null && (now - cached.fetchedAtMs) < ADMIRES_CACHE_TTL_MS) {
            _uiState.update { state ->
                val nextCounts = state.admireCountsByStroke.toMutableMap().apply { put(strokeId, cached.count) }
                val nextMine = if (cached.admiredByMe) state.myAdmiredStrokeIds + strokeId else state.myAdmiredStrokeIds - strokeId
                state.copy(admireCountsByStroke = nextCounts, myAdmiredStrokeIds = nextMine)
            }
            return
        }
        if (strokeId in strokeAdmireInFlight) return
        strokeAdmireInFlight.add(strokeId)
        val authorId = stroke?.userId
        viewModelScope.launch {
            try {
                val res = repository.fetchStrokeAdmireSummary(
                    strokeId = strokeId,
                    currentUserId = currentUserId,
                    strokeAuthorId = authorId
                )
                res.onSuccess { summary ->
                    if (!_uiState.value.performanceSettings.liveAdmiresStream) return@onSuccess
                    strokeAdmireCache[strokeId] = CachedStrokeAdmire(
                        count = summary.count,
                        admiredByMe = summary.admiredByMe,
                        fetchedAtMs = System.currentTimeMillis()
                    )
                    _uiState.update { state ->
                        val nextCounts = state.admireCountsByStroke.toMutableMap().apply {
                            put(strokeId, summary.count)
                        }
                        val nextMine = if (summary.admiredByMe) {
                            state.myAdmiredStrokeIds + strokeId
                        } else {
                            state.myAdmiredStrokeIds - strokeId
                        }
                        state.copy(
                            admireCountsByStroke = nextCounts,
                            myAdmiredStrokeIds = nextMine
                        )
                    }
                }.onFailure { err ->
                    if (err.isServerQuotaExceededError()) {
                        _uiState.update { it.copy(isServerQuotaExceeded = true, isServerQuotaDismissed = false) }
                    }
                }
            } finally {
                strokeAdmireInFlight.remove(strokeId)
            }
        }
    }

    /**
     * Scoped, 5-minute-cached received-admire counter for Artist Studio (P2 optimization, mirrors Web).
     * Consumes 1 Firestore COUNT() read instead of scanning 250 global admire records.
     */
    fun ensureArtistAdmiresLoaded(force: Boolean = false) {
        if (!_uiState.value.performanceSettings.liveAdmiresStream) return
        val now = System.currentTimeMillis()
        if (!force && (artistAdmiresLoading || (artistAdmiresLoadedAtMs > 0L && (now - artistAdmiresLoadedAtMs) < ADMIRES_CACHE_TTL_MS))) {
            return
        }
        artistAdmiresLoading = true
        viewModelScope.launch {
            try {
                val res = repository.fetchArtistReceivedAdmireCount(currentUserId)
                res.onSuccess { count ->
                    if (!_uiState.value.performanceSettings.liveAdmiresStream) return@onSuccess
                    artistAdmiresLoadedAtMs = System.currentTimeMillis()
                    _uiState.update { it.copy(totalAdmiresReceived = count) }
                }.onFailure { err ->
                    if (err.isServerQuotaExceededError()) {
                        _uiState.update { it.copy(isServerQuotaExceeded = true, isServerQuotaDismissed = false) }
                    }
                }
            } finally {
                artistAdmiresLoading = false
            }
        }
    }

    fun updatePerformanceSettings(settings: PerformanceSettings) {
        val prev = _uiState.value.performanceSettings
        _uiState.update { it.copy(performanceSettings = settings) }
        if (!prev.liveWallStream && settings.liveWallStream) {
            showNotice("Live wall sync resumed.")
        }
        if (!settings.animationsEnabled) {
            cancelCameraGlide()
        }
    }

    fun manualRefreshWall(silent: Boolean = false) {
        if (_uiState.value.isRefreshingWall) return
        _uiState.update { it.copy(isRefreshingWall = true) }
        viewModelScope.launch {
            val activeStudioSpace = _uiState.value.activeSpace as? ActiveWallSpace.PrivateStudioSpace
            if (activeStudioSpace != null) {
                val studioRepo = privateStudioRepository
                if (studioRepo == null) {
                    _uiState.update { it.copy(isRefreshingWall = false) }
                    return@launch
                }
                val res = studioRepo.fetchStudioStrokesDeltaOnce(
                    studioId = activeStudioSpace.studioId,
                    sinceMs = studioWatermarkMs
                )
                _uiState.update { it.copy(isRefreshingWall = false) }
                res.onSuccess { batch ->
                    ingestStudioDeltaBatch(activeStudioSpace.studioId, batch)
                    if (!silent) {
                        showNotice("Studio up to date (${studioStrokesFlow.value.size} strokes).")
                    }
                }.onFailure { err ->
                    reportCloudError(err, "Could not refresh studio.", showToastIfNotQuota = !silent)
                }
                return@launch
            }
            strokeCacheStore?.fetchCdnSeedIfNeeded(
                currentSeedGeneratedAt = wallSeedGeneratedAt,
                currentSeedCheckedAtMs = wallSeedCheckedAtMs,
                hasExistingStrokes = manualWallStrokes.value.isNotEmpty(),
                existingStrokeCount = manualWallStrokes.value.size,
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
                        existingStrokes = manualWallStrokes.value,
                        deletedIds = deletedStrokeIdsFlow.value
                    )
                    manualWallStrokes.value = merged
                    wallWatermarkMs = if (seed.watermarkMs > 0L) {
                        seed.watermarkMs
                    } else {
                        WallStrokeCacheStore.computeWatermarkMs(merged, wallWatermarkMs)
                    }
                    isGlobalWallCappedFlow.value = false
                    wallSyncMetaFlow.value = WallSyncMeta(loaded = true, errorMessage = null)
                    schedulePersistStrokeCache()
                }
            }
            val res = repository.fetchPublicWallStrokesDeltaOnce(
                sinceMs = wallWatermarkMs,
                forUserId = currentUserId
            )
            _uiState.update { it.copy(isRefreshingWall = false) }
            res.onSuccess { batch ->
                ingestDeltaBatch(batch)
                if (!silent) {
                    val totalVisibleCount = (wallFeedState.value as? WallFeedState.Ready)?.strokes?.size
                        ?: manualWallStrokes.value.size
                    showNotice("Wall up to date ($totalVisibleCount strokes).")
                }
            }.onFailure { err ->
                reportCloudError(err, "Could not refresh wall.", showToastIfNotQuota = !silent)
            }
        }
    }

    fun applyDeepLinkSpot(x: Float, y: Float, zoom: Float) {
        hasExternalDeepLinkCamera = true
        jumpToWorldPoint(x, y, zoom, animate = true)
        val sx = WallSectorMath.sectorCoord(x)
        val sy = WallSectorMath.sectorCoord(y)
        showNotice("Arrived at shared spot · Sector ($sx, $sy)")
    }

    fun pinCurrentCorner(label: String) {
        val cam = _cameraState.value
        pinCornerAt(label = label, x = cam.centerX, y = cam.centerY, zoom = cam.zoom)
    }

    fun pinCornerAt(label: String, x: Float, y: Float, zoom: Float) {
        val state = _uiState.value
        val studioSpace = state.activeSpace as? ActiveWallSpace.PrivateStudioSpace
        if (studioSpace != null) {
            if (state.isCurrentSpaceReadOnly) {
                showNotice("Studio is read-only — bookmarking is disabled.")
                return
            }
            val studioRepo = privateStudioRepository ?: return
            viewModelScope.launch {
                val res = studioRepo.saveStudioBookmark(
                    studioId = studioSpace.studioId,
                    label = label,
                    x = x,
                    y = y,
                    zoom = zoom
                )
                res.onSuccess {
                    showNotice("Pinned spot in Private Studio.")
                }.onFailure { err ->
                    showNotice(err.localizedMessage ?: "Could not save studio spot.")
                }
            }
            return
        }
        viewModelScope.launch {
            val res = repository.addSavedCorner(
                userId = currentUserId,
                label = label,
                x = x,
                y = y,
                zoom = zoom
            )
            res.onSuccess {
                showNotice("Corner pinned in Wall Atlas.")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Could not save corner.")
            }
        }
    }

    fun deleteSavedCorner(bookmarkId: String) {
        val state = _uiState.value
        val studioSpace = state.activeSpace as? ActiveWallSpace.PrivateStudioSpace
        if (studioSpace != null) {
            if (state.isCurrentSpaceReadOnly) {
                showNotice("Studio is read-only — bookmarking is disabled.")
                return
            }
            val studioRepo = privateStudioRepository ?: return
            viewModelScope.launch {
                val res = studioRepo.deleteStudioBookmark(studioSpace.studioId, bookmarkId)
                res.onFailure { err ->
                    showNotice(err.localizedMessage ?: "Could not remove studio spot.")
                }
            }
            return
        }
        viewModelScope.launch {
            val res = repository.deleteSavedCorner(currentUserId, bookmarkId)
            res.onFailure { err ->
                showNotice(err.localizedMessage ?: "Could not remove saved corner.")
            }
        }
    }

    fun toggleAdmireStroke(stroke: WallStroke) {
        if (stroke.id.isBlank()) return
        if (stroke.userId == currentUserId) {
            val count = _uiState.value.admireCountsByStroke[stroke.id] ?: 0
            showNotice(if (count == 1) "1 artist admired your drawing." else "$count artists admired your drawing.")
            return
        }
        val currentlyAdmired = stroke.id in _uiState.value.myAdmiredStrokeIds
        val optimisticMine = !currentlyAdmired
        val prevCount = _uiState.value.admireCountsByStroke[stroke.id] ?: 0
        val optimisticCount = if (currentlyAdmired) (prevCount - 1).coerceAtLeast(0) else prevCount + 1
        // Optimistic UI + per-stroke cache update even when Live Reactions stream is paused
        strokeAdmireCache[stroke.id] = CachedStrokeAdmire(
            count = optimisticCount,
            admiredByMe = optimisticMine,
            fetchedAtMs = System.currentTimeMillis()
        )
        _uiState.update { state ->
            val nextMine = if (optimisticMine) state.myAdmiredStrokeIds + stroke.id else state.myAdmiredStrokeIds - stroke.id
            val nextMap = state.admireCountsByStroke.toMutableMap().apply { put(stroke.id, optimisticCount) }
            state.copy(myAdmiredStrokeIds = nextMine, admireCountsByStroke = nextMap)
        }
        viewModelScope.launch {
            val res = repository.toggleAdmireStroke(currentUserId, stroke, currentlyAdmired)
            res.onSuccess { confirmedAdmired ->
                val confirmedCount = if (confirmedAdmired == optimisticMine) {
                    if (confirmedAdmired) optimisticCount.coerceAtLeast(1) else optimisticCount
                } else if (confirmedAdmired) {
                    prevCount + 1
                } else {
                    (prevCount - 1).coerceAtLeast(0)
                }
                strokeAdmireCache[stroke.id] = CachedStrokeAdmire(
                    count = confirmedCount,
                    admiredByMe = confirmedAdmired,
                    fetchedAtMs = System.currentTimeMillis()
                )
                _uiState.update { state ->
                    val nextMine = if (confirmedAdmired) state.myAdmiredStrokeIds + stroke.id else state.myAdmiredStrokeIds - stroke.id
                    val nextMap = state.admireCountsByStroke.toMutableMap().apply { put(stroke.id, confirmedCount) }
                    state.copy(myAdmiredStrokeIds = nextMine, admireCountsByStroke = nextMap)
                }
            }.onFailure { err ->
                // Revert optimistic update + cache on failure
                strokeAdmireCache[stroke.id] = CachedStrokeAdmire(
                    count = prevCount,
                    admiredByMe = currentlyAdmired,
                    fetchedAtMs = System.currentTimeMillis()
                )
                _uiState.update { state ->
                    val revertMine = if (currentlyAdmired) state.myAdmiredStrokeIds + stroke.id else state.myAdmiredStrokeIds - stroke.id
                    val revertMap = state.admireCountsByStroke.toMutableMap().apply { put(stroke.id, prevCount) }
                    state.copy(myAdmiredStrokeIds = revertMine, admireCountsByStroke = revertMap)
                }
                showNotice(err.localizedMessage ?: "Could not update admiration.")
            }
        }
    }

    fun sampleStrokePigment(stroke: WallStroke) {
        val state = _uiState.value
        if (state.isCurrentSpaceReadOnly) {
            showNotice("Read-only view — pigment sampling is disabled.")
            return
        }
        val profile = state.profile
        if (!state.allToolsUnlockedInCurrentSpace &&
            AtelierPalette.isMasterPigment(stroke.colorArgb) &&
            !AtelierPalette.isMasterPaletteUnlocked(profile.totalStrokes, profile.activeDays)
        ) {
            showNotice("Master Pigments unlock once all 6 mediums are mastered (85 strokes or 7 active days).")
            return
        }
        _uiState.update {
            it.copy(selectedColorArgb = stroke.colorArgb)
        }
        scheduleViewportAndPreferenceSync()
        showNotice("Pigment sampled from ${stroke.authorName}.")
    }

    private fun startQuotaClockTicker() {
        viewModelScope.launch {
            appInForegroundFlow.collectLatest { inForeground ->
                if (!inForeground) return@collectLatest
                while (isActive) {
                    val now = System.currentTimeMillis()
                    _uiState.update {
                        it.copy(
                            currentHourBucket = QuotaClock.currentHourBucket(now),
                            secondsUntilQuotaReset = QuotaClock.secondsUntilNextHour(now)
                        )
                    }
                    delay(1000L)
                }
            }
        }
    }

    private fun syncUndoStackWithServerStrokes(allStrokes: List<WallStroke>) {
        val myIdsInOrder = allStrokes
            .asSequence()
            .filter { it.userId == currentUserId && it.id.isNotBlank() }
            .map { it.id }
            .toList()
        _uiState.update { state ->
            // Preserve the user's chronological strokes so undo works seamlessly across sessions
            state.copy(undoStackIds = myIdsInOrder.takeLast(30))
        }
    }

    fun selectMode(mode: InteractionMode) {
        val state = _uiState.value
        val prev = state.interactionMode
        if (state.wallGazerMode && mode == InteractionMode.DRAW) {
            showNotice("Exit Wall Gazer mode to draw on the wall.")
            return
        }
        if (state.isCurrentSpaceReadOnly && mode == InteractionMode.DRAW) {
            showNotice("This studio is currently read-only.")
            return
        }
        draftPointsState.clear()
        _uiState.update { it.copy(interactionMode = mode) }
        if (prev != mode) {
            when (mode) {
                InteractionMode.PAN -> showNotice("Pan mode — drag freely to explore without selecting strokes.")
                InteractionMode.SELECT -> showNotice("Select mode — tap any drawing to inspect, admire, or hide.")
                InteractionMode.ZOOM_REGION -> showNotice("Zoom Box — drag a rectangle to zoom right into a spot.")
                InteractionMode.DRAW -> showNotice("Draw mode — sketch on the wall, or pinch with 2 fingers to zoom.")
            }
        }
    }

    fun setWallGazerMode(enabled: Boolean) {
        draftPointsState.clear()
        _uiState.update { state ->
            val studioReadOnly = state.activePrivateStudio?.let { !it.canDraw(currentUserId) } == true
            state.copy(
                wallGazerMode = enabled,
                interactionMode = if (enabled || studioReadOnly) InteractionMode.PAN else InteractionMode.DRAW
            )
        }
        if (enabled) {
            showNotice("Wall Gazer active — roam freely & tap any drawing to inspect.")
        } else {
            val studioReadOnly = _uiState.value.activePrivateStudio?.let { !it.canDraw(currentUserId) } == true
            showNotice(
                if (studioReadOnly) "Wall Gazer off — studio remains in read-only mode."
                else "Back to Draw mode — sketch on the wall."
            )
        }
    }

    fun toggleWallGazerMode() {
        setWallGazerMode(!_uiState.value.wallGazerMode)
    }

    fun publishPendingTrialStrokes(
        trials: List<PendingTrialStroke>,
        onComplete: (publishedLocalIds: List<String>) -> Unit
    ) {
        if (trials.isEmpty()) {
            onComplete(emptyList())
            return
        }
        viewModelScope.launch {
            val publishedIds = mutableListOf<String>()
            var runningProfile = _uiState.value.profile
            for (trial in trials) {
                val nowMillis = System.currentTimeMillis()
                val bucket = QuotaClock.currentHourBucket(nowMillis)
                if (runningProfile.remainingStrokesInBucket(bucket) <= 0) break
                val res = repository.commitStroke(
                    userId = currentUserId,
                    profile = runningProfile,
                    tool = trial.tool,
                    colorArgb = trial.colorArgb,
                    strokeWidth = trial.strokeWidth,
                    opacity = trial.opacity,
                    rawPoints = trial.points,
                    seed = trial.seed,
                    blendMode = trial.blendMode,
                    stencil = trial.stencil
                )
                if (res.isSuccess) {
                    publishedIds.add(trial.localId)
                    val todayUtc = QuotaClock.utcDateString(nowMillis)
                    val yesterdayUtc = QuotaClock.yesterdayUtcDateString(nowMillis)
                    val isNewDay = runningProfile.lastActiveDay != todayUtc
                    val nextActiveDays = if (isNewDay) runningProfile.activeDays + 1L else runningProfile.activeDays
                    val nextStreak = when {
                        runningProfile.lastActiveDay == todayUtc -> maxOf(1L, runningProfile.currentStreak)
                        runningProfile.lastActiveDay == yesterdayUtc -> runningProfile.currentStreak + 1L
                        else -> 1L
                    }
                    runningProfile = runningProfile.copy(
                        totalStrokes = runningProfile.totalStrokes + 1L,
                        activeDays = nextActiveDays,
                        currentStreak = nextStreak,
                        longestStreak = maxOf(runningProfile.longestStreak, nextStreak),
                        lastActiveDay = todayUtc,
                        hourBucket = bucket,
                        strokesThisHour = (runningProfile.effectiveStrokesInBucket(bucket) + 1).toLong()
                    )
                }
            }
            onComplete(publishedIds)
            if (publishedIds.isNotEmpty()) {
                val count = publishedIds.size
                showNotice("Synced $count local stroke${if (count == 1) "" else "s"} to the live wall!")
            }
        }
    }

    private fun shouldClearUnlockCelebration(
        state: WallUiState,
        tool: DrawingTool? = null,
        colorArgb: Long? = null,
        hasStencil: Boolean = false,
        hasGuide: Boolean = false
    ): Boolean {
        if (state.newlyUnlockedTool == null && !state.newlyUnlockedMasterPigments) return false
        val unlocked = state.newlyUnlockedTool
        val includesMaster = state.newlyUnlockedMasterPigments || unlocked == DrawingTool.GOUACHE_PAINT
        if (unlocked != null) {
            if (unlocked.isSecretKit && (tool?.isSecretKit == true || hasStencil)) return true
            if (unlocked.isDraftingKit && (tool?.isDraftingKit == true || hasGuide)) return true
            if (tool != null && tool == unlocked) return true
        }
        if (includesMaster && colorArgb != null && AtelierPalette.isMasterPigment(colorArgb)) {
            return true
        }
        return false
    }

    fun selectTool(tool: DrawingTool) {
        val state = _uiState.value
        val profile = state.profile
        if (!state.allToolsUnlockedInCurrentSpace && !tool.isUnlocked(profile.totalStrokes, profile.activeDays)) {
            showNotice("Unlock ${tool.displayName} with ${tool.unlockRequirementText()}.")
            return
        }
        val remembered = settingsForTool(tool)
        _uiState.update {
            val dismissUnlock = shouldClearUnlockCelebration(it, tool = tool)
            it.copy(
                selectedTool = tool,
                strokeWidth = remembered.width,
                strokeOpacity = remembered.opacity,
                selectedBlendMode = remembered.blendMode,
                interactionMode = if (it.isCurrentSpaceReadOnly) it.interactionMode else InteractionMode.DRAW,
                newlyUnlockedTool = if (dismissUnlock) null else it.newlyUnlockedTool,
                newlyUnlockedMasterPigments = if (dismissUnlock) false else it.newlyUnlockedMasterPigments
            )
        }
        scheduleViewportAndPreferenceSync()
    }

    fun selectColor(colorArgb: Long) {
        val state = _uiState.value
        val profile = state.profile
        if (!state.allToolsUnlockedInCurrentSpace &&
            AtelierPalette.isMasterPigment(colorArgb) &&
            !AtelierPalette.isMasterPaletteUnlocked(profile.totalStrokes, profile.activeDays)
        ) {
            showNotice("Master Pigments unlock once all 6 mediums are mastered (85 strokes or 7 active days).")
            return
        }
        _uiState.update {
            val dismissUnlock = shouldClearUnlockCelebration(it, colorArgb = colorArgb)
            it.copy(
                selectedColorArgb = colorArgb,
                interactionMode = if (it.isCurrentSpaceReadOnly) it.interactionMode else InteractionMode.DRAW,
                newlyUnlockedTool = if (dismissUnlock) null else it.newlyUnlockedTool,
                newlyUnlockedMasterPigments = if (dismissUnlock) false else it.newlyUnlockedMasterPigments
            )
        }
        scheduleViewportAndPreferenceSync()
    }

    fun setStrokeWidth(width: Float) {
        val current = _uiState.value
        val tool = current.selectedTool
        val clampedWidth = width.coerceIn(tool.minWidth, tool.maxWidth)
        persistToolSettings(
            tool,
            com.example.data.MediumBrushSettings(
                width = clampedWidth,
                opacity = current.strokeOpacity,
                blendMode = current.selectedBlendMode
            )
        )
        _uiState.update {
            it.copy(strokeWidth = clampedWidth)
        }
    }

    fun setStrokeOpacity(opacity: Float) {
        val current = _uiState.value
        val tool = current.selectedTool
        val clampedOpacity = opacity.coerceIn(0.15f, 1.0f)
        persistToolSettings(
            tool,
            com.example.data.MediumBrushSettings(
                width = current.strokeWidth,
                opacity = clampedOpacity,
                blendMode = current.selectedBlendMode
            )
        )
        _uiState.update {
            it.copy(strokeOpacity = clampedOpacity)
        }
    }

    fun selectBlendMode(mode: StrokeBlendMode) {
        val current = _uiState.value
        val tool = current.selectedTool
        persistToolSettings(
            tool,
            com.example.data.MediumBrushSettings(
                width = current.strokeWidth,
                opacity = current.strokeOpacity,
                blendMode = mode
            )
        )
        _uiState.update {
            it.copy(
                selectedBlendMode = mode,
                interactionMode = if (it.isCurrentSpaceReadOnly) it.interactionMode else InteractionMode.DRAW
            )
        }
    }

    fun resetCurrentMediumToDefaults() {
        val tool = _uiState.value.selectedTool
        val defaults = com.example.data.MediumBrushSettings.defaultFor(tool)
        persistToolSettings(tool, defaults)
        _uiState.update {
            it.copy(
                strokeWidth = defaults.width,
                strokeOpacity = defaults.opacity,
                selectedBlendMode = defaults.blendMode
            )
        }
        showNotice("Reset ${tool.shortName} to default settings.")
    }

    fun selectStencilShape(shape: com.example.data.StencilShape?) {
        val state = _uiState.value
        if (shape == null) {
            _uiState.update { it.copy(activeStencil = null) }
            return
        }
        if (state.isCurrentSpaceReadOnly) return
        if (!state.allToolsUnlockedInCurrentSpace && !state.profile.isStreetKitUnlocked) return
        val existing = state.activeStencil
        val cam = _cameraState.value
        val defaultRadius = (130.0 / cam.zoom.coerceIn(0.35f, 3.0f)).coerceIn(48.0, 320.0)
        val next = if (existing != null) {
            existing.copy(shape = shape.id).sanitized()
        } else {
            com.example.data.StencilMask(
                shape = shape.id,
                cx = cam.centerX.toDouble(),
                cy = cam.centerY.toDouble(),
                size = defaultRadius,
                rotation = 0.0,
                invert = false
            ).sanitized()
        }
        _uiState.update {
            val dismissUnlock = shouldClearUnlockCelebration(it, hasStencil = true)
            it.copy(
                activeStencil = next,
                activeGuide = null,
                interactionMode = InteractionMode.DRAW,
                newlyUnlockedTool = if (dismissUnlock) null else it.newlyUnlockedTool,
                newlyUnlockedMasterPigments = if (dismissUnlock) false else it.newlyUnlockedMasterPigments
            )
        }
    }

    fun updateActiveStencil(stencil: com.example.data.StencilMask) {
        _uiState.update { it.copy(activeStencil = stencil.sanitized()) }
    }

    fun toggleStencilInvert() {
        _uiState.update { state ->
            val current = state.activeStencil ?: return@update state
            state.copy(activeStencil = current.copy(invert = !current.invert))
        }
    }

    fun adjustStencilSize(scaleFactor: Float) {
        _uiState.update { state ->
            val current = state.activeStencil ?: return@update state
            state.copy(activeStencil = current.copy(size = current.size * scaleFactor).sanitized())
        }
    }

    fun adjustStencilRotation(deltaDegrees: Float) {
        _uiState.update { state ->
            val current = state.activeStencil ?: return@update state
            state.copy(activeStencil = current.copy(rotation = current.rotation + deltaDegrees).sanitized())
        }
    }

    fun centerActiveStencil() {
        val cam = _cameraState.value
        _uiState.update { state ->
            val current = state.activeStencil ?: return@update state
            state.copy(
                activeStencil = current.copy(
                    cx = cam.centerX.toDouble(),
                    cy = cam.centerY.toDouble()
                ).sanitized()
            )
        }
    }

    fun clearActiveStencil() {
        _uiState.update { it.copy(activeStencil = null) }
    }

    fun selectDraftingGuide(type: com.example.data.DraftingGuideType?) {
        val state = _uiState.value
        if (type == null) {
            _uiState.update { it.copy(activeGuide = null) }
            return
        }
        if (state.isCurrentSpaceReadOnly) return
        if (!state.allToolsUnlockedInCurrentSpace && !state.profile.isDraftingKitUnlocked) return
        val existing = state.activeGuide
        val cam = _cameraState.value
        val zoom = cam.zoom.coerceIn(0.35f, 3.0f)
        val defaultSize = when (type) {
            com.example.data.DraftingGuideType.RULER -> (230f / zoom).coerceIn(96f, 440f)
            com.example.data.DraftingGuideType.PROTRACTOR -> (150f / zoom).coerceIn(72f, 320f)
            com.example.data.DraftingGuideType.COMPASS -> (140f / zoom).coerceIn(64f, 300f)
        }
        val next = com.example.data.DraftingGuide(
            type = type,
            cx = existing?.cx ?: cam.centerX,
            cy = existing?.cy ?: cam.centerY,
            size = defaultSize,
            rotation = existing?.rotation ?: 0f
        ).sanitized()
        _uiState.update {
            val dismissUnlock = shouldClearUnlockCelebration(it, hasGuide = true)
            it.copy(
                activeGuide = next,
                activeStencil = null,
                interactionMode = InteractionMode.DRAW,
                newlyUnlockedTool = if (dismissUnlock) null else it.newlyUnlockedTool,
                newlyUnlockedMasterPigments = if (dismissUnlock) false else it.newlyUnlockedMasterPigments
            )
        }
    }

    fun updateActiveGuide(guide: com.example.data.DraftingGuide) {
        _uiState.update { it.copy(activeGuide = guide.sanitized()) }
    }

    fun adjustGuideSize(scaleFactor: Float) {
        _uiState.update { state ->
            val current = state.activeGuide ?: return@update state
            state.copy(activeGuide = current.copy(size = current.size * scaleFactor).sanitized())
        }
    }

    fun adjustGuideRotation(deltaDegrees: Float) {
        _uiState.update { state ->
            val current = state.activeGuide ?: return@update state
            state.copy(activeGuide = current.copy(rotation = current.rotation + deltaDegrees).sanitized())
        }
    }

    fun resetGuideRotation() {
        _uiState.update { state ->
            val current = state.activeGuide ?: return@update state
            state.copy(activeGuide = current.copy(rotation = 0f).sanitized())
        }
    }

    fun centerActiveGuide() {
        val cam = _cameraState.value
        _uiState.update { state ->
            val current = state.activeGuide ?: return@update state
            state.copy(
                activeGuide = current.copy(
                    cx = cam.centerX,
                    cy = cam.centerY
                ).sanitized()
            )
        }
    }

    fun clearActiveGuide() {
        _uiState.update { it.copy(activeGuide = null) }
    }

    fun updateArtistName(newName: String) {
        val clean = WallRepository.sanitizeArtistName(newName)
        viewModelScope.launch {
            val state = _uiState.value
            val cam = _cameraState.value
            val result = repository.syncPreferencesAndViewport(
                userId = currentUserId,
                artistName = clean,
                selectedTool = state.selectedTool,
                selectedColor = state.selectedColorArgb,
                viewportX = cam.centerX,
                viewportY = cam.centerY,
                viewportZoom = cam.zoom
            )
            result.onSuccess {
                showNotice("Artist signature saved as \"$clean\".")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Failed to update signature.")
            }
        }
    }

    fun beginStroke(worldPoint: StrokePoint) {
        val state = _uiState.value
        if (state.wallGazerMode) return
        if (!state.profileLoaded) {
            showNotice("Connecting to PubWall studio…")
            return
        }
        val activeStudio = state.activePrivateStudio
        if (activeStudio != null) {
            if (activeStudio.isGracePeriod) {
                val days = activeStudio.graceDaysRemaining() ?: 90
                showNotice("Studio is in its $days-day read-only grace period. You can still browse and export PNG artwork.")
                return
            }
            if (!activeStudio.canDraw(currentUserId)) {
                showNotice("You're visiting \"${activeStudio.name}\" in read-only mode.")
                return
            }
            val frontier = WallSectorMath.checkStrokeFrontier(worldPoint.x, worldPoint.y, currentSpaceStrokes())
            if (!frontier.allowed) {
                showNotice(
                    message = "Uncharted stone — draw within $MAX_FRONTIER_SECTORS sectors of existing art",
                    actionLabel = "Nearest Art",
                    actionTarget = frontier.nearestCenterX to frontier.nearestCenterY,
                    durationMs = 5600L
                )
                return
            }
            hasUserMovedCamera = true
            draftPointsState.clear()
            draftPointsState.add(worldPoint)
            _uiState.update {
                it.copy(activeDraftSeed = Random.nextLong(1L, 999_999_999L))
            }
            return
        }
        if (!state.profile.guidelinesAccepted) {
            showNotice("Please accept the PubWall Community Guidelines before drawing.")
            return
        }
        if (state.isQuotaExhausted) {
            val maxHourly = state.maxStrokesPerHour
            showNotice(
                "Hourly limit reached ($maxHourly/$maxHourly). " +
                    "Resets in ${QuotaClock.formatCountdown(state.secondsUntilQuotaReset)}."
            )
            return
        }
        val frontier = WallSectorMath.checkStrokeFrontier(worldPoint.x, worldPoint.y, currentSpaceStrokes())
        if (!frontier.allowed) {
            showNotice(
                message = "Uncharted stone — draw within $MAX_FRONTIER_SECTORS sectors of existing art",
                actionLabel = "Nearest Art",
                actionTarget = frontier.nearestCenterX to frontier.nearestCenterY,
                durationMs = 5600L
            )
            return
        }
        hasUserMovedCamera = true
        draftPointsState.clear()
        draftPointsState.add(worldPoint)
        _uiState.update {
            it.copy(activeDraftSeed = Random.nextLong(1L, 999_999_999L))
        }
    }

    private fun currentSpaceStrokes(): List<WallStroke> {
        val ready = (wallFeedState.value as? WallFeedState.Ready)?.strokes
        if (ready != null) return ready
        return if (_uiState.value.isInPrivateStudio) studioStrokesFlow.value else manualWallStrokes.value
    }

    fun extendStroke(worldPoint: StrokePoint) {
        if (draftPointsState.isEmpty()) return
        val last = draftPointsState[draftPointsState.lastIndex]
        val dx = worldPoint.x - last.x
        val dy = worldPoint.y - last.y
        // Keep smooth density without overflowing memory
        if (dx * dx + dy * dy < 1.5f) return
        draftPointsState.add(worldPoint)
    }

    fun cancelDraftStroke() {
        draftPointsState.clear()
    }

    fun finishStroke() {
        val state = _uiState.value
        if (draftPointsState.isEmpty()) return
        val draft = draftPointsState.toList()
        val seed = state.activeDraftSeed

        // Clear local draft immediately on start of commit; a new stroke also clears the redo stack
        draftPointsState.clear()
        _uiState.update {
            it.copy(
                isSyncingStroke = true,
                redoStack = emptyList()
            )
        }

        val strokeTool = state.selectedTool
        val strokeColor = state.selectedColorArgb
        val strokeHasStencil = state.activeStencil != null
        val strokeHasGuide = state.activeGuide != null

        val studioSpace = state.activeSpace as? ActiveWallSpace.PrivateStudioSpace
        if (studioSpace != null) {
            val studioRepo = privateStudioRepository
            if (studioRepo == null) {
                _uiState.update { it.copy(isSyncingStroke = false) }
                return
            }
            viewModelScope.launch {
                val res = studioRepo.commitPrivateStroke(
                    studioId = studioSpace.studioId,
                    userId = currentUserId,
                    authorName = state.profile.artistName,
                    tool = strokeTool,
                    colorArgb = strokeColor,
                    strokeWidth = state.strokeWidth,
                    opacity = state.strokeOpacity,
                    blendMode = state.selectedBlendMode,
                    stencil = state.activeStencil,
                    points = draft,
                    seed = seed
                )
                _uiState.update { it.copy(isSyncingStroke = false) }
                res.onSuccess { committed ->
                    _uiState.update { current ->
                        val dismissUnlock = shouldClearUnlockCelebration(
                            current,
                            tool = strokeTool,
                            colorArgb = strokeColor,
                            hasStencil = strokeHasStencil,
                            hasGuide = strokeHasGuide
                        )
                        if (!dismissUnlock) current else current.copy(
                            newlyUnlockedTool = null,
                            newlyUnlockedMasterPigments = false
                        )
                    }
                    ingestStudioDeltaBatch(
                        studioId = studioSpace.studioId,
                        batch = WallStrokeDeltaBatch(addedOrModified = listOf(committed))
                    )
                }.onFailure { err ->
                    reportCloudError(err, "Stroke could not be saved to your Private Studio.")
                }
            }
            return
        }

        val previouslyUnlocked = state.profile.unlockedTools().toSet()
        val wasMasterUnlocked = AtelierPalette.isMasterPaletteUnlocked(
            state.profile.totalStrokes,
            state.profile.activeDays
        )
        viewModelScope.launch {
            val result = repository.commitStroke(
                userId = currentUserId,
                profile = state.profile,
                tool = strokeTool,
                colorArgb = strokeColor,
                strokeWidth = state.strokeWidth,
                opacity = state.strokeOpacity,
                rawPoints = draft,
                seed = seed,
                blendMode = state.selectedBlendMode,
                stencil = state.activeStencil
            )
            _uiState.update { it.copy(isSyncingStroke = false) }
            result.onSuccess {
                // Check if this stroke crossed an unlock threshold
                val nextTotal = state.profile.totalStrokes + 1L
                val todayUtc = QuotaClock.utcDateString()
                val nextDays = if (state.profile.lastActiveDay != todayUtc) {
                    state.profile.activeDays + 1L
                } else {
                    state.profile.activeDays
                }
                val unlockedNow = DrawingTool.entries.firstOrNull { tool ->
                    tool !in previouslyUnlocked && tool.isUnlocked(nextTotal, nextDays)
                }
                val unlockedMasterNow = !wasMasterUnlocked &&
                    AtelierPalette.isMasterPaletteUnlocked(nextTotal, nextDays)
                _uiState.update { current ->
                    val dismissUnlock = shouldClearUnlockCelebration(
                        current,
                        tool = strokeTool,
                        colorArgb = strokeColor,
                        hasStencil = strokeHasStencil,
                        hasGuide = strokeHasGuide
                    )
                    val baseTool = if (dismissUnlock) null else current.newlyUnlockedTool
                    val baseMaster = if (dismissUnlock) false else current.newlyUnlockedMasterPigments
                    val nextTool = unlockedNow ?: baseTool
                    val nextMaster = baseMaster || unlockedMasterNow
                    if (nextTool == current.newlyUnlockedTool && nextMaster == current.newlyUnlockedMasterPigments) {
                        current
                    } else {
                        current.copy(
                            newlyUnlockedTool = nextTool,
                            newlyUnlockedMasterPigments = nextMaster
                        )
                    }
                }
                if (!_uiState.value.performanceSettings.liveWallStream) {
                    manualRefreshWall(silent = true)
                }
            }.onFailure { err ->
                reportCloudError(err, "Stroke could not be saved to the wall.")
            }
        }
    }

    fun undoLastStroke() {
        val state = _uiState.value
        if (state.wallGazerMode || state.isCurrentSpaceReadOnly) return
        val targetStrokeId = state.undoStackIds.lastOrNull() ?: return
        if (state.isUndoing || state.isRedoing) return

        // Snapshot the stroke from the active space before deleting so Redo can restore it
        val capturedStroke: WallStroke? = (wallFeedState.value as? WallFeedState.Ready)
            ?.strokes
            ?.firstOrNull { it.id == targetStrokeId }

        _uiState.update {
            it.copy(
                isUndoing = true,
                undoStackIds = it.undoStackIds.dropLast(1)
            )
        }

        val studioSpace = state.activeSpace as? ActiveWallSpace.PrivateStudioSpace
        if (studioSpace != null) {
            val studioRepo = privateStudioRepository
            if (studioRepo == null) {
                _uiState.update { it.copy(isUndoing = false) }
                return
            }
            viewModelScope.launch {
                val res = studioRepo.deletePrivateStroke(studioSpace.studioId, targetStrokeId)
                _uiState.update { current ->
                    current.copy(
                        isUndoing = false,
                        redoStack = if (res.isSuccess && capturedStroke != null) {
                            (current.redoStack + capturedStroke).takeLast(MAX_REDO_STACK)
                        } else {
                            current.redoStack
                        }
                    )
                }
                res.onSuccess {
                    deletedStrokeIdsFlow.update { it + targetStrokeId }
                    studioStrokesFlow.update { list -> list.filterNot { it.id == targetStrokeId } }
                    schedulePersistStudioCache(studioSpace.studioId)
                    showNotice("Undid last studio stroke.")
                }.onFailure { err ->
                    showNotice(err.localizedMessage ?: "Unable to undo studio stroke.")
                }
            }
            return
        }

        viewModelScope.launch {
            val result = repository.undoStroke(
                userId = currentUserId,
                strokeId = targetStrokeId,
                profile = state.profile
            )
            _uiState.update { current ->
                current.copy(
                    isUndoing = false,
                    redoStack = if (result.isSuccess && capturedStroke != null) {
                        (current.redoStack + capturedStroke).takeLast(MAX_REDO_STACK)
                    } else {
                        current.redoStack
                    }
                )
            }
            result.onSuccess {
                deletedStrokeIdsFlow.update { it + targetStrokeId }
                sectorCacheFlow.update { cache ->
                    cache.mapValues { (_, list) -> list.filterNot { it.id == targetStrokeId } }
                }
                manualWallStrokes.update { list -> list.filterNot { it.id == targetStrokeId } }
                schedulePersistStrokeCache()
                showNotice("Last stroke undone (+1 hourly quota restored).")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to undo stroke.")
            }
        }
    }

    fun redoLastStroke() {
        val state = _uiState.value
        if (state.wallGazerMode || state.isCurrentSpaceReadOnly) return
        if (state.isUndoing || state.isRedoing || state.isSyncingStroke) return
        val strokeToRestore = state.redoStack.lastOrNull() ?: return

        val studioSpace = state.activeSpace as? ActiveWallSpace.PrivateStudioSpace
        if (studioSpace == null && state.isQuotaExhausted) {
            showNotice("Hourly stroke quota reached. Wait for quota to recharge before redoing.")
            return
        }

        val count = minOf(strokeToRestore.pointsX.size, strokeToRestore.pointsY.size)
        if (count == 0) {
            _uiState.update { it.copy(redoStack = it.redoStack.dropLast(1)) }
            return
        }
        val restoredPoints = ArrayList<StrokePoint>(count)
        val hasPressures = strokeToRestore.pointsP.size == count
        for (i in 0 until count) {
            restoredPoints.add(
                StrokePoint(
                    x = strokeToRestore.pointsX[i].toFloat(),
                    y = strokeToRestore.pointsY[i].toFloat(),
                    pressure = if (hasPressures) strokeToRestore.pointsP[i].toFloat() else -1f
                )
            )
        }
        val tool = strokeToRestore.tool
        val blendMode = StrokeBlendMode.fromId(strokeToRestore.blendMode)
        val stencil = strokeToRestore.stencil?.sanitized()

        _uiState.update {
            it.copy(
                isRedoing = true,
                redoStack = it.redoStack.dropLast(1)
            )
        }

        if (studioSpace != null) {
            val studioRepo = privateStudioRepository
            if (studioRepo == null) {
                _uiState.update { it.copy(isRedoing = false) }
                return
            }
            viewModelScope.launch {
                val res = studioRepo.commitPrivateStroke(
                    studioId = studioSpace.studioId,
                    userId = currentUserId,
                    authorName = state.profile.artistName,
                    tool = tool,
                    colorArgb = strokeToRestore.colorArgb,
                    strokeWidth = strokeToRestore.strokeWidth.toFloat(),
                    opacity = strokeToRestore.opacity.toFloat(),
                    blendMode = blendMode,
                    stencil = stencil,
                    points = restoredPoints,
                    seed = strokeToRestore.seed
                )
                _uiState.update { current ->
                    current.copy(
                        isRedoing = false,
                        redoStack = if (res.isFailure) {
                            (current.redoStack + strokeToRestore).takeLast(MAX_REDO_STACK)
                        } else {
                            current.redoStack
                        }
                    )
                }
                res.onSuccess { committed ->
                    ingestStudioDeltaBatch(
                        studioId = studioSpace.studioId,
                        batch = WallStrokeDeltaBatch(addedOrModified = listOf(committed))
                    )
                    showNotice("Redid studio stroke.")
                }.onFailure { err ->
                    reportCloudError(err, "Unable to redo studio stroke.")
                }
            }
            return
        }

        viewModelScope.launch {
            val res = repository.commitStroke(
                userId = currentUserId,
                profile = state.profile,
                tool = tool,
                colorArgb = strokeToRestore.colorArgb,
                strokeWidth = strokeToRestore.strokeWidth.toFloat(),
                opacity = strokeToRestore.opacity.toFloat(),
                rawPoints = restoredPoints,
                seed = strokeToRestore.seed,
                blendMode = blendMode,
                stencil = stencil
            )
            _uiState.update { current ->
                current.copy(
                    isRedoing = false,
                    redoStack = if (res.isFailure) {
                        (current.redoStack + strokeToRestore).takeLast(MAX_REDO_STACK)
                    } else {
                        current.redoStack
                    }
                )
            }
            res.onSuccess {
                if (!_uiState.value.performanceSettings.liveWallStream) {
                    manualRefreshWall(silent = true)
                }
                showNotice("Redid stroke.")
            }.onFailure { err ->
                reportCloudError(err, "Unable to redo stroke.")
            }
        }
    }

    fun cancelCameraGlide() {
        cameraGlideJob?.cancel()
        cameraGlideJob = null
    }

    fun panCameraByScreenDelta(dxScreen: Float, dyScreen: Float) {
        hasUserMovedCamera = true
        cancelCameraGlide()
        _cameraState.update { cam ->
            val zoom = cam.zoom
            val nextX = (cam.centerX - dxScreen / zoom).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
            val nextY = (cam.centerY - dyScreen / zoom).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
            cam.copy(centerX = nextX, centerY = nextY)
        }
        scheduleViewportAndPreferenceSync()
    }

    fun zoomCameraAroundPoint(
        zoomFactor: Float,
        focalOffsetFromCenterX: Float,
        focalOffsetFromCenterY: Float
    ) {
        hasUserMovedCamera = true
        cancelCameraGlide()
        _cameraState.update { cam ->
            val oldZoom = cam.zoom
            val newZoom = (oldZoom * zoomFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
            if (newZoom == oldZoom) return@update cam

            // Keep the world coordinate under the focal gesture anchored
            val worldAtFocalX = cam.centerX + focalOffsetFromCenterX / oldZoom
            val worldAtFocalY = cam.centerY + focalOffsetFromCenterY / oldZoom
            val nextCenterX = (worldAtFocalX - focalOffsetFromCenterX / newZoom).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
            val nextCenterY = (worldAtFocalY - focalOffsetFromCenterY / newZoom).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)

            CameraState(
                centerX = nextCenterX,
                centerY = nextCenterY,
                zoom = newZoom
            )
        }
        scheduleViewportAndPreferenceSync()
    }

    fun zoomToWorldRect(
        worldMinX: Float,
        worldMinY: Float,
        worldMaxX: Float,
        worldMaxY: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float
    ) {
        val rectW = (worldMaxX - worldMinX).coerceAtLeast(40f)
        val rectH = (worldMaxY - worldMinY).coerceAtLeast(40f)
        val centerX = ((worldMinX + worldMaxX) * 0.5f).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
        val centerY = ((worldMinY + worldMaxY) * 0.5f).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
        val targetZoom = minOf(
            (viewportWidthPx * 0.85f) / rectW,
            (viewportHeightPx * 0.85f) / rectH
        ).coerceIn(MIN_ZOOM, MAX_ZOOM)

        _uiState.update { state ->
            state.copy(
                interactionMode = if (state.wallGazerMode || state.isCurrentSpaceReadOnly) {
                    InteractionMode.PAN
                } else {
                    InteractionMode.DRAW
                }
            )
        }
        jumpToWorldPoint(centerX, centerY, targetZoom, animate = true)
    }

    fun flingCamera(vxScreenPxPerSec: Float, vyScreenPxPerSec: Float) {
        if (!_uiState.value.performanceSettings.animationsEnabled) return
        val speed = kotlin.math.hypot(vxScreenPxPerSec.toDouble(), vyScreenPxPerSec.toDouble()).toFloat()
        if (speed < 90f) return
        hasUserMovedCamera = true
        cancelCameraGlide()
        val cap = 4800f
        val scale = if (speed > cap) cap / speed else 1f
        var vx = vxScreenPxPerSec * scale
        var vy = vyScreenPxPerSec * scale

        cameraGlideJob = viewModelScope.launch {
            var prevNs = System.nanoTime()
            while (true) {
                delay(16L)
                val nowNs = System.nanoTime()
                val dt = ((nowNs - prevNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                prevNs = nowNs

                val dxScreen = vx * dt
                val dyScreen = vy * dt
                _cameraState.update { cam ->
                    val zoom = cam.zoom
                    val nextX = (cam.centerX - dxScreen / zoom).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
                    val nextY = (cam.centerY - dyScreen / zoom).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
                    cam.copy(centerX = nextX, centerY = nextY)
                }

                val decay = kotlin.math.exp((-dt * 6.5f).toDouble()).toFloat()
                vx *= decay
                vy *= decay
                if (kotlin.math.hypot(vx.toDouble(), vy.toDouble()) < 14.0) break
            }
            cameraGlideJob = null
            scheduleViewportAndPreferenceSync()
        }
    }

    fun stepZoom(multiplier: Float) {
        val cam = _cameraState.value
        val targetZoom = (cam.zoom * multiplier).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (_uiState.value.performanceSettings.animationsEnabled) {
            jumpToWorldPoint(cam.centerX, cam.centerY, targetZoom, animate = true)
        } else {
            zoomCameraAroundPoint(multiplier, 0f, 0f)
        }
    }

    fun resetZoomTo100() {
        val cam = _cameraState.value
        jumpToWorldPoint(cam.centerX, cam.centerY, 1f, animate = true)
    }

    fun warpToCoordinates(worldX: Float, worldY: Float) {
        val curZoom = _cameraState.value.zoom
        val targetZoom = if (curZoom < 0.75f) 1f else curZoom
        jumpToWorldPoint(worldX, worldY, targetZoom = targetZoom, animate = true)
        val clampedX = worldX.coerceIn(-WORLD_LIMIT, WORLD_LIMIT).toInt()
        val clampedY = worldY.coerceIn(-WORLD_LIMIT, WORLD_LIMIT).toInt()
        val wasClamped = kotlin.math.abs(worldX) > WORLD_LIMIT || kotlin.math.abs(worldY) > WORLD_LIMIT
        showNotice(
            if (wasClamped) {
                "Warped to X $clampedX, Y $clampedY (clamped to wall bounds)."
            } else {
                "Warped to X $clampedX, Y $clampedY."
            }
        )
    }

    fun jumpToFrontierNearestArt() {
        val target = _uiState.value.statusNoticeTarget ?: (0f to 0f)
        val targetZoom = if (_cameraState.value.zoom < 0.75f) 1f else _cameraState.value.zoom
        dismissNotice()
        jumpToWorldPoint(target.first, target.second, targetZoom = targetZoom, animate = true)
    }

    fun panCameraToWorldPoint(worldX: Float, worldY: Float) {
        hasUserMovedCamera = true
        cancelCameraGlide()
        _cameraState.update { cam ->
            cam.copy(
                centerX = worldX.coerceIn(-WORLD_LIMIT, WORLD_LIMIT),
                centerY = worldY.coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
            )
        }
        scheduleViewportAndPreferenceSync()
    }

    fun jumpToWorldPoint(
        worldX: Float,
        worldY: Float,
        targetZoom: Float = 1f,
        animate: Boolean = true,
        durationMs: Long? = null,
        persistViewport: Boolean = true
    ) {
        hasUserMovedCamera = true
        val clampedX = worldX.coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
        val clampedY = worldY.coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
        val clampedZ = targetZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        cancelCameraGlide()

        val shouldAnimate = animate && _uiState.value.performanceSettings.animationsEnabled
        val start = _cameraState.value
        val delta = kotlin.math.hypot(
            (clampedX - start.centerX).toDouble(),
            (clampedY - start.centerY).toDouble()
        )
        if (!shouldAnimate || (delta < 2.0 && kotlin.math.abs(clampedZ - start.zoom) < 0.01f)) {
            _cameraState.value = CameraState(clampedX, clampedY, clampedZ)
            if (persistViewport) {
                scheduleViewportAndPreferenceSync()
            }
            return
        }

        cameraGlideJob = viewModelScope.launch {
            val glideDurationMs = durationMs ?: if (delta < 2.0) 220L else 360L
            val useSmoothInOut = glideDurationMs >= 1000L
            val startTime = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - startTime
                val t = (elapsed.toFloat() / glideDurationMs).coerceIn(0f, 1f)
                val eased = if (useSmoothInOut) {
                    if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f) * (-2f * t + 2f) * (-2f * t + 2f) / 2f
                } else {
                    1f - (1f - t) * (1f - t) * (1f - t)
                }
                val cx = start.centerX + (clampedX - start.centerX) * eased
                val cy = start.centerY + (clampedY - start.centerY) * eased
                val cz = start.zoom + (clampedZ - start.zoom) * eased
                _cameraState.value = CameraState(cx, cy, cz)
                if (t >= 1f) break
                delay(16L)
            }
            cameraGlideJob = null
            if (persistViewport) {
                scheduleViewportAndPreferenceSync()
            }
        }
    }

    fun jumpToSector(cx: Int, cy: Int) {
        val (wx, wy) = WallSectorMath.sectorCenterWorld(cx, cy)
        jumpToWorldPoint(wx, wy, 0.85f)
    }

    fun jumpToMyLatestStroke(strokes: List<WallStroke>) {
        val latest = strokes.lastOrNull { it.userId == currentUserId }
        if (latest == null) {
            showNotice("You haven't etched a stroke on the wall yet.")
            return
        }
        val cx = ((latest.minX + latest.maxX) * 0.5).toFloat()
        val cy = ((latest.minY + latest.maxY) * 0.5).toFloat()
        jumpToWorldPoint(cx, cy, 1.25f)
    }

    fun fitActiveWall(strokes: List<WallStroke>, viewportWidthPx: Float, viewportHeightPx: Float) {
        if (strokes.isEmpty()) {
            jumpToWorldPoint(0f, 0f, 1f)
            return
        }
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (s in strokes) {
            minX = minOf(minX, s.minX.toFloat())
            minY = minOf(minY, s.minY.toFloat())
            maxX = maxOf(maxX, s.maxX.toFloat())
            maxY = maxOf(maxY, s.maxY.toFloat())
        }
        zoomToWorldRect(
            worldMinX = minX - 80f,
            worldMinY = minY - 80f,
            worldMaxX = maxX + 80f,
            worldMaxY = maxY + 80f,
            viewportWidthPx = viewportWidthPx.coerceAtLeast(400f),
            viewportHeightPx = viewportHeightPx.coerceAtLeast(400f)
        )
    }

    fun centerOnArtwork(strokes: List<WallStroke>) {
        val (cx, cy) = computeArtworkCenter(strokes)
        jumpToWorldPoint(cx, cy, 1f)
    }

    fun jumpToRandomArtwork(strokes: List<WallStroke>) {
        if (strokes.isEmpty()) {
            jumpToWorldPoint(0f, 0f, 1f)
            return
        }
        val cam = _cameraState.value
        val (rx, ry) = pickRandomArtworkPoint(strokes, cam.centerX, cam.centerY)
        jumpToWorldPoint(rx, ry, 1f)
    }

    fun computeActiveSectors(strokes: List<WallStroke>): List<SectorSummary> {
        return strokes
            .groupBy { it.chunkId }
            .mapNotNull { (chunkId, list) ->
                val coords = WallSectorMath.parseSector(chunkId) ?: return@mapNotNull null
                SectorSummary(
                    chunkId = chunkId,
                    cx = coords.first,
                    cy = coords.second,
                    strokeCount = list.size,
                    artistCount = list.map { it.userId }.distinct().size
                )
            }
            .sortedByDescending { it.strokeCount }
    }

    fun computeOtherWallArtists(strokes: List<WallStroke>): List<ArtistWallEntry> {
        val currentChunkId = "c_${_uiState.value.currentSector.first}_${_uiState.value.currentSector.second}"
        return strokes
            .asSequence()
            .filter { it.userId.isNotBlank() && it.userId != currentUserId && it.id.isNotBlank() }
            .groupBy { it.userId }
            .map { (uid, list) ->
                val latest = list.last()
                val inCurrent = list.any { it.chunkId == currentChunkId }
                val focusX = ((latest.minX + latest.maxX) * 0.5).toFloat()
                val focusY = ((latest.minY + latest.maxY) * 0.5).toFloat()
                ArtistWallEntry(
                    userId = uid,
                    authorName = WallRepository.sanitizeArtistName(latest.authorName),
                    latestStrokeId = latest.id,
                    latestChunkId = latest.chunkId,
                    strokeCount = list.size,
                    isInCurrentSector = inCurrent,
                    previewStrokes = list.takeLast(80),
                    focusCenterX = focusX,
                    focusCenterY = focusY
                )
            }
            .sortedWith(
                compareByDescending<ArtistWallEntry> { it.isInCurrentSector }
                    .thenByDescending { it.strokeCount }
            )
    }

    fun acceptCommunityGuidelines() {
        viewModelScope.launch {
            val result = repository.acceptCommunityGuidelines(currentUserId)
            result.onSuccess {
                _uiState.update { state ->
                    state.copy(profile = state.profile.copy(guidelinesAccepted = true))
                }
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Could not save guidelines acceptance.")
            }
        }
    }

    fun blockArtist(targetUserId: String, authorName: String) {
        if (targetUserId == currentUserId) return
        val displayName = WallRepository.sanitizeArtistName(authorName)
        val updatedList = (_uiState.value.profile.blockedUserIds + targetUserId).distinct()
        viewModelScope.launch {
            val result = repository.updateBlockedUsers(currentUserId, updatedList)
            result.onSuccess {
                showNotice("Hid $displayName — their drawings are hidden from your wall.")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to hide artist.")
            }
        }
    }

    fun unblockArtist(targetUserId: String) {
        val updatedList = _uiState.value.profile.blockedUserIds.filterNot { it == targetUserId }
        viewModelScope.launch {
            val result = repository.updateBlockedUsers(currentUserId, updatedList)
            result.onSuccess {
                showNotice("Artist unhidden — their drawings are visible again.")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to unhide artist.")
            }
        }
    }

    fun reportArtistStroke(
        entry: ArtistWallEntry,
        reason: ReportReason,
        details: String,
        alsoBlock: Boolean
    ) {
        if (_uiState.value.isSubmittingReport) return
        val displayName = WallRepository.sanitizeArtistName(entry.authorName)
        _uiState.update { it.copy(isSubmittingReport = true) }
        viewModelScope.launch {
            val reportResult = repository.submitWallReport(
                reporterId = currentUserId,
                reportedUserId = entry.userId,
                reportedAuthorName = displayName,
                strokeId = entry.latestStrokeId,
                chunkId = entry.latestChunkId,
                reason = reason,
                details = details
            )
            if (reportResult.isSuccess && alsoBlock) {
                val updatedBlocked = (_uiState.value.profile.blockedUserIds + entry.userId).distinct()
                repository.updateBlockedUsers(currentUserId, updatedBlocked)
            }
            _uiState.update { it.copy(isSubmittingReport = false) }
            reportResult.onSuccess {
                showNotice(
                    if (alsoBlock) {
                        "Report submitted & $displayName hidden."
                    } else {
                        "Report submitted for moderation review. Thank you."
                    }
                )
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to submit report.")
            }
        }
    }

    fun moderatorDeleteStroke(strokeId: String, authorName: String) {
        if (!_uiState.value.staffRole.canModerate || strokeId.isBlank()) return
        if (_uiState.value.isPerformingModAction) return
        val displayName = WallRepository.sanitizeArtistName(authorName)
        _uiState.update { it.copy(isPerformingModAction = true) }
        viewModelScope.launch {
            val res = repository.moderatorDeleteStroke(strokeId)
            _uiState.update { it.copy(isPerformingModAction = false) }
            res.onSuccess {
                deletedStrokeIdsFlow.update { it + strokeId }
                sectorCacheFlow.update { cache ->
                    cache.mapValues { (_, list) -> list.filterNot { it.id == strokeId } }
                }
                manualWallStrokes.update { list -> list.filterNot { it.id == strokeId } }
                schedulePersistStrokeCache()
                showNotice("Deleted stroke by $displayName.")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to delete stroke.")
            }
        }
    }

    fun deleteSelectedStrokes(strokeIds: List<String>) {
        val unique = strokeIds.filter { it.isNotBlank() }.distinct()
        if (unique.isEmpty() || _uiState.value.isPerformingModAction) return
        val studioSpace = _uiState.value.activeSpace as? ActiveWallSpace.PrivateStudioSpace
        if (studioSpace != null) {
            if (_uiState.value.isCurrentSpaceReadOnly) {
                showNotice("Studio is read-only — deleting strokes is disabled.")
                return
            }
            val studioRepo = privateStudioRepository ?: return
            _uiState.update { it.copy(isPerformingModAction = true) }
            viewModelScope.launch {
                val res = studioRepo.deletePrivateStrokesByIds(studioSpace.studioId, unique)
                _uiState.update { it.copy(isPerformingModAction = false) }
                res.onSuccess { deleted ->
                    val deletedSet = deleted.toSet()
                    deletedStrokeIdsFlow.update { it + deletedSet }
                    studioStrokesFlow.update { list -> list.filterNot { it.id in deletedSet } }
                    schedulePersistStudioCache(studioSpace.studioId)
                    showNotice("Deleted ${deleted.size} studio stroke${if (deleted.size == 1) "" else "s"}.")
                }.onFailure { err ->
                    showNotice(err.localizedMessage ?: "Unable to delete selected studio strokes.")
                }
            }
            return
        }
        _uiState.update { it.copy(isPerformingModAction = true) }
        val deleteReason = if (_uiState.value.staffRole.canModerate) {
            WallRepository.DELETION_REASON_MOD_DELETE
        } else {
            WallRepository.DELETION_REASON_OWNER_DELETE
        }
        viewModelScope.launch {
            val res = repository.deleteStrokesByIds(unique, reason = deleteReason)
            _uiState.update { it.copy(isPerformingModAction = false) }
            res.onSuccess { deleted ->
                val deletedSet = deleted.toSet()
                deletedStrokeIdsFlow.update { it + deletedSet }
                sectorCacheFlow.update { cache ->
                    cache.mapValues { (_, list) -> list.filterNot { it.id in deletedSet } }
                }
                manualWallStrokes.update { list -> list.filterNot { it.id in deletedSet } }
                schedulePersistStrokeCache()
                showNotice("Deleted ${deleted.size} selected stroke${if (deleted.size == 1) "" else "s"}.")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to delete selected strokes.")
            }
        }
    }

    fun moderatorResolveReport(report: WallReportItem, alsoDeleteStroke: Boolean) {
        if (!_uiState.value.staffRole.canModerate || report.id.isBlank()) return
        if (_uiState.value.isPerformingModAction) return
        _uiState.update { it.copy(isPerformingModAction = true) }
        viewModelScope.launch {
            if (alsoDeleteStroke && report.strokeId.isNotBlank()) {
                val delRes = repository.moderatorDeleteStroke(report.strokeId)
                if (delRes.isSuccess) {
                    deletedStrokeIdsFlow.update { it + report.strokeId }
                    sectorCacheFlow.update { cache ->
                        cache.mapValues { (_, list) -> list.filterNot { it.id == report.strokeId } }
                    }
                    manualWallStrokes.update { list -> list.filterNot { it.id == report.strokeId } }
                    schedulePersistStrokeCache()
                }
            }
            val dismissRes = repository.moderatorDismissReport(report.id)
            _uiState.update { it.copy(isPerformingModAction = false) }
            dismissRes.onSuccess {
                showNotice(
                    if (alsoDeleteStroke) {
                        "Stroke removed & report resolved."
                    } else {
                        "Report dismissed."
                    }
                )
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to resolve report.")
            }
        }
    }

    fun moderatorPurgeArtistStrokes(targetUserId: String, artistName: String) {
        if (!_uiState.value.staffRole.canModerate || targetUserId.isBlank()) return
        if (_uiState.value.isPerformingModAction) return
        val displayName = WallRepository.sanitizeArtistName(artistName)
        _uiState.update { it.copy(isPerformingModAction = true) }
        viewModelScope.launch {
            val res = repository.moderatorDeleteArtistStrokes(targetUserId, maxCount = 50)
            _uiState.update { it.copy(isPerformingModAction = false) }
            res.onSuccess { deletedIds ->
                if (deletedIds.isEmpty()) {
                    showNotice("No public strokes found for $displayName.")
                } else {
                    val deletedSet = deletedIds.toSet()
                    deletedStrokeIdsFlow.update { it + deletedSet }
                    sectorCacheFlow.update { cache ->
                        cache.mapValues { (_, list) -> list.filterNot { it.id in deletedSet } }
                    }
                    manualWallStrokes.update { list -> list.filterNot { it.id in deletedSet } }
                    schedulePersistStrokeCache()
                    showNotice("Removed ${deletedIds.size} stroke${if (deletedIds.size == 1) "" else "s"} by $displayName.")
                }
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to remove artist's strokes.")
            }
        }
    }

    fun adminAdjustUserExtraQuota(targetUserId: String, newExtraQuota: Long, artistName: String) {
        if (!_uiState.value.staffRole.isAdmin || targetUserId.isBlank()) return
        val clamped = newExtraQuota.coerceIn(0L, MAX_EXTRA_HOURLY_QUOTA.toLong())
        val displayName = WallRepository.sanitizeArtistName(artistName)
        viewModelScope.launch {
            val res = repository.adminUpdateUserQuota(
                targetUserId = targetUserId,
                extraHourlyQuota = clamped,
                resetCurrentHour = false
            )
            res.onSuccess {
                val totalCap = MAX_STROKES_PER_HOUR + clamped.toInt()
                val msg = if (clamped > 0L) {
                    "$displayName hourly quota set to $totalCap/hr (+$clamped bonus)."
                } else {
                    "$displayName hourly quota reset to base ($MAX_STROKES_PER_HOUR/hr)."
                }
                showNotice(msg)
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to update quota.")
            }
        }
    }

    fun adminRefillUserHour(targetUserId: String, artistName: String) {
        if (!_uiState.value.staffRole.isAdmin || targetUserId.isBlank()) return
        val displayName = WallRepository.sanitizeArtistName(artistName)
        viewModelScope.launch {
            val res = repository.adminUpdateUserQuota(
                targetUserId = targetUserId,
                extraHourlyQuota = null,
                resetCurrentHour = true
            )
            res.onSuccess {
                showNotice("Refilled $displayName's current hourly stroke counter to 0.")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to refill hourly strokes.")
            }
        }
    }

    fun adminSetUserStaffRole(targetUserId: String, artistName: String, role: StaffRole) {
        if (!_uiState.value.staffRole.isAdmin || targetUserId.isBlank()) return
        val displayName = WallRepository.sanitizeArtistName(artistName)
        viewModelScope.launch {
            val res = repository.adminSetStaffRole(
                targetUserId = targetUserId,
                artistName = displayName,
                role = role
            )
            res.onSuccess {
                val msg = when (role) {
                    StaffRole.ADMIN -> "$displayName promoted to Admin."
                    StaffRole.MODERATOR -> "$displayName appointed as Moderator."
                    StaffRole.NONE -> "Removed staff role from $displayName."
                }
                showNotice(msg)
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to update staff role.")
            }
        }
    }

    fun refreshArtistAlertStatus() {
        if (!_uiState.value.staffRole.isAdmin) return
        viewModelScope.launch {
            repository.fetchArtistAlertStatus().onSuccess { status ->
                _uiState.update { it.copy(artistAlertStatus = status) }
            }
        }
    }

    suspend fun deleteAllFirestoreDataForAccount(): Result<Unit> {
        viewportSyncJob?.cancel()
        _uiState.update { it.copy(isDeletingAccount = true) }
        val result = repository.deleteAllUserData(currentUserId)
        if (result.isFailure) {
            _uiState.update { it.copy(isDeletingAccount = false) }
            showNotice(result.exceptionOrNull()?.localizedMessage ?: "Unable to delete account data.")
        }
        return result
    }

    fun setDeletingAccount(deleting: Boolean, errorMessage: String? = null) {
        _uiState.update { it.copy(isDeletingAccount = deleting) }
        if (!errorMessage.isNullOrBlank()) {
            showNotice(errorMessage)
        }
    }

    fun dismissUnlockCelebration() {
        _uiState.update {
            it.copy(
                newlyUnlockedTool = null,
                newlyUnlockedMasterPigments = false
            )
        }
    }

    fun equipUnlockedTool(tool: DrawingTool?) {
        _uiState.update {
            it.copy(
                newlyUnlockedTool = null,
                newlyUnlockedMasterPigments = false
            )
        }
        if (tool != null) {
            selectTool(tool)
        }
    }

    fun dismissNotice() {
        _uiState.update {
            it.copy(
                statusNotice = null,
                statusNoticeActionLabel = null,
                statusNoticeTarget = null
            )
        }
    }

    fun showNotice(
        message: String,
        actionLabel: String? = null,
        actionTarget: Pair<Float, Float>? = null,
        durationMs: Long = 3800L
    ) {
        _uiState.update {
            it.copy(
                statusNotice = message,
                statusNoticeActionLabel = actionLabel,
                statusNoticeTarget = actionTarget
            )
        }
        noticeClearJob?.cancel()
        noticeClearJob = viewModelScope.launch {
            delay(durationMs)
            _uiState.update { current ->
                if (current.statusNotice == message) {
                    current.copy(
                        statusNotice = null,
                        statusNoticeActionLabel = null,
                        statusNoticeTarget = null
                    )
                } else {
                    current
                }
            }
        }
    }

    // ── Private Studios Lifecycle, Invites, Surface & Admin Leases ──────────

    private fun observeMyPrivateStudios() {
        val studioRepo = privateStudioRepository ?: return
        viewModelScope.launch {
            appInForegroundFlow.flatMapLatest { inForeground ->
                if (inForeground) studioRepo.observeMyStudios(currentUserId) else emptyFlow()
            }.collect { studios ->
                val currentSpace = _uiState.value.activeSpace
                val lostActiveStudio = currentSpace is ActiveWallSpace.PrivateStudioSpace &&
                    studios.none { it.id == currentSpace.studioId }
                val updatedActiveStudio = (currentSpace as? ActiveWallSpace.PrivateStudioSpace)?.let { space ->
                    studios.firstOrNull { it.id == space.studioId }
                }
                _uiState.update { state ->
                    val becameReadOnly = updatedActiveStudio != null && !updatedActiveStudio.canDraw(currentUserId)
                    if (becameReadOnly) draftPointsState.clear()
                    state.copy(
                        myStudios = studios,
                        interactionMode = if (becameReadOnly && state.interactionMode == InteractionMode.DRAW) {
                            InteractionMode.PAN
                        } else {
                            state.interactionMode
                        },
                        activeStencil = if (becameReadOnly) null else state.activeStencil,
                        activeGuide = if (becameReadOnly) null else state.activeGuide
                    )
                }
                if (lostActiveStudio) {
                    enterPublicWall(announce = false)
                    showNotice("Returned to the Public Wall — studio is no longer available.")
                }
            }
        }
    }

    private fun observeActiveStudioData() {
        val studioRepo = privateStudioRepository ?: return
        viewModelScope.launch {
            combine(activeSpaceFlow, appInForegroundFlow, liveWallStreamFlow) { space, fg, live ->
                Triple(space, fg, live)
            }.distinctUntilChanged().collectLatest { (space, inForeground, liveEnabled) ->
                val studioSpace = space as? ActiveWallSpace.PrivateStudioSpace
                if (studioSpace == null || !inForeground) {
                    if (studioSpace == null) {
                        _uiState.update { it.copy(studioBookmarks = emptyList()) }
                    }
                    return@collectLatest
                }
                val studioId = studioSpace.studioId
                // 1. Hydrate studio strokes instantaneously from on-device cache (0 Firestore reads)
                studioStrokesFlow.value = emptyList()
                studioWatermarkMs = 0L
                studioSyncMetaFlow.value = WallSyncMeta(loaded = false, errorMessage = null)
                val cached = strokeCacheStore?.loadStudioCache(studioId)
                if (cached != null) {
                    studioStrokesFlow.value = cached.strokes
                    studioWatermarkMs = cached.watermarkMs
                    studioSyncMetaFlow.value = WallSyncMeta(loaded = true, errorMessage = null)
                }

                // 2. Observe studio bookmarks + delta-only strokes in parallel
                coroutineScope {
                    launch {
                        studioRepo.observeStudioBookmarks(studioId).collect { bms ->
                            _uiState.update { it.copy(studioBookmarks = bms) }
                        }
                    }
                    launch {
                        if (liveEnabled) {
                            studioRepo.observeStudioStrokesDelta(
                                studioId = studioId,
                                sinceMs = studioWatermarkMs
                            ).catch { err ->
                                val firestoreError = generateSequence(err) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (firestoreError == null && err is CancellationException) throw err
                                reportCloudError(firestoreError ?: err, "Could not load studio artwork.")
                                studioSyncMetaFlow.value = WallSyncMeta(
                                    loaded = studioStrokesFlow.value.isNotEmpty(),
                                    errorMessage = (firestoreError ?: err).localizedMessage ?: "Studio sync error."
                                )
                            }.collect { batch ->
                                ingestStudioDeltaBatch(studioId, batch)
                            }
                        } else {
                            val res = studioRepo.fetchStudioStrokesDeltaOnce(
                                studioId = studioId,
                                sinceMs = studioWatermarkMs
                            )
                            res.onSuccess { batch ->
                                ingestStudioDeltaBatch(studioId, batch)
                            }.onFailure { err ->
                                reportCloudError(err, "Could not load studio artwork.")
                                studioSyncMetaFlow.value = WallSyncMeta(
                                    loaded = studioStrokesFlow.value.isNotEmpty(),
                                    errorMessage = err.localizedMessage ?: "Studio sync error."
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun ingestStudioDeltaBatch(studioId: String, batch: WallStrokeDeltaBatch) {
        val current = studioStrokesFlow.value
        val allRemovedIds = batch.removedIds + deletedStrokeIdsFlow.value
        val merged = if (batch.isBootstrap) {
            WallStrokeCacheStore.mergeDelta(
                existing = emptyList(),
                addedOrModified = batch.addedOrModified,
                removedIds = allRemovedIds
            )
        } else {
            WallStrokeCacheStore.mergeDelta(
                existing = current,
                addedOrModified = batch.addedOrModified,
                removedIds = allRemovedIds
            )
        }
        studioStrokesFlow.value = merged
        studioWatermarkMs = WallStrokeCacheStore.computeWatermarkMs(merged, studioWatermarkMs)
        studioSyncMetaFlow.value = WallSyncMeta(loaded = true, errorMessage = null)
        schedulePersistStudioCache(studioId)
    }

    private fun schedulePersistStudioCache(studioId: String) {
        val store = strokeCacheStore ?: return
        studioCacheSaveJob?.cancel()
        studioCacheSaveJob = viewModelScope.launch {
            delay(1_200L)
            store.saveStudioCache(
                studioId = studioId,
                watermarkMs = studioWatermarkMs,
                strokes = studioStrokesFlow.value
            )
        }
    }

    fun enterPublicWall(announce: Boolean = true) {
        val state = _uiState.value
        val prevStudio = state.activeSpace as? ActiveWallSpace.PrivateStudioSpace ?: return
        savedStudioCameras[prevStudio.studioId] = _cameraState.value
        cancelCameraGlide()
        val restoreCam = savedPublicCamera ?: CameraState(
            centerX = state.profile.lastViewportX.toFloat(),
            centerY = state.profile.lastViewportY.toFloat(),
            zoom = state.profile.lastViewportZoom.toFloat().coerceIn(MIN_ZOOM, MAX_ZOOM)
        )
        // Ensure equipped tool & pigment are unlocked on the Public Wall
        val safeTool = if (state.selectedTool.isUnlocked(state.profile.totalStrokes, state.profile.activeDays)) {
            state.selectedTool
        } else {
            DrawingTool.GRAPHITE_PENCIL
        }
        val safeColor = if (AtelierPalette.isMasterPigment(state.selectedColorArgb) &&
            !AtelierPalette.isMasterPaletteUnlocked(state.profile.totalStrokes, state.profile.activeDays)
        ) {
            AtelierPalette.defaultColorArgb
        } else {
            state.selectedColorArgb
        }
        val safeStencil = if (state.profile.isStreetKitUnlocked) state.activeStencil else null
        val safeGuide = if (state.profile.isDraftingKitUnlocked) state.activeGuide else null
        draftPointsState.clear()
        _cameraState.value = restoreCam
        val remembered = settingsForTool(safeTool)
        _uiState.update {
            it.copy(
                activeSpace = ActiveWallSpace.PublicWall,
                selectedTool = safeTool,
                strokeWidth = remembered.width,
                strokeOpacity = remembered.opacity,
                selectedBlendMode = remembered.blendMode,
                selectedColorArgb = safeColor,
                activeStencil = safeStencil,
                activeGuide = safeGuide,
                studioBookmarks = emptyList(),
                redoStack = emptyList()
            )
        }
        if (announce) {
            showNotice("Returned to the Public Wall.")
        }
    }

    fun enterPrivateStudio(studioId: String) {
        if (studioId.isBlank()) return
        val state = _uiState.value
        val target = state.myStudios.firstOrNull { it.id == studioId } ?: return
        if (state.activeSpace is ActiveWallSpace.PublicWall) {
            savedPublicCamera = _cameraState.value
        } else if (state.activeSpace is ActiveWallSpace.PrivateStudioSpace) {
            savedStudioCameras[state.activeSpace.studioId] = _cameraState.value
        }
        cancelCameraGlide()
        val restoreCam = savedStudioCameras[studioId] ?: CameraState(0f, 0f, 1f)
        val isReadOnly = !target.canDraw(currentUserId)
        draftPointsState.clear()
        _cameraState.value = restoreCam
        _uiState.update {
            it.copy(
                activeSpace = ActiveWallSpace.PrivateStudioSpace(studioId),
                activeStencil = if (isReadOnly) null else it.activeStencil,
                activeGuide = if (isReadOnly) null else it.activeGuide,
                redoStack = emptyList(),
                interactionMode = if (isReadOnly && it.interactionMode == InteractionMode.DRAW) {
                    InteractionMode.PAN
                } else {
                    it.interactionMode
                }
            )
        }
        val modeNote = when {
            target.isGracePeriod -> "Entered \"${target.name}\" (90-day read-only grace)."
            isReadOnly -> "Visiting \"${target.name}\" (read-only)."
            else -> "Entered \"${target.name}\" · All mediums unlocked."
        }
        showNotice(modeNote)
    }

    fun createPrivateStudio(name: String, surfaceTone: StudioSurfaceTone, onCreated: (PrivateStudio) -> Unit = {}) {
        val studioRepo = privateStudioRepository ?: return
        val state = _uiState.value
        if (!state.canCreateNewStudio) {
            showNotice("No available studio lease slots. Request a Private Studio lease to open your space.")
            return
        }
        if (state.isStudioActionBusy) return
        _uiState.update { it.copy(isStudioActionBusy = true) }
        viewModelScope.launch {
            val res = studioRepo.createPrivateStudio(
                userId = currentUserId,
                ownerName = state.profile.artistName,
                name = name,
                surfaceTone = surfaceTone
            )
            _uiState.update { it.copy(isStudioActionBusy = false) }
            res.onSuccess { created ->
                _uiState.update { cur ->
                    val nextStudios = if (cur.myStudios.any { it.id == created.id }) cur.myStudios else listOf(created) + cur.myStudios
                    cur.copy(myStudios = nextStudios)
                }
                enterPrivateStudio(created.id)
                onCreated(created)
            }.onFailure { err ->
                reportCloudError(err, "Could not create Private Studio.")
            }
        }
    }

    fun updateActiveStudioSettings(
        studio: PrivateStudio,
        newName: String,
        newSurfaceTone: StudioSurfaceTone,
        inviteEnabled: Boolean,
        inviteDefaultRole: StudioRole,
        regenerateCode: Boolean = false
    ) {
        val studioRepo = privateStudioRepository ?: return
        if (_uiState.value.isStudioActionBusy) return
        _uiState.update { it.copy(isStudioActionBusy = true) }
        viewModelScope.launch {
            val res = studioRepo.updateStudioSettings(
                studio = studio,
                newName = newName,
                newSurfaceTone = newSurfaceTone,
                inviteEnabled = inviteEnabled,
                inviteDefaultRole = inviteDefaultRole,
                regenerateCode = regenerateCode
            )
            _uiState.update { it.copy(isStudioActionBusy = false) }
            res.onSuccess { updated ->
                showNotice(
                    if (regenerateCode) "Generated fresh invite code: ${updated.inviteCode}"
                    else "Saved studio settings for \"${updated.name}\"."
                )
            }.onFailure { err ->
                reportCloudError(err, "Could not update studio settings.")
            }
        }
    }

    fun joinStudioByInviteCode(
        rawCode: String,
        onError: () -> Unit = {},
        onJoined: (PrivateStudio) -> Unit = {}
    ) {
        val studioRepo = privateStudioRepository ?: return
        if (_uiState.value.isStudioActionBusy) return
        _uiState.update { it.copy(isStudioActionBusy = true) }
        viewModelScope.launch {
            val res = studioRepo.joinStudioByInviteCode(
                userId = currentUserId,
                artistName = _uiState.value.profile.artistName,
                rawCode = rawCode
            )
            _uiState.update { it.copy(isStudioActionBusy = false) }
            res.onSuccess { joined ->
                _uiState.update { cur ->
                    val nextStudios = if (cur.myStudios.any { it.id == joined.id }) cur.myStudios else cur.myStudios + joined
                    cur.copy(myStudios = nextStudios)
                }
                enterPrivateStudio(joined.id)
                onJoined(joined)
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Could not join studio with that code.")
                onError()
            }
        }
    }

    fun updateStudioMemberRole(studio: PrivateStudio, targetUserId: String, newRole: StudioRole) {
        val studioRepo = privateStudioRepository ?: return
        viewModelScope.launch {
            val res = studioRepo.updateMemberRole(studio, targetUserId, newRole)
            res.onSuccess {
                val memberName = studio.memberNames[targetUserId] ?: "Member"
                showNotice("$memberName is now a ${newRole.label}.")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Could not update member role.")
            }
        }
    }

    fun removeStudioMember(studio: PrivateStudio, targetUserId: String) {
        val studioRepo = privateStudioRepository ?: return
        viewModelScope.launch {
            val res = studioRepo.removeMember(studio, targetUserId)
            res.onSuccess {
                val memberName = studio.memberNames[targetUserId] ?: "Member"
                showNotice("Removed $memberName from \"${studio.name}\".")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Could not remove member.")
            }
        }
    }

    fun leaveStudio(studio: PrivateStudio) {
        val studioRepo = privateStudioRepository ?: return
        viewModelScope.launch {
            val res = studioRepo.leaveStudio(studio, currentUserId)
            res.onSuccess {
                if ((_uiState.value.activeSpace as? ActiveWallSpace.PrivateStudioSpace)?.studioId == studio.id) {
                    enterPublicWall()
                }
                showNotice("Left \"${studio.name}\".")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Could not leave studio.")
            }
        }
    }

    fun deleteStudio(studio: PrivateStudio) {
        val studioRepo = privateStudioRepository ?: return
        if (_uiState.value.isStudioActionBusy) return
        _uiState.update { it.copy(isStudioActionBusy = true) }
        viewModelScope.launch {
            val res = studioRepo.deleteStudio(studio)
            _uiState.update { it.copy(isStudioActionBusy = false) }
            res.onSuccess {
                if ((_uiState.value.activeSpace as? ActiveWallSpace.PrivateStudioSpace)?.studioId == studio.id) {
                    enterPublicWall()
                }
                showNotice("Deleted Private Studio \"${studio.name}\".")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Could not delete studio.")
            }
        }
    }

    fun adminSetUserLeaseSlots(targetUserId: String, newSlots: Long, artistName: String) {
        if (!_uiState.value.staffRole.isAdmin || targetUserId.isBlank()) return
        val studioRepo = privateStudioRepository ?: return
        val clamped = newSlots.coerceIn(0L, MAX_STUDIO_LEASE_SLOTS.toLong())
        val displayName = WallRepository.sanitizeArtistName(artistName)
        viewModelScope.launch {
            val res = studioRepo.adminUpdateUserLeaseSlots(targetUserId, clamped)
            res.onSuccess {
                showNotice("$displayName studio lease slots set to $clamped.")
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to update studio lease slots.")
            }
        }
    }

    fun adminSetStudioLeaseStatus(studio: PrivateStudio, status: StudioLeaseStatus) {
        if (!_uiState.value.staffRole.isAdmin || studio.id.isBlank()) return
        val studioRepo = privateStudioRepository ?: return
        viewModelScope.launch {
            val res = studioRepo.adminSetStudioLeaseStatus(studio.id, status, graceDays = 90)
            res.onSuccess {
                val msg = if (status == StudioLeaseStatus.GRACE) {
                    "\"${studio.name}\" placed in 90-day read-only grace period."
                } else {
                    "\"${studio.name}\" lease reactivated."
                }
                showNotice(msg)
            }.onFailure { err ->
                showNotice(err.localizedMessage ?: "Unable to update studio lease status.")
            }
        }
    }

    private fun scheduleViewportAndPreferenceSync() {
        val state = _uiState.value
        if (!state.profileLoaded || state.isInPrivateStudio) return
        hasPendingViewportSync = true
        viewportSyncJob?.cancel()
        viewportSyncJob = viewModelScope.launch {
            delay(PREF_SYNC_DEBOUNCE_MILLIS)
            commitViewportAndPreferenceSyncIfNeeded()
        }
    }

    private fun flushPendingViewportAndPreferenceSync() {
        val state = _uiState.value
        if (!hasPendingViewportSync || !state.profileLoaded || state.isInPrivateStudio) return
        viewportSyncJob?.cancel()
        viewportSyncJob = viewModelScope.launch {
            commitViewportAndPreferenceSyncIfNeeded()
        }
    }

    private suspend fun commitViewportAndPreferenceSyncIfNeeded() {
        hasPendingViewportSync = false
        val state = _uiState.value
        if (!state.profileLoaded) return
        val prevX = lastSyncedViewportX
        val prevY = lastSyncedViewportY
        val prevZoom = lastSyncedViewportZoom
        val cam = _cameraState.value
        val movedEnough = prevX == null || prevY == null || prevZoom == null ||
            hypot(cam.centerX - prevX, cam.centerY - prevY) >= 24f ||
            abs(cam.zoom - prevZoom) >= 0.04f
        val toolOrColorChanged =
            lastSyncedTool != state.selectedTool || lastSyncedColorArgb != state.selectedColorArgb
        if (!movedEnough && !toolOrColorChanged) return

        lastSyncedViewportX = cam.centerX
        lastSyncedViewportY = cam.centerY
        lastSyncedViewportZoom = cam.zoom
        lastSyncedTool = state.selectedTool
        lastSyncedColorArgb = state.selectedColorArgb
        repository.syncPreferencesAndViewport(
            userId = currentUserId,
            selectedTool = state.selectedTool,
            selectedColor = state.selectedColorArgb,
            viewportX = cam.centerX,
            viewportY = cam.centerY,
            viewportZoom = cam.zoom
        )
    }

    companion object {
        private const val TAG = "WallViewModel"
        private const val STOP_TIMEOUT_MILLIS = 60_000L
        private const val PREF_SYNC_DEBOUNCE_MILLIS = 8_000L
        private const val ADMIRES_CACHE_TTL_MS = 300_000L
        private const val MAX_REDO_STACK = 30
        const val MIN_ZOOM = 0.2f
        const val MAX_ZOOM = 6.0f
        private const val WORLD_LIMIT = 950_000f

        /**
         * Computes the true geometric center of the populated canvas (midpoint of the bounding box
         * spanning all strokes on the wall, falling back to origin if empty).
         */
        fun computeArtworkCenter(strokes: List<WallStroke>): Pair<Float, Float> {
            if (strokes.isEmpty()) return 0f to 0f
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (s in strokes) {
                minX = minOf(minX, s.minX.toFloat())
                minY = minOf(minY, s.minY.toFloat())
                maxX = maxOf(maxX, s.maxX.toFloat())
                maxY = maxOf(maxY, s.maxY.toFloat())
            }
            return ((minX + maxX) * 0.5f) to ((minY + maxY) * 0.5f)
        }

        /**
         * Picks a random piece of artwork on the wall, weighting by active sector so dense
         * clusters don't dominate, and preferring a region away from the current camera center.
         */
        fun pickRandomArtworkPoint(
            strokes: List<WallStroke>,
            currentCenterX: Float,
            currentCenterY: Float
        ): Pair<Float, Float> {
            if (strokes.isEmpty()) return 0f to 0f
            val grouped = strokes.groupBy { stroke ->
                stroke.chunkId.ifBlank {
                    val cx = ((stroke.minX + stroke.maxX) * 0.5).toFloat()
                    val cy = ((stroke.minY + stroke.maxY) * 0.5).toFloat()
                    WallSectorMath.chunkIdFor(cx, cy)
                }
            }
            val chosenStroke = if (grouped.size > 1) {
                val currentChunk = WallSectorMath.chunkIdFor(currentCenterX, currentCenterY)
                val otherGroups = grouped.entries.filter { (chunkId, list) ->
                    if (chunkId == currentChunk) return@filter false
                    val avgX = list.map { ((it.minX + it.maxX) * 0.5).toFloat() }.average().toFloat()
                    val avgY = list.map { ((it.minY + it.maxY) * 0.5).toFloat() }.average().toFloat()
                    val dx = avgX - currentCenterX
                    val dy = avgY - currentCenterY
                    dx * dx + dy * dy > 350f * 350f
                }
                val pool = otherGroups.ifEmpty { grouped.entries.filter { it.key != currentChunk } }
                    .ifEmpty { grouped.entries.toList() }
                val group = pool[Random.nextInt(pool.size)].value
                group[Random.nextInt(group.size)]
            } else {
                val away = strokes.filter { s ->
                    val cx = ((s.minX + s.maxX) * 0.5).toFloat()
                    val cy = ((s.minY + s.maxY) * 0.5).toFloat()
                    val dx = cx - currentCenterX
                    val dy = cy - currentCenterY
                    dx * dx + dy * dy > 180f * 180f
                }
                val pool = away.ifEmpty { strokes }
                pool[Random.nextInt(pool.size)]
            }
            val cx = ((chosenStroke.minX + chosenStroke.maxX) * 0.5).toFloat()
            val cy = ((chosenStroke.minY + chosenStroke.maxY) * 0.5).toFloat()
            return cx to cy
        }

        /**
         * Picks a lively "Frontier Spawn" landing spot: uniformly selects one active sector so
         * the origin doesn't monopolize newcomers, chooses an anchor drawing inside that sector,
         * and nudges outward by 160–320 world units so the artist sees community work alongside
         * fresh blank limestone ready to sketch on.
         */
        fun pickFrontierSpawnPoint(strokes: List<WallStroke>): Pair<Float, Float> {
            if (strokes.isEmpty()) return 0f to 0f
            val grouped = strokes.groupBy { stroke ->
                stroke.chunkId.ifBlank {
                    val cx = ((stroke.minX + stroke.maxX) * 0.5).toFloat()
                    val cy = ((stroke.minY + stroke.maxY) * 0.5).toFloat()
                    WallSectorMath.chunkIdFor(cx, cy)
                }
            }
            val sectorEntries = grouped.entries.toList()
            val chosenList = sectorEntries[Random.nextInt(sectorEntries.size)].value
            var sumX = 0.0
            var sumY = 0.0
            for (s in chosenList) {
                sumX += (s.minX + s.maxX) * 0.5
                sumY += (s.minY + s.maxY) * 0.5
            }
            val centroidX = (sumX / chosenList.size).toFloat()
            val centroidY = (sumY / chosenList.size).toFloat()

            val anchor = chosenList[Random.nextInt(chosenList.size)]
            val ax = ((anchor.minX + anchor.maxX) * 0.5).toFloat()
            val ay = ((anchor.minY + anchor.maxY) * 0.5).toFloat()

            val dx = ax - centroidX
            val dy = ay - centroidY
            val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            val (dirX, dirY) = if (dist > 24f) {
                (dx / dist) to (dy / dist)
            } else {
                val angle = Random.nextDouble(0.0, kotlin.math.PI * 2.0)
                kotlin.math.cos(angle).toFloat() to kotlin.math.sin(angle).toFloat()
            }
            val nudge = 160f + Random.nextFloat() * 160f
            val spawnX = (ax + dirX * nudge).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
            val spawnY = (ay + dirY * nudge).coerceIn(-WORLD_LIMIT, WORLD_LIMIT)
            return spawnX to spawnY
        }
    }
}
