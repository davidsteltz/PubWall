package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date
import kotlin.math.roundToLong

data class CachedWallSnapshot(
    val seedGeneratedAt: String = "",
    val seedStrokeCount: Int = 0,
    val seedCheckedAtMs: Long = 0L,
    val watermarkMs: Long = 0L,
    val strokes: List<WallStroke> = emptyList(),
    val needsSeedReconcile: Boolean = false
)

data class WallStrokeDeltaBatch(
    val addedOrModified: List<WallStroke> = emptyList(),
    val removedIds: Set<String> = emptySet(),
    val isBootstrap: Boolean = false
)

/**
 * Persistent on-device stroke cache + zero-read CDN wall seed loader (`wall-seed.json`).
 *
 * Cuts daily Firestore reads by ~99%:
 * 1. Hydrates instantly from `filesDir/pubwall_stroke_cache_v1.json` (0 Firestore reads).
 * 2. Refreshes historical baseline from `https://pubwall.art/archive/wall-seed.json` at most
 *    every 4 hours (0 Firestore reads, served from GitHub Pages CDN).
 * 3. Firestore only streams live deltas where `createdAt > watermarkMs - 5s`.
 */
class WallStrokeCacheStore(context: Context) {
    private val appContext = context.applicationContext
    private val cacheFile: File
        get() = File(appContext.filesDir, CACHE_FILE_NAME)

    suspend fun loadCache(): CachedWallSnapshot? = withContext(Dispatchers.IO) {
        val file = cacheFile
        if (!file.exists()) return@withContext null
        try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return@withContext null
            val root = JSONObject(raw)
            val arr = root.optJSONArray("strokes") ?: return@withContext null
            val strokes = parseStrokeArray(arr)
            if (strokes.isEmpty()) return@withContext null
            val watermark = computeWatermarkMs(strokes, root.optLong("watermarkMs", 0L))
            val seedStrokeCount = root.optInt("seedStrokeCount", 0)
            // Automatically heal older caches that may have been truncated at the legacy 4,000 cap
            val needsReconcile = seedStrokeCount <= 0 || strokes.size < seedStrokeCount
            CachedWallSnapshot(
                seedGeneratedAt = root.optString("seedGeneratedAt", ""),
                seedStrokeCount = seedStrokeCount,
                seedCheckedAtMs = root.optLong("seedCheckedAtMs", 0L),
                watermarkMs = watermark,
                strokes = strokes,
                needsSeedReconcile = needsReconcile
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read local wall stroke cache", e)
            null
        }
    }

