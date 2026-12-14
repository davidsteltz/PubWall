package com.example.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class LocalDeviceState(
    val deviceId: String,
    val profile: UserProfile,
    val strokes: List<PendingTrialStroke>,
    val publishedStrokeIds: Set<String>
) {
    val shortCookieTag: String
        get() = deviceId.removePrefix("dev_").take(6).uppercase()

    val unpublishedStrokes: List<PendingTrialStroke>
        get() = strokes.filter { it.localId !in publishedStrokeIds }
}

data class MediumBrushSettings(
    val width: Float,
    val opacity: Float,
    val blendMode: StrokeBlendMode = StrokeBlendMode.NORMAL
) {
    fun clampedFor(tool: DrawingTool): MediumBrushSettings = MediumBrushSettings(
        width = width.coerceIn(tool.minWidth, tool.maxWidth),
        opacity = opacity.coerceIn(0.15f, 1.0f),
        blendMode = blendMode
    )

    fun isDefaultFor(tool: DrawingTool): Boolean =
        kotlin.math.abs(width - tool.defaultWidth) < 0.05f &&
            kotlin.math.abs(opacity - tool.defaultOpacity) < 0.01f &&
            blendMode == StrokeBlendMode.NORMAL

    companion object {
        fun defaultFor(tool: DrawingTool): MediumBrushSettings = MediumBrushSettings(
            width = tool.defaultWidth,
            opacity = tool.defaultOpacity,
            blendMode = StrokeBlendMode.NORMAL
        )
    }
}

/**
 * Persistent on-device ("device cookie") storage backed by Android SharedPreferences.
 * Tracks an anonymous per-device cookie ID, saved strokes, the fair 30-strokes/hour quota,
 * daily practice streak, tool unlocks, and viewport preferences without requiring sign-in
 * or touching Firestore.
 */
class LocalDeviceWallStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Volatile
    private var cachedStrokesRaw: String? = null
    @Volatile
    private var cachedStrokesParsed: List<PendingTrialStroke> = emptyList()

    private fun readProfile(deviceId: String): UserProfile {
        val artistName = prefs.getString(KEY_ARTIST_NAME, DEFAULT_LOCAL_ARTIST_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_LOCAL_ARTIST_NAME

        return UserProfile(
            id = deviceId,
            userId = deviceId,
            artistName = artistName,
            totalStrokes = prefs.getLong(KEY_TOTAL_STROKES, 0L).coerceAtLeast(0L),
            activeDays = prefs.getLong(KEY_ACTIVE_DAYS, 0L).coerceAtLeast(0L),
            currentStreak = prefs.getLong(KEY_CURRENT_STREAK, 0L).coerceAtLeast(0L),
            longestStreak = prefs.getLong(KEY_LONGEST_STREAK, 0L).coerceAtLeast(0L),
            lastActiveDay = prefs.getString(KEY_LAST_ACTIVE_DAY, "").orEmpty(),
            hourBucket = prefs.getLong(KEY_HOUR_BUCKET, 0L),
            strokesThisHour = prefs.getLong(KEY_STROKES_THIS_HOUR, 0L).coerceAtLeast(0L),
            selectedTool = prefs.getString(KEY_SELECTED_TOOL, DrawingTool.GRAPHITE_PENCIL.id)
                ?: DrawingTool.GRAPHITE_PENCIL.id,
            selectedColor = prefs.getLong(KEY_SELECTED_COLOR, AtelierPalette.defaultColorArgb),
            lastViewportX = java.lang.Double.longBitsToDouble(
                prefs.getLong(KEY_VIEWPORT_X, java.lang.Double.doubleToRawLongBits(0.0))
            ),
            lastViewportY = java.lang.Double.longBitsToDouble(
                prefs.getLong(KEY_VIEWPORT_Y, java.lang.Double.doubleToRawLongBits(0.0))
            ),
            lastViewportZoom = java.lang.Double.longBitsToDouble(
                prefs.getLong(KEY_VIEWPORT_ZOOM, java.lang.Double.doubleToRawLongBits(1.0))
            ).coerceIn(0.2, 6.0),
            guidelinesAccepted = prefs.getBoolean(KEY_GUIDELINES_ACCEPTED, false)
        )
    }

    private fun loadCachedStrokes(): List<PendingTrialStroke> {
        val raw = prefs.getString(KEY_STROKES_JSON, null)
        if (raw.isNullOrBlank()) {
            cachedStrokesRaw = null
            cachedStrokesParsed = emptyList()
            return emptyList()
        }
        val prevRaw = cachedStrokesRaw
        if (prevRaw != null && prevRaw == raw) {
            return cachedStrokesParsed
        }
        val parsed = deserializeStrokes(raw)
        cachedStrokesRaw = raw
        cachedStrokesParsed = parsed
        return parsed
    }

    /**
     * Fast, zero-JSON state load for initial Frame-1 composition; strokes hydrate asynchronously.
     */
    fun loadProfileStateOnly(): LocalDeviceState {
        val deviceId = ensureDeviceId()
        val profile = readProfile(deviceId)
        val publishedIds = prefs.getStringSet(KEY_PUBLISHED_IDS, emptySet())?.toSet() ?: emptySet()
        return LocalDeviceState(
            deviceId = deviceId,
            profile = profile,
            strokes = emptyList(),
            publishedStrokeIds = publishedIds
        )
    }

    fun loadState(): LocalDeviceState {
        val deviceId = ensureDeviceId()
        val profile = readProfile(deviceId)
        val strokes = loadCachedStrokes()
        val publishedIds = prefs.getStringSet(KEY_PUBLISHED_IDS, emptySet())?.toSet() ?: emptySet()

        return LocalDeviceState(
            deviceId = deviceId,
            profile = profile,
            strokes = strokes,
            publishedStrokeIds = publishedIds
        )
    }

    fun recordStroke(
        stroke: PendingTrialStroke,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<LocalDeviceState, DrawingTool?> {
        val current = loadState()
        val bucket = QuotaClock.currentHourBucket(nowMillis)
        val usedThisHour = current.profile.effectiveStrokesInBucket(bucket)
        if (usedThisHour >= MAX_STROKES_PER_HOUR) {
            return current to null
        }

        val previouslyUnlocked = current.profile.unlockedTools().toSet()
        val todayUtc = QuotaClock.utcDateString(nowMillis)
        val yesterdayUtc = QuotaClock.yesterdayUtcDateString(nowMillis)
        val isNewDay = current.profile.lastActiveDay != todayUtc
        val nextActiveDays = if (isNewDay) current.profile.activeDays + 1L else current.profile.activeDays
        val nextStreak = when {
            current.profile.lastActiveDay == todayUtc -> maxOf(1L, current.profile.currentStreak)
            current.profile.lastActiveDay == yesterdayUtc -> current.profile.currentStreak + 1L
            else -> 1L
        }
        val nextLongest = maxOf(current.profile.longestStreak, nextStreak)
        val nextTotal = current.profile.totalStrokes + 1L
        val nextStrokesThisHour = (usedThisHour + 1).toLong()

        val updatedProfile = current.profile.copy(
            totalStrokes = nextTotal,
            activeDays = nextActiveDays,
            currentStreak = nextStreak,
            longestStreak = nextLongest,
            lastActiveDay = todayUtc,
            hourBucket = bucket,
            strokesThisHour = nextStrokesThisHour
        )

        val updatedStrokes = (current.strokes + stroke).takeLast(MAX_STORED_LOCAL_STROKES)
        val validIds = updatedStrokes.mapTo(HashSet()) { it.localId }
        val trimmedPublished = current.publishedStrokeIds.filterTo(HashSet()) { it in validIds }

        val updatedState = current.copy(
            profile = updatedProfile,
            strokes = updatedStrokes,
            publishedStrokeIds = trimmedPublished
        )
        persistState(updatedState)

        val newlyUnlocked = updatedProfile.unlockedTools()
            .firstOrNull { it !in previouslyUnlocked }
        return updatedState to newlyUnlocked
    }

    fun undoLastStroke(nowMillis: Long = System.currentTimeMillis()): LocalDeviceState {
        return undoLastStrokeWithRemoved(nowMillis).first
    }

    fun undoLastStrokeWithRemoved(
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<LocalDeviceState, PendingTrialStroke?> {
        val current = loadState()
        if (current.strokes.isEmpty()) return current to null

        val removed = current.strokes.last()
        val remainingStrokes = current.strokes.dropLast(1)
        val bucket = QuotaClock.currentHourBucket(nowMillis)
        val refundedHourCount = if (current.profile.hourBucket == bucket) {
            (current.profile.strokesThisHour - 1L).coerceAtLeast(0L)
        } else {
            current.profile.strokesThisHour
        }
        val updatedProfile = current.profile.copy(
            totalStrokes = (current.profile.totalStrokes - 1L).coerceAtLeast(0L),
            strokesThisHour = refundedHourCount
        )
        val updatedPublished = current.publishedStrokeIds - removed.localId
        val updatedState = current.copy(
            profile = updatedProfile,
            strokes = remainingStrokes,
            publishedStrokeIds = updatedPublished
        )
        persistState(updatedState)
        return updatedState to removed
    }

    fun removeStrokesByIds(ids: Set<String>): LocalDeviceState {
        if (ids.isEmpty()) return loadState()
        val current = loadState()
        val remaining = current.strokes.filterNot { it.localId in ids }
        if (remaining.size == current.strokes.size) return current
        val updatedState = current.copy(
            strokes = remaining,
            publishedStrokeIds = current.publishedStrokeIds - ids
        )
        persistState(updatedState)
        return updatedState
    }

    fun updatePreferences(
        artistName: String? = null,
        selectedTool: DrawingTool? = null,
        selectedColor: Long? = null,
        viewportX: Float? = null,
        viewportY: Float? = null,
        viewportZoom: Float? = null
    ): LocalDeviceState {
        val current = loadState()
        val cleanName = artistName?.let { sanitizeLocalArtistName(it) } ?: current.profile.artistName
        val updatedProfile = current.profile.copy(
            artistName = cleanName,
            selectedTool = selectedTool?.id ?: current.profile.selectedTool,
            selectedColor = selectedColor ?: current.profile.selectedColor,
            lastViewportX = viewportX?.toDouble() ?: current.profile.lastViewportX,
            lastViewportY = viewportY?.toDouble() ?: current.profile.lastViewportY,
            lastViewportZoom = viewportZoom?.toDouble()?.coerceIn(0.2, 6.0)
                ?: current.profile.lastViewportZoom
        )
        val updatedState = current.copy(profile = updatedProfile)
        persistProfile(updatedProfile)
        return updatedState
    }

    fun acceptGuidelines(): LocalDeviceState {
        val current = loadState()
        val updatedProfile = current.profile.copy(guidelinesAccepted = true)
        prefs.edit().putBoolean(KEY_GUIDELINES_ACCEPTED, true).apply()
        return current.copy(profile = updatedProfile)
    }

    fun getUnpublishedStrokes(): List<PendingTrialStroke> {
        return loadState().unpublishedStrokes
    }

    fun markStrokesPublished(localIds: Collection<String>): LocalDeviceState {
        if (localIds.isEmpty()) return loadState()
        val current = loadState()
        val merged = current.publishedStrokeIds + localIds
        prefs.edit().putStringSet(KEY_PUBLISHED_IDS, merged).apply()
        return current.copy(publishedStrokeIds = merged)
    }

    fun clearAllLocalData(): LocalDeviceState {
        val freshDeviceId = generateDeviceId()
        cachedStrokesRaw = null
        cachedStrokesParsed = emptyList()
        prefs.edit()
            .clear()
            .putString(KEY_DEVICE_ID, freshDeviceId)
            .apply()
        return loadState()
    }

    fun isNavTipDismissed(): Boolean {
        return prefs.getBoolean(KEY_NAV_TIP_DISMISSED, false)
    }

    fun dismissNavTip() {
        prefs.edit().putBoolean(KEY_NAV_TIP_DISMISSED, true).apply()
    }

    fun getSignInNudgeDismissedAtMs(): Long {
        return prefs.getLong(KEY_SIGNIN_NUDGE_DISMISSED_AT_MS, 0L)
    }

    fun isSignInNudgeDismissed(): Boolean {
        val ts = getSignInNudgeDismissedAtMs()
        if (ts > 0L) return true
        return prefs.getBoolean(KEY_SIGNIN_NUDGE_DISMISSED, false)
    }

    fun dismissSignInNudge(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_SIGNIN_NUDGE_DISMISSED_AT_MS, nowMs)
            .putBoolean(KEY_SIGNIN_NUDGE_DISMISSED, true)
            .apply()
    }

    fun loadGridStyleId(): String {
        return prefs.getString(KEY_GRID_STYLE, "square") ?: "square"
    }

    fun saveGridStyleId(styleId: String) {
        prefs.edit().putString(KEY_GRID_STYLE, styleId).apply()
    }

    fun hasSavedViewport(): Boolean {
        if (prefs.getBoolean(KEY_HAS_SAVED_VIEWPORT, false)) return true
        val vx = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_VIEWPORT_X, java.lang.Double.doubleToRawLongBits(0.0))
        )
        val vy = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_VIEWPORT_Y, java.lang.Double.doubleToRawLongBits(0.0))
        )
        val total = prefs.getLong(KEY_TOTAL_STROKES, 0L)
        return total > 0L || kotlin.math.abs(vx) > 1.0 || kotlin.math.abs(vy) > 1.0
    }

    fun markViewportSaved() {
        prefs.edit().putBoolean(KEY_HAS_SAVED_VIEWPORT, true).apply()
    }

    fun loadPerformanceSettings(): PerformanceSettings {
        return PerformanceSettings(
            liveWallStream = prefs.getBoolean(KEY_PERF_LIVE_WALL, true),
            liveAdmiresStream = prefs.getBoolean(KEY_PERF_LIVE_ADMIRES, true),
            animationsEnabled = prefs.getBoolean(KEY_PERF_ANIMATIONS, true),
            floatingNibsEnabled = prefs.getBoolean(KEY_PERF_FLOATING_NIBS, true),
            richSurfaceGrain = prefs.getBoolean(KEY_PERF_RICH_GRAIN, true),
            frostedOverlays = prefs.getBoolean(KEY_PERF_FROSTED_OVERLAYS, true),
            frontierSpawnEveryVisit = prefs.getBoolean(KEY_PERF_FRONTIER_SPAWN, false),
            studioSoundEnabled = prefs.getBoolean(KEY_STUDIO_SOUND_ENABLED, false),
            studioSoundVolume = prefs.getFloat(KEY_STUDIO_SOUND_VOLUME, 0.65f).coerceIn(0f, 1f)
        )
    }

    fun savePerformanceSettings(settings: PerformanceSettings) {
        prefs.edit()
            .putBoolean(KEY_PERF_LIVE_WALL, settings.liveWallStream)
            .putBoolean(KEY_PERF_LIVE_ADMIRES, settings.liveAdmiresStream)
            .putBoolean(KEY_PERF_ANIMATIONS, settings.animationsEnabled)
            .putBoolean(KEY_PERF_FLOATING_NIBS, settings.floatingNibsEnabled)
            .putBoolean(KEY_PERF_RICH_GRAIN, settings.richSurfaceGrain)
            .putBoolean(KEY_PERF_FROSTED_OVERLAYS, settings.frostedOverlays)
            .putBoolean(KEY_PERF_FRONTIER_SPAWN, settings.frontierSpawnEveryVisit)
            .putBoolean(KEY_STUDIO_SOUND_ENABLED, settings.studioSoundEnabled)
            .putFloat(KEY_STUDIO_SOUND_VOLUME, settings.studioSoundVolume.coerceIn(0f, 1f))
            .apply()
    }

    fun loadLocalBookmarks(): List<SavedCorner> {
        val raw = prefs.getString(KEY_LOCAL_BOOKMARKS_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = ArrayList<SavedCorner>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val label = obj.optString("label", "").trim().take(32)
                if (label.isEmpty()) continue
                val x = obj.optDouble("x", 0.0).coerceIn(-1_000_000.0, 1_000_000.0)
                val y = obj.optDouble("y", 0.0).coerceIn(-1_000_000.0, 1_000_000.0)
                val zoom = obj.optDouble("zoom", 1.0).coerceIn(0.15, 8.0)
                val chunkId = obj.optString("chunkId", "").ifBlank {
                    WallSectorMath.chunkIdFor(x.toFloat(), y.toFloat())
                }
                result.add(
                    SavedCorner(
                        id = id,
                        label = label,
                        x = x,
                        y = y,
                        zoom = zoom,
                        chunkId = chunkId
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addLocalBookmark(label: String, x: Float, y: Float, zoom: Float): List<SavedCorner> {
        val cleanLabel = label.trim().replace(Regex("\\s+"), " ").take(32)
            .ifEmpty { "Sector (${WallSectorMath.sectorCoord(x)}, ${WallSectorMath.sectorCoord(y)})" }
        val corner = SavedCorner(
            id = "bm_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
            label = cleanLabel,
            x = x.toDouble().coerceIn(-999_000.0, 999_000.0),
            y = y.toDouble().coerceIn(-999_000.0, 999_000.0),
            zoom = zoom.toDouble().coerceIn(0.15, 8.0),
            chunkId = WallSectorMath.chunkIdFor(x, y)
        )
        val updated = (listOf(corner) + loadLocalBookmarks()).take(MAX_BOOKMARKS)
        persistLocalBookmarks(updated)
        return updated
    }

    fun deleteLocalBookmark(bookmarkId: String): List<SavedCorner> {
        val updated = loadLocalBookmarks().filterNot { it.id == bookmarkId }
        persistLocalBookmarks(updated)
        return updated
    }

    private fun persistLocalBookmarks(bookmarks: List<SavedCorner>) {
        val array = JSONArray()
        for (b in bookmarks) {
            val obj = JSONObject()
            obj.put("id", b.id)
            obj.put("label", b.label)
            obj.put("x", b.x)
            obj.put("y", b.y)
            obj.put("zoom", b.zoom)
            obj.put("chunkId", b.chunkId)
            array.put(obj)
        }
        prefs.edit().putString(KEY_LOCAL_BOOKMARKS_JSON, array.toString()).apply()
    }

    private fun ensureDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = generateDeviceId()
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    private fun generateDeviceId(): String = "dev_${UUID.randomUUID().toString().replace("-", "")}"

    private fun persistState(state: LocalDeviceState) {
        val p = state.profile
        val strokesJson = serializeStrokes(state.strokes)
        cachedStrokesRaw = strokesJson
        cachedStrokesParsed = state.strokes
        prefs.edit()
            .putString(KEY_DEVICE_ID, state.deviceId)
            .putString(KEY_ARTIST_NAME, p.artistName)
            .putLong(KEY_TOTAL_STROKES, p.totalStrokes)
            .putLong(KEY_ACTIVE_DAYS, p.activeDays)
            .putLong(KEY_CURRENT_STREAK, p.currentStreak)
            .putLong(KEY_LONGEST_STREAK, p.longestStreak)
            .putString(KEY_LAST_ACTIVE_DAY, p.lastActiveDay)
            .putLong(KEY_HOUR_BUCKET, p.hourBucket)
            .putLong(KEY_STROKES_THIS_HOUR, p.strokesThisHour)
            .putString(KEY_SELECTED_TOOL, p.selectedTool)
            .putLong(KEY_SELECTED_COLOR, p.selectedColor)
            .putLong(KEY_VIEWPORT_X, java.lang.Double.doubleToRawLongBits(p.lastViewportX))
            .putLong(KEY_VIEWPORT_Y, java.lang.Double.doubleToRawLongBits(p.lastViewportY))
            .putLong(KEY_VIEWPORT_ZOOM, java.lang.Double.doubleToRawLongBits(p.lastViewportZoom))
            .putBoolean(KEY_GUIDELINES_ACCEPTED, p.guidelinesAccepted)
            .putString(KEY_STROKES_JSON, strokesJson)
            .putStringSet(KEY_PUBLISHED_IDS, state.publishedStrokeIds)
            .apply()
    }

    private fun persistProfile(p: UserProfile) {
        prefs.edit()
            .putString(KEY_ARTIST_NAME, p.artistName)
            .putString(KEY_SELECTED_TOOL, p.selectedTool)
            .putLong(KEY_SELECTED_COLOR, p.selectedColor)
            .putLong(KEY_VIEWPORT_X, java.lang.Double.doubleToRawLongBits(p.lastViewportX))
            .putLong(KEY_VIEWPORT_Y, java.lang.Double.doubleToRawLongBits(p.lastViewportY))
            .putLong(KEY_VIEWPORT_ZOOM, java.lang.Double.doubleToRawLongBits(p.lastViewportZoom))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "pubwall_device_cookie_store"
        private const val KEY_DEVICE_ID = "device_cookie_id"
        private const val KEY_ARTIST_NAME = "artist_name"
        private const val KEY_TOTAL_STROKES = "total_strokes"
        private const val KEY_ACTIVE_DAYS = "active_days"
        private const val KEY_CURRENT_STREAK = "current_streak"
        private const val KEY_LONGEST_STREAK = "longest_streak"
        private const val KEY_LAST_ACTIVE_DAY = "last_active_day"
        private const val KEY_HOUR_BUCKET = "hour_bucket"
        private const val KEY_STROKES_THIS_HOUR = "strokes_this_hour"
        private const val KEY_SELECTED_TOOL = "selected_tool"
        private const val KEY_SELECTED_COLOR = "selected_color"
        private const val KEY_VIEWPORT_X = "viewport_x"
        private const val KEY_VIEWPORT_Y = "viewport_y"
        private const val KEY_VIEWPORT_ZOOM = "viewport_zoom"
        private const val KEY_GUIDELINES_ACCEPTED = "guidelines_accepted"
        private const val KEY_STROKES_JSON = "local_strokes_json"
        private const val KEY_PUBLISHED_IDS = "published_stroke_ids"
        private const val KEY_NAV_TIP_DISMISSED = "nav_tip_dismissed"
        private const val KEY_SIGNIN_NUDGE_DISMISSED = "signin_nudge_dismissed"
        private const val KEY_SIGNIN_NUDGE_DISMISSED_AT_MS = "signin_nudge_dismissed_at_ms"
        private const val KEY_PERF_LIVE_WALL = "perf_live_wall_stream"
        private const val KEY_PERF_LIVE_ADMIRES = "perf_live_admires_stream"
        private const val KEY_PERF_ANIMATIONS = "perf_animations_enabled"
        private const val KEY_PERF_RICH_GRAIN = "perf_rich_surface_grain"
        private const val KEY_PERF_FROSTED_OVERLAYS = "perf_frosted_overlays"
        private const val KEY_PERF_FRONTIER_SPAWN = "perf_frontier_spawn_every_visit"
        private const val KEY_PERF_FLOATING_NIBS = "perf_floating_nibs"
        private const val KEY_STUDIO_SOUND_ENABLED = "studio_sound_enabled"
        private const val KEY_STUDIO_SOUND_VOLUME = "studio_sound_volume"
        private const val KEY_HAS_SAVED_VIEWPORT = "has_saved_viewport"
        private const val KEY_LOCAL_BOOKMARKS_JSON = "local_bookmarks_json"
        private const val KEY_RECENT_MARKS_JSON = "recent_marks_json_v1"
        private const val KEY_GRID_STYLE = "wall_grid_style"
        private const val KEY_MEDIUM_SETTINGS_JSON = "medium_settings_json_v1"

        private const val DEFAULT_LOCAL_ARTIST_NAME = "Local Artist"
        private const val MAX_STORED_LOCAL_STROKES = 400
        private const val MAX_BOOKMARKS = 30
        private const val MAX_RECENT_MARKS = 5

        fun sanitizeLocalArtistName(raw: String): String {
            val trimmed = raw.trim().replace(Regex("\\s+"), " ")
            return if (trimmed.isEmpty()) DEFAULT_LOCAL_ARTIST_NAME else trimmed.take(40)
        }

        internal fun serializeStrokes(strokes: List<PendingTrialStroke>): String {
            val array = JSONArray()
            for (s in strokes) {
                val obj = JSONObject()
                obj.put("id", s.localId)
                obj.put("tool", s.tool.id)
                obj.put("color", s.colorArgb)
                obj.put("width", s.strokeWidth.toDouble())
                obj.put("opacity", s.opacity.toDouble())
                obj.put("blend", s.blendMode.id)
                obj.put("seed", s.seed)
                s.stencil?.sanitized()?.let { st ->
                    val stObj = JSONObject()
                    stObj.put("shape", st.shape)
                    stObj.put("cx", st.cx)
                    stObj.put("cy", st.cy)
                    stObj.put("size", st.size)
                    stObj.put("rotation", st.rotation)
                    stObj.put("invert", st.invert)
                    obj.put("stencil", stObj)
                }
                val xs = JSONArray()
                val ys = JSONArray()
                val extractedP = StrokeSimplifier.extractPressureList(s.points)
                for (pt in s.points) {
                    xs.put(pt.x.toDouble())
                    ys.put(pt.y.toDouble())
                }
                obj.put("xs", xs)
                obj.put("ys", ys)
                if (extractedP != null) {
                    val ps = JSONArray()
                    for (pv in extractedP) ps.put(pv)
                    obj.put("ps", ps)
                }
                array.put(obj)
            }
            return array.toString()
        }

        internal fun deserializeStrokes(rawJson: String?): List<PendingTrialStroke> {
            if (rawJson.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(rawJson)
                val list = ArrayList<PendingTrialStroke>(array.length())
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                    val tool = DrawingTool.fromId(obj.optString("tool", DrawingTool.GRAPHITE_PENCIL.id))
                    val color = obj.optLong("color", AtelierPalette.defaultColorArgb)
                    val width = obj.optDouble("width", tool.defaultWidth.toDouble()).toFloat()
                    val opacity = obj.optDouble("opacity", tool.defaultOpacity.toDouble()).toFloat()
                    val blendMode = StrokeBlendMode.fromId(obj.optString("blend", StrokeBlendMode.NORMAL.id))
                    val seed = obj.optLong("seed", 0L)
                    val stencilObj = obj.optJSONObject("stencil")
                    val stencil = stencilObj?.let { st ->
                        StencilMask(
                            shape = st.optString("shape", StencilShape.CIRCLE.id),
                            cx = st.optDouble("cx", 0.0),
                            cy = st.optDouble("cy", 0.0),
                            size = st.optDouble("size", 140.0),
                            rotation = st.optDouble("rotation", 0.0),
                            invert = st.optBoolean("invert", false)
                        ).sanitized()
                    }
                    val xs = obj.optJSONArray("xs") ?: continue
                    val ys = obj.optJSONArray("ys") ?: continue
                    val ps = obj.optJSONArray("ps")
                    val count = minOf(xs.length(), ys.length())
                    if (count < 2) continue
                    val points = ArrayList<StrokePoint>(count)
                    for (p in 0 until count) {
                        val pv = if (ps != null && ps.length() == count) ps.optDouble(p, -1.0).toFloat() else -1f
                        points.add(StrokePoint(xs.optDouble(p, 0.0).toFloat(), ys.optDouble(p, 0.0).toFloat(), pv))
                    }
                    list.add(
                        PendingTrialStroke(
                            localId = id,
                            tool = tool,
                            colorArgb = color,
                            strokeWidth = width,
                            opacity = opacity,
                            points = points,
                            seed = seed,
                            blendMode = blendMode,
                            stencil = stencil
                        )
                    )
                }
                list
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    fun loadRecentMarks(spaceKey: String = "public"): List<RecentMarkSpot> {
        val raw = prefs.getString(KEY_RECENT_MARKS_JSON, null) ?: return emptyList()
        return try {
            val root = JSONObject(raw)
            val arr = root.optJSONArray(spaceKey) ?: return emptyList()
            val out = ArrayList<RecentMarkSpot>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val x = obj.optDouble("x", 0.0).toFloat()
                val y = obj.optDouble("y", 0.0).toFloat()
                val zoom = obj.optDouble("zoom", 1.0).toFloat().coerceIn(0.25f, 3.0f)
                val chunkId = obj.optString("chunkId", WallSectorMath.chunkIdFor(x, y))
                val toolId = obj.optString("toolId", DrawingTool.GRAPHITE_PENCIL.id)
                val strokeCount = obj.optInt("strokeCount", 1).coerceAtLeast(1)
                val updatedAtMs = obj.optLong("updatedAtMs", 0L)
                out.add(RecentMarkSpot(id, x, y, zoom, chunkId, toolId, strokeCount, updatedAtMs))
            }
            out.take(MAX_RECENT_MARKS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordRecentMark(
        spaceKey: String = "public",
        x: Float,
        y: Float,
        zoom: Float,
        toolId: String
    ): List<RecentMarkSpot> {
        val now = System.currentTimeMillis()
        val current = loadRecentMarks(spaceKey).toMutableList()
        val existingIdx = current.indexOfFirst {
            kotlin.math.hypot((it.x - x).toDouble(), (it.y - y).toDouble()) <= 480.0
        }
        val clampedZoom = zoom.coerceIn(0.25f, 2.5f)
        val chunkId = WallSectorMath.chunkIdFor(x, y)
        if (existingIdx >= 0) {
            val prev = current.removeAt(existingIdx)
            current.add(
                0,
                prev.copy(
                    x = x,
                    y = y,
                    zoom = clampedZoom,
                    chunkId = chunkId,
                    toolId = toolId,
                    strokeCount = prev.strokeCount + 1,
                    updatedAtMs = now
                )
            )
        } else {
            current.add(
                0,
                RecentMarkSpot(
                    id = "mk_${now}_${(100..999).random()}",
                    x = x,
                    y = y,
                    zoom = clampedZoom,
                    chunkId = chunkId,
                    toolId = toolId,
                    strokeCount = 1,
                    updatedAtMs = now
                )
            )
        }
        val trimmed = current.take(MAX_RECENT_MARKS)
        try {
            val raw = prefs.getString(KEY_RECENT_MARKS_JSON, null)
            val root = if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
            val arr = JSONArray()
            for (spot in trimmed) {
                arr.put(
                    JSONObject().apply {
                        put("id", spot.id)
                        put("x", spot.x.toDouble())
                        put("y", spot.y.toDouble())
                        put("zoom", spot.zoom.toDouble())
                        put("chunkId", spot.chunkId)
                        put("toolId", spot.toolId)
                        put("strokeCount", spot.strokeCount)
                        put("updatedAtMs", spot.updatedAtMs)
                    }
                )
            }
            root.put(spaceKey, arr)
            prefs.edit().putString(KEY_RECENT_MARKS_JSON, root.toString()).apply()
        } catch (_: Exception) {
            // Ignore SharedPreferences write errors
        }
        return trimmed
    }

    fun loadAllMediumSettings(): Map<String, MediumBrushSettings> {
        val raw = prefs.getString(KEY_MEDIUM_SETTINGS_JSON, null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, MediumBrushSettings>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val toolId = keys.next()
                val tool = DrawingTool.entries.firstOrNull { it.id == toolId } ?: continue
                val obj = root.optJSONObject(toolId) ?: continue
                val width = obj.optDouble("width", tool.defaultWidth.toDouble()).toFloat()
                val opacity = obj.optDouble("opacity", tool.defaultOpacity.toDouble()).toFloat()
                val blend = StrokeBlendMode.fromId(obj.optString("blend", StrokeBlendMode.NORMAL.id))
                result[toolId] = MediumBrushSettings(width, opacity, blend).clampedFor(tool)
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun loadMediumSettings(tool: DrawingTool): MediumBrushSettings {
        return loadAllMediumSettings()[tool.id] ?: MediumBrushSettings.defaultFor(tool)
    }

    fun saveMediumSettings(tool: DrawingTool, settings: MediumBrushSettings) {
        val clamped = settings.clampedFor(tool)
        try {
            val raw = prefs.getString(KEY_MEDIUM_SETTINGS_JSON, null)
            val root = if (raw.isNullOrBlank()) JSONObject() else JSONObject(raw)
            if (clamped.isDefaultFor(tool)) {
                root.remove(tool.id)
            } else {
                root.put(
                    tool.id,
                    JSONObject().apply {
                        put("width", clamped.width.toDouble())
                        put("opacity", clamped.opacity.toDouble())
                        put("blend", clamped.blendMode.id)
                    }
                )
            }
            prefs.edit().putString(KEY_MEDIUM_SETTINGS_JSON, root.toString()).apply()
        } catch (_: Exception) {
            // Ignore SharedPreferences write errors
        }
    }

    fun resetMediumSettings(tool: DrawingTool): MediumBrushSettings {
        val defaults = MediumBrushSettings.defaultFor(tool)
        saveMediumSettings(tool, defaults)
        return defaults
    }
}
