package com.example.data.repository

import android.content.Context
import com.example.data.local.AnnouncementEntity
import com.example.data.local.BusinessEntity
import com.example.data.local.FeatureEntitlementEntity
import com.example.data.local.KarobarDao
import com.example.data.local.MessageReceiptEntity
import com.example.data.local.NotificationEventEntity
import com.example.data.local.OwnerMessageEntity
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.VerificationApplicationEntity
import com.example.data.remote.FsAnnouncement
import com.example.data.remote.FsBusiness
import com.example.data.remote.FsFeatureEntitlement
import com.example.data.remote.FsMessageReceipt
import com.example.data.remote.FsNotificationEvent
import com.example.data.remote.FsOwnerMessage
import com.example.data.remote.FsUserProfile
import com.example.data.remote.FsVerificationApplication
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.data.sync.KarobarSyncWorker
import org.json.JSONObject
import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.AnnouncementStatus
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.MessageReadStatus
import com.example.domain.model.NotificationEventItem
import com.example.domain.model.OwnerAccessState
import com.example.domain.model.OwnerMessageItem
import com.example.domain.model.RegistrationState
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SyncOutboxStatus
import com.example.domain.model.SyncStatus
import com.example.domain.model.UserProfileItem
import com.example.domain.model.VerificationApplicationItem
import com.example.domain.model.VerificationStatus
import com.example.domain.repository.BusinessRepository
import com.example.domain.rules.AnnouncementPolicy
import com.example.domain.rules.MessageRetentionPolicy
import com.example.domain.rules.ProfileIdFormat
import com.example.domain.util.PerformanceTelemetry
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.UUID

private val BOOTSTRAP_OWNER_EMAILS = setOf(
    "mypvtworkspace@gmail.com",
    "zk0967518@gmail.com"
)

