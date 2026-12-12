package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.Date
import java.util.Locale

/**
 * Firestore data layer for PubWall Private Studios:
 * - Member-isolated infinite private walls (/private_studios/{studioId})
 * - Delta-synced private strokes (/private_studios/{studioId}/strokes/{strokeId})
 * - Shared studio bookmarks (/private_studios/{studioId}/bookmarks/{bookmarkId})
 * - Secret invite code lookup (/studio_invites/{inviteCode})
 * - Admin lease slot & 90-day read-only grace period controls
 */
class PrivateStudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    @Volatile
    private var pointsPRejectedByRules: Boolean = false

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Sign in with Google to access Private Studios." }
        return uid
    }

    fun observeMyStudios(userId: String): Flow<List<PrivateStudio>> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "private_studios"
        emitAll(
            db.collection("private_studios")
                .whereArrayContains("memberIds", uid)
                .limit(50L)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        PrivateStudio::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<PrivateStudio> { it.ownerId == uid }
                            .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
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

    fun observeAllStudiosForAdmin(): Flow<List<PrivateStudio>> = flow {
        val uid = requireUserId()
        val path = "private_studios"
        emitAll(
            db.collection("private_studios")
                .limit(100L)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        PrivateStudio::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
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

    fun observeStudioStrokesDelta(
        studioId: String,
        sinceMs: Long,
        bootstrapLimit: Long = STUDIO_STROKE_BOOTSTRAP_LIMIT
    ): Flow<WallStrokeDeltaBatch> = callbackFlow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || studioId.isBlank()) {
            close()
            return@callbackFlow
        }
        val path = "private_studios/$studioId/strokes"
        val isBootstrap = sinceMs <= 0L
        val baseCol = db.collection("private_studios").document(studioId).collection("strokes")
        val query = if (!isBootstrap) {
            val cutoff = Timestamp(Date((sinceMs - 5_000L).coerceAtLeast(0L)))
            baseCol
                .whereGreaterThan("createdAt", cutoff)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(bootstrapLimit)
        } else {
            baseCol
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(bootstrapLimit)
        }

        var firstEvent = true
        val reg = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                close(error)
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener

            val addedOrModified = ArrayList<WallStroke>()
            val removedIds = LinkedHashSet<String>()
            if (firstEvent && isBootstrap) {
                for (doc in snapshot.documents) {
                    doc.toObject(
                        WallStroke::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )?.let { addedOrModified.add(it) }
                }
            } else {
                for (change in snapshot.documentChanges) {
                    when (change.type) {
                        DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                            change.document.toObject(
                                WallStroke::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )?.let { addedOrModified.add(it) }
                        }
                        DocumentChange.Type.REMOVED -> {
                            removedIds.add(change.document.id)
                        }
                    }
                }
            }
            val batchBootstrap = firstEvent && isBootstrap
            firstEvent = false
            trySend(
                WallStrokeDeltaBatch(
                    addedOrModified = addedOrModified,
                    removedIds = removedIds,
                    isBootstrap = batchBootstrap
                )
            )
        }
        awaitClose { reg.remove() }
    }

    suspend fun fetchStudioStrokesDeltaOnce(
        studioId: String,
        sinceMs: Long,
        bootstrapLimit: Long = STUDIO_STROKE_BOOTSTRAP_LIMIT
    ): Result<WallStrokeDeltaBatch> {
        val path = "private_studios/$studioId/strokes"
        return try {
            requireUserId()
            require(studioId.isNotBlank()) { "Studio ID is required." }
            val isBootstrap = sinceMs <= 0L
            val baseCol = db.collection("private_studios").document(studioId).collection("strokes")
            val query = if (!isBootstrap) {
                val cutoff = Timestamp(Date((sinceMs - 5_000L).coerceAtLeast(0L)))
                baseCol
                    .whereGreaterThan("createdAt", cutoff)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(bootstrapLimit)
            } else {
                baseCol
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(bootstrapLimit)
            }
            val snap = query.get().await()
            val strokes = snap.toObjects(
                WallStroke::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
            Result.success(
                WallStrokeDeltaBatch(
                    addedOrModified = strokes,
                    removedIds = emptySet(),
                    isBootstrap = isBootstrap
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observeStudioBookmarks(studioId: String): Flow<List<SavedCorner>> = flow {
        val uid = requireUserId()
        if (studioId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "private_studios/$studioId/bookmarks"
        emitAll(
            db.collection("private_studios").document(studioId)
                .collection("bookmarks")
                .limit(50L)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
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

    suspend fun createPrivateStudio(
        userId: String,
        ownerName: String,
        name: String,
        surfaceTone: StudioSurfaceTone
    ): Result<PrivateStudio> {
        var path = "private_studios"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user studio creation." }
            val cleanName = sanitizeStudioName(name)
            val cleanOwner = WallRepository.sanitizeArtistName(ownerName)
            val inviteCode = generateInviteCode()
            val studioRef = db.collection("private_studios").document()
            path = studioRef.path
            val studioId = studioRef.id

            val studioPayload = mapOf(
                "ownerId" to uid,
                "ownerName" to cleanOwner,
                "name" to cleanName,
                "surfaceTone" to surfaceTone.id,
                "leaseStatus" to StudioLeaseStatus.ACTIVE.id,
                "memberIds" to listOf(uid),
                "memberRoles" to mapOf(uid to StudioRole.OWNER.id),
                "memberNames" to mapOf(uid to cleanOwner),
                "inviteEnabled" to false,
                "inviteCode" to inviteCode,
                "inviteDefaultRole" to StudioRole.COLLABORATOR.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            // Create studio doc first so isStudioOwner(studioId) passes on invite doc write
            studioRef.set(studioPayload).await()

            val inviteRef = db.collection("studio_invites").document(inviteCode)
            inviteRef.set(
                mapOf(
                    "studioId" to studioId,
                    "studioName" to cleanName,
                    "ownerId" to uid,
                    "ownerName" to cleanOwner,
                    "defaultRole" to StudioRole.COLLABORATOR.id,
                    "active" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                PrivateStudio(
                    id = studioId,
                    ownerId = uid,
                    ownerName = cleanOwner,
                    name = cleanName,
                    surfaceTone = surfaceTone.id,
                    leaseStatus = StudioLeaseStatus.ACTIVE.id,
                    memberIds = listOf(uid),
                    memberRoles = mapOf(uid to StudioRole.OWNER.id),
                    memberNames = mapOf(uid to cleanOwner),
                    inviteEnabled = false,
                    inviteCode = inviteCode,
                    inviteDefaultRole = StudioRole.COLLABORATOR.id
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStudioSettings(
        studio: PrivateStudio,
        newName: String,
        newSurfaceTone: StudioSurfaceTone,
        inviteEnabled: Boolean,
        inviteDefaultRole: StudioRole,
        regenerateCode: Boolean = false
    ): Result<PrivateStudio> {
        val path = "private_studios/${studio.id}"
        return try {
            val uid = requireUserId()
            check(studio.ownerId == uid) { "Only the studio owner can update studio settings." }
            check(!studio.isGracePeriod) { "Studio settings cannot be changed during the read-only grace period." }
            val cleanName = sanitizeStudioName(newName)
            val roleId = if (inviteDefaultRole == StudioRole.VISITOR) {
                StudioRole.VISITOR.id
            } else {
                StudioRole.COLLABORATOR.id
            }
            val oldCode = studio.inviteCode.trim().uppercase(Locale.US)
            val nextCode = if (regenerateCode || oldCode.length < 6) generateInviteCode() else oldCode

            db.collection("private_studios").document(studio.id).update(
                mapOf(
                    "name" to cleanName,
                    "surfaceTone" to newSurfaceTone.id,
                    "inviteEnabled" to inviteEnabled,
                    "inviteCode" to nextCode,
                    "inviteDefaultRole" to roleId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (oldCode.isNotEmpty() && oldCode != nextCode) {
                runCatching { db.collection("studio_invites").document(oldCode).delete().await() }
            }
            if (nextCode.isNotEmpty()) {
                val inviteRef = db.collection("studio_invites").document(nextCode)
                val existingInvite = runCatching { inviteRef.get().await() }.getOrNull()
                if (existingInvite != null && existingInvite.exists()) {
                    inviteRef.update(
                        mapOf(
                            "studioName" to cleanName,
                            "defaultRole" to roleId,
                            "active" to inviteEnabled,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    inviteRef.set(
                        mapOf(
                            "studioId" to studio.id,
                            "studioName" to cleanName,
                            "ownerId" to uid,
                            "ownerName" to WallRepository.sanitizeArtistName(studio.ownerName),
                            "defaultRole" to roleId,
                            "active" to inviteEnabled,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(
                studio.copy(
                    name = cleanName,
                    surfaceTone = newSurfaceTone.id,
                    inviteEnabled = inviteEnabled,
                    inviteCode = nextCode,
                    inviteDefaultRole = roleId
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinStudioByInviteCode(
        userId: String,
        artistName: String,
        rawCode: String
    ): Result<PrivateStudio> {
        val code = rawCode.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
        if (code.length < 6 || code.length > 16) {
            return Result.failure(IllegalArgumentException("Enter a valid 6–16 character studio invite code."))
        }
        var path = "studio_invites/$code"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user studio join." }
            val cleanArtist = WallRepository.sanitizeArtistName(artistName)

            val inviteSnap = db.collection("studio_invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No Private Studio matches invite code \"$code\"."))
            }
            val invite = inviteSnap.toObject(
                StudioInviteInfo::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalArgumentException("Invalid invite record."))
            if (!invite.active) {
                return Result.failure(IllegalStateException("This studio invite link is currently paused by the owner."))
            }

            val studioId = invite.studioId
            path = "private_studios/$studioId"
            val studioRef = db.collection("private_studios").document(studioId)

            // Check if already a member
            val existingSnap = runCatching { studioRef.get().await() }.getOrNull()
            if (existingSnap != null && existingSnap.exists()) {
                val existingStudio = existingSnap.toObject(
                    PrivateStudio::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existingStudio != null && uid in existingStudio.memberIds) {
                    return Result.success(existingStudio)
                }
            }

            val joinRole = if (invite.defaultRole == StudioRole.VISITOR.id) {
                StudioRole.VISITOR.id
            } else {
                StudioRole.COLLABORATOR.id
            }

            studioRef.update(
                mapOf(
                    "memberIds" to FieldValue.arrayUnion(uid),
                    "memberRoles.$uid" to joinRole,
                    "memberNames.$uid" to cleanArtist,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val joinedSnap = studioRef.get().await()
            val joinedStudio = joinedSnap.toObject(
                PrivateStudio::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: PrivateStudio(
                id = studioId,
                ownerId = invite.ownerId,
                ownerName = invite.ownerName,
                name = invite.studioName
            )
            Result.success(joinedStudio)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberRole(
        studio: PrivateStudio,
        targetUserId: String,
        newRole: StudioRole
    ): Result<Unit> {
        val path = "private_studios/${studio.id}"
        return try {
            val uid = requireUserId()
            check(studio.ownerId == uid) { "Only the studio owner can change member roles." }
            check(!studio.isGracePeriod) { "Member roles cannot be changed during the read-only grace period." }
            require(targetUserId.isNotBlank() && targetUserId != studio.ownerId) {
                "Cannot change the studio owner's role."
            }
            val roleId = if (newRole == StudioRole.VISITOR) StudioRole.VISITOR.id else StudioRole.COLLABORATOR.id
            db.collection("private_studios").document(studio.id).update(
                mapOf(
                    "memberRoles.$targetUserId" to roleId,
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

    suspend fun removeMember(studio: PrivateStudio, targetUserId: String): Result<Unit> {
        val path = "private_studios/${studio.id}"
        return try {
            val uid = requireUserId()
            check(studio.ownerId == uid) { "Only the studio owner can remove members." }
            require(targetUserId.isNotBlank() && targetUserId != studio.ownerId) {
                "Cannot remove the studio owner."
            }
            db.collection("private_studios").document(studio.id).update(
                mapOf(
                    "memberIds" to FieldValue.arrayRemove(targetUserId),
                    "memberRoles.$targetUserId" to FieldValue.delete(),
                    "memberNames.$targetUserId" to FieldValue.delete(),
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

    suspend fun leaveStudio(studio: PrivateStudio, userId: String): Result<Unit> {
        val path = "private_studios/${studio.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId && studio.ownerId != uid) { "Only non-owner members can leave a studio." }
            db.collection("private_studios").document(studio.id).update(
                mapOf(
                    "memberIds" to FieldValue.arrayRemove(uid),
                    "memberRoles.$uid" to FieldValue.delete(),
                    "memberNames.$uid" to FieldValue.delete(),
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

    suspend fun deleteStudio(studio: PrivateStudio): Result<Unit> {
        val path = "private_studios/${studio.id}"
        return try {
            requireUserId()
            val studioRef = db.collection("private_studios").document(studio.id)
            // Best-effort subcollection cleanup (skipped during read-only 90-day grace where rules block subcollection deletes)
            if (!studio.isGracePeriod) {
                runCatching {
                    val strokesSnap = studioRef.collection("strokes").limit(500L).get().await()
                    for (chunk in strokesSnap.documents.chunked(200)) {
                        val batch = db.batch()
                        for (doc in chunk) batch.delete(doc.reference)
                        batch.commit().await()
                    }
                }
                runCatching {
                    val bmSnap = studioRef.collection("bookmarks").limit(200L).get().await()
                    for (chunk in bmSnap.documents.chunked(200)) {
                        val batch = db.batch()
                        for (doc in chunk) batch.delete(doc.reference)
                        batch.commit().await()
                    }
                }
            }
            if (studio.inviteCode.isNotBlank()) {
                runCatching { db.collection("studio_invites").document(studio.inviteCode).delete().await() }
            }
            studioRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun commitPrivateStroke(
        studioId: String,
        userId: String,
        authorName: String,
        tool: DrawingTool,
        colorArgb: Long,
        strokeWidth: Float,
        opacity: Float,
        blendMode: StrokeBlendMode = StrokeBlendMode.NORMAL,
        stencil: StencilMask? = null,
        points: List<StrokePoint>,
        seed: Long
    ): Result<WallStroke> {
        var path = "private_studios/$studioId/strokes"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user private stroke write." }
            require(studioId.isNotBlank()) { "Studio ID is required." }
            val prepared = StrokeSimplifier.prepareForPersistence(points)
            require(prepared.size >= 2) { "Stroke requires at least two points." }

            val pointsX = prepared.map { it.x.toDouble() }
            val pointsY = prepared.map { it.y.toDouble() }
            val pointsP = StrokeSimplifier.extractPressureList(prepared)
            val minX = pointsX.minOrNull() ?: 0.0
            val maxX = pointsX.maxOrNull() ?: 0.0
            val minY = pointsY.minOrNull() ?: 0.0
            val maxY = pointsY.maxOrNull() ?: 0.0
            val chunkId = WallSectorMath.chunkIdFor(prepared.first().x, prepared.first().y)
            val cleanAuthor = WallRepository.sanitizeArtistName(authorName)
            val clampedWidth = strokeWidth.toDouble().coerceIn(1.0, 60.0)
            val clampedOpacity = opacity.toDouble().coerceIn(0.1, 1.0)
            val cleanStencil = stencil?.sanitized()

            val strokeRef = db.collection("private_studios").document(studioId)
                .collection("strokes").document()
            path = strokeRef.path

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "authorName" to cleanAuthor,
                "visibility" to "private",
                "toolId" to tool.id,
                "colorArgb" to colorArgb,
                "strokeWidth" to clampedWidth,
                "opacity" to clampedOpacity,
                "blendMode" to blendMode.id,
                "seed" to seed,
                "chunkId" to chunkId,
                "pointsX" to pointsX,
                "pointsY" to pointsY,
                "minX" to minX,
                "minY" to minY,
                "maxX" to maxX,
                "maxY" to maxY,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val includePointsP = pointsP != null && !pointsPRejectedByRules
            if (includePointsP) {
                payload["pointsP"] = pointsP!!
            }
            if (cleanStencil != null) {
                payload["stencil"] = cleanStencil.toFirestoreMap()
            }
            var savedPointsP = if (includePointsP) pointsP.orEmpty() else emptyList()
            try {
                strokeRef.set(payload).await()
            } catch (err: FirebaseFirestoreException) {
                if (includePointsP && err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    pointsPRejectedByRules = true
                    payload.remove("pointsP")
                    savedPointsP = emptyList()
                    strokeRef.set(payload).await()
                } else {
                    throw err
                }
            }

            Result.success(
                WallStroke(
                    id = strokeRef.id,
                    userId = uid,
                    authorName = cleanAuthor,
                    visibility = "private",
                    toolId = tool.id,
                    colorArgb = colorArgb,
                    strokeWidth = clampedWidth,
                    opacity = clampedOpacity,
                    blendMode = blendMode.id,
                    stencil = cleanStencil,
                    seed = seed,
                    chunkId = chunkId,
                    pointsX = pointsX,
                    pointsY = pointsY,
                    pointsP = savedPointsP,
                    minX = minX,
                    minY = minY,
                    maxX = maxX,
                    maxY = maxY,
                    createdAt = Timestamp.now()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePrivateStroke(studioId: String, strokeId: String): Result<Unit> {
        val path = "private_studios/$studioId/strokes/$strokeId"
        return try {
            requireUserId()
            require(studioId.isNotBlank() && strokeId.isNotBlank())
            db.collection("private_studios").document(studioId)
                .collection("strokes").document(strokeId)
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

    suspend fun deletePrivateStrokesByIds(studioId: String, strokeIds: List<String>): Result<List<String>> {
        val unique = strokeIds.filter { it.isNotBlank() }.distinct()
        if (unique.isEmpty()) return Result.success(emptyList())
        val path = "private_studios/$studioId/strokes"
        return try {
            requireUserId()
            val col = db.collection("private_studios").document(studioId).collection("strokes")
            for (chunk in unique.chunked(200)) {
                val batch = db.batch()
                for (id in chunk) batch.delete(col.document(id))
                batch.commit().await()
            }
            Result.success(unique)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStudioBookmark(
        studioId: String,
        label: String,
        x: Float,
        y: Float,
        zoom: Float
    ): Result<SavedCorner> {
        var path = "private_studios/$studioId/bookmarks"
        return try {
            requireUserId()
            val cleanLabel = label.trim().replace(Regex("\\s+"), " ").take(32).ifEmpty { "Studio Spot" }
            val clampedX = x.toDouble().coerceIn(-999_000.0, 999_000.0)
            val clampedY = y.toDouble().coerceIn(-999_000.0, 999_000.0)
            val clampedZoom = zoom.toDouble().coerceIn(0.15, 8.0)
            val chunkId = WallSectorMath.chunkIdFor(clampedX.toFloat(), clampedY.toFloat())
            val docRef = db.collection("private_studios").document(studioId)
                .collection("bookmarks").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "label" to cleanLabel,
                    "x" to clampedX,
                    "y" to clampedY,
                    "zoom" to clampedZoom,
                    "chunkId" to chunkId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(
                SavedCorner(
                    id = docRef.id,
                    label = cleanLabel,
                    x = clampedX,
                    y = clampedY,
                    zoom = clampedZoom,
                    chunkId = chunkId,
                    createdAt = Timestamp.now()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudioBookmark(studioId: String, bookmarkId: String): Result<Unit> {
        val path = "private_studios/$studioId/bookmarks/$bookmarkId"
        return try {
            requireUserId()
            require(studioId.isNotBlank() && bookmarkId.isNotBlank())
            db.collection("private_studios").document(studioId)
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

    suspend fun adminUpdateUserLeaseSlots(targetUserId: String, slots: Long): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            require(targetUserId.isNotBlank()) { "Target user ID is required." }
            val clamped = slots.coerceIn(0L, MAX_STUDIO_LEASE_SLOTS.toLong())
            db.collection("users").document(targetUserId).update(
                mapOf(
                    "studioLeaseSlots" to clamped,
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

    suspend fun adminSetStudioLeaseStatus(
        studioId: String,
        status: StudioLeaseStatus,
        graceDays: Int = 90
    ): Result<Unit> {
        val path = "private_studios/$studioId"
        return try {
            requireUserId()
            require(studioId.isNotBlank()) { "Studio ID is required." }
            val updates = mutableMapOf<String, Any?>(
                "leaseStatus" to status.id,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status == StudioLeaseStatus.GRACE) {
                val endMillis = System.currentTimeMillis() + graceDays.coerceIn(1, 365) * 86_400_000L
                updates["graceEndsAt"] = Timestamp(Date(endMillis))
            } else {
                updates["graceEndsAt"] = null
            }
            db.collection("private_studios").document(studioId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val STUDIO_STROKE_BOOTSTRAP_LIMIT = 1200L
        private const val INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val secureRandom = SecureRandom()

        fun sanitizeStudioName(raw: String?): String {
            val clean = raw?.trim().orEmpty().replace(Regex("\\s+"), " ")
            return when {
                clean.isEmpty() -> "My Private Studio"
                clean.length > 40 -> clean.take(40)
                else -> clean
            }
        }

        fun generateInviteCode(length: Int = 8): String {
            val sb = StringBuilder(length)
            repeat(length) {
                sb.append(INVITE_ALPHABET[secureRandom.nextInt(INVITE_ALPHABET.length)])
            }
            return sb.toString()
        }
    }
}
