package app.blik.core.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreMessengerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun fetchOwnProfile(uid: String): Result<FirestoreUserProfile?> {
        if (uid.isBlank()) return Result.success(null)
        val path = "users/$uid"
        return try {
            val snap = db.collection("users").document(uid).get().await()
            val profile = snap.toObject(
                FirestoreUserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun isBidAvailable(rawHandle: String): Result<Boolean> {
        val handleOnly = BlikBidUtils.normalizeHandleOnly(rawHandle)
        if (!BlikBidUtils.isValidHandleOnly(handleOnly)) return Result.success(false)
        if (auth.currentUser == null) return Result.success(false)
        val path = "bids/$handleOnly"
        return try {
            val snap = db.collection("bids").document(handleOnly).get().await()
            val uid = auth.currentUser?.uid
            val takenByOther = snap.exists() && snap.getString("userId") != uid
            Result.success(!takenByOther)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun claimProfileAndBid(
        nickname: String,
        rawHandle: String,
        email: String?,
        avatarUrl: String?,
        identityKey: String,
    ): Result<FirestoreUserProfile> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uid"
        return try {
            val verifiedUid = requireUserId()
            val cleanName = nickname.trim().take(32)
            require(cleanName.length >= 2) { "Nickname must be at least 2 characters" }
            val handleOnly = BlikBidUtils.normalizeHandleOnly(rawHandle)
            require(BlikBidUtils.isValidHandleOnly(handleOnly)) { "Invalid bID handle" }

            val existingUserSnap = db.collection("users").document(verifiedUid).get().await()
            if (existingUserSnap.exists()) {
                val existingProfile = existingUserSnap.toObject(
                    FirestoreUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                if (existingProfile != null) {
                    return Result.success(existingProfile)
                }
            }

            val bidRef = db.collection("bids").document(handleOnly)
            val existingBid = bidRef.get().await()
            if (existingBid.exists() && existingBid.getString("userId") != verifiedUid) {
                throw IllegalStateException("This bID is already taken")
            }

            val fullBid = BlikBidUtils.formatFullBid(handleOnly)
            val remoteAvatar = BlikBidUtils.remoteAvatarOrNull(avatarUrl)
            val safeKey = identityKey.take(256)

            val userPayload = mapOf(
                "userId" to verifiedUid,
                "bID" to fullBid,
                "bIDLower" to handleOnly,
                "nickname" to cleanName,
                "email" to email?.trim()?.take(160)?.takeIf { it.isNotEmpty() },
                "status" to "",
                "avatarUrl" to remoteAvatar,
                "identityKey" to safeKey,
                "online" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val bidPayload = mapOf(
                "userId" to verifiedUid,
                "bID" to fullBid,
                "bIDLower" to handleOnly,
                "nickname" to cleanName,
                "status" to "",
                "avatarUrl" to remoteAvatar,
                "identityKey" to safeKey,
                "online" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(db.collection("users").document(verifiedUid), userPayload)
            if (!existingBid.exists()) {
                batch.set(bidRef, bidPayload)
            }
            batch.commit().await()

            val createdSnap = db.collection("users").document(verifiedUid).get().await()
            val created = createdSnap.toObject(
                FirestoreUserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: FirestoreUserProfile(
                id = verifiedUid,
                userId = verifiedUid,
                bID = fullBid,
                bIDLower = handleOnly,
                nickname = cleanName,
                email = email,
                avatarUrl = remoteAvatar,
                identityKey = safeKey,
                online = true,
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        nickname: String? = null,
        status: String? = null,
        avatarUrl: String? = null,
        online: Boolean? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uid"
        return try {
            val verifiedUid = requireUserId()
            val userSnap = db.collection("users").document(verifiedUid).get().await()
            if (!userSnap.exists()) return Result.success(Unit)
            val bIDLower = userSnap.getString("bIDLower").orEmpty()

            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (nickname != null) {
                val trimmed = nickname.trim().take(32)
                if (trimmed.length >= 2) updates["nickname"] = trimmed
            }
            if (status != null) {
                updates["status"] = status.trim().take(48)
            }
            if (avatarUrl != null) {
                val remote = BlikBidUtils.remoteAvatarOrNull(avatarUrl)
                if (remote != null) updates["avatarUrl"] = remote
            }
            if (online != null) {
                updates["online"] = online
            }

            if (updates.size <= 1) return Result.success(Unit)

            val batch = db.batch()
            batch.update(db.collection("users").document(verifiedUid), updates)
            if (BlikBidUtils.isValidHandleOnly(bIDLower)) {
                batch.update(db.collection("bids").document(bIDLower), updates)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupUserByBid(rawQuery: String): Result<FirestoreBidEntry?> {
        val handleOnly = BlikBidUtils.normalizeHandleOnly(rawQuery)
        if (!BlikBidUtils.isValidHandleOnly(handleOnly)) return Result.success(null)
        val path = "bids/$handleOnly"
        return try {
            requireUserId()
            val snap = db.collection("bids").document(handleOnly).get().await()
            val entry = snap.toObject(
                FirestoreBidEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun observeFriendRequests(uid: String): Flow<List<FirestoreFriendRequest>> {
        if (uid.isBlank() || auth.currentUser?.uid != uid) return emptyFlow()
        val path = "friend_requests"
        return db.collection(path)
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreFriendRequest::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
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
    }

    suspend fun sendFriendRequest(
        myBid: String,
        myNickname: String,
        myIdentityKey: String,
        target: FirestoreBidEntry,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val reqId = BlikBidUtils.deterministicPairId(uid, target.userId)
        val path = "friend_requests/$reqId"
        return try {
            val verifiedUid = requireUserId()
            require(target.userId.isNotBlank() && target.userId != verifiedUid) {
                "Cannot send friend request to yourself"
            }
            val safeReqId = BlikBidUtils.deterministicPairId(verifiedUid, target.userId)
            val docRef = db.collection("friend_requests").document(safeReqId)
            val existing = docRef.get().await()
            val participants = BlikBidUtils.sortedParticipants(verifiedUid, target.userId)

            val myCleanNick = myNickname.trim().ifBlank { myBid }.take(32)
            val mySafeBid = myBid.ifBlank { "bID_user" }.take(28)
            val targetCleanNick = target.nickname.trim().ifBlank { target.bID }.take(32)

            if (!existing.exists()) {
                val payload = mapOf(
                    "fromUid" to verifiedUid,
                    "toUid" to target.userId,
                    "participantUids" to participants,
                    "fromBid" to mySafeBid,
                    "fromNickname" to myCleanNick,
                    "fromIdentityKey" to myIdentityKey.take(256),
                    "toBid" to target.bID.take(28),
                    "toNickname" to targetCleanNick,
                    "toIdentityKey" to target.identityKey.take(256),
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
                return Result.success("sent")
            }

            val currentStatus = existing.getString("status").orEmpty()
            when (currentStatus) {
                "accepted" -> Result.success("already_friends")
                "pending" -> Result.success("already_pending")
                "declined" -> {
                    docRef.update(
                        mapOf(
                            "fromUid" to verifiedUid,
                            "toUid" to target.userId,
                            "fromBid" to mySafeBid,
                            "fromNickname" to myCleanNick,
                            "fromIdentityKey" to myIdentityKey.take(256),
                            "toBid" to target.bID.take(28),
                            "toNickname" to targetCleanNick,
                            "toIdentityKey" to target.identityKey.take(256),
                            "status" to "pending",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                    Result.success("sent")
                }
                else -> Result.success("already_pending")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(
        request: FirestoreFriendRequest,
        accept: Boolean,
        myBid: String,
        myNickname: String,
        myIdentityKey: String,
    ): Result<String?> {
        val reqId = request.id.ifBlank { BlikBidUtils.deterministicPairId(request.fromUid, request.toUid) }
        val path = "friend_requests/$reqId"
        return try {
            val verifiedUid = requireUserId()
            require(request.toUid == verifiedUid) { "Only recipient can respond to friend request" }
            require(request.status == "pending") { "Friend request is no longer pending" }

            val newStatus = if (accept) "accepted" else "declined"
            db.collection("friend_requests").document(reqId).update(
                mapOf(
                    "status" to newStatus,
                    "toNickname" to myNickname.trim().ifBlank { myBid }.take(32),
                    "toIdentityKey" to myIdentityKey.take(256),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()

            if (accept) {
                val chatId = ensureSharedChat(
                    myBid = myBid,
                    myName = myNickname,
                    peerUid = request.fromUid,
                    peerBid = request.fromBid,
                    peerName = request.fromNickname,
                ).getOrNull()
                Result.success(chatId)
            } else {
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelOrRemoveFriend(requestId: String): Result<Unit> {
        val path = "friend_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Request ID must not be blank" }
            db.collection("friend_requests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureSharedChat(
        myBid: String,
        myName: String,
        peerUid: String,
        peerBid: String,
        peerName: String,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val chatId = BlikBidUtils.deterministicPairId(uid, peerUid)
        val path = "chats/$chatId"
        return try {
            val verifiedUid = requireUserId()
            require(peerUid.isNotBlank() && peerUid != verifiedUid) { "Invalid peer UID" }
            val safeChatId = BlikBidUtils.deterministicPairId(verifiedUid, peerUid)
            val docRef = db.collection("chats").document(safeChatId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val participants = BlikBidUtils.sortedParticipants(verifiedUid, peerUid)
                val mySafeName = myName.trim().ifBlank { myBid }.take(32)
                val peerSafeName = peerName.trim().ifBlank { peerBid }.take(32)
                val mySafeBid = myBid.ifBlank { "bID_user" }.take(28)
                val peerSafeBid = peerBid.ifBlank { "bID_peer" }.take(28)

                val p1IsMe = verifiedUid <= peerUid
                val payload = mapOf(
                    "participantUids" to participants,
                    "p1Uid" to if (p1IsMe) verifiedUid else peerUid,
                    "p1Bid" to if (p1IsMe) mySafeBid else peerSafeBid,
                    "p1Name" to if (p1IsMe) mySafeName else peerSafeName,
                    "p2Uid" to if (p1IsMe) peerUid else verifiedUid,
                    "p2Bid" to if (p1IsMe) peerSafeBid else mySafeBid,
                    "p2Name" to if (p1IsMe) peerSafeName else mySafeName,
                    "lastMessagePreview" to "End-to-end encrypted chat started",
                    "lastSenderUid" to verifiedUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(safeChatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeChats(uid: String): Flow<List<FirestoreChat>> {
        if (uid.isBlank() || auth.currentUser?.uid != uid) return emptyFlow()
        val path = "chats"
        return db.collection(path)
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreChat::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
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
    }

    fun observeMessages(chatId: String, uid: String): Flow<List<FirestoreMessage>> {
        if (uid.isBlank() || chatId.isBlank() || auth.currentUser?.uid != uid) return emptyFlow()
        val path = "chats/$chatId/messages"
        return db.collection("chats").document(chatId).collection("messages")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).sortedBy { it.createdAt?.toDate()?.time ?: 0L }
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
    }

    suspend fun sendMessage(
        chatId: String,
        messageId: String,
        participantUids: List<String>,
        senderBid: String,
        previewLabel: String,
        contentType: String,
        plaintextPreview: String,
        ciphertextBase64: String,
        ratchetHeaderBase64: String,
        replyToId: String? = null,
        replyPreview: String? = null,
        pollJson: String? = null,
        contactBid: String? = null,
        contactName: String? = null,
        locationLat: Double? = null,
        locationLng: Double? = null,
        effectType: String? = null,
        mediaUri: String? = null,
        viewOnce: Boolean = false,
        silent: Boolean = false,
        expiresAtEpochMs: Long? = null,
    ): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            val verifiedUid = requireUserId()
            require(verifiedUid in participantUids && participantUids.size == 2) {
                "Invalid participant list"
            }
            val safeMediaUri = BlikBidUtils.remoteAvatarOrNull(mediaUri)
            val messagePayload = mapOf(
                "chatId" to chatId,
                "senderUid" to verifiedUid,
                "senderBid" to senderBid.ifBlank { "bID_user" }.take(28),
                "participantUids" to participantUids,
                "contentType" to contentType,
                "plaintextPreview" to plaintextPreview.take(4000),
                "ciphertextBase64" to ciphertextBase64.take(8000),
                "ratchetHeaderBase64" to ratchetHeaderBase64.take(1024),
                "replyToId" to replyToId?.take(128),
                "replyPreview" to replyPreview?.take(200),
                "pollJson" to pollJson?.take(4000),
                "contactBid" to contactBid?.take(40),
                "contactName" to contactName?.take(64),
                "locationLat" to locationLat,
                "locationLng" to locationLng,
                "effectType" to effectType?.take(32),
                "mediaUri" to safeMediaUri,
                "reactionsJson" to "",
                "blinkCount" to 0L,
                "state" to "sent",
                "viewOnce" to viewOnce,
                "viewed" to false,
                "silent" to silent,
                "edited" to false,
                "pinned" to false,
                "expiresAtEpochMs" to expiresAtEpochMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val chatRef = db.collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document(messageId)
            val batch = db.batch()
            batch.set(msgRef, messagePayload)
            batch.update(
                chatRef,
                mapOf(
                    "lastMessagePreview" to previewLabel.take(500),
                    "lastSenderUid" to verifiedUid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMessageInteraction(
        chatId: String,
        messageId: String,
        fields: Map<String, Any>,
    ): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            if (fields.isEmpty()) return Result.success(Unit)
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .update(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRemoteMessage(chatId: String, messageId: String): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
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

    fun observeIncomingCalls(uid: String): Flow<List<FirestoreCallSignal>> {
        if (uid.isBlank() || auth.currentUser?.uid != uid) return emptyFlow()
        val path = "calls"
        return db.collection(path)
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreCallSignal::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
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
    }

    suspend fun createCallSignal(
        callId: String = UUID.randomUUID().toString(),
        calleeUid: String,
        callerBid: String,
        callerName: String,
        calleeBid: String,
        calleeName: String,
        chatId: String,
        video: Boolean,
    ): Result<String> {
        val path = "calls/$callId"
        return try {
            val verifiedUid = requireUserId()
            require(calleeUid.isNotBlank() && calleeUid != verifiedUid)
            val participants = BlikBidUtils.sortedParticipants(verifiedUid, calleeUid)
            val payload = mapOf(
                "callerUid" to verifiedUid,
                "calleeUid" to calleeUid,
                "participantUids" to participants,
                "callerBid" to callerBid.ifBlank { "bID_user" }.take(28),
                "callerName" to callerName.trim().ifBlank { callerBid }.take(32),
                "calleeBid" to calleeBid.ifBlank { "bID_peer" }.take(28),
                "calleeName" to calleeName.trim().ifBlank { calleeBid }.take(32),
                "chatId" to chatId,
                "video" to video,
                "status" to "ringing",
                "durationSec" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("calls").document(callId).set(payload).await()
            Result.success(callId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallSignal(callId: String, status: String, durationSec: Int = 0): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            if (callId.isBlank()) return Result.success(Unit)
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to status,
                    "durationSec" to durationSec.coerceIn(0, 86400).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserAccountData(uid: String, bidLower: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            val verifiedUid = requireUserId()
            check(verifiedUid == uid)
            val batch = db.batch()
            if (BlikBidUtils.isValidHandleOnly(bidLower)) {
                batch.delete(db.collection("bids").document(bidLower))
            }
            batch.delete(db.collection("users").document(verifiedUid))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
