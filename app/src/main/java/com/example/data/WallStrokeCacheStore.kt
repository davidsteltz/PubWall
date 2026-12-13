package com.example.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import android.util.Log
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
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
 * Uses streaming [JsonReader] and [JsonWriter] with 32 KB buffers so loading, parsing, and
 * saving thousands of wall strokes stays O(1) in temporary memory (never building an in-memory
 * `org.json` DOM tree or multi-megabyte `StringBuilder`).
 *
 * Cuts daily Firestore reads by ~99%:
 * 1. Hydrates instantly from `filesDir/pubwall_stroke_cache_v1.json` (0 Firestore reads).
 * 2. Refreshes historical baseline from `https://pubwall.art/archive/wall-seed.json` at most
 *    every 4 hours (0 Firestore reads, served from GitHub Pages CDN).
 * 3. Firestore only streams live deltas where `createdAt > watermarkMs - 5s`.
 */
class WallStrokeCacheStore(context: Context) {
    private val appContext = context.applicationContext
    private val writeMutex = Mutex()
    private val cacheFile: File
        get() = File(appContext.filesDir, CACHE_FILE_NAME)

    suspend fun loadCache(): CachedWallSnapshot? = withContext(Dispatchers.IO) {
        val file = cacheFile
        if (!file.exists()) return@withContext null
        try {
            FileInputStream(file).use { fis ->
                streamReadWallPayload(fis, isSeedFormat = false)?.let { parsed ->
                    if (parsed.strokes.isEmpty()) return@withContext null
                    val watermark = computeWatermarkMs(parsed.strokes, parsed.watermarkMs)
                    val needsReconcile = parsed.seedStrokeCount <= 0 || parsed.strokes.size < parsed.seedStrokeCount
                    CachedWallSnapshot(
                        seedGeneratedAt = parsed.seedGeneratedAt,
                        seedStrokeCount = parsed.seedStrokeCount,
                        seedCheckedAtMs = parsed.seedCheckedAtMs,
                        watermarkMs = watermark,
                        strokes = parsed.strokes,
                        needsSeedReconcile = needsReconcile
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read local wall stroke cache", t)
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
        writeMutex.withLock {
            val tmpFile = File(appContext.filesDir, "$CACHE_FILE_NAME.tmp")
            try {
            val capped = if (strokes.size > MAX_CACHED_STROKES) {
                strokes.takeLast(MAX_CACHED_STROKES)
            } else {
                strokes
            }
            val computedWatermark = computeWatermarkMs(capped, watermarkMs)
            BufferedWriter(
                OutputStreamWriter(FileOutputStream(tmpFile), Charsets.UTF_8),
                STREAM_BUFFER_BYTES
            ).use { buffered ->
                JsonWriter(buffered).use { writer ->
                    writer.beginObject()
                    writer.name("version").value(2)
                    writer.name("savedAtMs").value(System.currentTimeMillis())
                    writer.name("seedGeneratedAt").value(seedGeneratedAt)
                    writer.name("seedStrokeCount").value(seedStrokeCount)
                    writer.name("seedCheckedAtMs").value(seedCheckedAtMs)
                    writer.name("watermarkMs").value(computedWatermark)
                    writer.name("strokes")
                    writeStrokeArray(writer, capped)
                    writer.endObject()
                }
            }
            if (!tmpFile.renameTo(cacheFile)) {
                tmpFile.copyTo(cacheFile, overwrite = true)
                tmpFile.delete()
            }
            } catch (e: CancellationException) {
                tmpFile.delete()
                throw e
            } catch (t: Throwable) {
                tmpFile.delete()
                Log.w(TAG, "Failed to persist local wall stroke cache", t)
            }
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
            FileInputStream(file).use { fis ->
                streamReadWallPayload(fis, isSeedFormat = false)?.let { parsed ->
                    val watermark = computeWatermarkMs(parsed.strokes, parsed.watermarkMs)
                    CachedWallSnapshot(
                        watermarkMs = watermark,
                        strokes = parsed.strokes
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read studio stroke cache for $studioId", t)
            null
        }
    }

    suspend fun saveStudioCache(
        studioId: String,
        watermarkMs: Long,
        strokes: List<WallStroke>
    ) = withContext(Dispatchers.IO) {
        if (studioId.isBlank()) return@withContext
        writeMutex.withLock {
            val file = studioCacheFile(studioId)
            val tmpFile = File(appContext.filesDir, "${file.name}.tmp")
            try {
            val capped = if (strokes.size > MAX_CACHED_STROKES) {
                strokes.takeLast(MAX_CACHED_STROKES)
            } else {
                strokes
            }
            val computedWatermark = computeWatermarkMs(capped, watermarkMs)
            BufferedWriter(
                OutputStreamWriter(FileOutputStream(tmpFile), Charsets.UTF_8),
                STREAM_BUFFER_BYTES
            ).use { buffered ->
                JsonWriter(buffered).use { writer ->
                    writer.beginObject()
                    writer.name("version").value(1)
                    writer.name("savedAtMs").value(System.currentTimeMillis())
                    writer.name("watermarkMs").value(computedWatermark)
                    writer.name("strokes")
                    writeStrokeArray(writer, capped)
                    writer.endObject()
                }
            }
            if (!tmpFile.renameTo(file)) {
                tmpFile.copyTo(file, overwrite = true)
                tmpFile.delete()
            }
            } catch (e: CancellationException) {
                tmpFile.delete()
                throw e
            } catch (t: Throwable) {
                tmpFile.delete()
                Log.w(TAG, "Failed to persist studio stroke cache for $studioId", t)
            }
        }
    }

    private data class ArchiveIndexMeta(
        val updatedAt: String,
        val strokeCount: Int,
        val latestCreatedAtMs: Long
    )

    private data class StreamedWallPayload(
        val seedGeneratedAt: String,
        val seedStrokeCount: Int,
        val seedCheckedAtMs: Long,
        val watermarkMs: Long,
        val strokes: List<WallStroke>,
        val skippedUnchanged: Boolean = false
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
        } catch (e: CancellationException) {
            throw e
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
            val parsed = conn.inputStream.use { stream ->
                streamReadWallPayload(
                    input = stream,
                    isSeedFormat = true,
                    skipIfUnchanged = { genAt, count ->
                        !force &&
                            !needsReconcile &&
                            genAt.isNotBlank() &&
                            genAt == currentSeedGeneratedAt &&
                            hasExistingStrokes &&
                            count > 0 &&
                            existingStrokeCount >= count
                    }
                )
            } ?: return@withContext null

            val seedCount = parsed.seedStrokeCount.coerceAtLeast(parsed.strokes.size)
            if (
                parsed.skippedUnchanged ||
                (!force &&
                    !needsReconcile &&
                    parsed.seedGeneratedAt.isNotBlank() &&
                    parsed.seedGeneratedAt == currentSeedGeneratedAt &&
                    hasExistingStrokes &&
                    existingStrokeCount >= seedCount)
            ) {
                return@withContext CachedWallSnapshot(
                    seedGeneratedAt = parsed.seedGeneratedAt,
                    seedStrokeCount = seedCount,
                    seedCheckedAtMs = now,
                    watermarkMs = parsed.watermarkMs,
                    strokes = emptyList(), // signal "checked & unchanged"
                    needsSeedReconcile = false
                )
            }
            val watermark = computeWatermarkMs(parsed.strokes, parsed.watermarkMs)
            CachedWallSnapshot(
                seedGeneratedAt = parsed.seedGeneratedAt,
                seedStrokeCount = seedCount,
                seedCheckedAtMs = now,
                watermarkMs = watermark,
                strokes = parsed.strokes,
                needsSeedReconcile = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.d(TAG, "CDN wall-seed.json unavailable (${t.message}); will use cache/delta fallback")
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun streamReadWallPayload(
        input: InputStream,
        isSeedFormat: Boolean,
        skipIfUnchanged: ((generatedAt: String, strokeCount: Int) -> Boolean)? = null
    ): StreamedWallPayload? {
        BufferedReader(InputStreamReader(input, Charsets.UTF_8), STREAM_BUFFER_BYTES).use { buffered ->
            JsonReader(buffered).use { reader ->
                if (reader.peek() != JsonToken.BEGIN_OBJECT) return null
                var seedGeneratedAt = ""
                var seedStrokeCount = 0
                var seedCheckedAtMs = 0L
                var watermarkMs = 0L
                var strokes: List<WallStroke> = emptyList()
                var hasStrokesField = false
                var skippedUnchanged = false

                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "generatedAt" -> {
                            val v = readStringOrEmpty(reader)
                            if (isSeedFormat || seedGeneratedAt.isEmpty()) seedGeneratedAt = v
                        }
                        "seedGeneratedAt" -> {
                            seedGeneratedAt = readStringOrEmpty(reader)
                        }
                        "strokeCount" -> {
                            val v = readIntOrDefault(reader, 0)
                            if (isSeedFormat || seedStrokeCount == 0) seedStrokeCount = v
                        }
                        "seedStrokeCount" -> {
                            seedStrokeCount = readIntOrDefault(reader, 0)
                        }
                        "seedCheckedAtMs" -> {
                            seedCheckedAtMs = readLongOrDefault(reader, 0L)
                        }
                        "latestCreatedAtMs" -> {
                            val v = readLongOrDefault(reader, 0L)
                            if (isSeedFormat || watermarkMs == 0L) watermarkMs = v
                        }
                        "watermarkMs" -> {
                            watermarkMs = readLongOrDefault(reader, 0L)
                        }
                        "strokes" -> {
                            hasStrokesField = true
                            if (skipIfUnchanged != null && skipIfUnchanged(seedGeneratedAt, seedStrokeCount)) {
                                reader.skipValue()
                                skippedUnchanged = true
                            } else {
                                strokes = readStrokeArray(reader, expectedCount = seedStrokeCount)
                            }
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()

                if (!hasStrokesField) return null
                return StreamedWallPayload(
                    seedGeneratedAt = seedGeneratedAt,
                    seedStrokeCount = seedStrokeCount,
                    seedCheckedAtMs = seedCheckedAtMs,
                    watermarkMs = watermarkMs,
                    strokes = strokes,
                    skippedUnchanged = skippedUnchanged
                )
            }
        }
    }

    private fun readStrokeArray(reader: JsonReader, expectedCount: Int = 0): List<WallStroke> {
        if (reader.peek() != JsonToken.BEGIN_ARRAY) {
            reader.skipValue()
            return emptyList()
        }
        val out = ArrayList<WallStroke>(expectedCount.coerceIn(64, MAX_CACHED_STROKES))
        reader.beginArray()
        while (reader.hasNext()) {
            val stroke = readStroke(reader)
            if (stroke != null) {
                out.add(stroke)
            }
        }
        reader.endArray()
        out.sortBy { strokeTimestampMs(it) }
        return out
    }

    private fun readStroke(reader: JsonReader): WallStroke? {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            reader.skipValue()
            return null
        }
        var id = ""
        var userId = ""
        var authorName = "Wall Artist"
        var toolId = DrawingTool.GRAPHITE_PENCIL.id
        var colorArgb = AtelierPalette.defaultColorArgb
        var strokeWidth = 4.0
        var opacity = 0.85
        var blendMode = StrokeBlendMode.NORMAL.id
        var seed = 7L
        var chunkId: String? = null
        var pointsX: ArrayList<Double>? = null
        var pointsY: ArrayList<Double>? = null
        var pointsP: ArrayList<Double>? = null
        var hasMinX = false
        var hasMinY = false
        var hasMaxX = false
        var hasMaxY = false
        var minX = 0.0
        var minY = 0.0
        var maxX = 0.0
        var maxY = 0.0
        var createdAtMs = 0L
        var stencil: StencilMask? = null

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = readStringOrEmpty(reader).trim()
                "userId" -> userId = readStringOrEmpty(reader)
                "authorName" -> authorName = readStringOrEmpty(reader).ifEmpty { "Wall Artist" }
                "toolId" -> toolId = readStringOrEmpty(reader).ifEmpty { DrawingTool.GRAPHITE_PENCIL.id }
                "colorArgb" -> colorArgb = readLongOrDefault(reader, AtelierPalette.defaultColorArgb)
                "strokeWidth" -> strokeWidth = readDoubleOrDefault(reader, 4.0)
                "opacity" -> opacity = readDoubleOrDefault(reader, 0.85)
                "blendMode" -> blendMode = readStringOrEmpty(reader).ifEmpty { StrokeBlendMode.NORMAL.id }
                "seed" -> seed = readLongOrDefault(reader, 7L)
                "chunkId" -> chunkId = readStringOrEmpty(reader).takeIf { it.isNotEmpty() }
                "pointsX" -> pointsX = readDoubleArray(reader)
                "pointsY" -> pointsY = readDoubleArray(reader)
                "pointsP" -> pointsP = readDoubleArray(reader)
                "minX" -> {
                    minX = readDoubleOrDefault(reader, 0.0)
                    hasMinX = true
                }
                "minY" -> {
                    minY = readDoubleOrDefault(reader, 0.0)
                    hasMinY = true
                }
                "maxX" -> {
                    maxX = readDoubleOrDefault(reader, 0.0)
                    hasMaxX = true
                }
                "maxY" -> {
                    maxY = readDoubleOrDefault(reader, 0.0)
                    hasMaxY = true
                }
                "createdAtMs" -> createdAtMs = readLongOrDefault(reader, 0L)
                "stencil" -> stencil = readStencil(reader)
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (id.isEmpty()) return null
        val rawX = pointsX ?: return null
        val rawY = pointsY ?: return null
        val count = minOf(rawX.size, rawY.size)
        if (count < 2) return null

        val finalX = if (rawX.size == count) rawX else ArrayList(rawX.subList(0, count))
        val finalY = if (rawY.size == count) rawY else ArrayList(rawY.subList(0, count))

        var calcMinX = Double.POSITIVE_INFINITY
        var calcMaxX = Double.NEGATIVE_INFINITY
        var calcMinY = Double.POSITIVE_INFINITY
        var calcMaxY = Double.NEGATIVE_INFINITY
        if (!hasMinX || !hasMinY || !hasMaxX || !hasMaxY) {
            for (j in 0 until count) {
                val x = finalX[j]
                val y = finalY[j]
                if (x < calcMinX) calcMinX = x
                if (x > calcMaxX) calcMaxX = x
                if (y < calcMinY) calcMinY = y
                if (y > calcMaxY) calcMaxY = y
            }
        }

        val finalP: List<Double> = if (pointsP != null && pointsP.size == count) {
            for (j in 0 until count) {
                pointsP[j] = pointsP[j].coerceIn(0.05, 1.0)
            }
            pointsP
        } else {
            emptyList()
        }

        val createdAt = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null
        return WallStroke(
            id = id,
            userId = userId,
            authorName = WallRepository.sanitizeArtistName(authorName),
            visibility = "public",
            toolId = toolId,
            colorArgb = colorArgb,
            strokeWidth = strokeWidth,
            opacity = opacity,
            blendMode = blendMode,
            stencil = stencil,
            seed = seed,
            chunkId = chunkId ?: WallSectorMath.chunkIdFor(finalX[0].toFloat(), finalY[0].toFloat()),
            pointsX = finalX,
            pointsY = finalY,
            pointsP = finalP,
            minX = if (hasMinX) minX else calcMinX,
            minY = if (hasMinY) minY else calcMinY,
            maxX = if (hasMaxX) maxX else calcMaxX,
            maxY = if (hasMaxY) maxY else calcMaxY,
            createdAt = createdAt
        )
    }

    private fun readStencil(reader: JsonReader): StencilMask? {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            reader.skipValue()
            return null
        }
        var shape = StencilShape.CIRCLE.id
        var cx = 0.0
        var cy = 0.0
        var size = 140.0
        var rotation = 0.0
        var invert = false
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "shape" -> shape = readStringOrEmpty(reader).ifEmpty { StencilShape.CIRCLE.id }
                "cx" -> cx = readDoubleOrDefault(reader, 0.0)
                "cy" -> cy = readDoubleOrDefault(reader, 0.0)
                "size" -> size = readDoubleOrDefault(reader, 140.0)
                "rotation" -> rotation = readDoubleOrDefault(reader, 0.0)
                "invert" -> invert = readBooleanOrDefault(reader, false)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return StencilMask(
            shape = shape,
            cx = cx,
            cy = cy,
            size = size,
            rotation = rotation,
            invert = invert
        ).sanitized()
    }

    private fun readDoubleArray(reader: JsonReader): ArrayList<Double>? {
        if (reader.peek() != JsonToken.BEGIN_ARRAY) {
            reader.skipValue()
            return null
        }
        val list = ArrayList<Double>(24)
        reader.beginArray()
        while (reader.hasNext()) {
            list.add(readDoubleOrDefault(reader, 0.0))
        }
        reader.endArray()
        list.trimToSize()
        return list
    }

    private fun readStringOrEmpty(reader: JsonReader): String {
        return when (reader.peek()) {
            JsonToken.STRING -> reader.nextString()
            JsonToken.NUMBER -> reader.nextString()
            JsonToken.BOOLEAN -> reader.nextBoolean().toString()
            JsonToken.NULL -> {
                reader.nextNull()
                ""
            }
            else -> {
                reader.skipValue()
                ""
            }
        }
    }

    private fun readLongOrDefault(reader: JsonReader, fallback: Long): Long {
        return when (reader.peek()) {
            JsonToken.NUMBER -> try {
                reader.nextLong()
            } catch (_: NumberFormatException) {
                reader.nextDouble().toLong()
            }
            JsonToken.STRING -> reader.nextString().toLongOrNull() ?: fallback
            JsonToken.NULL -> {
                reader.nextNull()
                fallback
            }
            else -> {
                reader.skipValue()
                fallback
            }
        }
    }

    private fun readIntOrDefault(reader: JsonReader, fallback: Int): Int {
        return when (reader.peek()) {
            JsonToken.NUMBER -> try {
                reader.nextInt()
            } catch (_: NumberFormatException) {
                reader.nextDouble().toInt()
            }
            JsonToken.STRING -> reader.nextString().toIntOrNull() ?: fallback
            JsonToken.NULL -> {
                reader.nextNull()
                fallback
            }
            else -> {
                reader.skipValue()
                fallback
            }
        }
    }

    private fun readDoubleOrDefault(reader: JsonReader, fallback: Double): Double {
        return when (reader.peek()) {
            JsonToken.NUMBER -> {
                val d = reader.nextDouble()
                if (d.isFinite()) d else fallback
            }
            JsonToken.STRING -> reader.nextString().toDoubleOrNull()?.takeIf { it.isFinite() } ?: fallback
            JsonToken.NULL -> {
                reader.nextNull()
                fallback
            }
            else -> {
                reader.skipValue()
                fallback
            }
        }
    }

    private fun readBooleanOrDefault(reader: JsonReader, fallback: Boolean): Boolean {
        return when (reader.peek()) {
            JsonToken.BOOLEAN -> reader.nextBoolean()
            JsonToken.STRING -> reader.nextString().toBooleanStrictOrNull() ?: fallback
            JsonToken.NULL -> {
                reader.nextNull()
                fallback
            }
            else -> {
                reader.skipValue()
                fallback
            }
        }
    }

    private fun writeStrokeArray(writer: JsonWriter, strokes: List<WallStroke>) {
        writer.beginArray()
        for (s in strokes) {
            writeStroke(writer, s)
        }
        writer.endArray()
    }

    private fun writeStroke(writer: JsonWriter, s: WallStroke) {
        writer.beginObject()
        writer.name("id").value(s.id)
        writer.name("userId").value(s.userId)
        writer.name("authorName").value(s.authorName)
        writer.name("visibility").value("public")
        writer.name("toolId").value(s.toolId)
        writer.name("colorArgb").value(s.colorArgb)
        writer.name("strokeWidth").value(round1(s.strokeWidth))
        writer.name("opacity").value(round3(s.opacity))
        writer.name("blendMode").value(s.blendMode)
        writer.name("seed").value(s.seed)
        writer.name("chunkId").value(s.chunkId)
        writer.name("pointsX")
        writer.beginArray()
        for (v in s.pointsX) writer.value(round1(v))
        writer.endArray()
        writer.name("pointsY")
        writer.beginArray()
        for (v in s.pointsY) writer.value(round1(v))
        writer.endArray()
        if (s.pointsP.size == s.pointsX.size && s.pointsP.isNotEmpty()) {
            writer.name("pointsP")
            writer.beginArray()
            for (p in s.pointsP) {
                writer.value(round3(p.coerceIn(0.05, 1.0)))
            }
            writer.endArray()
        }
        writer.name("minX").value(round1(s.minX))
        writer.name("minY").value(round1(s.minY))
        writer.name("maxX").value(round1(s.maxX))
        writer.name("maxY").value(round1(s.maxY))
        writer.name("createdAtMs").value(strokeTimestampMs(s))
        s.stencil?.let { st ->
            val clean = st.sanitized()
            writer.name("stencil")
            writer.beginObject()
            writer.name("shape").value(clean.shape)
            writer.name("cx").value(round1(clean.cx))
            writer.name("cy").value(round1(clean.cy))
            writer.name("size").value(round1(clean.size))
            writer.name("rotation").value(round1(clean.rotation))
            writer.name("invert").value(clean.invert)
            writer.endObject()
        }
        writer.endObject()
    }

    private fun round1(v: Double): Double =
        if (v.isFinite()) (v * 10.0).roundToLong() / 10.0 else 0.0

    private fun round3(v: Double): Double =
        if (v.isFinite()) (v * 1000.0).roundToLong() / 1000.0 else 0.0

    companion object {
        private const val TAG = "WallStrokeCacheStore"
        private const val CACHE_FILE_NAME = "pubwall_stroke_cache_v1.json"
        private const val WALL_SEED_URL = "https://pubwall.art/archive/wall-seed.json"
        private const val WALL_ARCHIVE_INDEX_URL = "https://pubwall.art/archive/index.json"
        private const val SEED_CHECK_COOLDOWN_MS = 5L * 60L * 1000L
        private const val SEED_REFRESH_INTERVAL_MS = 4L * 60L * 60L * 1000L
        private const val MAX_CACHED_STROKES = 50_000
        private const val STREAM_BUFFER_BYTES = 32 * 1024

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
