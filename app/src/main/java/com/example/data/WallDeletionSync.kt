package com.example.data

import android.content.SharedPreferences
import com.google.firebase.Timestamp

/**
 * Exact Firestore Timestamp cursor `(sec, ns)` for bounded, resumable sync against
 * `/wall_stroke_deletions/{strokeId}`, matching Web's `docs/cloud-sync.js` contract 1:1.
 */
data class WallDeletionCursor(
    val sec: Long,
    val ns: Int = 0
) : Comparable<WallDeletionCursor> {

    override fun compareTo(other: WallDeletionCursor): Int {
        val secCmp = sec.compareTo(other.sec)
        return if (secCmp != 0) secCmp else ns.compareTo(other.ns)
    }

    fun toTimestamp(): Timestamp {
        if (sec <= 0L) return Timestamp(0L, 0)
        return Timestamp(sec, ns.coerceIn(0, 999_999_999))
    }

    fun serialize(): String = "$sec:${ns.coerceIn(0, 999_999_999)}"

    companion object {
        fun fromMillis(ms: Long): WallDeletionCursor {
            val safeMs = ms.coerceAtLeast(0L)
            val sec = safeMs / 1_000L
            val ns = ((safeMs % 1_000L) * 1_000_000L).toInt()
            return WallDeletionCursor(sec = sec, ns = ns)
        }

        fun fromTimestamp(ts: Timestamp?): WallDeletionCursor? {
            if (ts == null || ts.seconds <= 0L) return null
            return WallDeletionCursor(
                sec = ts.seconds,
                ns = ts.nanoseconds.coerceIn(0, 999_999_999)
            )
        }

        fun parse(raw: String?): WallDeletionCursor? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.trim().split(':')
            if (parts.size != 2) return null
            val sec = parts[0].toLongOrNull() ?: return null
            val ns = parts[1].toIntOrNull() ?: 0
            if (sec <= 0L) return null
            return WallDeletionCursor(sec = sec, ns = ns.coerceIn(0, 999_999_999))
        }
    }
}

internal data class WallDeletionPageResult(
    val removedIds: Set<String>,
    val maxCursor: WallDeletionCursor
)

/**
 * Bounded FIFO cache of confirmed deleted stroke IDs to prevent stale snapshots,
 * rolling-window backfills, or cache hydration from resurrecting deleted artwork.
 */
internal class BoundedDeletedIdCache(
    private val maxSize: Int = WallRepository.MAX_CONFIRMED_DELETED_CACHE
) {
    private val ids = LinkedHashSet<String>()

    @Synchronized
    fun contains(strokeId: String): Boolean = strokeId.isNotBlank() && ids.contains(strokeId)

    @Synchronized
    fun record(strokeId: String) {
        val clean = strokeId.trim()
        if (clean.isEmpty() || ids.contains(clean)) return
        ids.add(clean)
        evictIfNeeded()
    }

    @Synchronized
    fun markIfNew(strokeId: String): Boolean {
        val clean = strokeId.trim()
        if (clean.isEmpty() || ids.contains(clean)) return false
        ids.add(clean)
        evictIfNeeded()
        return true
    }

    private fun evictIfNeeded() {
        while (ids.size > maxSize) {
            val oldest = ids.iterator().next()
            ids.remove(oldest)
        }
    }
}

/**
 * Persistent monotonic cursor store (`pubwall_deletion_cursor_v1`) backed by SharedPreferences
 * with an in-memory mirror so resumption stays reliable across app restarts and unit tests.
 */
internal class WallDeletionCursorStore(
    private val prefsProvider: () -> SharedPreferences?
) {
    private var loadedFromPrefs = false
    private var cachedCursor: WallDeletionCursor? = null

    @Synchronized
    fun current(): WallDeletionCursor? {
        if (!loadedFromPrefs) {
            loadedFromPrefs = true
            cachedCursor = runCatching {
                prefsProvider()?.getString(WallRepository.DELETION_CURSOR_STORAGE_KEY, null)
            }.getOrNull()?.let { WallDeletionCursor.parse(it) }
        }
        return cachedCursor
    }

    @Synchronized
    fun advance(nextCursor: WallDeletionCursor?) {
        if (nextCursor == null || nextCursor.sec <= 0L) return
        val existing = current()
        if (existing == null || nextCursor > existing) {
            val normalized = WallDeletionCursor(
                sec = nextCursor.sec,
                ns = nextCursor.ns.coerceIn(0, 999_999_999)
            )
            cachedCursor = normalized
            runCatching {
                prefsProvider()?.edit()
                    ?.putString(WallRepository.DELETION_CURSOR_STORAGE_KEY, normalized.serialize())
                    ?.apply()
            }
        }
    }

    @Synchronized
    fun resolve(
        fallbackSinceMs: Long,
        advanceToFallback: Boolean = false
    ): WallDeletionCursor {
        val fallbackCursor = if (fallbackSinceMs > 0L) {
            WallDeletionCursor.fromMillis((fallbackSinceMs - 5_000L).coerceAtLeast(0L))
        } else {
            null
        }
        if (advanceToFallback && fallbackCursor != null) {
            advance(fallbackCursor)
        }
        current()?.let { return it }
        fallbackCursor?.let { return it }
        return WallDeletionCursor.fromMillis((System.currentTimeMillis() - 5_000L).coerceAtLeast(0L))
    }
}