@OptIn(ExperimentalCoroutinesApi::class)
class BusinessFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val dao: KarobarDao? = null,
    private val appContext: Context? = null,
    private val ioScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : BusinessRepository {

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in with Google.")

    private fun isVerifiedBootstrapEmail(email: String?): Boolean =
        !email.isNullOrBlank() &&
            BOOTSTRAP_OWNER_EMAILS.any { it.equals(email.trim(), ignoreCase = true) } &&
            (auth.currentUser?.isEmailVerified == true)

    override fun observeMyBusinesses(uid: String): Flow<List<BusinessProfile>> {
        if (uid.isBlank()) return flow { emit(emptyList()) }
        val path = "businesses"
        val remoteFlow = db.collection(path)
            .whereEqualTo("ownerUid", uid)
            .limit(20)
            .snapshots()
            .map { snapshot ->
                val list = snapshot.toObjects(FsBusiness::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
                dao?.let { localDao ->
                    val entities = list.map { remoteBiz ->
                        val existingById = localDao.getBusinessById(remoteBiz.id)
                        val candidateProfileId = remoteBiz.profileId.ifBlank {
                            existingById?.profileId.orEmpty()
                        }
                        val conflictingOther = if (candidateProfileId.isNotBlank()) {
                            localDao.getBusinessByProfileId(candidateProfileId)
                                ?.takeIf { it.id != remoteBiz.id }
                        } else null
                        val safeProfileId = if (conflictingOther != null) {
                            existingById?.profileId?.takeIf { it != candidateProfileId }.orEmpty()
                        } else {
                            candidateProfileId
                        }
                        remoteBiz.copy(profileId = safeProfileId).toRoomEntity(SyncStatus.SYNCED.name)
                    }
                    localDao.upsertBusinesses(entities)
                }
                list
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                }
                val cached = dao?.getBusinessesForOwner(uid).orEmpty().map { it.toDomain() }
                if (cached.isNotEmpty()) {
                    emit(cached)
                } else {
                    throw error
                }
            }

        val localDao = dao ?: return remoteFlow
        return combine(
            localDao.observeBusinessesForOwner(uid),
            remoteFlow.onStart { emit(localDao.getBusinessesForOwner(uid).map { it.toDomain() }) }
        ) { localList, remoteList ->
            if (remoteList.isNotEmpty()) {
                val pendingLocal = localList.filter { it.syncStatus != SyncStatus.SYNCED.name }
                    .map { it.toDomain() }
                (remoteList + pendingLocal.filter { p -> remoteList.none { it.id == p.id } })
                    .sortedByDescending { it.createdAtEpochMs }
            } else {
                localList.map { it.toDomain() }.sortedByDescending { it.createdAtEpochMs }
            }
        }
    }

    override fun observeIsOwnerAdmin(uid: String, email: String?): Flow<Boolean> =
        observeOwnerAccessState(uid, email).map { it is OwnerAccessState.Authorized }

    override fun observeOwnerAccessState(uid: String, email: String?): Flow<OwnerAccessState> {
        if (uid.isBlank()) {
            return flow { emit(OwnerAccessState.AccessDenied("Sign in with Google first.")) }
        }
        val path = "admins/$uid"
        return flow {
            val cachedProfile = dao?.getUserProfile(uid)
            val bootstrapVerified = isVerifiedBootstrapEmail(email)
            val hasAdminClaim = runCatching {
                auth.currentUser?.getIdToken(false)?.await()?.claims?.get("admin") == true
            }.getOrDefault(false)

            if (bootstrapVerified || hasAdminClaim || cachedProfile?.isOwnerAdminCached == true) {
                emit(OwnerAccessState.Authorized(email.orEmpty(), fromOfflineCache = true))
            } else {
                emit(OwnerAccessState.Loading)
            }

            db.collection("admins").document(uid)
                .snapshots()
                .collect { snap ->
                    val adminStatus = snap.getString("status").orEmpty().ifBlank { "ACTIVE" }
                    val explicitlyRevoked = snap.exists() && !adminStatus.equals("ACTIVE", ignoreCase = true)
                    val authorized = !explicitlyRevoked &&
                        (snap.exists() || hasAdminClaim || isVerifiedBootstrapEmail(email))
                    if (authorized) {
                        cacheAdminFlag(uid, email.orEmpty(), true)
                        emit(OwnerAccessState.Authorized(email.orEmpty(), fromOfflineCache = false))
                    } else {
                        cacheAdminFlag(uid, email.orEmpty(), false)
                        val denialReason = if (explicitlyRevoked) {
                            "Owner admin access has been ${adminStatus.lowercase()} for this account."
                        } else {
                            "Only verified platform owner accounts can access Owner Control Center."
                        }
                        emit(OwnerAccessState.AccessDenied(denialReason))
                    }
                }
        }.catch { error ->
            val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            if (auth.currentUser?.uid == uid) {
                handleFirestoreError(fsErr ?: error, OperationType.GET, path)
            }
            if (fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                cacheAdminFlag(uid, email.orEmpty(), false)
                emit(OwnerAccessState.AccessDenied("Admin access denied or revoked by security rules."))
                return@catch
            }
            val cached = dao?.getUserProfile(uid)?.isOwnerAdminCached == true
            val hasAdminClaim = runCatching {
                auth.currentUser?.getIdToken(false)?.await()?.claims?.get("admin") == true
            }.getOrDefault(false)
            if (cached || hasAdminClaim || isVerifiedBootstrapEmail(email)) {
                emit(OwnerAccessState.Authorized(email.orEmpty(), fromOfflineCache = true))
            } else {
                emit(OwnerAccessState.ErrorWithRetry((fsErr ?: error).message ?: "Could not verify owner permission."))
            }
        }
    }

    private suspend fun cacheAdminFlag(uid: String, email: String, isAdmin: Boolean) {
        val localDao = dao ?: return
        val existing = localDao.getUserProfile(uid)
        val nowMs = System.currentTimeMillis()
        if (existing != null) {
            if (existing.isOwnerAdminCached != isAdmin) {
                localDao.upsertUserProfile(existing.copy(isOwnerAdminCached = isAdmin, updatedAtEpochMs = nowMs))
            }
        } else {
            localDao.upsertUserProfile(
                UserProfileEntity(
                    uid = uid,
                    email = email.take(200),
                    displayName = email.substringBefore("@").ifBlank { "Karobar User" },
                    activeBusinessId = "",
                    preferredLanguage = "en",
                    registrationState = RegistrationState.IDENTITY_CREATED.name,
                    isOwnerAdminCached = isAdmin,
                    updatedAtEpochMs = nowMs
                )
            )
        }
    }

    override fun observeUserProfile(uid: String): Flow<UserProfileItem?> {
        if (uid.isBlank()) return flow { emit(null) }
        val remoteFlow = db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(FsUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain(isOwnerAdminCached = dao?.getUserProfile(uid)?.isOwnerAdminCached == true)
                    ?.also { item ->
                        val existingLocal = dao?.getUserProfile(uid)
                        dao?.upsertUserProfile(
                            UserProfileEntity(
                                uid = item.uid,
                                email = item.email,
                                displayName = item.displayName,
                                activeBusinessId = item.activeBusinessId,
                                preferredLanguage = item.preferredLanguage,
                                registrationState = item.registrationState.name,
                                isOwnerAdminCached = item.isOwnerAdminCached,
                                updatedAtEpochMs = System.currentTimeMillis(),
                                primaryProfileId = item.primaryProfileId.ifBlank { existingLocal?.primaryProfileId.orEmpty() },
                                phone = item.phone.ifBlank { existingLocal?.phone.orEmpty() },
                                createdAtEpochMs = if (item.createdAtEpochMs > 0L) item.createdAtEpochMs else existingLocal?.createdAtEpochMs ?: 0L
                            )
                        )
                    }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(dao?.getUserProfile(uid)?.toDomain())
            }

        val localDao = dao ?: return remoteFlow
        return combine(
            localDao.observeUserProfile(uid),
            remoteFlow.onStart { emit(localDao.getUserProfile(uid)?.toDomain()) }
        ) { local, remote ->
            remote ?: local?.toDomain()
        }
    }

    override fun observeFeatureEntitlement(businessId: String, featureKey: String): Flow<FeatureEntitlementItem?> {
        if (businessId.isBlank() || featureKey.isBlank()) return flow { emit(null) }
        val path = "businesses/$businessId/entitlements/$featureKey"
        val remoteFlow = db.collection("businesses").document(businessId)
            .collection("entitlements").document(featureKey)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(FsFeatureEntitlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDomain()
                    ?.also { item ->
                        dao?.upsertFeatureEntitlement(item.toRoomEntity())
                    }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                emit(null)
            }
        val localDao = dao ?: return remoteFlow
        return combine(
            localDao.observeFeatureEntitlement(businessId, featureKey),
            remoteFlow.onStart { emit(null) }
        ) { local, remote ->
            remote ?: local?.toDomain()
        }
    }

    override fun observeAllEntitlementsForBusiness(businessId: String): Flow<Map<String, FeatureEntitlementItem>> {
        if (businessId.isBlank()) return flow { emit(emptyMap()) }
        val remoteFlow = db.collection("businesses").document(businessId)
            .collection("entitlements")
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsFeatureEntitlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                if (list.isNotEmpty()) {
                    dao?.upsertFeatureEntitlements(list.map { it.toRoomEntity() })
                }
                list.associateBy { it.featureKey }
            }
            .catch { emit(emptyMap()) }
        val localDao = dao ?: return remoteFlow
        return combine(
            localDao.observeEntitlementsForBusiness(businessId),
            remoteFlow.onStart { emit(emptyMap()) }
        ) { localList, remoteMap ->
            val merged = localList.associate { it.featureKey to it.toDomain() }.toMutableMap()
            merged.putAll(remoteMap)
            merged
        }
    }

    override fun observeMyVerificationApplications(businessId: String): Flow<List<VerificationApplicationItem>> {
        if (businessId.isBlank()) return flow { emit(emptyList()) }
        val remoteFlow = db.collection("verificationApplications")
            .whereEqualTo("businessId", businessId)
            .limit(20)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsVerificationApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.submittedAtEpochMs }
                if (list.isNotEmpty()) {
                    dao?.upsertVerificationApplications(list.map { it.toRoomEntity() })
                }
                list
            }
            .catch { emit(emptyList()) }
        val localDao = dao ?: return remoteFlow
        return combine(
            localDao.observeVerificationApplicationsForBusiness(businessId),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, remote ->
            if (remote.isNotEmpty()) remote else local.map { it.toDomain() }
        }
    }

    override fun observeActiveAnnouncements(): Flow<List<AnnouncementBanner>> {
        val path = "announcements"
        val remoteFlow = db.collection(path)
            .whereEqualTo("status", "ACTIVE")
            .limit(20)
            .snapshots()
            .map { snapshot ->
                val list = snapshot.toObjects(FsAnnouncement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                dao?.upsertAnnouncements(
                    list.map {
                        AnnouncementEntity(
                            id = it.id,
                            title = it.title,
                            message = it.message,
                            audience = it.audience.name,
                            status = it.status.name,
                            publishedAtEpochMs = it.publishedAtEpochMs,
                            expiresAtEpochMs = it.expiresAtEpochMs,
                            createdByUid = it.createdByUid
                        )
                    }
                )
                list
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                emit(emptyList())
            }

        val localDao = dao ?: return remoteFlow
        return combine(
            localDao.observeActiveAnnouncements(System.currentTimeMillis()),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, remote ->
            if (remote.isNotEmpty()) remote
            else local.map {
                AnnouncementBanner(
                    id = it.id,
                    title = it.title,
                    message = it.message,
                    audience = AnnouncementAudience.fromRaw(it.audience),
                    status = AnnouncementStatus.fromRaw(it.status),
                    publishedAtEpochMs = it.publishedAtEpochMs,
                    expiresAtEpochMs = it.expiresAtEpochMs,
                    createdByUid = it.createdByUid
                )
            }
        }
    }

    override fun observeOwnerMessages(uid: String, businessType: BusinessType): Flow<List<OwnerMessageItem>> {
        if (uid.isBlank()) return flow { emit(emptyList()) }
        val localDao = dao ?: return flow { emit(emptyList()) }
        val scopeKey = if (businessType == BusinessType.WHOLESALER) "WHOLESALERS" else "RETAILERS"

        // Start Firestore listeners for direct UID messages and broadcast scope messages without ever deleting UNREAD items.
        val directFlow = db.collection("ownerMessages")
            .whereEqualTo("recipientUid", uid)
            .limit(50)
            .snapshots()
            .map { snap ->
                val items = snap.toObjects(FsOwnerMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                cacheSyncedOwnerMessages(localDao, items)
                items
            }
            .catch { emit(emptyList()) }

        val broadcastFlow = db.collection("ownerMessages")
            .whereIn("recipientScope", listOf("ALL", scopeKey))
            .limit(30)
            .snapshots()
            .map { snap ->
                val items = snap.toObjects(FsOwnerMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                cacheSyncedOwnerMessages(localDao, items)
                items
            }
            .catch { emit(emptyList()) }

        val receiptsFlow = db.collection("users").document(uid)
            .collection("messageReceipts")
            .limit(100)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsMessageReceipt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .mapNotNull { r ->
                        val msgId = r.messageId.ifBlank { r.docId }
                        if (msgId.isBlank()) null
                        else MessageReceiptEntity(
                            id = "${uid}__$msgId",
                            userId = uid,
                            messageId = msgId,
                            readStatus = r.readStatus.ifBlank { MessageReadStatus.READ.name },
                            readAtEpochMs = r.readAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                            syncStatus = SyncStatus.SYNCED.name
                        )
                    }
                if (list.isNotEmpty()) localDao.upsertMessageReceipts(list)
                list
            }
            .catch { emit(emptyList()) }

        return combine(
            localDao.observeOwnerInboxMessages(uid, scopeKey),
            localDao.observeReadReceiptsForUser(uid),
            directFlow.onStart { emit(emptyList()) },
            broadcastFlow.onStart { emit(emptyList()) },
            receiptsFlow.onStart { emit(emptyList()) }
        ) { localEntities, receipts, _, _, _ ->
            val receiptByMsgId = receipts.associateBy { it.messageId }
            val nowMs = System.currentTimeMillis()
            localEntities
                .map { entity ->
                    val receipt = receiptByMsgId[entity.messageId]
                    val merged = if (receipt != null && receipt.readStatus == MessageReadStatus.READ.name) {
                        entity.copy(
                            readStatus = MessageReadStatus.READ.name,
                            readAtEpochMs = entity.readAtEpochMs.takeIf { it > 0L } ?: receipt.readAtEpochMs
                        )
                    } else entity
                    merged.toDomain()
                }
                .filter { MessageRetentionPolicy.isMessageVisibleInInbox(it, nowMs) }
        }
    }

    private suspend fun cacheSyncedOwnerMessages(localDao: KarobarDao, remoteItems: List<OwnerMessageItem>) {
        if (remoteItems.isEmpty()) return
        val merged = remoteItems.map { remote ->
            val existing = localDao.getOwnerMessageById(remote.messageId)
            // Never regress an already-locally-read status while offline read is pending sync
            val finalReadStatus = if (existing?.readStatus == MessageReadStatus.READ.name) {
                MessageReadStatus.READ.name
            } else {
                remote.readStatus.name
            }
            val finalReadAt = if (existing != null && existing.readAtEpochMs > 0L) existing.readAtEpochMs else remote.readAtEpochMs
            OwnerMessageEntity(
                messageId = remote.messageId,
                senderId = remote.senderId,
                recipientUid = remote.recipientUid,
                recipientScope = remote.recipientScope,
                title = remote.title,
                messageText = remote.messageText,
                createdAtEpochMs = remote.createdAtEpochMs,
                expiresAtEpochMs = remote.expiresAtEpochMs,
                readStatus = finalReadStatus,
                readAtEpochMs = finalReadAt,
                deliveryStatus = remote.deliveryStatus,
                deletedAtEpochMs = if (finalReadStatus == MessageReadStatus.UNREAD.name) 0L else remote.deletedAtEpochMs,
                deletionReason = remote.deletionReason,
                syncStatus = existing?.syncStatus ?: SyncStatus.SYNCED.name
            )
        }
        localDao.upsertOwnerMessages(merged)
    }

    override suspend fun markOwnerMessageAsRead(uid: String, messageId: String): Result<Unit> = try {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val nowMs = System.currentTimeMillis()
        val msg = dao?.getOwnerMessageById(messageId)
        val receiptId = "${uid}__$messageId"
        val receiptEntity = MessageReceiptEntity(
            id = receiptId,
            userId = uid,
            messageId = messageId,
            readStatus = MessageReadStatus.READ.name,
            readAtEpochMs = nowMs,
            syncStatus = SyncStatus.PENDING_SYNC.name
        )
        dao?.upsertMessageReceipt(receiptEntity)
        if (msg != null && msg.recipientUid == uid) {
            dao?.markOwnerMessageRead(messageId, nowMs, SyncStatus.PENDING_SYNC.name)
        }

        try {
            db.collection("users").document(uid)
                .collection("messageReceipts").document(messageId)
                .set(
                    mapOf(
                        "messageId" to messageId,
                        "userId" to uid,
                        "readStatus" to MessageReadStatus.READ.name,
                        "readAtEpochMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            dao?.markMessageReceiptSyncStatus(receiptId, SyncStatus.SYNCED.name)

            if (msg == null || msg.recipientUid == uid) {
                db.collection("ownerMessages").document(messageId).set(
                    mapOf(
                        "readStatus" to MessageReadStatus.READ.name,
                        "readAtEpochMs" to nowMs,
                        "deliveryStatus" to "READ"
                    ),
                    SetOptions.merge()
                ).await()
                dao?.markOwnerMessageSyncStatus(messageId, SyncStatus.SYNCED.name)
            }
        } catch (_: Exception) {
            dao?.upsertPendingSyncOp(
                PendingSyncOpEntity(
                    id = "op_msg_receipt_${uid}_$messageId",
                    userId = uid,
                    businessId = "",
                    entityType = "MESSAGE_RECEIPT",
                    entityId = receiptId,
                    operation = "UPSERT",
                    status = SyncOutboxStatus.PENDING.name,
                    retryCount = 0,
                    lastError = "",
                    createdAtEpochMs = nowMs,
                    payloadJson = JSONObject().apply {
                        put("messageId", messageId)
                        put("isDirect", msg?.recipientUid == uid)
                        put("readAtEpochMs", nowMs)
                    }.toString()
                )
            )
            appContext?.let { KarobarSyncWorker.enqueueImmediateSync(it) }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override fun observeNotifications(uid: String): Flow<List<NotificationEventItem>> {
        if (uid.isBlank()) return flow { emit(emptyList()) }
        val localDao = dao ?: return flow { emit(emptyList()) }
        val remoteFlow = db.collection("notificationEvents")
            .whereEqualTo("recipientUid", uid)
            .limit(50)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsNotificationEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                localDao.upsertNotificationEvents(
                    list.map {
                        NotificationEventEntity(
                            eventId = it.eventId,
                            recipientUid = it.recipientUid,
                            category = it.category,
                            title = it.title,
                            body = it.body,
                            targetRoute = it.targetRoute,
                            dedupKey = it.dedupKey,
                            readAtEpochMs = it.readAtEpochMs,
                            deliveryStatus = it.deliveryStatus,
                            createdAtEpochMs = it.createdAtEpochMs
                        )
                    }
                )
                list
            }
            .catch { emit(emptyList()) }

        return combine(
            localDao.observeNotifications(uid),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toDomain() }
        }
    }

    override suspend fun markNotificationAsRead(uid: String, eventId: String): Result<Unit> = try {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val nowMs = System.currentTimeMillis()
        dao?.markNotificationRead(eventId, nowMs)
        runCatching {
            db.collection("notificationEvents").document(eventId).set(
                mapOf("readAtEpochMs" to nowMs),
                SetOptions.merge()
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun ensureUserProfileAndAdminBootstrap(
        uid: String,
        email: String,
        displayName: String
    ): Result<Unit> = try {
        val startMs = System.currentTimeMillis()
        val currentUid = requireUserId()
        check(currentUid == uid) { "Signed-in user mismatch" }
        val isVerifiedBootstrapOwner = isVerifiedBootstrapEmail(email)
        val safeName = displayName.ifBlank { email.substringBefore("@").ifBlank { "Karobar User" } }.take(120)

        // Cache immediately in Room so even offline reloads preserve identity state
        val localDao = dao
        val nowMs = System.currentTimeMillis()
        if (localDao != null) {
            val existing = localDao.getUserProfile(uid)
            localDao.upsertUserProfile(
                UserProfileEntity(
                    uid = uid,
                    email = email.take(200),
                    displayName = safeName,
                    activeBusinessId = existing?.activeBusinessId.orEmpty(),
                    preferredLanguage = existing?.preferredLanguage ?: "en",
                    registrationState = existing?.registrationState ?: RegistrationState.IDENTITY_CREATED.name,
                    isOwnerAdminCached = (existing?.isOwnerAdminCached == true) || isVerifiedBootstrapOwner,
                    updatedAtEpochMs = nowMs,
                    primaryProfileId = existing?.primaryProfileId.orEmpty(),
                    phone = existing?.phone.orEmpty(),
                    createdAtEpochMs = existing?.createdAtEpochMs?.takeIf { it > 0L } ?: nowMs
                )
            )
        }

        withTimeout(10_000L) {
            coroutineScope {
                val userTask = async(Dispatchers.IO) {
                    val userRef = db.collection("users").document(uid)
                    val snap = userRef.get().await()
                    if (!snap.exists()) {
                        userRef.set(
                            mapOf(
                                "uid" to uid,
                                "email" to email.take(200),
                                "displayName" to safeName,
                                "activeBusinessId" to "",
                                "preferredLanguage" to "en",
                                "registrationState" to RegistrationState.USER_PROFILE_PENDING.name,
                                "isOwnerAdminCached" to isVerifiedBootstrapOwner,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        userRef.update(
                            mapOf(
                                "displayName" to safeName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
                val adminTask = if (isVerifiedBootstrapOwner) {
                    async(Dispatchers.IO) {
                        val adminRef = db.collection("admins").document(uid)
                        val existingAdmin = runCatching { adminRef.get().await() }.getOrNull()
                        val existingStatus = existingAdmin?.getString("status").orEmpty()
                        if (existingAdmin != null && existingAdmin.exists() &&
                            existingStatus.isNotBlank() && !existingStatus.equals("ACTIVE", ignoreCase = true)
                        ) {
                            cacheAdminFlag(uid, email, false)
                        } else {
                            runCatching {
                                adminRef.set(
                                    mapOf(
                                        "uid" to uid,
                                        "email" to email.take(200),
                                        "status" to "ACTIVE",
                                        "role" to "OWNER_ADMIN",
                                        "grantedAt" to FieldValue.serverTimestamp()
                                    ),
                                    SetOptions.merge()
                                ).await()
                            }.onFailure { err ->
                                val fsErr = generateSequence<Throwable>(err) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                                if (fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                    cacheAdminFlag(uid, email, false)
                                } else {
                                    throw err
                                }
                            }
                        }
                    }
                } else null

                userTask.await()
                adminTask?.await()
            }
        }
        PerformanceTelemetry.recordSample(
            operation = "auth_bootstrap_parallel",
            durationMs = System.currentTimeMillis() - startMs,
            fromCache = false,
            success = true
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid")
        val fsErr = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            dao?.upsertPendingSyncOp(
                PendingSyncOpEntity(
                    id = "op_user_profile_$uid",
                    userId = uid,
                    businessId = "",
                    entityType = "USER_PROFILE",
                    entityId = uid,
                    operation = "UPSERT",
                    status = SyncOutboxStatus.PENDING.name,
                    retryCount = 0,
                    lastError = e.message.orEmpty().take(120),
                    createdAtEpochMs = System.currentTimeMillis()
                )
            )
            appContext?.let { KarobarSyncWorker.enqueueImmediateSync(it) }
        }
        Result.failure(e)
    }

    override suspend fun createBusiness(
        uid: String,
        name: String,
        businessType: BusinessType,
        city: String,
        phone: String,
        category: String,
        catalogSummary: String,
        moqText: String
    ): Result<BusinessProfile> = try {
        val currentUid = requireUserId()
        check(currentUid == uid) { "Signed-in user mismatch" }
        val trimmedName = name.trim().take(120)
        val trimmedCity = city.trim().take(80)
        val trimmedCat = category.trim().take(80)
        val trimmedPhone = phone.trim().take(40)
        require(trimmedName.isNotBlank()) { "Business name is required" }
        require(trimmedCity.isNotBlank()) { "City is required" }
        require(trimmedCat.isNotBlank()) { "Category is required" }

        // Idempotent guard: reuse existing business of same type for this user if already registered locally
        val existingLocalSameType = dao?.getBusinessesForOwner(uid)
            ?.firstOrNull { it.businessType == businessType.name }
        if (existingLocalSameType != null && existingLocalSameType.profileId.isNotBlank()) {
            return Result.success(existingLocalSameType.toDomain())
        }

        val businessId = existingLocalSameType?.id ?: "biz_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val nowMs = System.currentTimeMillis()
        val initialStatus = if (businessType == BusinessType.RETAILER) {
            BusinessStatus.ACTIVE
        } else {
            BusinessStatus.PENDING_APPROVAL
        }
        val regState = if (businessType == BusinessType.RETAILER) {
            RegistrationState.DASHBOARD_OPERATIONAL
        } else {
            RegistrationState.OWNER_REVIEW_REQUIRED
        }
        val ownerEmail = auth.currentUser?.email.orEmpty().take(200)
        val ownerDisplayName = auth.currentUser?.displayName.orEmpty().ifBlank { trimmedName }.take(120)

        var profile = BusinessProfile(
            id = businessId,
            ownerUid = uid,
            name = trimmedName,
            businessType = businessType,
            status = initialStatus,
            city = trimmedCity,
            phone = trimmedPhone,
            category = trimmedCat,
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.NONE,
            subscriptionExpiresAtEpochMs = 0L,
            createdAtEpochMs = nowMs,
            profileId = "",
            ownerName = ownerDisplayName,
            ownerEmail = ownerEmail,
            verificationStatus = VerificationStatus.PENDING,
            verificationUpdatedAtEpochMs = nowMs,
            verificationNote = "",
            ownerFeaturesUnlocked = false
        )

        // Save in Room immediately with profileId="" ("Pending Server Allocation") so offline state is clean & truthful
        dao?.let { localDao ->
            localDao.upsertBusiness(profile.toRoomEntity(SyncStatus.PENDING_SYNC.name))
            val existingUser = localDao.getUserProfile(uid)
            if (existingUser != null) {
                localDao.upsertUserProfile(
                    existingUser.copy(
                        activeBusinessId = businessId,
                        registrationState = regState.name,
                        phone = trimmedPhone.ifBlank { existingUser.phone },
                        updatedAtEpochMs = nowMs
                    )
                )
            }
        }

        val counterKey = if (businessType == BusinessType.WHOLESALER) "wholesaler" else "retailer"
        val prefix = ProfileIdFormat.prefix(businessType)
        val lockId = "${uid}_${businessType.name}"
        val cleanSummary = catalogSummary.trim().ifBlank { "$trimmedCat wholesale supply" }.take(500)
        val cleanMoq = moqText.trim().ifBlank { "10 Units MOQ" }.take(200)

        try {
            val allocatedProfile = db.runTransaction { tx ->
                val lockRef = db.collection("profileProvisioningLocks").document(lockId)
                val userRef = db.collection("users").document(uid)
                val counterRef = db.collection("profileIdCounters").document(counterKey)

                val lockSnap = tx.get(lockRef)
                val userSnap = tx.get(userRef)
                val counterSnap = tx.get(counterRef)

                if (lockSnap.exists()) {
                    val lockedBizId = lockSnap.getString("businessId").orEmpty()
                    if (lockedBizId.isNotBlank()) {
                        val existingBizSnap = tx.get(db.collection("businesses").document(lockedBizId))
                        val existingDomain = existingBizSnap.toObject(FsBusiness::class.java)?.toDomain()
                        if (existingDomain != null) {
                            return@runTransaction existingDomain
                        }
                    }
                }

                val seqToAllocate = if (counterSnap.exists()) {
                    (counterSnap.getLong("nextSeq") ?: 1L).coerceAtLeast(1L)
                } else 1L
                val nextSeqAfter = seqToAllocate + 1L
                val allocatedId = ProfileIdFormat.format(businessType, seqToAllocate)
                val indexRef = db.collection("profileIdIndex").document(allocatedId)
                val indexSnap = tx.get(indexRef)
                check(!indexSnap.exists()) { "Profile ID $allocatedId collision detected; retry transaction." }

                if (counterSnap.exists()) {
                    tx.update(
                        counterRef,
                        mapOf(
                            "nextSeq" to nextSeqAfter,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        counterRef,
                        mapOf(
                            "prefix" to prefix,
                            "nextSeq" to nextSeqAfter,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    lockRef,
                    mapOf(
                        "uid" to uid,
                        "businessId" to businessId,
                        "profileId" to allocatedId,
                        "businessType" to businessType.name,
                        "createdAtEpochMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    indexRef,
                    mapOf(
                        "profileId" to allocatedId,
                        "businessId" to businessId,
                        "ownerUid" to uid,
                        "businessType" to businessType.name,
                        "createdAtEpochMs" to nowMs
                    )
                )

                val bizPayload = mapOf(
                    "ownerUid" to uid,
                    "name" to trimmedName,
                    "nameLower" to trimmedName.lowercase(java.util.Locale.ROOT),
                    "ownerName" to ownerDisplayName,
                    "ownerEmail" to ownerEmail,
                    "businessType" to businessType.name,
                    "status" to initialStatus.name,
                    "city" to trimmedCity,
                    "phone" to trimmedPhone,
                    "category" to trimmedCat,
                    "taxRateBps" to 0,
                    "allowNegativeStock" to false,
                    "subscriptionStatus" to "NONE",
                    "subscriptionExpiresAtEpochMs" to 0L,
                    "profileId" to allocatedId,
                    "verificationStatus" to VerificationStatus.PENDING.name,
                    "verificationUpdatedAtEpochMs" to nowMs,
                    "verificationNote" to "",
                    "ownerFeaturesUnlocked" to false,
                    "createdAtEpochMs" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(db.collection("businesses").document(businessId), bizPayload)

                if (businessType == BusinessType.WHOLESALER) {
                    tx.set(
                        db.collection("publicWholesalers").document(businessId),
                        mapOf(
                            "businessId" to businessId,
                            "ownerUid" to uid,
                            "name" to trimmedName,
                            "city" to trimmedCity,
                            "category" to trimmedCat,
                            "approvalStatus" to BusinessStatus.PENDING_APPROVAL.name,
                            "catalogSummary" to cleanSummary,
                            "moqText" to cleanMoq,
                            "ratingAvg" to 0.0,
                            "ratingCount" to 0,
                            "ratingSum" to 0,
                            "sponsoredUntilEpochMs" to 0L,
                            "profileId" to allocatedId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    db.collection("verificationApplications").document("ver_$businessId"),
                    mapOf(
                        "applicationId" to "ver_$businessId",
                        "businessId" to businessId,
                        "profileId" to allocatedId,
                        "applicantUid" to uid,
                        "businessType" to businessType.name,
                        "businessName" to trimmedName,
                        "ownerName" to ownerDisplayName,
                        "ownerEmail" to ownerEmail,
                        "phone" to trimmedPhone,
                        "city" to trimmedCity,
                        "evidenceNote" to "Initial registration profile queued for verification.",
                        "evidenceUri" to "",
                        "status" to VerificationStatus.PENDING.name,
                        "submittedAtEpochMs" to nowMs,
                        "updatedAtEpochMs" to nowMs
                    )
                )

                if (!userSnap.exists()) {
                    tx.set(
                        userRef,
                        mapOf(
                            "uid" to uid,
                            "email" to ownerEmail,
                            "displayName" to ownerDisplayName,
                            "activeBusinessId" to businessId,
                            "primaryProfileId" to allocatedId,
                            "phone" to trimmedPhone,
                            "preferredLanguage" to "en",
                            "registrationState" to regState.name,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val userUpdate = mutableMapOf<String, Any>(
                        "displayName" to ownerDisplayName,
                        "activeBusinessId" to businessId,
                        "registrationState" to regState.name,
                        "phone" to trimmedPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (userSnap.getString("primaryProfileId").isNullOrBlank()) {
                        userUpdate["primaryProfileId"] = allocatedId
                    }
                    tx.update(userRef, userUpdate)
                }

                val notifId = "notif_welcome_$businessId"
                tx.set(
                    db.collection("notificationEvents").document(notifId),
                    mapOf(
                        "recipientUid" to uid,
                        "category" to "PROFILE_CREATED",
                        "title" to "Profile Created: $allocatedId",
                        "body" to "Your ${businessType.name.lowercase()} profile is registered ($allocatedId). Protected features unlock after Owner verification.",
                        "targetRoute" to "my_profile",
                        "dedupKey" to "welcome_$businessId",
                        "readAtEpochMs" to 0L,
                        "deliveryStatus" to "DELIVERED",
                        "createdAtEpochMs" to nowMs
                    )
                )

                profile.copy(profileId = allocatedId)
            }.await()

            profile = allocatedProfile
            dao?.let { localDao ->
                localDao.upsertBusiness(profile.toRoomEntity(SyncStatus.SYNCED.name))
                val existingUser = localDao.getUserProfile(uid)
                if (existingUser != null) {
                    localDao.upsertUserProfile(
                        existingUser.copy(
                            activeBusinessId = profile.id,
                            primaryProfileId = existingUser.primaryProfileId.ifBlank { profile.profileId },
                            registrationState = regState.name,
                            updatedAtEpochMs = nowMs
                        )
                    )
                }
                localDao.upsertVerificationApplication(
                    VerificationApplicationEntity(
                        applicationId = "ver_${profile.id}",
                        businessId = profile.id,
                        profileId = profile.profileId,
                        applicantUid = uid,
                        accountType = profile.businessType.name,
                        businessName = profile.name,
                        ownerName = profile.ownerName,
                        phone = profile.phone,
                        city = profile.city,
                        notes = "Initial registration profile queued for verification.",
                        evidenceUri = "",
                        status = VerificationStatus.PENDING.name,
                        submittedAtEpochMs = nowMs,
                        updatedAtEpochMs = nowMs,
                        syncStatus = SyncStatus.SYNCED.name
                    )
                )
            }
        } catch (remoteErr: Exception) {
            val fsErr = generateSequence<Throwable>(remoteErr) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                throw remoteErr
            }
            // Transient offline error: keep Room business with profileId="" and queue atomic allocation on sync
            dao?.upsertPendingSyncOp(
                PendingSyncOpEntity(
                    id = "op_biz_$businessId",
                    userId = uid,
                    businessId = businessId,
                    entityType = "BUSINESS",
                    entityId = businessId,
                    operation = "UPSERT",
                    status = SyncOutboxStatus.PENDING.name,
                    retryCount = 0,
                    lastError = remoteErr.message.orEmpty().take(120),
                    createdAtEpochMs = nowMs,
                    payloadJson = JSONObject().apply {
                        put("catalogSummary", cleanSummary)
                        put("moqText", cleanMoq)
                    }.toString()
                )
            )
            appContext?.let { KarobarSyncWorker.enqueueImmediateSync(it, businessId) }
        }

        Result.success(profile)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "businesses")
        Result.failure(e)
    }

    override suspend fun submitVerificationApplication(
        uid: String,
        business: BusinessProfile,
        ownerName: String,
        phone: String,
        city: String,
        notes: String,
        evidenceUri: String
    ): Result<VerificationApplicationItem> = try {
        val currentUid = requireUserId()
        check(currentUid == uid && uid == business.ownerUid)
        val nowMs = System.currentTimeMillis()
        val appId = "ver_${business.id}_${nowMs}"
        val cleanOwner = ownerName.trim().ifBlank { business.ownerName.ifBlank { business.name } }.take(120)
        val cleanPhone = phone.trim().ifBlank { business.phone }.take(40)
        val cleanCity = city.trim().ifBlank { business.city }.take(80)
        val cleanNotes = notes.trim().take(600)
        val item = VerificationApplicationItem(
            applicationId = appId,
            businessId = business.id,
            profileId = business.profileId,
            applicantUid = uid,
            accountType = business.businessType,
            businessName = business.name,
            ownerName = cleanOwner,
            phone = cleanPhone,
            city = cleanCity,
            notes = cleanNotes,
            evidenceUri = evidenceUri.trim().take(400),
            status = VerificationStatus.PENDING,
            submittedAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs,
            syncStatus = SyncStatus.PENDING_SYNC
        )
        dao?.upsertVerificationApplication(item.toRoomEntity())
        try {
            db.collection("verificationApplications").document(appId).set(
                mapOf(
                    "applicationId" to item.applicationId,
                    "businessId" to item.businessId,
                    "profileId" to item.profileId,
                    "applicantUid" to item.applicantUid,
                    "businessType" to item.accountType.name,
                    "businessName" to item.businessName,
                    "ownerName" to item.ownerName,
                    "ownerEmail" to business.ownerEmail.ifBlank { auth.currentUser?.email.orEmpty() }.take(200),
                    "phone" to item.phone,
                    "city" to item.city,
                    "evidenceNote" to item.notes,
                    "evidenceUri" to item.evidenceUri,
                    "status" to VerificationStatus.PENDING.name,
                    "submittedAtEpochMs" to item.submittedAtEpochMs,
                    "updatedAtEpochMs" to item.updatedAtEpochMs
                )
            ).await()
            dao?.upsertVerificationApplication(item.copy(syncStatus = SyncStatus.SYNCED).toRoomEntity())
            Result.success(item.copy(syncStatus = SyncStatus.SYNCED))
        } catch (_: Exception) {
            dao?.upsertPendingSyncOp(
                PendingSyncOpEntity(
                    id = "op_ver_$appId",
                    userId = uid,
                    businessId = business.id,
                    entityType = "VERIFICATION_APP",
                    entityId = appId,
                    operation = "UPSERT",
                    status = SyncOutboxStatus.PENDING.name,
                    retryCount = 0,
                    lastError = "Offline verification submission queued",
                    createdAtEpochMs = nowMs
                )
            )
            appContext?.let { KarobarSyncWorker.enqueueImmediateSync(it, business.id) }
            Result.success(item)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun updateBusinessSettings(
        businessId: String,
        name: String,
        city: String,
        phone: String,
        category: String,
        taxRateBps: Int,
        allowNegativeStock: Boolean
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(businessId.isNotBlank()) { "Business ID required" }
        val trimmedName = name.trim().take(120)
        val trimmedCity = city.trim().take(80)
        val trimmedCat = category.trim().take(80)
        require(trimmedName.isNotBlank() && trimmedCity.isNotBlank() && trimmedCat.isNotBlank()) {
            "Name, city, and category are required"
        }
        val clampedTax = taxRateBps.coerceIn(0, 5000)
        val nowMs = System.currentTimeMillis()
        val existingBiz = dao?.getBusinessById(businessId)
        existingBiz?.let { existing ->
            dao.upsertBusiness(
                existing.copy(
                    name = trimmedName,
                    city = trimmedCity,
                    phone = phone.trim().take(40),
                    category = trimmedCat,
                    taxRateBps = clampedTax,
                    allowNegativeStock = allowNegativeStock,
                    updatedAtEpochMs = nowMs,
                    syncStatus = SyncStatus.PENDING_SYNC.name
                )
            )
        }
        try {
            val batch = db.batch()
            batch.update(
                db.collection("businesses").document(businessId),
                mapOf(
                    "name" to trimmedName,
                    "nameLower" to trimmedName.lowercase(java.util.Locale.ROOT),
                    "city" to trimmedCity,
                    "phone" to phone.trim().take(40),
                    "category" to trimmedCat,
                    "taxRateBps" to clampedTax,
                    "allowNegativeStock" to allowNegativeStock,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (existingBiz?.businessType == BusinessType.WHOLESALER.name) {
                batch.update(
                    db.collection("publicWholesalers").document(businessId),
                    mapOf(
                        "name" to trimmedName,
                        "city" to trimmedCity,
                        "category" to trimmedCat,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            dao?.markBusinessSyncStatus(businessId, SyncStatus.SYNCED.name)
        } catch (remoteErr: Exception) {
            dao?.upsertPendingSyncOp(
                PendingSyncOpEntity(
                    id = "op_biz_upd_$businessId",
                    userId = uid,
                    businessId = businessId,
                    entityType = "BUSINESS",
                    entityId = businessId,
                    operation = "UPSERT",
                    status = SyncOutboxStatus.PENDING.name,
                    retryCount = 0,
                    lastError = remoteErr.message.orEmpty().take(120),
                    createdAtEpochMs = nowMs
                )
            )
            appContext?.let { KarobarSyncWorker.enqueueImmediateSync(it, businessId) }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId")
        Result.failure(e)
    }
}

private fun BusinessProfile.toRoomEntity(syncStatus: String) = BusinessEntity(
    id = id,
    ownerUid = ownerUid,
    name = name,
    businessType = businessType.name,
    status = status.name,
    city = city,
    phone = phone,
    category = category,
    taxRateBps = taxRateBps,
    allowNegativeStock = allowNegativeStock,
    subscriptionStatus = subscriptionStatus.name,
    subscriptionExpiresAtEpochMs = subscriptionExpiresAtEpochMs,
    statusReason = statusReason,
    syncStatus = syncStatus,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = System.currentTimeMillis(),
    profileId = profileId,
    ownerName = ownerName,
    ownerEmail = ownerEmail,
    verificationStatus = verificationStatus.name,
    verificationUpdatedAtEpochMs = verificationUpdatedAtEpochMs,
    verificationNote = verificationNote,
    ownerFeaturesUnlocked = ownerFeaturesUnlocked
)

private fun BusinessEntity.toDomain() = BusinessProfile(
    id = id,
    ownerUid = ownerUid,
    name = name,
    businessType = BusinessType.fromRaw(businessType),
    status = BusinessStatus.fromRaw(status),
    city = city,
    phone = phone,
    category = category,
    taxRateBps = taxRateBps,
    allowNegativeStock = allowNegativeStock,
    subscriptionStatus = SubscriptionStatus.fromRaw(subscriptionStatus),
    subscriptionExpiresAtEpochMs = subscriptionExpiresAtEpochMs,
    statusReason = statusReason,
    createdAtEpochMs = createdAtEpochMs,
    profileId = profileId,
    ownerName = ownerName,
    ownerEmail = ownerEmail,
    verificationStatus = VerificationStatus.fromRaw(verificationStatus),
    verificationUpdatedAtEpochMs = verificationUpdatedAtEpochMs,
    verificationNote = verificationNote,
    ownerFeaturesUnlocked = ownerFeaturesUnlocked
)

private fun UserProfileEntity.toDomain() = UserProfileItem(
    uid = uid,
    email = email,
    displayName = displayName,
    activeBusinessId = activeBusinessId,
    preferredLanguage = preferredLanguage,
    registrationState = RegistrationState.fromRaw(registrationState),
    isOwnerAdminCached = isOwnerAdminCached,
    updatedAtEpochMs = updatedAtEpochMs,
    primaryProfileId = primaryProfileId,
    phone = phone,
    createdAtEpochMs = createdAtEpochMs
)

private fun FeatureEntitlementItem.toRoomEntity() = FeatureEntitlementEntity(
    id = "${businessId}__$featureKey",
    businessId = businessId,
    ownerUid = ownerUid,
    featureKey = featureKey,
    enabled = enabled,
    grantedByUid = grantedByUid,
    note = note,
    expiresAtEpochMs = expiresAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

private fun FeatureEntitlementEntity.toDomain() = FeatureEntitlementItem(
    businessId = businessId,
    ownerUid = ownerUid,
    featureKey = featureKey,
    enabled = enabled,
    grantedByUid = grantedByUid,
    note = note,
    expiresAtEpochMs = expiresAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

private fun VerificationApplicationItem.toRoomEntity() = VerificationApplicationEntity(
    applicationId = applicationId,
    businessId = businessId,
    profileId = profileId,
    applicantUid = applicantUid,
    accountType = accountType.name,
    businessName = businessName,
    ownerName = ownerName,
    phone = phone,
    city = city,
    notes = notes,
    evidenceUri = evidenceUri,
    status = status.name,
    reviewReason = reviewReason,
    reviewedByUid = reviewedByUid,
    submittedAtEpochMs = submittedAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    syncStatus = syncStatus.name
)

private fun VerificationApplicationEntity.toDomain() = VerificationApplicationItem(
    applicationId = applicationId,
    businessId = businessId,
    profileId = profileId,
    applicantUid = applicantUid,
    accountType = BusinessType.fromRaw(accountType),
    businessName = businessName,
    ownerName = ownerName,
    phone = phone,
    city = city,
    notes = notes,
    evidenceUri = evidenceUri,
    status = VerificationStatus.fromRaw(status),
    reviewReason = reviewReason,
    reviewedByUid = reviewedByUid,
    submittedAtEpochMs = submittedAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun OwnerMessageEntity.toDomain() = OwnerMessageItem(
    messageId = messageId,
    senderId = senderId,
    recipientUid = recipientUid,
    recipientScope = recipientScope,
    title = title,
    messageText = messageText,
    createdAtEpochMs = createdAtEpochMs,
    expiresAtEpochMs = expiresAtEpochMs,
    readStatus = MessageReadStatus.fromRaw(readStatus),
    readAtEpochMs = readAtEpochMs,
    deliveryStatus = deliveryStatus,
    deletedAtEpochMs = deletedAtEpochMs,
    deletionReason = deletionReason,
    syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun NotificationEventEntity.toDomain() = NotificationEventItem(
    eventId = eventId,
    recipientUid = recipientUid,
    category = category,
    title = title,
    body = body,
    targetRoute = targetRoute,
    dedupKey = dedupKey,
    readAtEpochMs = readAtEpochMs,
    deliveryStatus = deliveryStatus,
    createdAtEpochMs = createdAtEpochMs
)
