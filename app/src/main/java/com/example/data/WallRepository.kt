package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Date
import kotlin.math.max
import kotlin.math.min

data class StrokeAdmireSummary(
    val strokeId: String,
    val count: Int,
    val admiredByMe: Boolean
)

class WallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    @Volatile
    private var pointsPRejectedByRules: Boolean = false

    private val confirmedDeletedIds = BoundedDeletedIdCache(MAX_CONFIRMED_DELETED_CACHE)

    private val deletionCursorStore = WallDeletionCursorStore {
        runCatching {
            db.app.applicationContext.getSharedPreferences(
                DELETION_CURSOR_PREFS_NAME,
                Context.MODE_PRIVATE
            )
        }.getOrNull()
    }

    private fun deletionDocRef(strokeId: String): DocumentReference =
        db.collection(WALL_DELETIONS_COLLECTION).document(strokeId)

    private fun buildDeletionRecord(
        strokeId: String,
        deletedByUid: String,
        reason: String = DELETION_REASON_OWNER_DELETE
    ): Map<String, Any> {
        val safeReason = if (reason in ALLOWED_DELETION_REASONS) reason else DELETION_REASON_OWNER_DELETE
        return mapOf(
            "strokeId" to strokeId,
            "deletedBy" to deletedByUid,
            "reason" to safeReason,
            "deletedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun mapWallStrokeDocument(
        doc: DocumentSnapshot,
        forUserId: String?,
        rawGoogleName: String?
    ): WallStroke? {
        val stroke = doc.toObject(
            WallStroke::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ) ?: return null
        val displayAuthor = if (forUserId != null && stroke.userId == forUserId) {
            maskRawGoogleNameIfUnchanged(stroke.authorName, rawGoogleName)
        } else {
            sanitizeArtistName(stroke.authorName)
        }
        return stroke.copy(authorName = displayAuthor)
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch for profile stream." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.let { profile ->
                            profile.copy(
                                artistName = maskRawGoogleNameIfUnchanged(
                                    storedName = profile.artistName,
                                    rawGoogleName = auth.currentUser?.displayName
                                )
                            )
                        }
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observePublicWallStrokes(): Flow<List<WallStroke>> = flow {
        val uid = requireUserId()
        val path = "wall_strokes"
        emitAll(
            db.collection("wall_strokes")
                .whereEqualTo("visibility", "public")
                .limit(600L)
                .snapshots()
                .map { snapshot ->
                    val rawGoogleName = auth.currentUser?.displayName
                    snapshot.toObjects(
                        WallStroke::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { stroke ->
                        val displayAuthor = if (stroke.userId == uid) {
                            maskRawGoogleNameIfUnchanged(stroke.authorName, rawGoogleName)
                        } else {
                            sanitizeArtistName(stroke.authorName)
                        }
                        stroke.copy(authorName = displayAuthor)
                    }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Streams public wall strokes (`visibility == "public"`) read-only without requiring sign-in,
     * powering public Wall Gazer exploration while all writes remain strictly authenticated.
     */
    fun observePublicWallStrokesReadOnly(
        onError: ((Throwable) -> Unit)? = null
    ): Flow<List<WallStroke>> =
        db.collection("wall_strokes")
            .whereEqualTo("visibility", "public")
            .limit(600L)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    WallStroke::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).map { stroke ->
                    stroke.copy(authorName = sanitizeArtistName(stroke.authorName))
                }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                onError?.invoke(firestoreError ?: error)
                emit(emptyList())
            }

    /**
     * Bounded, resumable catch-up reader for `/wall_stroke_deletions/{strokeId}`.
     * Pages forward strictly after [startCursor] ordered by `deletedAt` ASC (single-field index),
     * mirroring Web's `docs/cloud-sync.js` `_fetchDeletionPages` 1:1.
     */
    private suspend fun fetchDeletionPages(
        startCursor: WallDeletionCursor,
        onPage: (suspend (Set<String>) -> Unit)? = null
    ): WallDeletionPageResult {
        val allRemoved = LinkedHashSet<String>()
        var maxCursor = startCursor
        var pageCursorDoc: DocumentSnapshot? = null
        val startTs = startCursor.toTimestamp()

        for (page in 0 until DELETION_FEED_MAX_PAGES) {
            var q: Query = db.collection(WALL_DELETIONS_COLLECTION)
                .whereGreaterThan("deletedAt", startTs)
                .orderBy("deletedAt", Query.Direction.ASCENDING)
            if (pageCursorDoc != null) {
                q = q.startAfter(pageCursorDoc)
            }
            val snap = q.limit(DELETION_FEED_PAGE_LIMIT).get().await()
            val docs = snap.documents

            val pageRemoved = LinkedHashSet<String>()
            var pageMaxCursor = maxCursor
            for (docSnap in docs) {
                val strokeId = (docSnap.getString("strokeId") ?: docSnap.id).trim()
                val serverTs = if (!docSnap.metadata.hasPendingWrites()) {
                    docSnap.getTimestamp(
                        "deletedAt",
                        DocumentSnapshot.ServerTimestampBehavior.NONE
                    )
                } else {
                    null
                }
                val tsCursor = WallDeletionCursor.fromTimestamp(serverTs)
                if (tsCursor != null && tsCursor > pageMaxCursor) {
                    pageMaxCursor = tsCursor
                }
                if (strokeId.isNotEmpty() && confirmedDeletedIds.markIfNew(strokeId)) {
                    pageRemoved.add(strokeId)
                    allRemoved.add(strokeId)
                }
            }

            if (pageMaxCursor > maxCursor) {
                maxCursor = pageMaxCursor
                deletionCursorStore.advance(maxCursor)
            }
            if (pageRemoved.isNotEmpty()) {
                onPage?.invoke(pageRemoved)
            }
            if (docs.size < DELETION_FEED_PAGE_LIMIT.toInt()) break
            pageCursorDoc = docs.lastOrNull()
        }

        return WallDeletionPageResult(
            removedIds = allRemoved,
            maxCursor = maxCursor
        )
    }

    /**
     * One-shot bounded, resumable sync of confirmed deletion tombstones strictly after the
     * persisted deletion cursor (or `sinceMs - 5s` fallback). Non-fatal on transient failure
     * so wall stroke delta reads are never blocked.
     */
    suspend fun fetchWallDeletionsOnce(sinceMs: Long = 0L): Set<String> {
        return try {
            val startCursor = deletionCursorStore.resolve(sinceMs)
            fetchDeletionPages(startCursor).removedIds
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Wall deletion one-shot sync unavailable; continuing stroke sync", e)
            emptySet()
        }
    }

    private suspend fun streamWallDeletions(
        fallbackSinceMs: Long,
        advanceToFallback: Boolean,
        onRemovedIds: suspend (Set<String>) -> Unit
    ) {
        try {
            var currentCursor = deletionCursorStore.resolve(
                fallbackSinceMs = fallbackSinceMs,
                advanceToFallback = advanceToFallback
            )

            while (currentCoroutineContext().isActive) {
                // 1. Bounded catch-up pagination (up to DELETION_FEED_MAX_PAGES x 250)
                val catchup = fetchDeletionPages(
                    startCursor = currentCursor,
                    onPage = { pageRemoved -> onRemovedIds(pageRemoved) }
                )
                val tailCursor = if (catchup.maxCursor > currentCursor) {
                    catchup.maxCursor
                } else {
                    currentCursor
                }

                // 2. Live tail listener strictly after tailCursor (limit 250, deletedAt ASC).
                // Processes ONLY ADDED/MODIFIED changes and rolls over cleanly if >= 250
                // tombstones accumulate in a single live session.
                var tailMaxCursor = tailCursor
                var rolloverCursor: WallDeletionCursor? = null
                db.collection(WALL_DELETIONS_COLLECTION)
                    .whereGreaterThan("deletedAt", tailCursor.toTimestamp())
                    .orderBy("deletedAt", Query.Direction.ASCENDING)
                    .limit(DELETION_FEED_PAGE_LIMIT)
                    .snapshots()
                    .takeWhile { snapshot ->
                        val newlyConfirmed = LinkedHashSet<String>()
                        var batchMaxCursor: WallDeletionCursor? = null

                        for (change in snapshot.documentChanges) {
                            if (change.type != DocumentChange.Type.ADDED &&
                                change.type != DocumentChange.Type.MODIFIED
                            ) {
                                continue
                            }
                            val docSnap = change.document
                            val strokeId = (docSnap.getString("strokeId") ?: docSnap.id).trim()
                            val serverTs = if (!docSnap.metadata.hasPendingWrites()) {
                                docSnap.getTimestamp(
                                    "deletedAt",
                                    DocumentSnapshot.ServerTimestampBehavior.NONE
                                )
                            } else {
                                null
                            }
                            val tsCursor = WallDeletionCursor.fromTimestamp(serverTs)
                            if (tsCursor != null && (batchMaxCursor == null || tsCursor > batchMaxCursor)) {
                                batchMaxCursor = tsCursor
                            }
                            if (strokeId.isNotEmpty() && confirmedDeletedIds.markIfNew(strokeId)) {
                                newlyConfirmed.add(strokeId)
                            }
                        }

                        if (batchMaxCursor != null) {
                            deletionCursorStore.advance(batchMaxCursor)
                            if (batchMaxCursor > tailMaxCursor) {
                                tailMaxCursor = batchMaxCursor
                            }
                        }
                        if (newlyConfirmed.isNotEmpty()) {
                            onRemovedIds(newlyConfirmed)
                        }

                        val shouldRollover = snapshot.documents.size >= DELETION_FEED_PAGE_LIMIT.toInt() &&
                            tailMaxCursor > tailCursor
                        if (shouldRollover) {
                            rolloverCursor = tailMaxCursor
                        }
                        !shouldRollover
                    }
                    .collect { }

                val nextCursor = rolloverCursor ?: break
                currentCursor = nextCursor
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Non-fatal: never disrupt the primary public wall stroke stream.
            Log.w(TAG, "Wall deletion feed unavailable; continuing stroke sync", e)
        }
    }

    /**
     * Ultra-low-read delta stream (`visibility == "public"` AND `createdAt > sinceMs - 5s`,
     * ordered by `createdAt DESC`, limit 250) paired with a bounded, resumable deletion tombstone
     * feed on `/wall_stroke_deletions`.
     *
     * - Applies ONLY `ADDED` and `MODIFIED` entries from `snapshot.documentChanges` instead of
     *   re-mapping and re-sorting all 250 documents on every snapshot.
     * - NEVER treats `DocumentChange.Type.REMOVED` from the rolling `limit(250)` query as a stroke
     *   deletion (query window eviction must never delete valid local artwork).
     * - Confirmed deletions (including historical moderator deletes outside the 250-stroke window)
     *   arrive exclusively via `/wall_stroke_deletions/{strokeId}` tombstones.
     */
    fun observePublicWallStrokesDelta(
        sinceMs: Long,
        forUserId: String? = null,
        limitCount: Long = WALL_DELTA_WINDOW_LIMIT,
        onError: ((Throwable) -> Unit)? = null
    ): Flow<WallStrokeDeltaBatch> = channelFlow {
        val safeSinceMs = (sinceMs - 5_000L).coerceAtLeast(0L)
        val cutoff = Timestamp(Date(safeSinceMs))
        val effectiveLimit = limitCount.coerceAtLeast(1L)

        val deletionJob = launch {
            streamWallDeletions(
                fallbackSinceMs = sinceMs,
                advanceToFallback = sinceMs <= 0L
            ) { removedIds ->
                if (removedIds.isNotEmpty()) {
                    send(
                        WallStrokeDeltaBatch(
                            addedOrModified = emptyList(),
                            removedIds = removedIds,
                            isBootstrap = false
                        )
                    )
                }
            }
        }

        var isFirstSnapshot = true
        var didCheckBackfill = false
        try {
            db.collection("wall_strokes")
                .whereEqualTo("visibility", "public")
                .whereGreaterThan("createdAt", cutoff)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(effectiveLimit)
                .snapshots()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    if (forUserId != null && auth.currentUser?.uid == forUserId && rootError is Exception) {
                        handleFirestoreError(rootError, OperationType.LIST, "wall_strokes")
                    }
                    onError?.invoke(rootError)
                }
                .collect { snapshot ->
                    val rawGoogleName = if (forUserId != null) auth.currentUser?.displayName else null
                    val changedStrokes = ArrayList<WallStroke>(snapshot.documentChanges.size)
                    for (change in snapshot.documentChanges) {
                        // Rolling-window REMOVED events are query window evictions, NOT deletions.
                        if (change.type != DocumentChange.Type.ADDED &&
                            change.type != DocumentChange.Type.MODIFIED
                        ) {
                            continue
                        }
                        val doc = change.document
                        if (doc.id.isBlank() || confirmedDeletedIds.contains(doc.id)) continue
                        val mapped = mapWallStrokeDocument(doc, forUserId, rawGoogleName) ?: continue
                        changedStrokes.add(mapped)
                    }
                    if (changedStrokes.size > 1) {
                        changedStrokes.sortBy { it.createdAt ?: Timestamp(0, 0) }
                    }
                    val emitInitial = isFirstSnapshot
                    isFirstSnapshot = false
                    if (changedStrokes.isNotEmpty() || emitInitial) {
                        send(
                            WallStrokeDeltaBatch(
                                addedOrModified = changedStrokes,
                                removedIds = emptySet(),
                                isBootstrap = false
                            )
                        )
                    }

                    if (!didCheckBackfill) {
                        didCheckBackfill = true
                        if (snapshot.documents.size >= effectiveLimit.toInt()) {
                            var cursor: DocumentSnapshot? = snapshot.documents.lastOrNull()
                            val maxBackfillPages = 12 // Up to 3,000 catch-up strokes max
                            for (page in 0 until maxBackfillPages) {
                                val pageCursor = cursor ?: break
                                val pageSnap = db.collection("wall_strokes")
                                    .whereEqualTo("visibility", "public")
                                    .whereGreaterThan("createdAt", cutoff)
                                    .orderBy("createdAt", Query.Direction.DESCENDING)
                                    .startAfter(pageCursor)
                                    .limit(effectiveLimit)
                                    .get()
                                    .await()
                                val pageStrokes = ArrayList<WallStroke>(pageSnap.documents.size)
                                for (doc in pageSnap.documents) {
                                    if (doc.id.isBlank() || confirmedDeletedIds.contains(doc.id)) continue
                                    val mapped = mapWallStrokeDocument(doc, forUserId, rawGoogleName) ?: continue
                                    pageStrokes.add(mapped)
                                }
                                if (pageStrokes.size > 1) {
                                    pageStrokes.sortBy { it.createdAt ?: Timestamp(0, 0) }
                                }
                                if (pageStrokes.isNotEmpty()) {
                                    send(
                                        WallStrokeDeltaBatch(
                                            addedOrModified = pageStrokes,
                                            removedIds = emptySet(),
                                            isBootstrap = false
                                        )
                                    )
                                }
                                if (pageSnap.documents.size < effectiveLimit.toInt()) break
                                cursor = pageSnap.documents.lastOrNull()
                            }
                        }
                    }
                }
        } finally {
            deletionJob.cancel()
        }
    }

    /**
     * One-shot delta fetch when `sinceMs > 0` (1 read when idle, paginated if >250 strokes arrived,
     * plus bounded catch-up of `/wall_stroke_deletions`), or one-time bootstrap fetch (up to 1,200
     * strokes) when neither local cache nor CDN `wall-seed.json` is available yet.
     */
    suspend fun fetchPublicWallStrokesDeltaOnce(
        sinceMs: Long = 0L,
        forUserId: String? = null,
        limitCount: Long = WALL_DELTA_WINDOW_LIMIT
    ): Result<WallStrokeDeltaBatch> {
        val path = "wall_strokes"
        return try {
            val isBootstrap = sinceMs <= 0L
            val rawGoogleName = if (forUserId != null) auth.currentUser?.displayName else null
            val effectiveLimit = limitCount.coerceAtLeast(1L)
            if (isBootstrap) {
                val snapshot = db.collection("wall_strokes")
                    .whereEqualTo("visibility", "public")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(WALL_GLOBAL_BOOTSTRAP_LIMIT)
                    .get()
                    .await()
                val list = ArrayList<WallStroke>(snapshot.documents.size)
                for (doc in snapshot.documents) {
                    if (doc.id.isBlank() || confirmedDeletedIds.contains(doc.id)) continue
                    val mapped = mapWallStrokeDocument(doc, forUserId, rawGoogleName) ?: continue
                    list.add(mapped)
                }
                if (list.size > 1) {
                    list.sortBy { it.createdAt ?: Timestamp(0, 0) }
                }
                // Advance deletion cursor to "now - 5s" on fresh bootstrap so ancient tombstones
                // are not unnecessarily replayed before live sync attaches.
                deletionCursorStore.resolve(
                    fallbackSinceMs = System.currentTimeMillis(),
                    advanceToFallback = true
                )
                return Result.success(
                    WallStrokeDeltaBatch(
                        addedOrModified = list,
                        removedIds = emptySet(),
                        isBootstrap = true
                    )
                )
            }

            val cutoff = Timestamp(Date((sinceMs - 5_000L).coerceAtLeast(0L)))
            val byId = LinkedHashMap<String, WallStroke>()
            var cursor: DocumentSnapshot? = null
            val maxPages = 12 // Up to 3,000 catch-up strokes max
            for (page in 0 until maxPages) {
                var q: Query = db.collection("wall_strokes")
                    .whereEqualTo("visibility", "public")
                    .whereGreaterThan("createdAt", cutoff)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                if (cursor != null) {
                    q = q.startAfter(cursor)
                }
                val snapshot = q.limit(effectiveLimit).get().await()
                for (doc in snapshot.documents) {
                    if (doc.id.isBlank() || confirmedDeletedIds.contains(doc.id)) continue
                    val mapped = mapWallStrokeDocument(doc, forUserId, rawGoogleName) ?: continue
                    if (mapped.id.isNotBlank()) byId[mapped.id] = mapped
                }
                if (snapshot.documents.size < effectiveLimit.toInt()) break
                cursor = snapshot.documents.lastOrNull()
            }
            val removedIds = fetchWallDeletionsOnce(sinceMs)
            for (removedId in removedIds) {
                byId.remove(removedId)
            }
            val list = byId.values.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            Result.success(
                WallStrokeDeltaBatch(
                    addedOrModified = list,
                    removedIds = removedIds,
                    isBootstrap = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    /**
     * One-shot fetch of public strokes used when the user disables Live Wall Sync
     * (Slow Connection Mode / manual refresh) to save background bandwidth.
     */
    suspend fun fetchPublicWallStrokesOnce(
        forUserId: String? = null,
        limitCount: Long = WALL_GLOBAL_BOOTSTRAP_LIMIT
    ): Result<List<WallStroke>> {
        val path = "wall_strokes"
        return try {
            val snapshot = db.collection("wall_strokes")
                .whereEqualTo("visibility", "public")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .get()
                .await()
            val rawGoogleName = auth.currentUser?.displayName
            val list = snapshot.toObjects(
                WallStroke::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).map { stroke ->
                val displayAuthor = if (forUserId != null && stroke.userId == forUserId) {
                    maskRawGoogleNameIfUnchanged(stroke.authorName, rawGoogleName)
                } else {
                    sanitizeArtistName(stroke.authorName)
                }
                stroke.copy(authorName = displayAuthor)
            }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    /**
     * One-shot sector-chunked fetch (`visibility == "public"` AND `chunkId == chunkId`) so older
     * neighborhoods remain loadable on demand even after the global live horizon exceeds 600 strokes.
     * Uses two single-field equality filters with client-side timestamp sort to avoid composite index errors.
     */
    suspend fun fetchSectorStrokes(
        chunkId: String,
        forUserId: String? = null,
        limitCount: Long = 250L
    ): Result<List<WallStroke>> {
        val path = "wall_strokes"
        return try {
            require(chunkId.isNotBlank()) { "Sector chunkId must not be blank." }
            val snapshot = db.collection("wall_strokes")
                .whereEqualTo("visibility", "public")
                .whereEqualTo("chunkId", chunkId)
                .limit(limitCount)
                .get()
                .await()
            val rawGoogleName = if (forUserId != null) auth.currentUser?.displayName else null
            val list = snapshot.toObjects(
                WallStroke::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).map { stroke ->
                val displayAuthor = if (forUserId != null && stroke.userId == forUserId) {
                    maskRawGoogleNameIfUnchanged(stroke.authorName, rawGoogleName)
                } else {
                    sanitizeArtistName(stroke.authorName)
                }
                stroke.copy(authorName = displayAuthor)
            }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    /**
     * Live snapshot stream scoped to a single focused sector (`visibility == "public"` AND `chunkId == chunkId`),
     * keeping real-time ink visible in deep or historic neighborhoods beyond the global horizon.
     */
    fun observeSectorStrokes(
        chunkId: String,
        forUserId: String? = null,
        limitCount: Long = 250L
    ): Flow<List<WallStroke>> =
        db.collection("wall_strokes")
            .whereEqualTo("visibility", "public")
            .whereEqualTo("chunkId", chunkId)
            .limit(limitCount)
            .snapshots()
            .map { snapshot ->
                val rawGoogleName = if (forUserId != null) auth.currentUser?.displayName else null
                snapshot.toObjects(
                    WallStroke::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).map { stroke ->
                    val displayAuthor = if (forUserId != null && stroke.userId == forUserId) {
                        maskRawGoogleNameIfUnchanged(stroke.authorName, rawGoogleName)
                    } else {
                        sanitizeArtistName(stroke.authorName)
                    }
                    stroke.copy(authorName = displayAuthor)
                }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && forUserId != null && auth.currentUser?.uid == forUserId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, "wall_strokes")
                }
                emit(emptyList())
            }

    fun observeSavedCorners(userId: String): Flow<List<SavedCorner>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user saved corners stream." }
        val path = "users/$userId/bookmarks"
        emitAll(
            db.collection("users").document(userId).collection("bookmarks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedCorner::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun addSavedCorner(
        userId: String,
        label: String,
        x: Float,
        y: Float,
        zoom: Float
    ): Result<String> {
        var path = "users/$userId/bookmarks"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user bookmark create." }
            val clampedX = x.toDouble().coerceIn(-999_000.0, 999_000.0)
            val clampedY = y.toDouble().coerceIn(-999_000.0, 999_000.0)
            val clampedZoom = zoom.toDouble().coerceIn(0.15, 8.0)
            val chunkId = WallSectorMath.chunkIdFor(clampedX.toFloat(), clampedY.toFloat())
            val cleanLabel = label.trim().replace(Regex("\\s+"), " ").take(32)
                .ifEmpty { "Sector (${WallSectorMath.sectorCoord(clampedX.toFloat())}, ${WallSectorMath.sectorCoord(clampedY.toFloat())})" }
            val ref = db.collection("users").document(userId).collection("bookmarks").document()
            path = ref.path
            val payload = mapOf(
                "label" to cleanLabel,
                "x" to clampedX,
                "y" to clampedY,
                "zoom" to clampedZoom,
                "chunkId" to chunkId,
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedCorner(userId: String, bookmarkId: String): Result<Unit> {
        val path = "users/$userId/bookmarks/$bookmarkId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user bookmark delete." }
            require(bookmarkId.isNotBlank()) { "Bookmark ID must not be blank." }
            db.collection("users").document(userId)
                .collection("bookmarks").document(bookmarkId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Scoped admire lookup for a single inspected public stroke (P2 optimization, mirrors Web).
     * - Runs a server-side COUNT() aggregation on `visibility == "public" && strokeId == strokeId`
     *   (1 Firestore read per 1,000 admires).
     * - When signed in and inspecting another artist's stroke, performs a 1-read point lookup on
     *   `wall_admires/{strokeId}__{currentUserId}` to determine `admiredByMe`.
     * Total cost: 1 read (guest or own stroke) or 2 reads (signed-in inspecting another artist's stroke),
     * replacing the old 250-read global collection fetch and staying accurate beyond 250 total admires.
     */
    suspend fun fetchStrokeAdmireSummary(
        strokeId: String,
        currentUserId: String? = null,
        strokeAuthorId: String? = null
    ): Result<StrokeAdmireSummary> {
        val cleanStrokeId = strokeId.trim()
        if (cleanStrokeId.isBlank() || cleanStrokeId.startsWith("loc_")) {
            return Result.success(StrokeAdmireSummary(cleanStrokeId, count = 0, admiredByMe = false))
        }
        val path = "wall_admires"
        return try {
            val shouldCheckMine = !currentUserId.isNullOrBlank() && strokeAuthorId != currentUserId
            val summary = coroutineScope {
                val countDeferred = async {
                    db.collection("wall_admires")
                        .whereEqualTo("visibility", "public")
                        .whereEqualTo("strokeId", cleanStrokeId)
                        .count()
                        .get(AggregateSource.SERVER)
                        .await()
                        .count
                        .coerceAtLeast(0L)
                        .toInt()
                }
                val mineDeferred = if (shouldCheckMine) {
                    async {
                        val admireId = "${cleanStrokeId}__$currentUserId"
                        db.collection("wall_admires")
                            .document(admireId)
                            .get()
                            .await()
                            .exists()
                    }
                } else {
                    null
                }
                val rawCount = countDeferred.await()
                val admiredByMe = mineDeferred?.await() ?: false
                StrokeAdmireSummary(
                    strokeId = cleanStrokeId,
                    count = if (admiredByMe) max(1, rawCount) else rawCount,
                    admiredByMe = admiredByMe
                )
            }
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    /**
     * Scoped received-admire count for a single artist's Studio badge (P2 optimization, mirrors Web).
     * Runs a server-side COUNT() aggregation on `visibility == "public" && strokeAuthorId == artistUserId`
     * (1 Firestore read per 1,000 received admires), replacing the old 250-read global collection fetch.
     */
    suspend fun fetchArtistReceivedAdmireCount(artistUserId: String): Result<Int> {
        val cleanUid = artistUserId.trim()
        if (cleanUid.isBlank()) return Result.success(0)
        val path = "wall_admires"
        return try {
            val count = db.collection("wall_admires")
                .whereEqualTo("visibility", "public")
                .whereEqualTo("strokeAuthorId", cleanUid)
                .count()
                .get(AggregateSource.SERVER)
                .await()
                .count
                .coerceAtLeast(0L)
                .toInt()
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAdmireStroke(
        userId: String,
        stroke: WallStroke,
        currentlyAdmired: Boolean
    ): Result<Boolean> {
        val admireId = "${stroke.id}__$userId"
        val path = "wall_admires/$admireId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user admire write." }
            require(stroke.id.isNotBlank()) { "Stroke ID is required." }
            require(stroke.userId != userId) { "Artists cannot admire their own stroke." }
            val ref = db.collection("wall_admires").document(admireId)
            val existingSnap = ref.get().await()
            if (existingSnap.exists()) {
                ref.delete().await()
                Result.success(false)
            } else if (currentlyAdmired) {
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to userId,
                    "strokeId" to stroke.id,
                    "strokeAuthorId" to stroke.userId,
                    "visibility" to "public",
                    "createdAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (currentlyAdmired) OperationType.DELETE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureUserProfile(userId: String, initialDisplayName: String): Result<UserProfile> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile initialization." }
            val docRef = db.collection("users").document(userId)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val existing = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existing != null) {
                    val maskedName = maskRawGoogleNameIfUnchanged(
                        storedName = existing.artistName,
                        rawGoogleName = auth.currentUser?.displayName
                    )
                    if (existing.artistName != maskedName) {
                        runCatching {
                            docRef.update(
                                mapOf(
                                    "artistName" to maskedName,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                    return Result.success(existing.copy(artistName = maskedName))
                }
            }

            val cleanName = formatDefaultGoogleName(initialDisplayName)
            val currentBucket = QuotaClock.currentHourBucket()
            val payload = mapOf(
                "userId" to userId,
                "artistName" to cleanName,
                "totalStrokes" to 0L,
                "activeDays" to 0L,
                "currentStreak" to 0L,
                "longestStreak" to 0L,
                "lastActiveDay" to "",
                "hourBucket" to currentBucket,
                "strokesThisHour" to 0L,
                "selectedTool" to DrawingTool.GRAPHITE_PENCIL.id,
                "selectedColor" to AtelierPalette.defaultColorArgb,
                "lastViewportX" to 0.0,
                "lastViewportY" to 0.0,
                "lastViewportZoom" to 1.0,
                "blockedUserIds" to emptyList<String>(),
                "guidelinesAccepted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                UserProfile(
                    id = userId,
                    userId = userId,
                    artistName = cleanName,
                    hourBucket = currentBucket
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun commitStroke(
        userId: String,
        profile: UserProfile,
        tool: DrawingTool,
        colorArgb: Long,
        strokeWidth: Float,
        opacity: Float,
        rawPoints: List<StrokePoint>,
        seed: Long,
        blendMode: StrokeBlendMode = StrokeBlendMode.NORMAL,
        stencil: StencilMask? = null
    ): Result<String> {
        var logPath = "wall_strokes"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user stroke commit." }
            require(tool.isUnlocked(profile.totalStrokes, profile.activeDays)) {
                "${tool.displayName} is not unlocked yet."
            }

            val nowMillis = System.currentTimeMillis()
            val currentBucket = QuotaClock.currentHourBucket(nowMillis)
            val currentHourlyCount = profile.effectiveStrokesInBucket(currentBucket)
            val maxHourly = profile.maxStrokesPerHour
            require(currentHourlyCount < maxHourly) {
                "Hourly stroke limit ($maxHourly/hr) reached."
            }

            val points = StrokeSimplifier.prepareForPersistence(rawPoints)
            require(points.size in 2..StrokeSimplifier.MAX_POINTS) {
                "Stroke must contain between 2 and ${StrokeSimplifier.MAX_POINTS} points."
            }

            val pointsX = points.map { it.x.toDouble() }
            val pointsY = points.map { it.y.toDouble() }
            val pointsP = StrokeSimplifier.extractPressureList(points)
            var minX = Double.POSITIVE_INFINITY
            var minY = Double.POSITIVE_INFINITY
            var maxX = Double.NEGATIVE_INFINITY
            var maxY = Double.NEGATIVE_INFINITY
            for (p in points) {
                minX = min(minX, p.x.toDouble())
                minY = min(minY, p.y.toDouble())
                maxX = max(maxX, p.x.toDouble())
                maxY = max(maxY, p.y.toDouble())
            }

            val chunkId = WallSectorMath.chunkIdFor(points.first().x, points.first().y)
            val strokeRef = db.collection("wall_strokes").document()
            logPath = strokeRef.path

            val todayUtc = QuotaClock.utcDateString(nowMillis)
            val yesterdayUtc = QuotaClock.yesterdayUtcDateString(nowMillis)
            val isNewDay = profile.lastActiveDay != todayUtc
            val newActiveDays = if (isNewDay) profile.activeDays + 1L else profile.activeDays
            val newStreak = when {
                profile.lastActiveDay == todayUtc -> max(1L, profile.currentStreak)
                profile.lastActiveDay == yesterdayUtc -> profile.currentStreak + 1L
                else -> 1L
            }
            val newLongestStreak = max(profile.longestStreak, newStreak)
            val newTotalStrokes = profile.totalStrokes + 1L
            val newStrokesThisHour = (currentHourlyCount + 1).toLong()

            val strokePayload = buildMap<String, Any> {
                put("userId", userId)
                put("authorName", sanitizeArtistName(profile.artistName))
                put("visibility", "public")
                put("toolId", tool.id)
                put("colorArgb", colorArgb)
                put("strokeWidth", strokeWidth.toDouble().coerceIn(1.0, 60.0))
                put("opacity", opacity.toDouble().coerceIn(0.1, 1.0))
                put("blendMode", blendMode.id)
                if (stencil != null) {
                    put("stencil", stencil.toFirestoreMap())
                }
                put("seed", seed)
                put("chunkId", chunkId)
                put("pointsX", pointsX)
                put("pointsY", pointsY)
                if (pointsP != null && !pointsPRejectedByRules) {
                    put("pointsP", pointsP)
                }
                put("minX", minX)
                put("minY", minY)
                put("maxX", maxX)
                put("maxY", maxY)
                put("createdAt", FieldValue.serverTimestamp())
            }

            val userRef = db.collection("users").document(userId)
            val profileUpdate = mapOf(
                "totalStrokes" to newTotalStrokes,
                "activeDays" to newActiveDays,
                "currentStreak" to newStreak,
                "longestStreak" to newLongestStreak,
                "lastActiveDay" to todayUtc,
                "hourBucket" to currentBucket,
                "strokesThisHour" to newStrokesThisHour,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            try {
                val batch = db.batch()
                batch.set(strokeRef, strokePayload)
                batch.update(userRef, profileUpdate)
                batch.commit().await()
            } catch (err: FirebaseFirestoreException) {
                if (strokePayload.containsKey("pointsP") && err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    pointsPRejectedByRules = true
                    val fallbackBatch = db.batch()
                    fallbackBatch.set(strokeRef, strokePayload - "pointsP")
                    fallbackBatch.update(userRef, profileUpdate)
                    fallbackBatch.commit().await()
                } else {
                    throw err
                }
            }

            Result.success(strokeRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logPath)
            Result.failure(e)
        }
    }

    suspend fun undoStroke(
        userId: String,
        strokeId: String,
        profile: UserProfile
    ): Result<Unit> {
        val strokePath = "wall_strokes/$strokeId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user undo." }
            require(strokeId.isNotBlank()) { "Stroke ID must not be blank." }

            val currentBucket = QuotaClock.currentHourBucket()
            val updatedHourly = if (profile.hourBucket == currentBucket) {
                (profile.strokesThisHour - 1L).coerceAtLeast(0L)
            } else {
                0L
            }
            val updatedTotal = (profile.totalStrokes - 1L).coerceAtLeast(0L)

            val strokeRef = db.collection("wall_strokes").document(strokeId)
            val tombstoneRef = deletionDocRef(strokeId)
            val userRef = db.collection("users").document(userId)

            val batch = db.batch()
            batch.delete(strokeRef)
            batch.set(tombstoneRef, buildDeletionRecord(strokeId, uid, DELETION_REASON_UNDO))
            batch.update(
                userRef,
                mapOf(
                    "totalStrokes" to updatedTotal,
                    "hourBucket" to currentBucket,
                    "strokesThisHour" to updatedHourly,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            confirmedDeletedIds.record(strokeId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, strokePath)
            Result.failure(e)
        }
    }

    suspend fun syncPreferencesAndViewport(
        userId: String,
        artistName: String? = null,
        selectedTool: DrawingTool,
        selectedColor: Long,
        viewportX: Float,
        viewportY: Float,
        viewportZoom: Float
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user preference sync." }

            val updates = mutableMapOf<String, Any>(
                "selectedTool" to selectedTool.id,
                "selectedColor" to selectedColor,
                "lastViewportX" to viewportX.toDouble().coerceIn(-999_000.0, 999_000.0),
                "lastViewportY" to viewportY.toDouble().coerceIn(-999_000.0, 999_000.0),
                "lastViewportZoom" to viewportZoom.toDouble().coerceIn(0.15, 8.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!artistName.isNullOrBlank()) {
                updates["artistName"] = sanitizeArtistName(artistName)
            }

            db.collection("users").document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptCommunityGuidelines(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user guidelines acceptance." }
            db.collection("users").document(userId).update(
                mapOf(
                    "guidelinesAccepted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBlockedUsers(userId: String, blockedUserIds: List<String>): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user block list update." }
            val cleaned = blockedUserIds
                .asSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != userId }
                .distinct()
                .take(200)
                .toList()
            db.collection("users").document(userId).update(
                mapOf(
                    "blockedUserIds" to cleaned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitWallReport(
        reporterId: String,
        reportedUserId: String,
        reportedAuthorName: String,
        strokeId: String,
        chunkId: String,
        reason: ReportReason,
        details: String
    ): Result<Unit> {
        var path = "wall_reports"
        return try {
            val uid = requireUserId()
            check(uid == reporterId) { "Refusing spoofed reporter UID." }
            require(reportedUserId != reporterId) { "You cannot report your own artwork." }
            val reportRef = db.collection("wall_reports").document()
            path = reportRef.path
            val payload = mapOf(
                "reporterId" to reporterId,
                "reportedUserId" to reportedUserId,
                "reportedAuthorName" to sanitizeArtistName(reportedAuthorName),
                "strokeId" to strokeId,
                "chunkId" to chunkId,
                "reason" to reason.id,
                "details" to details.trim().take(300),
                "createdAt" to FieldValue.serverTimestamp()
            )
            reportRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserData(userId: String): Result<Unit> {
        var path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user account data deletion." }

            // 1. Delete all wall strokes authored by this user with atomic tombstones in small
            // chunks (<= 6 strokes/batch) so non-moderator rule lookups stay well under Firestore's
            // 20-document batch access limit.
            path = "wall_strokes"
            val myStrokes = db.collection("wall_strokes")
                .whereEqualTo("userId", userId)
                .get()
                .await()
            for (chunk in myStrokes.documents.chunked(OWNER_DELETION_BATCH_SIZE)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                    batch.set(
                        deletionDocRef(doc.id),
                        buildDeletionRecord(doc.id, uid, DELETION_REASON_ACCOUNT_DELETE)
                    )
                }
                batch.commit().await()
                for (doc in chunk) {
                    confirmedDeletedIds.record(doc.id)
                }
            }

            // 2. Delete all moderation reports submitted by this user
            path = "wall_reports"
            val myReports = db.collection("wall_reports")
                .whereEqualTo("reporterId", userId)
                .get()
                .await()
            for (chunk in myReports.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }

            // 3. Delete all admires placed by this user
            path = "wall_admires"
            val myAdmires = db.collection("wall_admires")
                .whereEqualTo("userId", userId)
                .get()
                .await()
            for (chunk in myAdmires.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }

            // 4. Delete all saved corners under users/{userId}/bookmarks
            path = "users/$userId/bookmarks"
            val myBookmarks = db.collection("users").document(userId)
                .collection("bookmarks")
                .get()
                .await()
            for (chunk in myBookmarks.documents.chunked(400)) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }

            // 5. Delete user profile document
            path = "users/$userId"
            db.collection("users").document(userId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Observes the signed-in user's server-authorized staff role.
     * Bootstrap super-admin email (verified via Google Sign-In) is always ADMIN;
     * otherwise listens to /staff_roles/{uid}.
     */
    fun observeMyStaffRole(userId: String): Flow<StaffRole> = flow {
        val currentUser = auth.currentUser
        if (currentUser == null || currentUser.uid != userId) {
            emit(StaffRole.NONE)
            return@flow
        }
        val isBootstrapAdmin = currentUser.email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) &&
            currentUser.isEmailVerified
        if (isBootstrapAdmin) {
            emit(StaffRole.ADMIN)
            return@flow
        }
        emitAll(
            db.collection("staff_roles").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) StaffRole.NONE
                    else StaffRole.fromId(snap.getString("role"))
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(StaffRole.NONE)
                }
        )
    }

    fun observeAllWallReports(): Flow<List<WallReportItem>> = flow {
        val uid = requireUserId()
        val path = "wall_reports"
        emitAll(
            db.collection("wall_reports")
                .limit(200L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WallReportItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    fun observeAllArtistProfiles(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection("users")
                .limit(200L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { profile ->
                        profile.copy(
                            userId = profile.userId.ifBlank { profile.id },
                            artistName = sanitizeArtistName(profile.artistName)
                        )
                    }.sortedWith(
                        compareByDescending<UserProfile> { it.userId == uid }
                            .thenByDescending { it.totalStrokes }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    fun observeStaffRoles(): Flow<List<StaffMember>> = flow {
        val uid = requireUserId()
        val path = "staff_roles"
        emitAll(
            db.collection("staff_roles")
                .limit(100L)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StaffMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.artistName.lowercase() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun fetchArtistAlertStatus(): Result<ArtistAlertStatus?> {
        val path = "wall_meta/artist_alerts"
        return try {
            requireUserId()
            val snap = db.collection("wall_meta").document("artist_alerts").get().await()
            if (!snap.exists()) {
                Result.success(null)
            } else {
                val rawList = (snap.get("notifiedUserIds") as? List<*>)
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                Result.success(
                    ArtistAlertStatus(
                        id = snap.id,
                        notifiedUserIds = rawList,
                        lastCheckedAt = snap.getString("lastCheckedAt").orEmpty(),
                        lastNotifiedArtistName = snap.getString("lastNotifiedArtistName").orEmpty(),
                        alertRecipient = snap.getString("alertRecipient").orEmpty()
                            .ifBlank { PUBLIC_CONTACT_EMAIL }
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun moderatorDeleteStroke(strokeId: String): Result<Unit> {
        val path = "wall_strokes/$strokeId"
        return try {
            val actorUid = requireUserId()
            require(strokeId.isNotBlank()) { "Stroke ID must not be blank." }
            val batch = db.batch()
            batch.delete(db.collection("wall_strokes").document(strokeId))
            batch.set(
                deletionDocRef(strokeId),
                buildDeletionRecord(strokeId, actorUid, DELETION_REASON_MOD_DELETE)
            )
            batch.commit().await()
            confirmedDeletedIds.record(strokeId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStrokesByIds(
        strokeIds: List<String>,
        reason: String = DELETION_REASON_OWNER_DELETE
    ): Result<List<String>> {
        val unique = strokeIds.filter { it.isNotBlank() }.distinct()
        if (unique.isEmpty()) return Result.success(emptyList())
        val path = "wall_strokes"
        val safeReason = if (reason in ALLOWED_DELETION_REASONS) reason else DELETION_REASON_OWNER_DELETE
        return try {
            val actorUid = requireUserId()
            // Chunk by 6 so owner tombstone rule checks (2 lookups per stroke) stay well under
            // Firestore's 20-lookup batch cap.
            for (chunk in unique.chunked(OWNER_DELETION_BATCH_SIZE)) {
                val batch = db.batch()
                for (id in chunk) {
                    batch.delete(db.collection("wall_strokes").document(id))
                    batch.set(
                        deletionDocRef(id),
                        buildDeletionRecord(id, actorUid, safeReason)
                    )
                }
                batch.commit().await()
                for (id in chunk) {
                    confirmedDeletedIds.record(id)
                }
            }
            Result.success(unique)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun moderatorDeleteArtistStrokes(
        targetUserId: String,
        maxCount: Int = 50
    ): Result<List<String>> {
        val path = "wall_strokes"
        return try {
            val actorUid = requireUserId()
            require(targetUserId.isNotBlank()) { "Target user ID is required." }
            val querySnap = db.collection("wall_strokes")
                .whereEqualTo("visibility", "public")
                .whereEqualTo("userId", targetUserId)
                .limit(maxCount.toLong().coerceIn(1L, 100L))
                .get()
                .await()
            val deletedIds = querySnap.documents.map { it.id }
            if (deletedIds.isNotEmpty()) {
                val batch = db.batch()
                for (doc in querySnap.documents) {
                    batch.delete(doc.reference)
                    batch.set(
                        deletionDocRef(doc.id),
                        buildDeletionRecord(doc.id, actorUid, DELETION_REASON_MOD_DELETE)
                    )
                }
                batch.commit().await()
                for (id in deletedIds) {
                    confirmedDeletedIds.record(id)
                }
            }
            Result.success(deletedIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun moderatorDismissReport(reportId: String): Result<Unit> {
        val path = "wall_reports/$reportId"
        return try {
            requireUserId()
            require(reportId.isNotBlank()) { "Report ID must not be blank." }
            db.collection("wall_reports").document(reportId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateUserQuota(
        targetUserId: String,
        extraHourlyQuota: Long? = null,
        resetCurrentHour: Boolean = false
    ): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            require(targetUserId.isNotBlank()) { "Target user ID is required." }
            val userRef = db.collection("users").document(targetUserId)
            val currentBucket = QuotaClock.currentHourBucket()
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val clampedExtra = extraHourlyQuota?.coerceIn(0L, MAX_EXTRA_HOURLY_QUOTA.toLong())
            if (clampedExtra != null) {
                updates["extraHourlyQuota"] = clampedExtra
            }
            if (resetCurrentHour) {
                updates["hourBucket"] = currentBucket
                updates["strokesThisHour"] = 0L
            } else if (clampedExtra != null) {
                // Firestore rules enforce strokesThisHour <= 30 + extraHourlyQuota on every update.
                // Roll over stale hours to 0 or clamp the active hour to the new cap when lowering quota.
                val snap = userRef.get().await()
                if (snap.exists()) {
                    val nextCap = MAX_STROKES_PER_HOUR.toLong() + clampedExtra
                    val storedBucket = snap.getLong("hourBucket") ?: 0L
                    val storedUsed = (snap.getLong("strokesThisHour") ?: 0L).coerceAtLeast(0L)
                    if (storedBucket != currentBucket && storedUsed > nextCap) {
                        updates["hourBucket"] = currentBucket
                        updates["strokesThisHour"] = 0L
                    } else if (storedUsed > nextCap) {
                        updates["strokesThisHour"] = nextCap
                    }
                }
            }
            userRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSetStaffRole(
        targetUserId: String,
        artistName: String,
        role: StaffRole
    ): Result<Unit> {
        val path = "staff_roles/$targetUserId"
        return try {
            val adminUid = requireUserId()
            require(targetUserId.isNotBlank()) { "Target user ID is required." }
            val ref = db.collection("staff_roles").document(targetUserId)
            if (role == StaffRole.NONE) {
                ref.delete().await()
            } else {
                val existing = ref.get().await()
                val cleanName = sanitizeArtistName(artistName)
                if (existing.exists()) {
                    ref.update(
                        mapOf(
                            "role" to role.id,
                            "artistName" to cleanName,
                            "grantedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    ref.set(
                        mapOf(
                            "userId" to targetUserId,
                            "role" to role.id,
                            "artistName" to cleanName,
                            "grantedBy" to adminUid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (role == StaffRole.NONE) OperationType.DELETE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "WallRepository"
        const val PUBLIC_CONTACT_EMAIL = "projects@steltzdesign.com"
        const val BOOTSTRAP_ADMIN_EMAIL = "davidsteltz@gmail.com"
        const val WALL_GLOBAL_BOOTSTRAP_LIMIT = 1200L

        // Run 2B deletion/tombstone contract (1:1 parity with docs/cloud-sync.js & firestore.rules)
        const val WALL_DELETIONS_COLLECTION = "wall_stroke_deletions"
        const val WALL_DELTA_WINDOW_LIMIT = 250L
        const val DELETION_FEED_PAGE_LIMIT = 250L
        const val DELETION_FEED_MAX_PAGES = 8
        const val DELETION_CURSOR_PREFS_NAME = "pubwall_sync_state"
        const val DELETION_CURSOR_STORAGE_KEY = "pubwall_deletion_cursor_v1"
        const val OWNER_DELETION_BATCH_SIZE = 6
        const val MAX_CONFIRMED_DELETED_CACHE = 4000
        const val DELETION_REASON_UNDO = "undo"
        const val DELETION_REASON_OWNER_DELETE = "owner_delete"
        const val DELETION_REASON_MOD_DELETE = "mod_delete"
        const val DELETION_REASON_ACCOUNT_DELETE = "account_delete"
        val ALLOWED_DELETION_REASONS: Set<String> = setOf(
            DELETION_REASON_UNDO,
            DELETION_REASON_OWNER_DELETE,
            DELETION_REASON_MOD_DELETE,
            DELETION_REASON_ACCOUNT_DELETE
        )

        fun formatDefaultGoogleName(raw: String?): String {
            return ArtistNameFormatter.toFirstNameLastInitial(raw, fallback = "Wall Artist")
        }

        fun sanitizeArtistName(raw: String?): String {
            val trimmed = raw?.trim().orEmpty().replace(Regex("\\s+"), " ")
            return when {
                trimmed.isEmpty() -> "Wall Artist"
                trimmed.length > 40 -> trimmed.take(40)
                else -> trimmed
            }
        }

        fun maskRawGoogleNameIfUnchanged(storedName: String?, rawGoogleName: String?): String {
            val cleanStored = sanitizeArtistName(storedName)
            val cleanGoogle = rawGoogleName?.trim().orEmpty().replace(Regex("\\s+"), " ")
            if (cleanGoogle.isNotEmpty() && cleanStored.equals(cleanGoogle, ignoreCase = true)) {
                return formatDefaultGoogleName(cleanGoogle)
            }
            return cleanStored
        }
    }
}
