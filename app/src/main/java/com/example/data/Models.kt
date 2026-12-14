package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.hypot

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val artistName: String = "Wall Artist",
    val totalStrokes: Long = 0L,
    val activeDays: Long = 0L,
    val currentStreak: Long = 0L,
    val longestStreak: Long = 0L,
    val lastActiveDay: String = "",
    val hourBucket: Long = 0L,
    val strokesThisHour: Long = 0L,
    val extraHourlyQuota: Long = 0L,
    val selectedTool: String = DrawingTool.GRAPHITE_PENCIL.id,
    val selectedColor: Long = AtelierPalette.defaultColorArgb,
    val lastViewportX: Double = 0.0,
    val lastViewportY: Double = 0.0,
    val lastViewportZoom: Double = 1.0,
    val blockedUserIds: List<String> = emptyList(),
    val guidelinesAccepted: Boolean = false,
    val studioLeaseSlots: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val maxStrokesPerHour: Int
        get() = MAX_STROKES_PER_HOUR + extraHourlyQuota.toInt().coerceIn(0, MAX_EXTRA_HOURLY_QUOTA)

    fun effectiveStrokesInBucket(currentBucket: Long): Int {
        return if (hourBucket == currentBucket) strokesThisHour.toInt().coerceIn(0, maxStrokesPerHour) else 0
    }

    fun remainingStrokesInBucket(currentBucket: Long): Int {
        return (maxStrokesPerHour - effectiveStrokesInBucket(currentBucket)).coerceAtLeast(0)
    }

    fun unlockedTools(): List<DrawingTool> {
        return DrawingTool.entries.filter { it.isUnlocked(totalStrokes, activeDays) }
    }

    fun unlockedAtelierTools(): List<DrawingTool> {
        return DrawingTool.atelierTools.filter { it.isUnlocked(totalStrokes, activeDays) }
    }

    val isDraftingKitUnlocked: Boolean
        get() = DrawingTool.isDraftingKitUnlocked(totalStrokes)

    val isStreetKitUnlocked: Boolean
        get() = DrawingTool.isStreetKitUnlocked(totalStrokes)
}

const val MAX_EXTRA_HOURLY_QUOTA = 500
const val MAX_STUDIO_LEASE_SLOTS = 20

enum class StudioSurfaceTone(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val backgroundArgb: Long,
    val gridArgb: Long,
    val dotArgb: Long,
    val isDark: Boolean
) {
    LIMESTONE(
        id = "limestone",
        displayName = "Sunlit Limestone",
        subtitle = "Warm travertine wall like the public gallery",
        backgroundArgb = 0xFFF3EFE6L,
        gridArgb = 0x1F5E4E3CL,
        dotArgb = 0x2E5E4E3CL,
        isDark = false
    ),
    PAPER(
        id = "paper",
        displayName = "Cotton Sketch Paper",
        subtitle = "Bright cream archival rag for crisp studies",
        backgroundArgb = 0xFFFAF7F0L,
        gridArgb = 0x18665A4CL,
        dotArgb = 0x24665A4CL,
        isDark = false
    ),
    SLATE(
        id = "slate",
        displayName = "Charcoal Slate",
        subtitle = "Deep obsidian stone where bright chalk glows",
        backgroundArgb = 0xFF1F2226L,
        gridArgb = 0x22EAE2D2L,
        dotArgb = 0x2EEAE2D2L,
        isDark = true
    ),
    BLUEPRINT(
        id = "blueprint",
        displayName = "Atelier Blueprint",
        subtitle = "Prussian drafting blue for architectural sketches",
        backgroundArgb = 0xFF1B324BL,
        gridArgb = 0x2AD6E8FCL,
        dotArgb = 0x38D6E8FCL,
        isDark = true
    );

    companion object {
        fun fromId(raw: String?): StudioSurfaceTone {
            val clean = raw?.trim()?.lowercase(Locale.US)
            return entries.firstOrNull { it.id == clean } ?: LIMESTONE
        }
    }
}

enum class StudioRole(val id: String, val label: String) {
    OWNER("owner", "Owner"),
    COLLABORATOR("collaborator", "Collaborator"),
    VISITOR("visitor", "Visitor");

    val canDrawRole: Boolean get() = this == OWNER || this == COLLABORATOR

    companion object {
        fun fromId(raw: String?): StudioRole {
            val clean = raw?.trim()?.lowercase(Locale.US)
            return entries.firstOrNull { it.id == clean } ?: VISITOR
        }
    }
}

enum class StudioLeaseStatus(val id: String, val label: String) {
    ACTIVE("active", "Active Lease"),
    GRACE("grace", "90-Day Read-Only Grace");

    companion object {
        fun fromId(raw: String?): StudioLeaseStatus {
            val clean = raw?.trim()?.lowercase(Locale.US)
            return entries.firstOrNull { it.id == clean } ?: ACTIVE
        }
    }
}

