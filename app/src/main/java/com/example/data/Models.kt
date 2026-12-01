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
    val selectedTool: String = DrawingTool.GRAPHITE_PENCIL.id,
    val selectedColor: Long = AtelierPalette.defaultColorArgb,
    val lastViewportX: Double = 0.0,
    val lastViewportY: Double = 0.0,
    val lastViewportZoom: Double = 1.0,
    val blockedUserIds: List<String> = emptyList(),
    val guidelinesAccepted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveStrokesInBucket(currentBucket: Long): Int {
        return if (hourBucket == currentBucket) strokesThisHour.toInt().coerceIn(0, MAX_STROKES_PER_HOUR) else 0
    }

    fun remainingStrokesInBucket(currentBucket: Long): Int {
        return (MAX_STROKES_PER_HOUR - effectiveStrokesInBucket(currentBucket)).coerceAtLeast(0)
    }

    fun unlockedTools(): List<DrawingTool> {
        return DrawingTool.entries.filter { it.isUnlocked(totalStrokes, activeDays) }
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
    val seed: Long = 0L,
    val chunkId: String = "c_0_0",
    val pointsX: List<Double> = emptyList(),
    val pointsY: List<Double> = emptyList(),
    val minX: Double = 0.0,
    val minY: Double = 0.0,
    val maxX: Double = 0.0,
    val maxY: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val tool: DrawingTool get() = DrawingTool.fromId(toolId)
}

const val MAX_TRIAL_STROKES = 15

data class StrokePoint(
    val x: Float,
    val y: Float
)

data class PendingTrialStroke(
    val localId: String,
    val tool: DrawingTool,
    val colorArgb: Long,
    val strokeWidth: Float,
    val opacity: Float,
    val points: List<StrokePoint>,
    val seed: Long
) {
    fun toLocalWallStroke(): WallStroke {
        val xs = points.map { it.x.toDouble() }
        val ys = points.map { it.y.toDouble() }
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
            seed = seed,
            chunkId = WallSectorMath.chunkIdFor(first.x, first.y),
            pointsX = xs,
            pointsY = ys,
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
    val isInCurrentSector: Boolean
)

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
}

object StrokeSimplifier {
    const val MAX_POINTS = 250
    private const val WORLD_BOUND = 999_000f

    fun prepareForPersistence(rawPoints: List<StrokePoint>): List<StrokePoint> {
        if (rawPoints.isEmpty()) return emptyList()
        val clamped = rawPoints.map {
            StrokePoint(
                x = it.x.coerceIn(-WORLD_BOUND, WORLD_BOUND),
                y = it.y.coerceIn(-WORLD_BOUND, WORLD_BOUND)
            )
        }
        if (clamped.size == 1) {
            val p = clamped.first()
            return listOf(p, StrokePoint(p.x + 1.5f, p.y + 0.8f))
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
            deduped.add(StrokePoint(p.x + 1.5f, p.y + 0.8f))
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