    suspend fun saveCache(
        seedGeneratedAt: String,
        seedCheckedAtMs: Long,
        watermarkMs: Long,
        strokes: List<WallStroke>,
        seedStrokeCount: Int = 0
    ) = withContext(Dispatchers.IO) {
        if (strokes.isEmpty()) return@withContext
        try {
            val capped = if (strokes.size > MAX_CACHED_STROKES) {
                strokes.takeLast(MAX_CACHED_STROKES)
            } else {
                strokes
            }
            val arr = JSONArray()
            for (s in capped) {
                arr.put(serializeStroke(s))
            }
            val root = JSONObject().apply {
                put("version", 2)
                put("savedAtMs", System.currentTimeMillis())
                put("seedGeneratedAt", seedGeneratedAt)
                put("seedStrokeCount", seedStrokeCount)
                put("seedCheckedAtMs", seedCheckedAtMs)
                put("watermarkMs", computeWatermarkMs(capped, watermarkMs))
                put("strokes", arr)
            }
            val tmpFile = File(appContext.filesDir, "$CACHE_FILE_NAME.tmp")
            tmpFile.writeText(root.toString(), Charsets.UTF_8)
            if (!tmpFile.renameTo(cacheFile)) {
                cacheFile.writeText(root.toString(), Charsets.UTF_8)
                tmpFile.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to persist local wall stroke cache", e)
        }
    }

    private fun studioCacheFile(studioId: String): File {
        val safe = studioId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        return File(appContext.filesDir, "pubwall_studio_cache_$safe.json")
    }

    suspend fun loadStudioCache(studioId: String): CachedWallSnapshot? = withContext(Dispatchers.IO) {
        if (studioId.isBlank()) return@withContext null
        val file = studioCacheFile(studioId)
        if (!file.exists()) return@withContext null
        try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return@withContext null
            val root = JSONObject(raw)
            val arr = root.optJSONArray("strokes") ?: return@withContext null
            val strokes = parseStrokeArray(arr)
            val watermark = computeWatermarkMs(strokes, root.optLong("watermarkMs", 0L))
            CachedWallSnapshot(
                watermarkMs = watermark,
                strokes = strokes
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read studio stroke cache for $studioId", e)
            null
        }
    }

    suspend fun saveStudioCache(
        studioId: String,
        watermarkMs: Long,
        strokes: List<WallStroke>
    ) = withContext(Dispatchers.IO) {
        if (studioId.isBlank()) return@withContext
        val file = studioCacheFile(studioId)
        try {
            val capped = if (strokes.size > MAX_CACHED_STROKES) {
                strokes.takeLast(MAX_CACHED_STROKES)
            } else {
                strokes
            }
            val arr = JSONArray()
            for (s in capped) {
                arr.put(serializeStroke(s))
            }
            val root = JSONObject().apply {
                put("version", 1)
                put("savedAtMs", System.currentTimeMillis())
                put("watermarkMs", computeWatermarkMs(capped, watermarkMs))
                put("strokes", arr)
            }
            val tmpFile = File(appContext.filesDir, "${file.name}.tmp")
            tmpFile.writeText(root.toString(), Charsets.UTF_8)
            if (!tmpFile.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                tmpFile.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to persist studio stroke cache for $studioId", e)
        }
    }

    private data class ArchiveIndexMeta(
        val updatedAt: String,
        val strokeCount: Int,
        val latestCreatedAtMs: Long
    )

    private fun fetchArchiveIndexMeta(bucket: Long): ArchiveIndexMeta? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$WALL_ARCHIVE_INDEX_URL?b=$bucket")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 6_000
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (body.isBlank()) return null
            val root = JSONObject(body)
            val snapshots = root.optJSONArray("snapshots")
            val latest = if (snapshots != null && snapshots.length() > 0) snapshots.optJSONObject(0) else null
            val updatedAt = root.optString("updatedAt", "").ifBlank {
                latest?.optString("capturedAt", "").orEmpty()
            }
            ArchiveIndexMeta(
                updatedAt = updatedAt,
                strokeCount = latest?.optInt("strokeCount", 0) ?: 0,
                latestCreatedAtMs = latest?.optLong("latestCreatedAtMs", 0L) ?: 0L
            )
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Downloads the static CDN wall seed if our local copy is missing, truncated, or stale.
     * Checks the tiny ~5 KB `archive/index.json` first so unchanged clients skip downloading
     * the multi-MB `wall-seed.json` while still detecting new snapshots or missing strokes.
     */
    suspend fun fetchCdnSeedIfNeeded(
        currentSeedGeneratedAt: String,
        currentSeedCheckedAtMs: Long,
        hasExistingStrokes: Boolean,
        existingStrokeCount: Int = 0,
        needsReconcile: Boolean = false,
        force: Boolean = false
    ): CachedWallSnapshot? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (
            !force &&
            !needsReconcile &&
            hasExistingStrokes &&
            currentSeedCheckedAtMs > 0L &&
            (now - currentSeedCheckedAtMs) < SEED_CHECK_COOLDOWN_MS
        ) {
            return@withContext null
        }

        val bucket = now / 300_000L // 5-minute CDN bucket
        if (!force && hasExistingStrokes) {
            val meta = fetchArchiveIndexMeta(bucket)
            if (meta != null && meta.updatedAt.isNotBlank() && meta.strokeCount > 0) {
                val sameGen = meta.updatedAt == currentSeedGeneratedAt
                val hasAllSeedStrokes = existingStrokeCount >= meta.strokeCount
                if (sameGen && hasAllSeedStrokes) {
                    return@withContext CachedWallSnapshot(
                        seedGeneratedAt = meta.updatedAt,
                        seedStrokeCount = meta.strokeCount,
                        seedCheckedAtMs = now,
                        watermarkMs = meta.latestCreatedAtMs,
                        strokes = emptyList(), // signal "checked & unchanged"
                        needsSeedReconcile = false
                    )
                }
            } else if (
                !needsReconcile &&
                currentSeedCheckedAtMs > 0L &&
                (now - currentSeedCheckedAtMs) < SEED_REFRESH_INTERVAL_MS
            ) {
                return@withContext null
            }
        }

        var conn: HttpURLConnection? = null
        try {
            val url = URL("$WALL_SEED_URL?b=$bucket")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 25_000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext null
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (body.isBlank()) return@withContext null
            val root = JSONObject(body)
            val generatedAt = root.optString("generatedAt", "")
            val arr = root.optJSONArray("strokes") ?: return@withContext null
            val seedCount = root.optInt("strokeCount", arr.length()).coerceAtLeast(arr.length())
            if (
                !force &&
                !needsReconcile &&
                generatedAt.isNotBlank() &&
                generatedAt == currentSeedGeneratedAt &&
                hasExistingStrokes &&
                existingStrokeCount >= seedCount
            ) {
                return@withContext CachedWallSnapshot(
                    seedGeneratedAt = generatedAt,
                    seedStrokeCount = seedCount,
                    seedCheckedAtMs = now,
                    watermarkMs = root.optLong("latestCreatedAtMs", 0L),
                    strokes = emptyList(), // signal "checked & unchanged"
                    needsSeedReconcile = false
                )
            }
            val strokes = parseStrokeArray(arr)
            val watermark = computeWatermarkMs(strokes, root.optLong("latestCreatedAtMs", 0L))
            CachedWallSnapshot(
                seedGeneratedAt = generatedAt,
                seedStrokeCount = seedCount,
                seedCheckedAtMs = now,
                watermarkMs = watermark,
                strokes = strokes,
                needsSeedReconcile = false
            )
        } catch (e: Exception) {
            Log.d(TAG, "CDN wall-seed.json unavailable (${e.message}); will use cache/delta fallback")
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseStrokeArray(arr: JSONArray): List<WallStroke> {
        val out = ArrayList<WallStroke>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            if (id.isEmpty()) continue
            val pxArr = obj.optJSONArray("pointsX") ?: continue
            val pyArr = obj.optJSONArray("pointsY") ?: continue
            val count = minOf(pxArr.length(), pyArr.length())
            if (count < 2) continue

            val pointsX = ArrayList<Double>(count)
            val pointsY = ArrayList<Double>(count)
            var calcMinX = Double.POSITIVE_INFINITY
            var calcMaxX = Double.NEGATIVE_INFINITY
            var calcMinY = Double.POSITIVE_INFINITY
            var calcMaxY = Double.NEGATIVE_INFINITY
            for (j in 0 until count) {
                val x = pxArr.optDouble(j, 0.0)
                val y = pyArr.optDouble(j, 0.0)
                pointsX.add(x)
                pointsY.add(y)
                if (x < calcMinX) calcMinX = x
                if (x > calcMaxX) calcMaxX = x
                if (y < calcMinY) calcMinY = y
                if (y > calcMaxY) calcMaxY = y
            }

            val ppArr = obj.optJSONArray("pointsP")
            val pointsP = if (ppArr != null && ppArr.length() == count) {
                ArrayList<Double>(count).apply {
                    for (j in 0 until count) {
                        add(ppArr.optDouble(j, 0.5).coerceIn(0.05, 1.0))
                    }
                }
            } else {
                emptyList()
            }

            val stencilObj = obj.optJSONObject("stencil")
            val stencil = stencilObj?.let { s ->
                StencilMask(
                    shape = s.optString("shape", StencilShape.CIRCLE.id),
                    cx = s.optDouble("cx", 0.0),
                    cy = s.optDouble("cy", 0.0),
                    size = s.optDouble("size", 140.0),
                    rotation = s.optDouble("rotation", 0.0),
                    invert = s.optBoolean("invert", false)
                ).sanitized()
            }

            val createdAtMs = obj.optLong("createdAtMs", 0L)
            val createdAt = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null

            out.add(
                WallStroke(
                    id = id,
                    userId = obj.optString("userId", ""),
                    authorName = WallRepository.sanitizeArtistName(obj.optString("authorName", "Wall Artist")),
                    visibility = "public",
                    toolId = obj.optString("toolId", DrawingTool.GRAPHITE_PENCIL.id),
                    colorArgb = obj.optLong("colorArgb", AtelierPalette.defaultColorArgb),
                    strokeWidth = obj.optDouble("strokeWidth", 4.0),
                    opacity = obj.optDouble("opacity", 0.85),
                    blendMode = obj.optString("blendMode", StrokeBlendMode.NORMAL.id),
                    stencil = stencil,
                    seed = obj.optLong("seed", 7L),
                    chunkId = obj.optString(
                        "chunkId",
                        WallSectorMath.chunkIdFor(pointsX[0].toFloat(), pointsY[0].toFloat())
                    ),
                    pointsX = pointsX,
                    pointsY = pointsY,
                    pointsP = pointsP,
                    minX = if (obj.has("minX")) obj.optDouble("minX", calcMinX) else calcMinX,
                    minY = if (obj.has("minY")) obj.optDouble("minY", calcMinY) else calcMinY,
                    maxX = if (obj.has("maxX")) obj.optDouble("maxX", calcMaxX) else calcMaxX,
                    maxY = if (obj.has("maxY")) obj.optDouble("maxY", calcMaxY) else calcMaxY,
                    createdAt = createdAt
                )
            )
        }
        out.sortBy { strokeTimestampMs(it) }
        return out
    }

    private fun serializeStroke(s: WallStroke): JSONObject {
        val px = JSONArray()
        for (v in s.pointsX) px.put(round1(v))
        val py = JSONArray()
        for (v in s.pointsY) py.put(round1(v))
        return JSONObject().apply {
            put("id", s.id)
            put("userId", s.userId)
            put("authorName", s.authorName)
            put("visibility", "public")
            put("toolId", s.toolId)
            put("colorArgb", s.colorArgb)
            put("strokeWidth", round1(s.strokeWidth))
            put("opacity", ((s.opacity * 1000.0).roundToLong() / 1000.0))
            put("blendMode", s.blendMode)
            put("seed", s.seed)
            put("chunkId", s.chunkId)
            put("pointsX", px)
            put("pointsY", py)
            if (s.pointsP.size == s.pointsX.size && s.pointsP.isNotEmpty()) {
                val pp = JSONArray()
                for (p in s.pointsP) {
                    val clamped = p.coerceIn(0.05, 1.0)
                    pp.put((clamped * 1000.0).roundToLong() / 1000.0)
                }
                put("pointsP", pp)
            }
            put("minX", round1(s.minX))
            put("minY", round1(s.minY))
            put("maxX", round1(s.maxX))
            put("maxY", round1(s.maxY))
            put("createdAtMs", strokeTimestampMs(s))
            s.stencil?.let { st ->
                val clean = st.sanitized()
                put(
                    "stencil",
                    JSONObject().apply {
                        put("shape", clean.shape)
                        put("cx", round1(clean.cx))
                        put("cy", round1(clean.cy))
                        put("size", round1(clean.size))
                        put("rotation", round1(clean.rotation))
                        put("invert", clean.invert)
                    }
                )
            }
        }
    }

    private fun round1(v: Double): Double =
        if (v.isFinite()) (v * 10.0).roundToLong() / 10.0 else 0.0

    companion object {
        private const val TAG = "WallStrokeCacheStore"
        private const val CACHE_FILE_NAME = "pubwall_stroke_cache_v1.json"
        private const val WALL_SEED_URL = "https://pubwall.art/archive/wall-seed.json"
        private const val WALL_ARCHIVE_INDEX_URL = "https://pubwall.art/archive/index.json"
        private const val SEED_CHECK_COOLDOWN_MS = 5L * 60L * 1000L
        private const val SEED_REFRESH_INTERVAL_MS = 4L * 60L * 60L * 1000L
        private const val MAX_CACHED_STROKES = 50_000

        fun strokeTimestampMs(stroke: WallStroke): Long {
            val ts = stroke.createdAt ?: return 0L
            return ts.seconds * 1000L + ts.nanoseconds / 1_000_000L
        }

        fun computeWatermarkMs(strokes: List<WallStroke>, floorMs: Long = 0L): Long {
            var maxMs = floorMs.coerceAtLeast(0L)
            for (s in strokes) {
                val ms = strokeTimestampMs(s)
                if (ms > maxMs) maxMs = ms
            }
            return maxMs
        }

        fun mergeSeedBaseline(
            seedStrokes: List<WallStroke>,
            seedWatermarkMs: Long,
            existingStrokes: List<WallStroke>,
            deletedIds: Set<String> = emptySet()
        ): List<WallStroke> {
            val byId = LinkedHashMap<String, WallStroke>(seedStrokes.size + 32)
            for (s in seedStrokes) {
                if (s.id.isNotBlank() && s.id !in deletedIds) {
                    byId[s.id] = s
                }
            }
            for (existing in existingStrokes) {
                if (existing.id.isBlank() || existing.id in deletedIds) continue
                val ms = strokeTimestampMs(existing)
                if ((ms == 0L || ms > seedWatermarkMs) && existing.id !in byId) {
                    byId[existing.id] = existing
                }
            }
            return byId.values.sortedBy { strokeTimestampMs(it) }
        }

        fun mergeDelta(
            existing: List<WallStroke>,
            addedOrModified: List<WallStroke>,
            removedIds: Set<String>,
            deletedIds: Set<String> = emptySet()
        ): List<WallStroke> {
            val byId = LinkedHashMap<String, WallStroke>(existing.size + addedOrModified.size)
            for (s in existing) {
                if (s.id.isNotBlank() && s.id !in removedIds && s.id !in deletedIds) {
                    byId[s.id] = s
                }
            }
            for (s in addedOrModified) {
                if (s.id.isNotBlank() && s.id !in removedIds && s.id !in deletedIds) {
                    byId[s.id] = s
                }
            }
            return byId.values.sortedBy { strokeTimestampMs(it) }
        }
    }
}