@Keep
@IgnoreExtraProperties
data class PrivateStudio(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "Wall Artist",
    val name: String = "My Studio",
    val surfaceTone: String = StudioSurfaceTone.LIMESTONE.id,
    val leaseStatus: String = StudioLeaseStatus.ACTIVE.id,
    val graceEndsAt: Timestamp? = null,
    val memberIds: List<String> = emptyList(),
    val memberRoles: Map<String, String> = emptyMap(),
    val memberNames: Map<String, String> = emptyMap(),
    val inviteEnabled: Boolean = false,
    val inviteCode: String = "",
    val inviteDefaultRole: String = StudioRole.COLLABORATOR.id,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val tone: StudioSurfaceTone get() = StudioSurfaceTone.fromId(surfaceTone)
    val lease: StudioLeaseStatus get() = StudioLeaseStatus.fromId(leaseStatus)
    val defaultInviteRole: StudioRole
        get() = when (StudioRole.fromId(inviteDefaultRole)) {
            StudioRole.VISITOR -> StudioRole.VISITOR
            else -> StudioRole.COLLABORATOR
        }
    val isGracePeriod: Boolean get() = lease == StudioLeaseStatus.GRACE

    fun roleFor(userId: String): StudioRole {
        if (userId.isNotBlank() && userId == ownerId) return StudioRole.OWNER
        return StudioRole.fromId(memberRoles[userId])
    }

    fun isOwner(userId: String): Boolean = userId.isNotBlank() && userId == ownerId

    fun canDraw(userId: String): Boolean {
        if (lease != StudioLeaseStatus.ACTIVE) return false
        return roleFor(userId).canDrawRole
    }

    fun graceDaysRemaining(nowMillis: Long = System.currentTimeMillis()): Int? {
        if (!isGracePeriod) return null
        val endMs = graceEndsAt?.toDate()?.time ?: return 90
        val diff = endMs - nowMillis
        return ((diff + 86_399_999L) / 86_400_000L).toInt().coerceIn(0, 90)
    }
}

@Keep
@IgnoreExtraProperties
data class StudioInviteInfo(
    @DocumentId val id: String = "",
    val studioId: String = "",
    val studioName: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val defaultRole: String = StudioRole.COLLABORATOR.id,
    val active: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed class ActiveWallSpace {
    data object PublicWall : ActiveWallSpace()
    data class PrivateStudioSpace(val studioId: String) : ActiveWallSpace()
}

enum class StaffRole(val id: String, val label: String) {
    NONE("none", "Artist"),
    MODERATOR("moderator", "Moderator"),
    ADMIN("admin", "Admin");

    val canModerate: Boolean get() = this == MODERATOR || this == ADMIN
    val isAdmin: Boolean get() = this == ADMIN

    companion object {
        fun fromId(raw: String?): StaffRole = when (raw?.trim()?.lowercase(Locale.US)) {
            "admin" -> ADMIN
            "moderator" -> MODERATOR
            else -> NONE
        }
    }
}

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = StaffRole.MODERATOR.id,
    val artistName: String = "Staff",
    val grantedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val staffRole: StaffRole get() = StaffRole.fromId(role)
}

@Keep
@IgnoreExtraProperties
data class WallReportItem(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val reportedUserId: String = "",
    val reportedAuthorName: String = "Wall Artist",
    val strokeId: String = "",
    val chunkId: String = "c_0_0",
    val reason: String = ReportReason.OTHER.id,
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val reportReason: ReportReason
        get() = ReportReason.entries.firstOrNull { it.id == reason } ?: ReportReason.OTHER
}

@Keep
@IgnoreExtraProperties
data class ArtistAlertStatus(
    @DocumentId val id: String = "",
    val notifiedUserIds: List<String> = emptyList(),
    val lastCheckedAt: String = "",
    val lastNotifiedArtistName: String = "",
    val alertRecipient: String = "projects@steltzdesign.com"
)

@Keep
@IgnoreExtraProperties
data class StencilMask(
    val shape: String = StencilShape.CIRCLE.id,
    val cx: Double = 0.0,
    val cy: Double = 0.0,
    val size: Double = 140.0,
    val rotation: Double = 0.0,
    val invert: Boolean = false
) {
    val stencilShape: StencilShape get() = StencilShape.fromId(shape)

    fun sanitized(): StencilMask = copy(
        shape = stencilShape.id,
        cx = cx.coerceIn(-999_000.0, 999_000.0),
        cy = cy.coerceIn(-999_000.0, 999_000.0),
        size = size.coerceIn(24.0, 620.0),
        rotation = ((rotation % 360.0) + 540.0) % 360.0 - 180.0
    )

    fun toFirestoreMap(): Map<String, Any> {
        val clean = sanitized()
        return mapOf(
            "shape" to clean.shape,
            "cx" to clean.cx,
            "cy" to clean.cy,
            "size" to clean.size,
            "rotation" to clean.rotation,
            "invert" to clean.invert
        )
    }
}

@Keep
@IgnoreExtraProperties
data class WallStroke(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "Artist",
    val visibility: String = "public",
    val toolId: String = DrawingTool.GRAPHITE_PENCIL.id,
    val colorArgb: Long = AtelierPalette.defaultColorArgb,
    val strokeWidth: Double = 4.0,
    val opacity: Double = 0.8,
    val blendMode: String = StrokeBlendMode.NORMAL.id,
    val stencil: StencilMask? = null,
    val seed: Long = 0L,
    val chunkId: String = "c_0_0",
    val pointsX: List<Double> = emptyList(),
    val pointsY: List<Double> = emptyList(),
    val pointsP: List<Double> = emptyList(),
    val minX: Double = 0.0,
    val minY: Double = 0.0,
    val maxX: Double = 0.0,
    val maxY: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val tool: DrawingTool get() = DrawingTool.fromId(toolId)
    val strokeBlendMode: StrokeBlendMode get() = StrokeBlendMode.fromId(blendMode)
}

object WallStrokeMerger {
    const val MAX_CACHED_SECTORS = 48

    /**
     * Merges the global live horizon, on-demand sector cache, and focused center-sector live stream
     * into a deduplicated, chronologically ordered stroke list while excluding deleted stroke IDs.
     */
    fun merge(
        globalStrokes: List<WallStroke>,
        sectorCache: Map<String, List<WallStroke>>,
        focusedSectorStrokes: List<WallStroke> = emptyList(),
        deletedIds: Set<String> = emptySet()
    ): List<WallStroke> {
        if (sectorCache.isEmpty() && focusedSectorStrokes.isEmpty() && deletedIds.isEmpty()) {
            return globalStrokes
        }
        val byId = LinkedHashMap<String, WallStroke>(globalStrokes.size + focusedSectorStrokes.size + 64)
        for (list in sectorCache.values) {
            for (s in list) {
                if (s.id.isNotBlank() && s.id !in deletedIds) {
                    byId[s.id] = s
                }
            }
        }
        for (s in globalStrokes) {
            if (s.id.isNotBlank() && s.id !in deletedIds) {
                byId[s.id] = s
            }
        }
        for (s in focusedSectorStrokes) {
            if (s.id.isNotBlank() && s.id !in deletedIds) {
                byId[s.id] = s
            }
        }
        return byId.values.sortedBy { it.createdAt ?: Timestamp(0, 0) }
    }

    /**
     * Returns true only if the stroke was authored recently (or is a brand-new pending server write),
     * preventing historic sector loads during panning from firing false "Fresh Ink" alerts.
     */
    fun isFreshLiveStroke(
        stroke: WallStroke,
        nowMillis: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = 90_000L
    ): Boolean {
        val ts = stroke.createdAt ?: return true
        val strokeMillis = ts.seconds * 1000L + ts.nanoseconds / 1_000_000L
        return (nowMillis - strokeMillis) <= maxAgeMillis
    }

    fun putLru(
        current: Map<String, List<WallStroke>>,
        updates: Map<String, List<WallStroke>>,
        maxEntries: Int = MAX_CACHED_SECTORS
    ): Map<String, List<WallStroke>> {
        if (updates.isEmpty()) return current
        val next = LinkedHashMap<String, List<WallStroke>>(current.size + updates.size)
        for ((k, v) in current) {
            if (k !in updates) next[k] = v
        }
        for ((k, v) in updates) {
            next[k] = v
        }
        while (next.size > maxEntries) {
            val oldestKey = next.entries.firstOrNull()?.key ?: break
            next.remove(oldestKey)
        }
        return next
    }
}

const val MAX_TRIAL_STROKES = 15

data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float = -1f
)

data class RecentMarkSpot(
    val id: String,
    val x: Float,
    val y: Float,
    val zoom: Float,
    val chunkId: String,
    val toolId: String,
    val strokeCount: Int,
    val updatedAtMs: Long
)

data class PendingTrialStroke(
    val localId: String,
    val tool: DrawingTool,
    val colorArgb: Long,
    val strokeWidth: Float,
    val opacity: Float,
    val points: List<StrokePoint>,
    val seed: Long,
    val blendMode: StrokeBlendMode = StrokeBlendMode.NORMAL,
    val stencil: StencilMask? = null
) {
    fun toLocalWallStroke(): WallStroke {
        val xs = points.map { it.x.toDouble() }
        val ys = points.map { it.y.toDouble() }
        val ps = StrokeSimplifier.extractPressureList(points).orEmpty()
        val minX = xs.minOrNull() ?: 0.0
        val maxX = xs.maxOrNull() ?: 0.0
        val minY = ys.minOrNull() ?: 0.0
        val maxY = ys.maxOrNull() ?: 0.0
        val first = points.firstOrNull() ?: StrokePoint(0f, 0f)
        return WallStroke(
            id = localId,
            userId = "local_guest",
            authorName = "Guest Sketch",
            visibility = "public",
            toolId = tool.id,
            colorArgb = colorArgb,
            strokeWidth = strokeWidth.toDouble(),
            opacity = opacity.toDouble(),
            blendMode = blendMode.id,
            stencil = stencil?.sanitized(),
            seed = seed,
            chunkId = WallSectorMath.chunkIdFor(first.x, first.y),
            pointsX = xs,
            pointsY = ys,
            pointsP = ps,
            minX = minX,
            minY = minY,
            maxX = maxX,
            maxY = maxY
        )
    }
}

data class SectorSummary(
    val chunkId: String,
    val cx: Int,
    val cy: Int,
    val strokeCount: Int,
    val artistCount: Int
)

/**
 * Local per-device performance and data controls so users on slow connections or older hardware
 * can disable individual real-time listeners, animations, or procedural canvas grain.
 */
data class PerformanceSettings(
    val liveWallStream: Boolean = true,
    val liveAdmiresStream: Boolean = true,
    val animationsEnabled: Boolean = true,
    val floatingNibsEnabled: Boolean = true,
    val richSurfaceGrain: Boolean = true,
    val frostedOverlays: Boolean = true,
    val frontierSpawnEveryVisit: Boolean = false,
    val studioSoundEnabled: Boolean = false,
    val studioSoundVolume: Float = 0.65f
) {
    val isSlowConnectionMode: Boolean
        get() = !liveWallStream && !liveAdmiresStream && !animationsEnabled && !richSurfaceGrain

    companion object {
        val Full = PerformanceSettings(
            liveWallStream = true,
            liveAdmiresStream = true,
            animationsEnabled = true,
            richSurfaceGrain = true,
            frostedOverlays = true
        )
        val SlowConnection = PerformanceSettings(
            liveWallStream = false,
            liveAdmiresStream = false,
            animationsEnabled = false,
            richSurfaceGrain = false,
            frostedOverlays = false
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SavedCorner(
    @DocumentId val id: String = "",
    val label: String = "",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val zoom: Double = 1.0,
    val chunkId: String = "c_0_0",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WallAdmire(
    @DocumentId val id: String = "",
    val userId: String = "",
    val strokeId: String = "",
    val strokeAuthorId: String = "",
    val visibility: String = "public",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class ReportReason(val id: String, val label: String) {
    HATE_OR_HARASSMENT("hate_or_harassment", "Hate speech or harassment"),
    EXPLICIT_CONTENT("explicit_content", "Explicit or adult imagery"),
    SPAM_OR_VANDALISM("spam_or_vandalism", "Spam or vandalism"),
    OTHER("other", "Other guideline violation")
}

data class ArtistWallEntry(
    val userId: String,
    val authorName: String,
    val latestStrokeId: String,
    val latestChunkId: String,
    val strokeCount: Int,
    val isInCurrentSector: Boolean,
    val previewStrokes: List<WallStroke> = emptyList(),
    val focusCenterX: Float = 0f,
    val focusCenterY: Float = 0f
)

object ArtistNameFormatter {
    private val GENERIC_DEFAULTS = setOf("wall artist", "local artist", "artist", "guest sketch")

    /**
     * Formats an artist's public display name as "First L." (first name + last initial)
     * to protect full-name privacy while keeping drawings attributable.
     */
    fun toFirstNameLastInitial(rawName: String?, fallback: String = "Wall Artist"): String {
        val rawTrimmed = rawName.orEmpty().trim()
        if (rawTrimmed.isEmpty()) return fallback
        val normalized = if ("@" in rawTrimmed && !rawTrimmed.contains(" ")) {
            rawTrimmed.substringBefore("@").replace(Regex("[._-]+"), " ")
        } else {
            rawTrimmed
        }.trim().replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) return fallback
        if (normalized.lowercase(Locale.US) in GENERIC_DEFAULTS) return normalized.take(40)
        val parts = normalized.split(" ").filter { it.isNotBlank() }
        if (parts.size <= 1) return parts.first().take(40)
        val firstName = parts.first().take(36)
        val lastToken = parts.last().trimEnd('.')
        val lastInitial = lastToken.firstOrNull()?.uppercaseChar() ?: return firstName
        return "$firstName $lastInitial.".take(40)
    }
}

/**
 * Spatial sector hash grid partitioning wall strokes by 1200-unit sectors so rendering and
 * hit-testing stay O(visible sectors) as the infinite wall fills up to thousands of strokes.
 */
class SpatialStrokeIndex private constructor(
    private val strokes: List<WallStroke>,
    private val buckets: Map<Long, List<Int>>,
    private val bucketSigs: Map<Long, Long>,
    private val oversizedIndices: List<Int>,
    private val oversizedSig: Long
) {
    val totalStrokeCount: Int get() = strokes.size
    val activeSectorCount: Int get() = buckets.size

    fun sectorSignature(cx: Int, cy: Int): Long {
        if (strokes.size <= SMALL_WALL_THRESHOLD) {
            val lastIdHash = strokes.lastOrNull()?.id?.hashCode()?.toLong() ?: 0L
            return (strokes.size.toLong() shl 32) xor lastIdHash
        }
        val key = packSectorKey(cx, cy)
        val bSig = bucketSigs[key] ?: 0L
        val bCount = buckets[key]?.size?.toLong() ?: 0L
        return (bSig * 31L) xor (bCount shl 17) xor (oversizedSig * 17L) xor oversizedIndices.size.toLong()
    }

    fun querySector(cx: Int, cy: Int): List<WallStroke> {
        if (strokes.isEmpty()) return emptyList()
        if (strokes.size <= SMALL_WALL_THRESHOLD) return strokes
        val bucket = buckets[packSectorKey(cx, cy)]
        if (bucket == null && oversizedIndices.isEmpty()) return emptyList()
        if (bucket == null) return oversizedIndices.map { strokes[it] }
        if (oversizedIndices.isEmpty()) return bucket.map { strokes[it] }

        // Merge two sorted index lists in O(n)
        val out = ArrayList<WallStroke>(bucket.size + oversizedIndices.size)
        var bi = 0
        var oi = 0
        while (bi < bucket.size && oi < oversizedIndices.size) {
            val a = bucket[bi]
            val b = oversizedIndices[oi]
            when {
                a < b -> {
                    out.add(strokes[a])
                    bi++
                }
                b < a -> {
                    out.add(strokes[b])
                    oi++
                }
                else -> {
                    out.add(strokes[a])
                    bi++
                    oi++
                }
            }
        }
        while (bi < bucket.size) out.add(strokes[bucket[bi++]])
        while (oi < oversizedIndices.size) out.add(strokes[oversizedIndices[oi++]])
        return out
    }

    fun queryVisible(
        worldLeft: Float,
        worldTop: Float,
        worldRight: Float,
        worldBottom: Float
    ): List<WallStroke> {
        if (strokes.isEmpty()) return emptyList()
        if (strokes.size <= SMALL_WALL_THRESHOLD) return strokes

        val minCx = WallSectorMath.sectorCoord(worldLeft)
        val maxCx = WallSectorMath.sectorCoord(worldRight)
        val minCy = WallSectorMath.sectorCoord(worldTop)
        val maxCy = WallSectorMath.sectorCoord(worldBottom)

        // If zoomed extremely far out across dozens of sectors, iterating strokes directly is faster
        val spanCount = (maxCx.toLong() - minCx.toLong() + 1L) * (maxCy.toLong() - minCy.toLong() + 1L)
        if (spanCount > MAX_QUERY_SECTORS || spanCount <= 0L) {
            return strokes
        }

        val collected = ArrayList<Int>(128)
        val seen = HashSet<Int>(128)
        for (idx in oversizedIndices) {
            if (seen.add(idx)) collected.add(idx)
        }
        for (cx in minCx..maxCx) {
            for (cy in minCy..maxCy) {
                val bucket = buckets[packSectorKey(cx, cy)] ?: continue
                for (idx in bucket) {
                    if (seen.add(idx)) collected.add(idx)
                }
            }
        }
        if (collected.isEmpty()) return emptyList()
        collected.sort()
        val result = ArrayList<WallStroke>(collected.size)
        for (idx in collected) {
            result.add(strokes[idx])
        }
        return result
    }

    fun queryPoint(worldX: Float, worldY: Float, padWorld: Float): List<WallStroke> {
        return queryVisible(
            worldLeft = worldX - padWorld,
            worldTop = worldY - padWorld,
            worldRight = worldX + padWorld,
            worldBottom = worldY + padWorld
        )
    }

    companion object {
        private const val SMALL_WALL_THRESHOLD = 48
        private const val MAX_STROKE_SECTOR_SPAN = 16
        private const val MAX_QUERY_SECTORS = 96L

        private fun packSectorKey(cx: Int, cy: Int): Long {
            return (cx.toLong() shl 32) or (cy.toLong() and 0xFFFFFFFFL)
        }

        private fun strokeSigHash(stroke: WallStroke, idx: Int): Long {
            return (stroke.id.hashCode().toLong() * 31L) xor (idx.toLong() * 2654435761L)
        }

        fun updateFrom(previous: SpatialStrokeIndex?, strokes: List<WallStroke>): SpatialStrokeIndex {
            if (previous == null) return build(strokes)
            val prevStrokes = previous.strokes
            if (prevStrokes === strokes) return previous
            val prevSize = prevStrokes.size
            if (
                prevSize > SMALL_WALL_THRESHOLD &&
                strokes.size > prevSize &&
                strokes.firstOrNull()?.id == prevStrokes.firstOrNull()?.id &&
                strokes[prevSize - 1].id == prevStrokes[prevSize - 1].id
            ) {
                // O(k) incremental append: copy outer map shallowly and clone only touched buckets
                val map = HashMap<Long, List<Int>>(previous.buckets)
                val sigs = HashMap<Long, Long>(previous.bucketSigs)
                var oversized: MutableList<Int>? = null
                var nextOversizedSig = previous.oversizedSig

                for (idx in prevSize until strokes.size) {
                    val s = strokes[idx]
                    val h = strokeSigHash(s, idx)
                    val pad = (s.strokeWidth.toFloat() * 2f) + 24f
                    val minCx = WallSectorMath.sectorCoord(s.minX.toFloat() - pad)
                    val maxCx = WallSectorMath.sectorCoord(s.maxX.toFloat() + pad)
                    val minCy = WallSectorMath.sectorCoord(s.minY.toFloat() - pad)
                    val maxCy = WallSectorMath.sectorCoord(s.maxY.toFloat() + pad)
                    val spanX = maxCx - minCx + 1
                    val spanY = maxCy - minCy + 1
                    if (spanX <= 0 || spanY <= 0 || spanX > MAX_STROKE_SECTOR_SPAN || spanY > MAX_STROKE_SECTOR_SPAN) {
                        val ov = oversized ?: ArrayList(previous.oversizedIndices).also { oversized = it }
                        ov.add(idx)
                        nextOversizedSig = nextOversizedSig * 31L + h
                        continue
                    }
                    for (cx in minCx..maxCx) {
                        for (cy in minCy..maxCy) {
                            val key = packSectorKey(cx, cy)
                            val existing = map[key]
                            val updated = if (existing == null) {
                                ArrayList<Int>(8).apply { add(idx) }
                            } else {
                                ArrayList<Int>(existing.size + 1).apply {
                                    addAll(existing)
                                    add(idx)
                                }
                            }
                            map[key] = updated
                            sigs[key] = (sigs[key] ?: 0L) * 31L + h
                        }
                    }
                }
                return SpatialStrokeIndex(
                    strokes = strokes,
                    buckets = map,
                    bucketSigs = sigs,
                    oversizedIndices = oversized ?: previous.oversizedIndices,
                    oversizedSig = nextOversizedSig
                )
            }
            return build(strokes)
        }

        fun build(strokes: List<WallStroke>): SpatialStrokeIndex {
            if (strokes.size <= SMALL_WALL_THRESHOLD) {
                return SpatialStrokeIndex(strokes, emptyMap(), emptyMap(), emptyList(), 0L)
            }
            val map = HashMap<Long, MutableList<Int>>(64)
            val sigs = HashMap<Long, Long>(64)
            val oversized = ArrayList<Int>()
            var oversizedSig = 0L
            for (idx in strokes.indices) {
                val s = strokes[idx]
                val h = strokeSigHash(s, idx)
                val pad = (s.strokeWidth.toFloat() * 2f) + 24f
                val minCx = WallSectorMath.sectorCoord(s.minX.toFloat() - pad)
                val maxCx = WallSectorMath.sectorCoord(s.maxX.toFloat() + pad)
                val minCy = WallSectorMath.sectorCoord(s.minY.toFloat() - pad)
                val maxCy = WallSectorMath.sectorCoord(s.maxY.toFloat() + pad)
                val spanX = maxCx - minCx + 1
                val spanY = maxCy - minCy + 1
                if (spanX <= 0 || spanY <= 0 || spanX > MAX_STROKE_SECTOR_SPAN || spanY > MAX_STROKE_SECTOR_SPAN) {
                    oversized.add(idx)
                    oversizedSig = oversizedSig * 31L + h
                    continue
                }
                for (cx in minCx..maxCx) {
                    for (cy in minCy..maxCy) {
                        val key = packSectorKey(cx, cy)
                        val list = map[key] ?: ArrayList<Int>(16).also { map[key] = it }
                        list.add(idx)
                        sigs[key] = (sigs[key] ?: 0L) * 31L + h
                    }
                }
            }
            return SpatialStrokeIndex(strokes, map, sigs, oversized, oversizedSig)
        }
    }
}

object StrokeHitTester {
    /**
     * Finds the topmost stroke whose polyline passes within [toleranceWorld] of [worldPoint].
     * Uses [spatialIndex] when available to check only strokes in overlapping sectors.
     */
    fun findNearestStroke(
        strokes: List<WallStroke>,
        worldPoint: StrokePoint,
        toleranceWorld: Float,
        spatialIndex: SpatialStrokeIndex? = null
    ): WallStroke? {
        val candidates = spatialIndex?.queryPoint(
            worldX = worldPoint.x,
            worldY = worldPoint.y,
            padWorld = toleranceWorld + 32f
        ) ?: strokes
        var bestStroke: WallStroke? = null
        var bestDistSq = Float.POSITIVE_INFINITY

        for (idx in candidates.lastIndex downTo 0) {
            val s = candidates[idx]
            val count = minOf(s.pointsX.size, s.pointsY.size)
            if (count == 0) continue
            val pad = toleranceWorld + (s.strokeWidth.toFloat() * 0.55f)
            if (worldPoint.x < s.minX - pad || worldPoint.x > s.maxX + pad ||
                worldPoint.y < s.minY - pad || worldPoint.y > s.maxY + pad
            ) {
                continue
            }

            val maxDistSq = pad * pad
            var strokeMinDistSq = Float.POSITIVE_INFINITY
            if (count == 1) {
                val dx = worldPoint.x - s.pointsX[0].toFloat()
                val dy = worldPoint.y - s.pointsY[0].toFloat()
                strokeMinDistSq = dx * dx + dy * dy
            } else {
                for (i in 0 until count - 1) {
                    val dSq = distToSegmentSq(
                        px = worldPoint.x,
                        py = worldPoint.y,
                        ax = s.pointsX[i].toFloat(),
                        ay = s.pointsY[i].toFloat(),
                        bx = s.pointsX[i + 1].toFloat(),
                        by = s.pointsY[i + 1].toFloat()
                    )
                    if (dSq < strokeMinDistSq) {
                        strokeMinDistSq = dSq
                    }
                }
            }

            if (strokeMinDistSq <= maxDistSq && strokeMinDistSq < bestDistSq) {
                bestDistSq = strokeMinDistSq
                bestStroke = s
            }
        }
        return bestStroke
    }

    /**
     * Finds all strokes whose polyline geometry intersects the axis-aligned world rectangle.
     */
    fun findStrokesInRect(
        strokes: List<WallStroke>,
        minX: Float,
        minY: Float,
        maxX: Float,
        maxY: Float,
        spatialIndex: SpatialStrokeIndex? = null
    ): List<WallStroke> {
        val rMinX = minOf(minX, maxX)
        val rMaxX = maxOf(minX, maxX)
        val rMinY = minOf(minY, maxY)
        val rMaxY = maxOf(minY, maxY)
        val candidates = spatialIndex?.queryVisible(
            worldLeft = rMinX - 32f,
            worldTop = rMinY - 32f,
            worldRight = rMaxX + 32f,
            worldBottom = rMaxY + 32f
        ) ?: strokes

        val hits = ArrayList<WallStroke>()
        for (s in candidates) {
            val count = minOf(s.pointsX.size, s.pointsY.size)
            if (count == 0) continue
            val pad = (s.strokeWidth.toFloat() * 0.5f).coerceAtLeast(1f)
            if (s.maxX < rMinX - pad || s.minX > rMaxX + pad ||
                s.maxY < rMinY - pad || s.minY > rMaxY + pad
            ) {
                continue
            }
            val exMinX = rMinX - pad
            val exMaxX = rMaxX + pad
            val exMinY = rMinY - pad
            val exMaxY = rMaxY + pad
            val matched = if (count == 1) {
                val px = s.pointsX[0].toFloat()
                val py = s.pointsY[0].toFloat()
                px in exMinX..exMaxX && py in exMinY..exMaxY
            } else {
                var any = false
                for (i in 0 until count - 1) {
                    if (segmentIntersectsRect(
                            ax = s.pointsX[i].toFloat(),
                            ay = s.pointsY[i].toFloat(),
                            bx = s.pointsX[i + 1].toFloat(),
                            by = s.pointsY[i + 1].toFloat(),
                            rMinX = exMinX,
                            rMinY = exMinY,
                            rMaxX = exMaxX,
                            rMaxY = exMaxY
                        )
                    ) {
                        any = true
                        break
                    }
                }
                any
            }
            if (matched) hits.add(s)
        }
        return hits
    }

    private fun segmentIntersectsRect(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        rMinX: Float,
        rMinY: Float,
        rMaxX: Float,
        rMaxY: Float
    ): Boolean {
        var t0 = 0f
        var t1 = 1f
        val dx = bx - ax
        val dy = by - ay
        val pArr = floatArrayOf(-dx, dx, -dy, dy)
        val qArr = floatArrayOf(ax - rMinX, rMaxX - ax, ay - rMinY, rMaxY - ay)
        for (i in 0..3) {
            val p = pArr[i]
            val q = qArr[i]
            if (kotlin.math.abs(p) < 1e-6f) {
                if (q < 0f) return false
            } else {
                val r = q / p
                if (p < 0f) {
                    if (r > t1) return false
                    if (r > t0) t0 = r
                } else {
                    if (r < t0) return false
                    if (r < t1) t1 = r
                }
            }
        }
        return t0 <= t1
    }

    private fun distToSegmentSq(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val abx = bx - ax
        val aby = by - ay
        val lenSq = abx * abx + aby * aby
        if (lenSq < 0.0001f) {
            val dx = px - ax
            val dy = py - ay
            return dx * dx + dy * dy
        }
        val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
        val cx = ax + t * abx
        val cy = ay + t * aby
        val dx = px - cx
        val dy = py - cy
        return dx * dx + dy * dy
    }

    /**
     * Finds the contiguous cluster of strokes by the same artist connected to [seedStroke]
     * (touching, intersecting, or within [maxGapWorld] world units of each other).
     */
    fun findContiguousStrokeIds(
        seedStroke: WallStroke,
        strokes: List<WallStroke>,
        maxGapWorld: Float = 34f,
        maxClusterSize: Int = 60
    ): Set<String> {
        if (seedStroke.id.isBlank()) return emptySet()
        val sameArtist = strokes.filter { it.userId == seedStroke.userId && it.id.isNotBlank() }
        if (sameArtist.size <= 1) return setOf(seedStroke.id)

        val visited = LinkedHashSet<String>(minOf(sameArtist.size, maxClusterSize))
        val queue = ArrayDeque<WallStroke>()
        visited.add(seedStroke.id)
        queue.addLast(seedStroke)

        while (queue.isNotEmpty() && visited.size < maxClusterSize) {
            val current = queue.removeFirst()
            for (candidate in sameArtist) {
                if (candidate.id in visited) continue
                val pad = maxGapWorld + ((current.strokeWidth + candidate.strokeWidth) * 0.5).toFloat()
                if (current.maxX + pad < candidate.minX || candidate.maxX + pad < current.minX ||
                    current.maxY + pad < candidate.minY || candidate.maxY + pad < current.minY
                ) {
                    continue
                }
                if (areStrokesNear(current, candidate, pad)) {
                    visited.add(candidate.id)
                    queue.addLast(candidate)
                    if (visited.size >= maxClusterSize) break
                }
            }
        }
        return visited
    }

    private fun areStrokesNear(a: WallStroke, b: WallStroke, maxDist: Float): Boolean {
        val countA = minOf(a.pointsX.size, a.pointsY.size)
        val countB = minOf(b.pointsX.size, b.pointsY.size)
        if (countA == 0 || countB == 0) return false
        val maxDistSq = maxDist * maxDist

        if (countA == 1 && countB == 1) {
            val dx = a.pointsX[0].toFloat() - b.pointsX[0].toFloat()
            val dy = a.pointsY[0].toFloat() - b.pointsY[0].toFloat()
            return dx * dx + dy * dy <= maxDistSq
        }
        if (countA == 1) {
            val px = a.pointsX[0].toFloat()
            val py = a.pointsY[0].toFloat()
            for (j in 0 until countB - 1) {
                if (distToSegmentSq(
                        px, py,
                        b.pointsX[j].toFloat(), b.pointsY[j].toFloat(),
                        b.pointsX[j + 1].toFloat(), b.pointsY[j + 1].toFloat()
                    ) <= maxDistSq
                ) return true
            }
            return false
        }
        if (countB == 1) {
            val px = b.pointsX[0].toFloat()
            val py = b.pointsY[0].toFloat()
            for (i in 0 until countA - 1) {
                if (distToSegmentSq(
                        px, py,
                        a.pointsX[i].toFloat(), a.pointsY[i].toFloat(),
                        a.pointsX[i + 1].toFloat(), a.pointsY[i + 1].toFloat()
                    ) <= maxDistSq
                ) return true
            }
            return false
        }

        // Subsample very dense polylines modestly while always keeping endpoints
        val stepA = maxOf(1, (countA - 1) / 36)
        val stepB = maxOf(1, (countB - 1) / 36)
        var i = 0
        while (i < countA - 1) {
            val nextI = minOf(countA - 1, i + stepA)
            val ax1 = a.pointsX[i].toFloat()
            val ay1 = a.pointsY[i].toFloat()
            val ax2 = a.pointsX[nextI].toFloat()
            val ay2 = a.pointsY[nextI].toFloat()
            val segAMinX = minOf(ax1, ax2) - maxDist
            val segAMaxX = maxOf(ax1, ax2) + maxDist
            val segAMinY = minOf(ay1, ay2) - maxDist
            val segAMaxY = maxOf(ay1, ay2) + maxDist

            if (segAMaxX >= b.minX && segAMinX <= b.maxX && segAMaxY >= b.minY && segAMinY <= b.maxY) {
                var j = 0
                while (j < countB - 1) {
                    val nextJ = minOf(countB - 1, j + stepB)
                    val bx1 = b.pointsX[j].toFloat()
                    val by1 = b.pointsY[j].toFloat()
                    val bx2 = b.pointsX[nextJ].toFloat()
                    val by2 = b.pointsY[nextJ].toFloat()
                    if (maxOf(bx1, bx2) >= segAMinX && minOf(bx1, bx2) <= segAMaxX &&
                        maxOf(by1, by2) >= segAMinY && minOf(by1, by2) <= segAMaxY
                    ) {
                        if (segmentsDistanceSq(ax1, ay1, ax2, ay2, bx1, by1, bx2, by2) <= maxDistSq) {
                            return true
                        }
                    }
                    j = nextJ
                }
            }
            i = nextI
        }
        return false
    }

    private fun segmentsDistanceSq(
        ax1: Float, ay1: Float, ax2: Float, ay2: Float,
        bx1: Float, by1: Float, bx2: Float, by2: Float
    ): Float {
        if (segmentsIntersect(ax1, ay1, ax2, ay2, bx1, by1, bx2, by2)) return 0f
        var best = distToSegmentSq(ax1, ay1, bx1, by1, bx2, by2)
        val d2 = distToSegmentSq(ax2, ay2, bx1, by1, bx2, by2)
        if (d2 < best) best = d2
        val d3 = distToSegmentSq(bx1, by1, ax1, ay1, ax2, ay2)
        if (d3 < best) best = d3
        val d4 = distToSegmentSq(bx2, by2, ax1, ay1, ax2, ay2)
        if (d4 < best) best = d4
        return best
    }

    private fun segmentsIntersect(
        ax1: Float, ay1: Float, ax2: Float, ay2: Float,
        bx1: Float, by1: Float, bx2: Float, by2: Float
    ): Boolean {
        val d1 = cross(bx2 - bx1, by2 - by1, ax1 - bx1, ay1 - by1)
        val d2 = cross(bx2 - bx1, by2 - by1, ax2 - bx1, ay2 - by1)
        val d3 = cross(ax2 - ax1, ay2 - ay1, bx1 - ax1, by1 - ay1)
        val d4 = cross(ax2 - ax1, ay2 - ay1, bx2 - ax1, by2 - ay1)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }

    private fun cross(ax: Float, ay: Float, bx: Float, by: Float): Float = ax * by - ay * bx
}

object QuotaClock {
    fun currentHourBucket(nowMillis: Long = System.currentTimeMillis()): Long {
        return (nowMillis / 1000L) / 3600L
    }

    fun secondsUntilNextHour(nowMillis: Long = System.currentTimeMillis()): Int {
        val elapsedSeconds = ((nowMillis / 1000L) % 3600L).toInt()
        return (3600 - elapsedSeconds).coerceIn(1, 3600)
    }

    fun utcDateString(nowMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(nowMillis))
    }

    fun yesterdayUtcDateString(nowMillis: Long = System.currentTimeMillis()): String {
        return utcDateString(nowMillis - 86_400_000L)
    }

    fun formatCountdown(seconds: Int): String {
        val mins = seconds / 60
        val secs = seconds % 60
        return if (mins > 0) "${mins}m ${secs.toString().padStart(2, '0')}s" else "${secs}s"
    }

    fun dailyResetHint(nowMillis: Long = System.currentTimeMillis()): String {
        val nextUtcMidnightMs = ((nowMillis / 86_400_000L) + 1L) * 86_400_000L
        val tz = TimeZone.getDefault()
        if (tz.getOffset(nextUtcMidnightMs) == 0) {
            return "Resets 00:00 UTC"
        }
        val cal = java.util.Calendar.getInstance(tz).apply { timeInMillis = nextUtcMidnightMs }
        val pattern = if (cal.get(java.util.Calendar.MINUTE) == 0) "h a" else "h:mm a"
        val localTime = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(nextUtcMidnightMs))
        return "Resets $localTime (00:00 UTC)"
    }
}

object StrokeSimplifier {
    const val MAX_POINTS = 250
    private const val WORLD_BOUND = 999_000f

    fun prepareForPersistence(rawPoints: List<StrokePoint>): List<StrokePoint> {
        if (rawPoints.isEmpty()) return emptyList()
        val clamped = rawPoints.map {
            StrokePoint(
                x = it.x.coerceIn(-WORLD_BOUND, WORLD_BOUND),
                y = it.y.coerceIn(-WORLD_BOUND, WORLD_BOUND),
                pressure = if (it.pressure >= 0f && it.pressure.isFinite()) it.pressure.coerceIn(0.05f, 1f) else -1f
            )
        }
        if (clamped.size == 1) {
            val p = clamped.first()
            return listOf(p, StrokePoint(p.x + 1.5f, p.y + 0.8f, p.pressure))
        }

        // First deduplicate very close points
        val deduped = ArrayList<StrokePoint>(clamped.size)
        deduped.add(clamped.first())
        for (i in 1 until clamped.size) {
            val prev = deduped.last()
            val curr = clamped[i]
            if (hypot((curr.x - prev.x).toDouble(), (curr.y - prev.y).toDouble()) >= 1.2) {
                deduped.add(curr)
            }
        }
        if (deduped.size == 1) {
            val p = deduped.first()
            deduped.add(StrokePoint(p.x + 1.5f, p.y + 0.8f, p.pressure))
        }

        if (deduped.size <= MAX_POINTS) return deduped

        // Adaptive Ramer-Douglas-Peucker simplification to fit <= MAX_POINTS
        var epsilon = 1.5f
        var simplified = rdp(deduped, epsilon)
        while (simplified.size > MAX_POINTS && epsilon < 64f) {
            epsilon *= 1.6f
            simplified = rdp(deduped, epsilon)
        }
        if (simplified.size <= MAX_POINTS) return simplified

        // Final uniform downsample safety net
        val result = ArrayList<StrokePoint>(MAX_POINTS)
        val step = (simplified.size - 1).toFloat() / (MAX_POINTS - 1)
        for (i in 0 until MAX_POINTS) {
            val idx = (i * step).toInt().coerceIn(0, simplified.lastIndex)
            result.add(simplified[idx])
        }
        return result
    }

    /**
     * Extracts a compact quantized pressure list ONLY when real varying stylus pressure was captured.
     * Touch/mouse strokes return null so Firestore documents incur zero extra bytes.
     */
    fun extractPressureList(points: List<StrokePoint>): List<Double>? {
        if (points.size < 2) return null
        var validCount = 0
        var minP = 1f
        var maxP = 0f
        for (pt in points) {
            if (pt.pressure >= 0f && pt.pressure.isFinite()) {
                validCount++
                if (pt.pressure < minP) minP = pt.pressure
                if (pt.pressure > maxP) maxP = pt.pressure
            }
        }
        if (validCount < 2) return null
        val varies = (maxP - minP) >= 0.03f || (abs(minP - 0.5f) >= 0.04f && abs(minP - 1.0f) >= 0.04f)
        if (!varies) return null
        return points.map { pt ->
            val p = if (pt.pressure >= 0f && pt.pressure.isFinite()) pt.pressure.coerceIn(0.05f, 1f) else 0.5f
            kotlin.math.round(p * 100.0) / 100.0
        }
    }

    private fun rdp(points: List<StrokePoint>, epsilon: Float): List<StrokePoint> {
        if (points.size <= 2) return points
        var maxDist = 0f
        var index = 0
        val start = points.first()
        val end = points.last()
        for (i in 1 until points.lastIndex) {
            val dist = perpendicularDistance(points[i], start, end)
            if (dist > maxDist) {
                maxDist = dist
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdp(points.subList(0, index + 1), epsilon)
            val right = rdp(points.subList(index, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun perpendicularDistance(p: StrokePoint, a: StrokePoint, b: StrokePoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 0.0001f) {
            return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        }
        val num = abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x)
        return (num / kotlin.math.sqrt(lenSq.toDouble())).toFloat()
    }
}
