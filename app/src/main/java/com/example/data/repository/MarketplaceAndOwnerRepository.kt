package com.example.data.repository

import android.content.Context
import com.example.data.local.AdCampaignEntity
import com.example.data.local.AdPaymentEntity
import com.example.data.local.FeatureEntitlementEntity
import com.example.data.local.KarobarDao
import com.example.data.local.OwnerMessageEntity
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.PlatformConfigEntity
import com.example.data.local.SponsorApplicationEntity
import com.example.data.local.SupportTicketEntity
import com.example.data.local.VerificationApplicationEntity
import com.example.data.local.WholesalerApprovalEntity
import com.example.data.local.WholesalerPaymentEntity
import com.example.data.remote.FsAdCampaign
import com.example.data.remote.FsAdPayment
import com.example.data.remote.FsAnnouncement
import com.example.data.remote.FsBusiness
import com.example.data.remote.FsEnquiry
import com.example.data.remote.FsFeatureEntitlement
import com.example.data.remote.FsOwnerAuditLog
import com.example.data.remote.FsOwnerMessage
import com.example.data.remote.FsPlatformConfig
import com.example.data.remote.FsPromotion
import com.example.data.remote.FsPublicWholesaler
import com.example.data.remote.FsSponsorApplication
import com.example.data.remote.FsSupportTicket
import com.example.data.remote.FsUserProfile
import com.example.data.remote.FsVerificationApplication
import com.example.data.remote.FsWholesalerApproval
import com.example.data.remote.FsWholesalerPayment
import com.example.data.remote.FsWholesalerRating
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.data.sync.KarobarSyncWorker
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AdCtaAction
import com.example.domain.model.AdFormat
import com.example.domain.model.AdPaymentRecord
import com.example.domain.model.AdPlacement
import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.EnquiryItem
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.MessageReadStatus
import com.example.domain.model.OwnerAuditEntry
import com.example.domain.model.OwnerMessageItem
import com.example.domain.model.OwnerProfileSearchResult
import com.example.domain.model.PlatformConfigSnapshot
import com.example.domain.model.PlatformSettings
import com.example.domain.model.PromoStatus
import com.example.domain.model.PromoType
import com.example.domain.model.PromotionItem
import com.example.domain.model.SponsorApplicationItem
import com.example.domain.model.SponsorLifecycleState
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupportTicketItem
import com.example.domain.model.SyncOutboxStatus
import com.example.domain.model.SyncStatus
import com.example.domain.model.TicketStatus
import com.example.domain.model.TicketType
import com.example.domain.model.VerificationApplicationItem
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WholesalerApprovalRecord
import com.example.domain.model.WholesalerListing
import com.example.domain.model.WholesalerPaymentRecord
import com.example.domain.model.WholesalerReview
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.repository.SupportRepository
import com.example.domain.rules.AdDestinationValidator
import com.example.domain.rules.AnnouncementPolicy
import com.example.domain.rules.ProfileIdFormat
import com.example.domain.rules.RoleAndEntitlementPolicy
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToLong

class MarketplaceAndOwnerRepository(
    private val db: FirebaseFirestore,
    private val dao: KarobarDao,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null
) : MarketplaceRepository, SupportRepository, OwnerAdminRepository {

    private val ownerStreamErrorsFlow = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 16)

    override fun observeOwnerStreamErrors(): Flow<String> = ownerStreamErrorsFlow

    private fun recordOwnerStreamError(path: String, error: Throwable): String {
        val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        val chosen = fsErr ?: error
        handleFirestoreError(chosen, OperationType.LIST, path)
        val msg = chosen.message ?: "Failed to load $path"
        ownerStreamErrorsFlow.tryEmit(msg)
        return msg
    }

    private fun <T> Flow<List<T>>.onErrorEmitLastCached(path: String): Flow<List<T>> {
        val lastKnown = AtomicReference<List<T>>(emptyList())
        return this
            .onEach { lastKnown.set(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                recordOwnerStreamError(path, error)
                emit(lastKnown.get())
            }
    }

    private fun utcDayKey(nowMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(nowMs))

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in with Google.")

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    // --- MARKETPLACE ---
    override fun observeApprovedWholesalers(): Flow<List<WholesalerListing>> =
        db.collection("publicWholesalers")
            .whereEqualTo("approvalStatus", BusinessStatus.APPROVED.name)
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.toObjects(FsPublicWholesaler::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "publicWholesalers")
                throw error
            }

    override fun observeWholesalerReviews(wholesalerId: String): Flow<List<WholesalerReview>> {
        if (wholesalerId.isBlank()) return flow { emit(emptyList()) }
        return db.collection("publicWholesalers").document(wholesalerId)
            .collection("ratings")
            .limit(50)
            .snapshots()
            .map { snap ->
                snap.toObjects(FsWholesalerRating::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "publicWholesalers/$wholesalerId/ratings")
                emit(emptyList())
            }
    }

    override fun observeMyEnquiries(uid: String, isWholesaler: Boolean): Flow<List<EnquiryItem>> {
        if (uid.isBlank()) return flow { emit(emptyList()) }
        val field = if (isWholesaler) "wholesalerOwnerUid" else "retailerUid"
        return db.collection("enquiries")
            .whereEqualTo(field, uid)
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.toObjects(FsEnquiry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "enquiries")
                emit(emptyList())
            }
    }

    override fun observeMyPromotions(uid: String): Flow<List<PromotionItem>> {
        if (uid.isBlank()) return flow { emit(emptyList()) }
        return db.collection("promotions")
            .whereEqualTo("ownerUid", uid)
            .limit(50)
            .snapshots()
            .map { snap ->
                snap.toObjects(FsPromotion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "promotions")
                emit(emptyList())
            }
    }

    override fun observeActivePromotions(): Flow<List<PromotionItem>> =
        db.collection("promotions")
            .whereEqualTo("status", PromoStatus.ACTIVE.name)
            .limit(50)
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.toObjects(FsPromotion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .filter { it.expiresAtEpochMs > nowMs }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "promotions")
                emit(emptyList())
            }

    override fun observePlatformSettings(): Flow<PlatformSettings> {
        val remoteFlow = db.collection("platformConfig").document("settings")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(FsPlatformConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()
                    ?.also { cfg ->
                        dao.upsertPlatformConfig(
                            PlatformConfigEntity(
                                id = "settings",
                                configurationVersion = cfg.configurationVersion,
                                configJson = serializeSettings(cfg),
                                updatedByUid = cfg.updatedByUid,
                                updatedAtEpochMs = cfg.updatedAtEpochMs,
                                syncStatus = SyncStatus.SYNCED.name
                            )
                        )
                    }
            }
            .catch { emit(null) }

        return combine(
            dao.observePlatformConfig(),
            remoteFlow.onStart { emit(null) }
        ) { local, remote ->
            remote ?: local?.let { deserializeSettings(it.configJson) } ?: PlatformSettings()
        }
    }

    override fun observeDeliverableAdCampaigns(): Flow<List<AdCampaignItem>> {
        val remoteFlow = db.collection("adCampaigns")
            .whereIn("status", listOf(AdCampaignStatus.ACTIVE.name, AdCampaignStatus.SCHEDULED.name))
            .limit(100)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsAdCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                dao.upsertAdCampaigns(list.map { it.toRoomEntity() })
                list
            }
            .catch { emit(emptyList()) }

        return combine(
            dao.observeDeliverableAdCampaigns(),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toDomain() }
        }
    }

    override fun observeMyAdCampaigns(uid: String): Flow<List<AdCampaignItem>> {
        if (uid.isBlank()) return flow { emit(emptyList()) }
        val remoteFlow = db.collection("adCampaigns")
            .whereEqualTo("ownerUid", uid)
            .limit(50)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsAdCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                dao.upsertAdCampaigns(list.map { it.toRoomEntity() })
                list
            }
            .catch { emit(emptyList()) }

        return combine(
            dao.observeMyAdCampaigns(uid),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toDomain() }
        }
    }

    override fun observeMySponsorApplications(uid: String): Flow<List<SponsorApplicationItem>> {
        if (uid.isBlank()) return flow { emit(emptyList()) }
        val remoteFlow = db.collection("sponsorApplications")
            .whereEqualTo("applicantUid", uid)
            .limit(50)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsSponsorApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                dao.upsertSponsorApplications(list.map { it.toRoomEntity() })
                list
            }
            .catch { emit(emptyList()) }

        return combine(
            dao.observeSponsorApplicationsForUser(uid),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toDomain() }
        }
    }

    override suspend fun submitWholesalerReview(
        wholesaler: WholesalerListing,
        reviewerUid: String,
        reviewerName: String,
        stars: Int,
        comment: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == reviewerUid)
        if (!RoleAndEntitlementPolicy.canRateWholesaler(wholesaler, uid)) {
            return Result.failure(IllegalStateException("Wholesalers cannot rate their own business."))
        }
        val clampedStars = stars.coerceIn(1, 5)
        val wholesalerRef = db.collection("publicWholesalers").document(wholesaler.businessId)
        val ratingDocRef = wholesalerRef.collection("ratings").document(uid)
        val mutationId = newId("rat")

        // Transactional O(1) incremental rating update + mutationId idempotency token
        db.runTransaction { tx ->
            val wholesalerSnap = tx.get(wholesalerRef)
            val existingRatingSnap = tx.get(ratingDocRef)
            val prevCount = wholesalerSnap.getLong("ratingCount") ?: wholesaler.ratingCount.toLong()
            val prevAvg = wholesalerSnap.getDouble("ratingAvg") ?: wholesaler.ratingAvg
            val prevSum = wholesalerSnap.getLong("ratingSum")
                ?: (prevAvg * prevCount.toDouble()).roundToLong()

            val oldStars = if (existingRatingSnap.exists()) existingRatingSnap.getLong("stars") else null
            val newCount = if (oldStars != null) prevCount.coerceAtLeast(1L) else prevCount + 1L
            val newSum = if (oldStars != null) (prevSum - oldStars + clampedStars).coerceAtLeast(0L) else prevSum + clampedStars
            val newAvg = if (newCount > 0L) newSum.toDouble() / newCount.toDouble() else 0.0

            val ratingPayload = mutableMapOf<String, Any>(
                "wholesalerId" to wholesaler.businessId,
                "reviewerUid" to uid,
                "reviewerName" to reviewerName.ifBlank { "Verified Retailer" }.take(120),
                "stars" to clampedStars,
                "comment" to comment.trim().take(500),
                "reported" to false,
                "ratingMutationId" to mutationId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existingRatingSnap.exists() || existingRatingSnap.getTimestamp("createdAt") == null) {
                ratingPayload["createdAt"] = FieldValue.serverTimestamp()
            }
            tx.set(ratingDocRef, ratingPayload, SetOptions.merge())
            tx.update(
                wholesalerRef,
                mapOf(
                    "ratingAvg" to newAvg,
                    "ratingCount" to newCount,
                    "ratingSum" to newSum,
                    "lastRatingMutationId" to mutationId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            null
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "publicWholesalers/${wholesaler.businessId}/ratings")
        Result.failure(e)
    }

    override suspend fun submitEnquiry(
        retailerUid: String,
        retailerBusinessId: String,
        retailerName: String,
        wholesaler: WholesalerListing,
        requestedItems: String,
        message: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == retailerUid)
        val id = newId("enq")
        db.collection("enquiries").document(id).set(
            mapOf(
                "retailerUid" to uid,
                "retailerBusinessId" to retailerBusinessId,
                "retailerName" to retailerName.ifBlank { "Retailer" }.take(120),
                "wholesalerBusinessId" to wholesaler.businessId,
                "wholesalerOwnerUid" to wholesaler.ownerUid,
                "wholesalerName" to wholesaler.name.take(120),
                "requestedItems" to requestedItems.trim().ifBlank { "General Quote" }.take(500),
                "message" to message.trim().take(500),
                "status" to "OPEN",
                "quoteAmountPaisa" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        emitNotification(
            recipientUid = wholesaler.ownerUid,
            category = "ENQUIRY",
            title = "New Wholesale Enquiry",
            body = "$retailerName requested quote: ${requestedItems.take(80)}",
            targetRoute = "discover_wholesalers",
            dedupKey = "enq_new_$id",
            senderUid = uid,
            sourceId = id
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "enquiries")
        Result.failure(e)
    }

    override suspend fun respondToEnquiry(
        enquiryId: String,
        quoteSummary: String,
        quoteAmountPaisa: Long
    ): Result<Unit> = try {
        val uid = requireUserId()
        val enqRef = db.collection("enquiries").document(enquiryId)
        val snap = runCatching { enqRef.get().await() }.getOrNull()
        val retailerUid = snap?.getString("retailerUid").orEmpty()
        val wholesalerName = snap?.getString("wholesalerName").orEmpty().ifBlank { "Wholesaler" }
        enqRef.update(
            mapOf(
                "status" to "QUOTED",
                "quoteSummary" to quoteSummary.trim().take(500),
                "quoteAmountPaisa" to quoteAmountPaisa.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        if (retailerUid.isNotBlank() && retailerUid != uid) {
            emitNotification(
                recipientUid = retailerUid,
                category = "ENQUIRY_QUOTE",
                title = "Quote from $wholesalerName",
                body = quoteSummary.trim().ifBlank { "New wholesale quote received." }.take(160),
                targetRoute = "discover_wholesalers",
                dedupKey = "enq_quote_${enquiryId}_${System.currentTimeMillis() / 60000L}",
                senderUid = uid,
                sourceId = enquiryId
            )
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "enquiries/$enquiryId")
        Result.failure(e)
    }

    override suspend fun submitPromotionRequest(
        promoType: PromoType,
        business: BusinessProfile,
        headline: String,
        description: String,
        targetCity: String,
        audience: String,
        amountPaisa: Long,
        paymentRef: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == business.ownerUid)
        val id = newId("promo")
        db.collection("promotions").document(id).set(
            mapOf(
                "promoType" to promoType.name,
                "businessId" to business.id,
                "ownerUid" to uid,
                "businessName" to business.name.take(120),
                "headline" to headline.trim().ifBlank { business.name }.take(120),
                "description" to description.trim().take(500),
                "targetCity" to targetCity.trim().ifBlank { business.city }.take(80),
                "audience" to audience.ifBlank { "RETAILERS" }.take(60),
                "amountPaisa" to amountPaisa.coerceAtLeast(0L),
                "paymentRef" to paymentRef.trim().ifBlank { "MANUAL-PENDING" }.take(120),
                "status" to PromoStatus.PENDING_PAYMENT_VERIFICATION.name,
                "startAtEpochMs" to 0L,
                "expiresAtEpochMs" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "promotions")
        Result.failure(e)
    }

    override suspend fun submitSponsorApplication(
        applicantUid: String,
        business: BusinessProfile?,
        contactName: String,
        contactPhone: String,
        city: String,
        category: String,
        packageTier: String,
        headline: String,
        message: String,
        targetPlacement: AdPlacement,
        budgetPaisa: Long
    ): Result<SponsorApplicationItem> = try {
        val uid = requireUserId()
        check(uid == applicantUid)
        val trimmedContact = contactName.trim().take(120)
        val trimmedHeadline = headline.trim().take(120)
        require(trimmedContact.isNotBlank()) { "Contact name is required." }
        require(trimmedHeadline.isNotBlank()) { "Sponsorship headline is required." }

        val id = newId("spon")
        val nowMs = System.currentTimeMillis()
        val item = SponsorApplicationItem(
            applicationId = id,
            applicantUid = uid,
            businessId = business?.id.orEmpty(),
            businessName = business?.name ?: trimmedContact,
            contactName = trimmedContact,
            contactPhone = contactPhone.trim().take(40),
            city = city.trim().ifBlank { business?.city ?: "Lahore" }.take(80),
            category = category.trim().ifBlank { business?.category ?: "General" }.take(80),
            packageTier = packageTier.ifBlank { "STANDARD" }.take(40),
            headline = trimmedHeadline,
            message = message.trim().take(600),
            targetPlacement = targetPlacement,
            budgetPaisa = budgetPaisa.coerceAtLeast(0L),
            state = SponsorLifecycleState.SPONSOR_APPLICATION_SUBMITTED,
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs,
            syncStatus = SyncStatus.PENDING_SYNC
        )
        dao.upsertSponsorApplication(item.toRoomEntity())
        try {
            db.collection("sponsorApplications").document(id).set(
                mapOf(
                    "applicantUid" to item.applicantUid,
                    "businessId" to item.businessId,
                    "businessName" to item.businessName,
                    "contactName" to item.contactName,
                    "contactPhone" to item.contactPhone,
                    "city" to item.city,
                    "category" to item.category,
                    "packageTier" to item.packageTier,
                    "headline" to item.headline,
                    "message" to item.message,
                    "targetPlacement" to item.targetPlacement.name,
                    "budgetPaisa" to item.budgetPaisa,
                    "state" to item.state.name,
                    "createdAtEpochMs" to item.createdAtEpochMs,
                    "updatedAtEpochMs" to item.updatedAtEpochMs
                )
            ).await()
            dao.markSponsorAppSyncStatus(id, SyncStatus.SYNCED.name)
            emitNotification(
                recipientUid = uid,
                category = "SPONSORSHIP",
                title = "Sponsor Application Submitted",
                body = "${item.headline} is queued for Owner review.",
                targetRoute = "advertise_with_us",
                dedupKey = "spon_sub_$id"
            )
            Result.success(item.copy(syncStatus = SyncStatus.SYNCED))
        } catch (remoteErr: Exception) {
            dao.upsertPendingSyncOp(
                PendingSyncOpEntity(
                    id = "op_spon_$id",
                    userId = uid,
                    businessId = item.businessId,
                    entityType = "SPONSOR_APP",
                    entityId = id,
                    operation = "UPSERT",
                    status = SyncOutboxStatus.PENDING.name,
                    retryCount = 0,
                    lastError = remoteErr.message.orEmpty().take(120),
                    createdAtEpochMs = nowMs
                )
            )
            appContext?.let { KarobarSyncWorker.enqueueImmediateSync(it, item.businessId) }
            Result.success(item)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun submitAdCampaignRequest(
        business: BusinessProfile,
        sponsorApplicationId: String,
        format: AdFormat,
        placement: AdPlacement,
        headline: String,
        description: String,
        mediaUrl: String,
        thumbnailUrl: String,
        mediaDurationSec: Int,
        ctaAction: AdCtaAction,
        destinationUrl: String,
        targetCity: String,
        audience: String,
        amountPaisa: Long,
        paymentRef: String
    ): Result<AdCampaignItem> = try {
        val uid = requireUserId()
        check(uid == business.ownerUid)
        val trimmedHeadline = headline.trim().take(120)
        require(trimmedHeadline.isNotBlank()) { "Ad headline is required." }
        require(AdDestinationValidator.isValidDestinationUrl(destinationUrl)) {
            "Enter a valid HTTPS destination URL or karobar:// action route."
        }
        val mediaReq = format == AdFormat.BANNER || format == AdFormat.VIDEO
        require(AdDestinationValidator.isValidMediaUrl(mediaUrl, required = mediaReq)) {
            "Banner and Video campaigns require a media asset or HTTPS media URL."
        }

        val id = newId("ad")
        val nowMs = System.currentTimeMillis()
        val campaign = AdCampaignItem(
            campaignId = id,
            businessId = business.id,
            ownerUid = uid,
            businessName = business.name.take(120),
            sponsorApplicationId = sponsorApplicationId.trim(),
            format = format,
            placement = placement,
            headline = trimmedHeadline,
            description = description.trim().take(500),
            mediaUrl = mediaUrl.trim(),
            thumbnailUrl = thumbnailUrl.trim(),
            mediaDurationSec = mediaDurationSec.coerceAtLeast(0),
            ctaAction = ctaAction,
            destinationUrl = destinationUrl.trim(),
            targetCity = targetCity.trim().ifBlank { "All" }.take(80),
            audience = audience.ifBlank { "ALL" }.take(60),
            amountPaisa = amountPaisa.coerceAtLeast(0L),
            paymentRef = paymentRef.trim().ifBlank { "CASH-PENDING" }.take(120),
            approvalStatus = "PENDING_REVIEW",
            paymentConfirmed = false,
            paymentReceiptId = "",
            status = AdCampaignStatus.PENDING_OWNER_REVIEW,
            startAtEpochMs = nowMs,
            expiresAtEpochMs = nowMs + 30L * 86_400_000L,
            dailyStartMinute = 0,
            dailyEndMinute = 1439,
            timezoneId = "Asia/Karachi",
            priority = 5,
            maxDailyFrequency = 10,
            impressionsCount = 0L,
            clicksCount = 0L,
            reviewReason = "",
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs,
            syncStatus = SyncStatus.PENDING_SYNC
        )
        dao.upsertAdCampaign(campaign.toRoomEntity())
        try {
            db.collection("adCampaigns").document(id).set(
                mapOf(
                    "businessId" to campaign.businessId,
                    "ownerUid" to campaign.ownerUid,
                    "businessName" to campaign.businessName,
                    "sponsorApplicationId" to campaign.sponsorApplicationId,
                    "format" to campaign.format.name,
                    "placement" to campaign.placement.name,
                    "headline" to campaign.headline,
                    "description" to campaign.description,
                    "mediaUrl" to campaign.mediaUrl,
                    "thumbnailUrl" to campaign.thumbnailUrl,
                    "mediaDurationSec" to campaign.mediaDurationSec,
                    "ctaAction" to campaign.ctaAction.name,
                    "destinationUrl" to campaign.destinationUrl,
                    "targetCity" to campaign.targetCity,
                    "audience" to campaign.audience,
                    "amountPaisa" to campaign.amountPaisa,
                    "paymentRef" to campaign.paymentRef,
                    "approvalStatus" to campaign.approvalStatus,
                    "paymentConfirmed" to false,
                    "paymentReceiptId" to "",
                    "status" to campaign.status.name,
                    "startAtEpochMs" to campaign.startAtEpochMs,
                    "expiresAtEpochMs" to campaign.expiresAtEpochMs,
                    "dailyStartMinute" to campaign.dailyStartMinute,
                    "dailyEndMinute" to campaign.dailyEndMinute,
                    "timezoneId" to campaign.timezoneId,
                    "priority" to campaign.priority,
                    "maxDailyFrequency" to campaign.maxDailyFrequency,
                    "impressionsCount" to 0L,
                    "clicksCount" to 0L,
                    "createdAtEpochMs" to campaign.createdAtEpochMs,
                    "updatedAtEpochMs" to campaign.updatedAtEpochMs
                )
            ).await()
            dao.markAdCampaignSyncStatus(id, SyncStatus.SYNCED.name)
            Result.success(campaign.copy(syncStatus = SyncStatus.SYNCED))
        } catch (remoteErr: Exception) {
            dao.upsertPendingSyncOp(
                PendingSyncOpEntity(
                    id = "op_ad_$id",
                    userId = uid,
                    businessId = business.id,
                    entityType = "AD_CAMPAIGN",
                    entityId = id,
                    operation = "UPSERT",
                    status = SyncOutboxStatus.PENDING.name,
                    retryCount = 0,
                    lastError = remoteErr.message.orEmpty().take(120),
                    createdAtEpochMs = nowMs
                )
            )
            appContext?.let { KarobarSyncWorker.enqueueImmediateSync(it, business.id) }
            Result.success(campaign)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun editAdCampaign(
        campaign: AdCampaignItem,
        format: AdFormat,
        placement: AdPlacement,
        headline: String,
        description: String,
        mediaUrl: String,
        thumbnailUrl: String,
        mediaDurationSec: Int,
        ctaAction: AdCtaAction,
        destinationUrl: String,
        targetCity: String,
        audience: String,
        paymentRef: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == campaign.ownerUid) { "Only the campaign owner can edit this creative." }
        require(
            campaign.status == AdCampaignStatus.PENDING_OWNER_REVIEW ||
                campaign.status == AdCampaignStatus.CHANGES_REQUESTED
        ) { "Only campaigns pending review or requesting changes can be edited." }

        val trimmedHeadline = headline.trim().take(120)
        require(trimmedHeadline.isNotBlank()) { "Ad headline is required." }
        require(AdDestinationValidator.isValidDestinationUrl(destinationUrl)) {
            "Enter a valid HTTPS destination URL or karobar:// action route."
        }
        val mediaReq = format == AdFormat.BANNER || format == AdFormat.VIDEO
        require(AdDestinationValidator.isValidMediaUrl(mediaUrl, required = mediaReq)) {
            "Banner and Video campaigns require a media asset or HTTPS media URL."
        }

        val nowMs = System.currentTimeMillis()
        val updated = campaign.copy(
            format = format,
            placement = placement,
            headline = trimmedHeadline,
            description = description.trim().take(500),
            mediaUrl = mediaUrl.trim(),
            thumbnailUrl = thumbnailUrl.trim(),
            mediaDurationSec = mediaDurationSec.coerceAtLeast(0),
            ctaAction = ctaAction,
            destinationUrl = destinationUrl.trim(),
            targetCity = targetCity.trim().ifBlank { "All" }.take(80),
            audience = audience.trim().ifBlank { "ALL" }.take(60),
            paymentRef = paymentRef.trim().ifBlank { campaign.paymentRef }.take(120),
            approvalStatus = "PENDING_REVIEW",
            status = AdCampaignStatus.PENDING_OWNER_REVIEW,
            updatedAtEpochMs = nowMs,
            syncStatus = SyncStatus.PENDING_SYNC
        )
        dao.upsertAdCampaign(updated.toRoomEntity())

        try {
            db.collection("adCampaigns").document(campaign.campaignId).update(
                mapOf(
                    "format" to updated.format.name,
                    "placement" to updated.placement.name,
                    "headline" to updated.headline,
                    "description" to updated.description,
                    "mediaUrl" to updated.mediaUrl,
                    "thumbnailUrl" to updated.thumbnailUrl,
                    "mediaDurationSec" to updated.mediaDurationSec,
                    "ctaAction" to updated.ctaAction.name,
                    "destinationUrl" to updated.destinationUrl,
                    "targetCity" to updated.targetCity,
                    "audience" to updated.audience,
                    "paymentRef" to updated.paymentRef,
                    "approvalStatus" to "PENDING_REVIEW",
                    "status" to AdCampaignStatus.PENDING_OWNER_REVIEW.name,
                    "updatedAtEpochMs" to nowMs
                )
            ).await()
            dao.markAdCampaignSyncStatus(campaign.campaignId, SyncStatus.SYNCED.name)
        } catch (remoteErr: Exception) {
            val fsErr = generateSequence<Throwable>(remoteErr) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                throw remoteErr
            }
            dao.upsertPendingSyncOp(
                PendingSyncOpEntity(
                    id = "op_ad_edit_${campaign.campaignId}",
                    userId = uid,
                    businessId = campaign.businessId,
                    entityType = "AD_CAMPAIGN",
                    entityId = campaign.campaignId,
                    operation = "UPSERT",
                    status = SyncOutboxStatus.PENDING.name,
                    retryCount = 0,
                    lastError = remoteErr.message.orEmpty().take(120),
                    createdAtEpochMs = nowMs
                )
            )
            appContext?.let { KarobarSyncWorker.enqueueImmediateSync(it, campaign.businessId) }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun updateOwnAdCampaignStatus(
        campaign: AdCampaignItem,
        newStatus: AdCampaignStatus
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == campaign.ownerUid) { "Only the campaign owner can update campaign status." }
        require(
            newStatus == AdCampaignStatus.ACTIVE ||
                newStatus == AdCampaignStatus.PAUSED ||
                newStatus == AdCampaignStatus.STOPPED
        ) { "Unsupported advertiser status transition." }
        require(campaign.approvalStatus == "APPROVED" && campaign.paymentConfirmed && campaign.paymentReceiptId.isNotBlank()) {
            "Campaign must be Owner-approved with verified cash payment first."
        }
        val nowMs = System.currentTimeMillis()
        val updated = campaign.copy(
            status = newStatus,
            updatedAtEpochMs = nowMs,
            syncStatus = SyncStatus.PENDING_SYNC
        )
        dao.upsertAdCampaign(updated.toRoomEntity())
        db.collection("adCampaigns").document(campaign.campaignId).update(
            mapOf(
                "status" to newStatus.name,
                "updatedAtEpochMs" to nowMs
            )
        ).await()
        dao.markAdCampaignSyncStatus(campaign.campaignId, SyncStatus.SYNCED.name)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordAdImpression(campaignId: String): Result<Unit> =
        recordAdTelemetryEvent(campaignId, eventType = "IMPRESSION", countField = "impressionsCount")

    override suspend fun recordAdClick(campaignId: String): Result<Unit> =
        recordAdTelemetryEvent(campaignId, eventType = "CLICK", countField = "clicksCount")

    private suspend fun recordAdTelemetryEvent(
        campaignId: String,
        eventType: String,
        countField: String
    ): Result<Unit> = try {
        val nowMs = System.currentTimeMillis()
        if (eventType == "IMPRESSION") {
            dao.incrementAdImpressionLocal(campaignId, nowMs)
        } else {
            dao.incrementAdClickLocal(campaignId, nowMs)
        }
        val uid = auth.currentUser?.uid
        if (!uid.isNullOrBlank()) {
            val dayKey = utcDayKey(nowMs)
            val eventId = "${uid}_${eventType}_$dayKey"
            runCatching {
                db.runTransaction { tx ->
                    val campRef = db.collection("adCampaigns").document(campaignId)
                    val eventRef = campRef.collection("events").document(eventId)
                    val eventSnap = tx.get(eventRef)
                    if (!eventSnap.exists()) {
                        val campSnap = tx.get(campRef)
                        if (campSnap.exists()) {
                            val currentVal = (campSnap.getLong(countField) ?: 0L).coerceAtLeast(0L)
                            tx.set(
                                eventRef,
                                mapOf(
                                    "uid" to uid,
                                    "campaignId" to campaignId,
                                    "eventType" to eventType,
                                    "dayKey" to dayKey,
                                    "createdAtEpochMs" to nowMs
                                )
                            )
                            tx.update(
                                campRef,
                                mapOf(
                                    countField to currentVal + 1L,
                                    "lastEventId" to eventId,
                                    "updatedAtEpochMs" to nowMs
                                )
                            )
                        }
                    }
                    null
                }.await()
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- SUPPORT TICKETS (WITH OFFLINE QUEUE) ---
    override fun observeMySupportTickets(userId: String): Flow<List<SupportTicketItem>> {
        if (userId.isBlank()) return flow { emit(emptyList()) }
        val remoteFlow = db.collection("supportTickets")
            .whereEqualTo("userId", userId)
            .limit(50)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsSupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
                dao.upsertSupportTickets(
                    list.map {
                        SupportTicketEntity(
                            id = it.id,
                            userId = it.userId,
                            businessId = it.businessId,
                            businessName = it.businessName,
                            ticketType = it.ticketType.name,
                            featureKey = it.featureKey,
                            subject = it.subject,
                            message = it.message,
                            status = it.status.name,
                            ownerReply = it.ownerReply,
                            syncStatus = SyncStatus.SYNCED.name,
                            createdAtEpochMs = it.createdAtEpochMs,
                            updatedAtEpochMs = it.createdAtEpochMs
                        )
                    }
                )
                list
            }
            .catch { emit(emptyList()) }

        return combine(
            dao.observeSupportTickets(userId),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map {
                SupportTicketItem(
                    id = it.id,
                    userId = it.userId,
                    businessId = it.businessId,
                    businessName = it.businessName,
                    ticketType = TicketType.fromRaw(it.ticketType),
                    featureKey = it.featureKey,
                    subject = it.subject,
                    message = it.message,
                    status = TicketStatus.fromRaw(it.status),
                    ownerReply = it.ownerReply,
                    createdAtEpochMs = it.createdAtEpochMs,
                    syncStatus = SyncStatus.fromRaw(it.syncStatus)
                )
            }
        }
    }

    override suspend fun submitSupportTicket(
        userId: String,
        businessId: String,
        businessName: String,
        ticketType: TicketType,
        featureKey: String,
        subject: String,
        message: String
    ): Result<Unit> = submitSupportTicketWithIdentity(
        userId = userId,
        businessId = businessId,
        businessName = businessName,
        profileId = dao.getBusinessById(businessId)?.profileId.orEmpty(),
        accountType = dao.getBusinessById(businessId)?.businessType.orEmpty(),
        ticketType = ticketType,
        featureKey = featureKey,
        subject = subject,
        message = message
    )

    override suspend fun submitSupportTicketWithIdentity(
        userId: String,
        businessId: String,
        businessName: String,
        profileId: String,
        accountType: String,
        ticketType: TicketType,
        featureKey: String,
        subject: String,
        message: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        val id = newId("tkt")
        val nowMs = System.currentTimeMillis()
        val resolvedBiz = dao.getBusinessById(businessId)
        val cleanProfileId = profileId.ifBlank { resolvedBiz?.profileId.orEmpty() }
        val cleanAccountType = accountType.ifBlank { resolvedBiz?.businessType.orEmpty() }
        val entity = SupportTicketEntity(
            id = id,
            userId = uid,
            businessId = businessId,
            businessName = businessName.ifBlank { "Karobar Business" }.take(120),
            ticketType = ticketType.name,
            featureKey = featureKey.take(64),
            subject = subject.trim().take(120),
            message = message.trim().take(1000),
            status = TicketStatus.OPEN.name,
            ownerReply = "",
            syncStatus = SyncStatus.PENDING_SYNC.name,
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs,
            profileId = cleanProfileId,
            accountType = cleanAccountType
        )
        dao.upsertSupportTicket(entity)

        val payload = mapOf(
            "userId" to uid,
            "businessId" to businessId,
            "businessName" to entity.businessName,
            "profileId" to cleanProfileId.takeIf { it.isNotBlank() },
            "accountType" to cleanAccountType.takeIf { it.isNotBlank() },
            "ticketType" to ticketType.name,
            "featureKey" to featureKey.takeIf { it.isNotBlank() },
            "subject" to entity.subject,
            "message" to entity.message,
            "status" to TicketStatus.OPEN.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>

        try {
            db.collection("supportTickets").document(id).set(payload).await()
            dao.markTicketSyncStatus(id, SyncStatus.SYNCED.name)
        } catch (remoteErr: Exception) {
            dao.upsertPendingSyncOp(
                PendingSyncOpEntity(
                    id = "op_tkt_$id",
                    userId = uid,
                    businessId = businessId,
                    entityType = "SUPPORT_TICKET",
                    entityId = id,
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
        handleFirestoreError(e, OperationType.CREATE, "supportTickets")
        Result.failure(e)
    }

    // --- OWNER ADMIN CONTROL CENTER ---
    override fun observeAllBusinesses(): Flow<List<BusinessProfile>> =
        db.collection("businesses").limit(200).snapshots()
            .map { snap ->
                snap.toObjects(FsBusiness::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
            }
            .onErrorEmitLastCached("businesses")

    override fun observeAllWholesalers(): Flow<List<WholesalerListing>> =
        db.collection("publicWholesalers").limit(200).snapshots()
            .map { snap ->
                snap.toObjects(FsPublicWholesaler::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
            }
            .onErrorEmitLastCached("publicWholesalers")

    override fun observeAllPromotions(): Flow<List<PromotionItem>> =
        db.collection("promotions").limit(200).snapshots()
            .map { snap ->
                snap.toObjects(FsPromotion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
            }
            .onErrorEmitLastCached("promotions")

    override fun observeAllAnnouncements(): Flow<List<AnnouncementBanner>> =
        db.collection("announcements").limit(50).snapshots()
            .map { snap ->
                snap.toObjects(FsAnnouncement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.publishedAtEpochMs }
            }
            .onErrorEmitLastCached("announcements")

    override fun observeAllTickets(): Flow<List<SupportTicketItem>> =
        db.collection("supportTickets").limit(200).snapshots()
            .map { snap ->
                snap.toObjects(FsSupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
            }
            .onErrorEmitLastCached("supportTickets")

    override fun observeAuditLogs(): Flow<List<OwnerAuditEntry>> =
        db.collection("ownerAuditLogs").limit(100).snapshots()
            .map { snap ->
                snap.toObjects(FsOwnerAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
            }
            .onErrorEmitLastCached("ownerAuditLogs")

    override fun observeAllSponsorApplications(): Flow<List<SponsorApplicationItem>> {
        val remoteFlow = db.collection("sponsorApplications").limit(200).snapshots()
            .map { snap ->
                val list = snap.toObjects(FsSponsorApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                dao.upsertSponsorApplications(list.map { it.toRoomEntity() })
                list
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                recordOwnerStreamError("sponsorApplications", error)
                emit(emptyList())
            }

        return combine(
            dao.observeAllSponsorApplications(),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toDomain() }
        }
    }

    override fun observeAllAdCampaigns(): Flow<List<AdCampaignItem>> {
        val remoteFlow = db.collection("adCampaigns").limit(200).snapshots()
            .map { snap ->
                val list = snap.toObjects(FsAdCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                dao.upsertAdCampaigns(list.map { it.toRoomEntity() })
                list
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                recordOwnerStreamError("adCampaigns", error)
                emit(emptyList())
            }

        return combine(
            dao.observeAllAdCampaigns(),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toDomain() }
        }
    }

    override fun observeAllAdPayments(): Flow<List<AdPaymentRecord>> {
        val remoteFlow = db.collection("adPayments").limit(200).snapshots()
            .map { snap ->
                val list = snap.toObjects(FsAdPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                dao.upsertAdPayments(list.map { it.toRoomEntity() })
                list
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                recordOwnerStreamError("adPayments", error)
                emit(emptyList())
            }

        return combine(
            dao.observeAllAdPayments(),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toDomain() }
        }
    }

    override fun observeAllOwnerMessages(): Flow<List<OwnerMessageItem>> =
        db.collection("ownerMessages").limit(100).snapshots()
            .map { snap ->
                snap.toObjects(FsOwnerMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
            }
            .onErrorEmitLastCached("ownerMessages")

    override fun observePlatformConfigHistory(): Flow<List<PlatformConfigSnapshot>> =
        db.collection("platformConfigHistory")
            .orderBy("configurationVersion", Query.Direction.DESCENDING)
            .limit(20)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    val ver = doc.getLong("configurationVersion") ?: return@mapNotNull null
                    val savedBy = doc.getString("savedByUid").orEmpty()
                    val savedAt = doc.getLong("savedAtEpochMs") ?: 0L
                    val json = doc.getString("configJson").orEmpty()
                    if (json.isBlank()) return@mapNotNull null
                    PlatformConfigSnapshot(
                        versionId = doc.id,
                        configurationVersion = ver,
                        savedByUid = savedBy,
                        savedAtEpochMs = savedAt,
                        settings = deserializeSettings(json)
                    )
                }
            }
            .onErrorEmitLastCached("platformConfigHistory")

    override fun observeAllVerificationApplications(): Flow<List<VerificationApplicationItem>> {
        val remoteFlow = db.collection("verificationApplications")
            .limit(200)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsVerificationApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.submittedAtEpochMs }
                if (list.isNotEmpty()) {
                    dao.upsertVerificationApplications(list.map { it.toVerificationRoomEntity() })
                }
                list
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                recordOwnerStreamError("verificationApplications", error)
                emit(emptyList())
            }
        return combine(
            dao.observeAllVerificationApplications(),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toVerificationDomain() }
        }
    }

    override fun observeAllWholesalerApprovals(): Flow<List<WholesalerApprovalRecord>> {
        val remoteFlow = db.collection("wholesalerApprovals")
            .limit(200)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsWholesalerApproval::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.createdAtEpochMs }
                if (list.isNotEmpty()) {
                    dao.upsertWholesalerApprovals(list.map { it.toRoomEntity() })
                }
                list
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                recordOwnerStreamError("wholesalerApprovals", error)
                emit(emptyList())
            }
        return combine(
            dao.observeAllWholesalerApprovals(),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toDomain() }
        }
    }

    override fun observeAllWholesalerPayments(): Flow<List<WholesalerPaymentRecord>> {
        val remoteFlow = db.collection("wholesalerPayments")
            .limit(200)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FsWholesalerPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toDomain() }
                    .sortedByDescending { it.confirmedAtEpochMs }
                if (list.isNotEmpty()) {
                    dao.upsertWholesalerPayments(list.map { it.toRoomEntity() })
                }
                list
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                recordOwnerStreamError("wholesalerPayments", error)
                emit(emptyList())
            }
        return combine(
            dao.observeAllWholesalerPayments(),
            remoteFlow.onStart { emit(emptyList()) }
        ) { local, _ ->
            local.map { it.toDomain() }
        }
    }

    override suspend fun updateBusinessApprovalOrStatus(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        newStatus: BusinessStatus,
        reason: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val trimmedReason = reason.trim().take(400)
        require(trimmedReason.isNotBlank()) { "Audit reason is mandatory for owner status changes." }
        val nowMs = System.currentTimeMillis()
        val batch = db.batch()
        batch.update(
            db.collection("businesses").document(business.id),
            mapOf(
                "status" to newStatus.name,
                "statusReason" to trimmedReason,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        if (business.businessType == BusinessType.WHOLESALER) {
            batch.set(
                db.collection("publicWholesalers").document(business.id),
                mapOf(
                    "approvalStatus" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            val approvalId = newId("wapp")
            batch.set(
                db.collection("wholesalerApprovals").document(approvalId),
                mapOf(
                    "recordId" to approvalId,
                    "businessId" to business.id,
                    "profileId" to business.profileId,
                    "ownerUid" to business.ownerUid,
                    "businessName" to business.name.take(120),
                    "previousStatus" to business.status.name,
                    "newStatus" to newStatus.name,
                    "reason" to trimmedReason,
                    "actorUid" to currentUid,
                    "actorEmail" to cleanActorEmail,
                    "createdAtEpochMs" to nowMs
                )
            )
        }
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "BUSINESS_STATUS_${newStatus.name}",
                "targetType" to business.businessType.name,
                "targetId" to business.id,
                "profileId" to business.profileId,
                "reason" to trimmedReason,
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        emitNotification(
            recipientUid = business.ownerUid,
            category = "BUSINESS_STATUS",
            title = "${business.name}: ${newStatus.name}",
            body = trimmedReason,
            targetRoute = "my_profile",
            dedupKey = "biz_stat_${business.id}_${newStatus.name}_$nowMs"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}")
        Result.failure(e)
    }

    override suspend fun setFeatureEntitlement(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        featureKey: String,
        enabled: Boolean,
        note: String
    ): Result<Unit> = setFeatureEntitlementWithExpiry(
        actorUid = actorUid,
        actorEmail = actorEmail,
        business = business,
        featureKey = featureKey,
        enabled = enabled,
        expiresAtEpochMs = 0L,
        note = note
    )

    override suspend fun setFeatureEntitlementWithExpiry(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        featureKey: String,
        enabled: Boolean,
        expiresAtEpochMs: Long,
        note: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val cleanNote = note.trim().take(300)
        val docRef = db.collection("businesses").document(business.id)
            .collection("entitlements").document(featureKey)
        val existingEntSnap = runCatching { docRef.get().await() }.getOrNull()
        val batch = db.batch()
        if (existingEntSnap != null && existingEntSnap.exists() && existingEntSnap.getTimestamp("createdAt") != null) {
            batch.update(
                docRef,
                mapOf(
                    "enabled" to enabled,
                    "grantedByUid" to currentUid,
                    "expiresAtEpochMs" to expiresAtEpochMs.coerceAtLeast(0L),
                    "note" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        } else {
            batch.set(
                docRef,
                mapOf(
                    "businessId" to business.id,
                    "ownerUid" to business.ownerUid,
                    "featureKey" to featureKey,
                    "enabled" to enabled,
                    "grantedByUid" to currentUid,
                    "expiresAtEpochMs" to expiresAtEpochMs.coerceAtLeast(0L),
                    "note" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to if (enabled) "GRANT_$featureKey" else "REVOKE_$featureKey",
                "targetType" to "BUSINESS",
                "targetId" to business.id,
                "profileId" to business.profileId,
                "reason" to cleanNote.ifBlank { "Feature entitlement update" }.take(400),
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        dao.upsertFeatureEntitlement(
            FeatureEntitlementEntity(
                id = "${business.id}__$featureKey",
                businessId = business.id,
                ownerUid = business.ownerUid,
                featureKey = featureKey,
                enabled = enabled,
                grantedByUid = currentUid,
                note = cleanNote,
                expiresAtEpochMs = expiresAtEpochMs.coerceAtLeast(0L),
                updatedAtEpochMs = nowMs
            )
        )
        emitNotification(
            recipientUid = business.ownerUid,
            category = "FEATURE_ENTITLEMENT",
            title = if (enabled) "Feature Unlocked: $featureKey" else "Feature Locked: $featureKey",
            body = cleanNote.ifBlank { "Owner updated permission for ${business.profileId.ifBlank { business.name }}." },
            targetRoute = "my_profile",
            dedupKey = "ent_${business.id}_${featureKey}_$nowMs"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/entitlements/$featureKey")
        Result.failure(e)
    }

    override suspend fun verifyPromotionRequest(
        actorUid: String,
        actorEmail: String,
        promotion: PromotionItem,
        newStatus: PromoStatus,
        durationDays: Int,
        reason: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val startMs = if (newStatus == PromoStatus.ACTIVE) nowMs else 0L
        val expMs = if (newStatus == PromoStatus.ACTIVE) nowMs + durationDays.coerceIn(1, 365) * 86_400_000L else 0L
        val batch = db.batch()
        batch.update(
            db.collection("promotions").document(promotion.id),
            mapOf(
                "status" to newStatus.name,
                "startAtEpochMs" to startMs,
                "expiresAtEpochMs" to expMs,
                "reviewReason" to reason.trim().ifBlank { newStatus.name }.take(400),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        if (newStatus == PromoStatus.ACTIVE && promotion.promoType == PromoType.SPONSORSHIP) {
            batch.set(
                db.collection("publicWholesalers").document(promotion.businessId),
                mapOf(
                    "sponsoredUntilEpochMs" to expMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
        }
        if (newStatus == PromoStatus.ACTIVE && promotion.promoType == PromoType.SUBSCRIPTION) {
            batch.update(
                db.collection("businesses").document(promotion.businessId),
                mapOf(
                    "subscriptionStatus" to SubscriptionStatus.ACTIVE.name,
                    "subscriptionExpiresAtEpochMs" to expMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "PROMO_${promotion.promoType.name}_${newStatus.name}",
                "targetType" to "PROMOTION",
                "targetId" to promotion.id,
                "reason" to reason.trim().ifBlank { "Manual payment review" }.take(400),
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "promotions/${promotion.id}")
        Result.failure(e)
    }

    override suspend fun updateWholesalerSubscription(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        status: SubscriptionStatus,
        durationDays: Int,
        reason: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val expMs = if (status == SubscriptionStatus.ACTIVE) nowMs + durationDays.coerceIn(1, 365) * 86_400_000L else 0L
        val batch = db.batch()
        batch.update(
            db.collection("businesses").document(business.id),
            mapOf(
                "subscriptionStatus" to status.name,
                "subscriptionExpiresAtEpochMs" to expMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "SUBSCRIPTION_${status.name}",
                "targetType" to "BUSINESS",
                "targetId" to business.id,
                "profileId" to business.profileId,
                "reason" to reason.trim().ifBlank { "Owner subscription update" }.take(400),
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}")
        Result.failure(e)
    }

    override suspend fun publishAnnouncement(
        actorUid: String,
        actorEmail: String,
        title: String,
        message: String,
        audience: AnnouncementAudience,
        durationDays: Int
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val clampedDays = durationDays.coerceIn(1, 3)
        val expiresMs = nowMs + (clampedDays * 86_400_000L).coerceAtMost(AnnouncementPolicy.THREE_DAYS_MS)
        val id = newId("ann")
        val batch = db.batch()
        batch.set(
            db.collection("announcements").document(id),
            mapOf(
                "title" to title.trim().ifBlank { "Owner Notice" }.take(120),
                "message" to message.trim().take(400),
                "audience" to audience.name,
                "status" to "ACTIVE",
                "publishedAtEpochMs" to nowMs,
                "expiresAtEpochMs" to expiresMs,
                "createdByUid" to currentUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "PUBLISH_ANNOUNCEMENT",
                "targetType" to "ANNOUNCEMENT",
                "targetId" to id,
                "reason" to "${audience.name} (${clampedDays}d): ${title.take(80)}",
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "announcements")
        Result.failure(e)
    }

    override suspend fun withdrawAnnouncement(
        actorUid: String,
        actorEmail: String,
        announcementId: String,
        reason: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val batch = db.batch()
        batch.update(
            db.collection("announcements").document(announcementId),
            mapOf(
                "status" to "WITHDRAWN",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "WITHDRAW_ANNOUNCEMENT",
                "targetType" to "ANNOUNCEMENT",
                "targetId" to announcementId,
                "reason" to reason.trim().ifBlank { "Withdrawn by owner" }.take(400),
                "createdAtEpochMs" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "announcements/$announcementId")
        Result.failure(e)
    }

    override suspend fun sendOwnerMessage(
        actorUid: String,
        actorEmail: String,
        recipientUid: String,
        recipientScope: String,
        title: String,
        messageText: String,
        expiresAfterDays: Int
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val cleanTitle = title.trim().ifBlank { "Message from Platform Owner" }.take(120)
        val cleanMsg = messageText.trim().take(1000)
        require(cleanMsg.isNotBlank()) { "Message text is required." }

        val id = newId("msg")
        val nowMs = System.currentTimeMillis()
        val expiresMs = if (expiresAfterDays > 0) nowMs + expiresAfterDays * 86_400_000L else 0L
        val scopeVal = recipientScope.ifBlank { if (recipientUid.isBlank()) "ALL" else "DIRECT" }

        dao.upsertOwnerMessage(
            OwnerMessageEntity(
                messageId = id,
                senderId = currentUid,
                recipientUid = recipientUid.trim(),
                recipientScope = scopeVal,
                title = cleanTitle,
                messageText = cleanMsg,
                createdAtEpochMs = nowMs,
                expiresAtEpochMs = expiresMs,
                readStatus = MessageReadStatus.UNREAD.name,
                readAtEpochMs = 0L,
                deliveryStatus = "SENT",
                deletedAtEpochMs = 0L,
                deletionReason = "",
                syncStatus = SyncStatus.SYNCED.name
            )
        )

        val batch = db.batch()
        batch.set(
            db.collection("ownerMessages").document(id),
            mapOf(
                "senderId" to currentUid,
                "recipientUid" to recipientUid.trim(),
                "recipientScope" to scopeVal,
                "title" to cleanTitle,
                "messageText" to cleanMsg,
                "createdAtEpochMs" to nowMs,
                "expiresAtEpochMs" to expiresMs,
                "readStatus" to MessageReadStatus.UNREAD.name,
                "readAtEpochMs" to 0L,
                "deliveryStatus" to "SENT",
                "deletedAtEpochMs" to 0L
            )
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "SEND_OWNER_MESSAGE",
                "targetType" to "OWNER_MESSAGE",
                "targetId" to id,
                "reason" to "$scopeVal: ${cleanTitle.take(80)}",
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        if (recipientUid.isNotBlank()) {
            emitNotification(
                recipientUid = recipientUid.trim(),
                category = "OWNER_MESSAGE",
                title = cleanTitle,
                body = cleanMsg.take(160),
                targetRoute = "messages_inbox",
                dedupKey = "msg_$id"
            )
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun replyToTicket(
        actorUid: String,
        actorEmail: String,
        ticketId: String,
        reply: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val batch = db.batch()
        batch.update(
            db.collection("supportTickets").document(ticketId),
            mapOf(
                "status" to TicketStatus.REPLIED.name,
                "ownerReply" to reply.trim().take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "REPLY_TICKET",
                "targetType" to "SUPPORT_TICKET",
                "targetId" to ticketId,
                "reason" to "Owner replied to ticket",
                "createdAtEpochMs" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "supportTickets/$ticketId")
        Result.failure(e)
    }

    override suspend fun updatePlatformSettings(
        actorUid: String,
        actorEmail: String,
        settings: PlatformSettings
    ): Result<Unit> = savePlatformConfigTransactional(
        actorUid = actorUid,
        actorEmail = actorEmail,
        settings = settings,
        auditActionPrefix = "UPDATE_PLATFORM_CONFIG"
    ).map { Unit }

    override suspend fun rollbackPlatformSettings(
        actorUid: String,
        actorEmail: String,
        targetVersion: Long
    ): Result<PlatformSettings> = try {
        requireUserId()
        val snap = db.collection("platformConfigHistory").document("v$targetVersion").get().await()
        require(snap.exists()) { "Configuration snapshot v$targetVersion not found." }
        val json = snap.getString("configJson").orEmpty()
        require(json.isNotBlank()) { "Configuration snapshot v$targetVersion has no payload." }
        val targetSettings = deserializeSettings(json)
        savePlatformConfigTransactional(
            actorUid = actorUid,
            actorEmail = actorEmail,
            settings = targetSettings,
            auditActionPrefix = "ROLLBACK_PLATFORM_CONFIG_FROM_V$targetVersion"
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "platformConfig/settings")
        Result.failure(e)
    }

    private suspend fun savePlatformConfigTransactional(
        actorUid: String,
        actorEmail: String,
        settings: PlatformSettings,
        auditActionPrefix: String
    ): Result<PlatformSettings> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val configRef = db.collection("platformConfig").document("settings")
        val localVer = dao.getPlatformConfig()?.configurationVersion ?: 0L

        val savedVersioned = db.runTransaction { tx ->
            val currentSnap = tx.get(configRef)
            val remoteVer = currentSnap.getLong("configurationVersion") ?: 0L
            val nextVer = maxOf(remoteVer, localVer, settings.configurationVersion - 1L) + 1L
            val versioned = settings.copy(
                monthlySubscriptionFeePaisa = settings.monthlySubscriptionFeePaisa.coerceAtLeast(0L),
                sponsorshipFeePaisa = settings.sponsorshipFeePaisa.coerceAtLeast(0L),
                advertisementFeePaisa = settings.advertisementFeePaisa.coerceAtLeast(0L),
                announcementDefaultDays = settings.announcementDefaultDays.coerceIn(1, 3),
                configurationVersion = nextVer,
                defaultTimezoneId = settings.defaultTimezoneId.ifBlank { "Asia/Karachi" },
                maxAdDurationDays = settings.maxAdDurationDays.coerceIn(1, 365),
                offlineSyncIntervalMinutes = settings.offlineSyncIntervalMinutes.coerceIn(5, 180),
                syncBatchLimit = settings.syncBatchLimit.coerceIn(10, 200),
                updatedByUid = currentUid,
                updatedAtEpochMs = nowMs
            )
            val serializedJson = serializeSettings(versioned)

            tx.set(
                configRef,
                mapOf(
                    "monthlySubscriptionFeePaisa" to versioned.monthlySubscriptionFeePaisa,
                    "sponsorshipFeePaisa" to versioned.sponsorshipFeePaisa,
                    "advertisementFeePaisa" to versioned.advertisementFeePaisa,
                    "announcementDefaultDays" to versioned.announcementDefaultDays,
                    "configurationVersion" to nextVer,
                    "registrationEnabled" to versioned.registrationEnabled,
                    "retailerEnabled" to versioned.retailerEnabled,
                    "wholesalerSignupEnabled" to versioned.wholesalerSignupEnabled,
                    "sponsorshipEnabled" to versioned.sponsorshipEnabled,
                    "adsEnabled" to versioned.adsEnabled,
                    "retailerBannerPlacementEnabled" to versioned.retailerBannerPlacementEnabled,
                    "discoverPlacementEnabled" to versioned.discoverPlacementEnabled,
                    "bestWholesalersPlacementEnabled" to versioned.bestWholesalersPlacementEnabled,
                    "allowedAdFormats" to versioned.allowedAdFormats,
                    "defaultTimezoneId" to versioned.defaultTimezoneId,
                    "maxAdDurationDays" to versioned.maxAdDurationDays,
                    "offlineSyncIntervalMinutes" to versioned.offlineSyncIntervalMinutes,
                    "syncBatchLimit" to versioned.syncBatchLimit,
                    "aiAdvisorEnabled" to versioned.aiAdvisorEnabled,
                    "customerInsightsGateEnabled" to versioned.customerInsightsGateEnabled,
                    "retailerRequireVerification" to versioned.retailerRequireVerification,
                    "wholesalerRequireVerification" to versioned.wholesalerRequireVerification,
                    "ownerSupportPhone" to versioned.ownerSupportPhone,
                    "ownerSupportWhatsApp" to versioned.ownerSupportWhatsApp,
                    "ownerSupportEmail" to versioned.ownerSupportEmail,
                    "updatedByUid" to currentUid,
                    "updatedAtEpochMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            tx.set(
                db.collection("platformConfigHistory").document("v$nextVer"),
                mapOf(
                    "configurationVersion" to nextVer,
                    "savedByUid" to currentUid,
                    "savedAtEpochMs" to nowMs,
                    "configJson" to serializedJson
                )
            )
            tx.set(
                db.collection("ownerAuditLogs").document(newId("audit")),
                mapOf(
                    "actorUid" to currentUid,
                    "actorEmail" to cleanActorEmail,
                    "action" to "${auditActionPrefix}_V$nextVer",
                    "targetType" to "PLATFORM_CONFIG",
                    "targetId" to "settings",
                    "reason" to "reg=${versioned.registrationEnabled}, ads=${versioned.adsEnabled}, sponsor=${versioned.sponsorshipEnabled}, tz=${versioned.defaultTimezoneId}",
                    "createdAtEpochMs" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            versioned to serializedJson
        }.await()

        dao.upsertPlatformConfig(
            PlatformConfigEntity(
                id = "settings",
                configurationVersion = savedVersioned.first.configurationVersion,
                configJson = savedVersioned.second,
                updatedByUid = currentUid,
                updatedAtEpochMs = nowMs,
                syncStatus = SyncStatus.SYNCED.name
            )
        )
        Result.success(savedVersioned.first)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "platformConfig/settings")
        Result.failure(e)
    }

    override suspend fun reviewSponsorApplication(
        actorUid: String,
        actorEmail: String,
        application: SponsorApplicationItem,
        newState: SponsorLifecycleState,
        ownerNote: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val cleanNote = ownerNote.trim().take(400)
        val existing = dao.getSponsorApplicationById(application.applicationId)
        val updatedEntity = (existing ?: application.toRoomEntity()).copy(
            state = newState.name,
            ownerNote = cleanNote,
            updatedAtEpochMs = nowMs,
            syncStatus = SyncStatus.SYNCED.name
        )
        dao.upsertSponsorApplication(updatedEntity)

        val batch = db.batch()
        batch.set(
            db.collection("sponsorApplications").document(application.applicationId),
            mapOf(
                "state" to newState.name,
                "ownerNote" to cleanNote,
                "updatedAtEpochMs" to nowMs
            ),
            SetOptions.merge()
        )
        if (newState == SponsorLifecycleState.ACTIVE && application.businessId.isNotBlank()) {
            val thirtyDaysMs = nowMs + 30L * 86_400_000L
            batch.set(
                db.collection("publicWholesalers").document(application.businessId),
                mapOf("sponsoredUntilEpochMs" to thirtyDaysMs, "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge()
            )
        }
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "SPONSOR_${newState.name}",
                "targetType" to "SPONSOR_APPLICATION",
                "targetId" to application.applicationId,
                "reason" to cleanNote.ifBlank { newState.name },
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        emitNotification(
            recipientUid = application.applicantUid,
            category = "SPONSORSHIP",
            title = "Sponsor Application: ${newState.name}",
            body = cleanNote.ifBlank { "Owner updated ${application.headline} to ${newState.name}." },
            targetRoute = "advertise_with_us",
            dedupKey = "spon_${application.applicationId}_${newState.name}_$nowMs"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun reviewAdCampaign(
        actorUid: String,
        actorEmail: String,
        campaign: AdCampaignItem,
        approvalStatus: String,
        reason: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val cleanReason = reason.trim().take(400)
        val nextStatus = when (approvalStatus) {
            "APPROVED" -> if (campaign.paymentConfirmed && campaign.paymentReceiptId.isNotBlank()) {
                AdCampaignStatus.CASH_CONFIRMED_READY
            } else {
                AdCampaignStatus.APPROVED_PAYMENT_PENDING
            }
            "CHANGES_REQUESTED" -> AdCampaignStatus.CHANGES_REQUESTED
            else -> AdCampaignStatus.REJECTED
        }
        val existing = dao.getAdCampaignById(campaign.campaignId) ?: campaign.toRoomEntity()
        dao.upsertAdCampaign(
            existing.copy(
                approvalStatus = approvalStatus,
                status = nextStatus.name,
                reviewReason = cleanReason,
                updatedAtEpochMs = nowMs,
                syncStatus = SyncStatus.SYNCED.name
            )
        )

        val batch = db.batch()
        batch.set(
            db.collection("adCampaigns").document(campaign.campaignId),
            mapOf(
                "approvalStatus" to approvalStatus,
                "status" to nextStatus.name,
                "reviewReason" to cleanReason,
                "updatedAtEpochMs" to nowMs
            ),
            SetOptions.merge()
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "AD_REVIEW_$approvalStatus",
                "targetType" to "AD_CAMPAIGN",
                "targetId" to campaign.campaignId,
                "reason" to cleanReason.ifBlank { approvalStatus },
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        emitNotification(
            recipientUid = campaign.ownerUid,
            category = "AD_CAMPAIGN",
            title = "Ad Review: $approvalStatus",
            body = cleanReason.ifBlank { "${campaign.headline} status: ${nextStatus.name}" },
            targetRoute = "advertise_with_us",
            dedupKey = "ad_rev_${campaign.campaignId}_${approvalStatus}_$nowMs"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun confirmAdManualCashPayment(
        actorUid: String,
        actorEmail: String,
        campaign: AdCampaignItem,
        amountPaisa: Long,
        paymentRef: String,
        note: String
    ): Result<AdPaymentRecord> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        require(amountPaisa > 0L) { "Confirmed cash amount must be greater than 0." }
        val paymentId = newId("cash")
        val nowMs = System.currentTimeMillis()
        val cleanRef = paymentRef.trim().ifBlank { paymentId }.take(120)
        val cleanNote = note.trim().ifBlank { "Manual cash payment verified by Owner" }.take(400)

        val record = AdPaymentRecord(
            paymentId = paymentId,
            campaignId = campaign.campaignId,
            applicationId = campaign.sponsorApplicationId,
            businessId = campaign.businessId,
            payerUid = campaign.ownerUid,
            businessName = campaign.businessName,
            amountPaisa = amountPaisa,
            paymentMethod = "CASH",
            paymentRef = cleanRef,
            receivedByUid = currentUid,
            confirmedAtEpochMs = nowMs,
            note = cleanNote
        )
        dao.upsertAdPayment(record.toRoomEntity())

        val existing = dao.getAdCampaignById(campaign.campaignId) ?: campaign.toRoomEntity()
        val nextStatus = if (existing.approvalStatus == "APPROVED") {
            AdCampaignStatus.CASH_CONFIRMED_READY.name
        } else {
            existing.status
        }
        dao.upsertAdCampaign(
            existing.copy(
                paymentConfirmed = true,
                paymentReceiptId = paymentId,
                paymentRef = cleanRef,
                amountPaisa = amountPaisa,
                status = nextStatus,
                updatedAtEpochMs = nowMs,
                syncStatus = SyncStatus.SYNCED.name
            )
        )

        val batch = db.batch()
        batch.set(
            db.collection("adPayments").document(paymentId),
            mapOf(
                "campaignId" to record.campaignId,
                "applicationId" to record.applicationId,
                "businessId" to record.businessId,
                "payerUid" to record.payerUid,
                "businessName" to record.businessName,
                "amountPaisa" to record.amountPaisa,
                "paymentMethod" to record.paymentMethod,
                "paymentRef" to record.paymentRef,
                "receivedByUid" to currentUid,
                "confirmedAtEpochMs" to record.confirmedAtEpochMs,
                "note" to record.note
            )
        )
        batch.set(
            db.collection("adCampaigns").document(campaign.campaignId),
            mapOf(
                "paymentConfirmed" to true,
                "paymentReceiptId" to paymentId,
                "paymentRef" to cleanRef,
                "amountPaisa" to amountPaisa,
                "status" to nextStatus,
                "updatedAtEpochMs" to nowMs
            ),
            SetOptions.merge()
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "CONFIRM_AD_CASH_PAYMENT",
                "targetType" to "AD_PAYMENT",
                "targetId" to paymentId,
                "reason" to "Campaign ${campaign.campaignId} Ref=$cleanRef",
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        emitNotification(
            recipientUid = campaign.ownerUid,
            category = "AD_PAYMENT",
            title = "Cash Payment Confirmed",
            body = "Receipt $paymentId confirmed for ${campaign.headline}.",
            targetRoute = "advertise_with_us",
            dedupKey = "ad_pay_$paymentId"
        )
        Result.success(record)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun configureAndScheduleAdCampaign(
        actorUid: String,
        actorEmail: String,
        campaignId: String,
        placement: AdPlacement,
        format: AdFormat,
        startAtEpochMs: Long,
        expiresAtEpochMs: Long,
        dailyStartMinute: Int,
        dailyEndMinute: Int,
        timezoneId: String,
        audience: String,
        priority: Int,
        maxDailyFrequency: Int,
        targetCity: String,
        newStatus: AdCampaignStatus
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val local = dao.getAdCampaignById(campaignId)
        val remoteSnap = if (local == null) db.collection("adCampaigns").document(campaignId).get().await() else null
        val approvalStatus = local?.approvalStatus ?: remoteSnap?.getString("approvalStatus").orEmpty()
        val paymentConfirmed = local?.paymentConfirmed ?: (remoteSnap?.getBoolean("paymentConfirmed") == true)
        val receiptId = local?.paymentReceiptId ?: remoteSnap?.getString("paymentReceiptId").orEmpty()
        val destUrl = local?.destinationUrl ?: remoteSnap?.getString("destinationUrl").orEmpty()
        val ownerUid = local?.ownerUid ?: remoteSnap?.getString("ownerUid").orEmpty()
        val headline = local?.headline ?: remoteSnap?.getString("headline").orEmpty()

        require(expiresAtEpochMs > startAtEpochMs) { "End date must be after start date." }
        if (newStatus == AdCampaignStatus.ACTIVE || newStatus == AdCampaignStatus.SCHEDULED) {
            require(approvalStatus == "APPROVED") {
                "Campaign must be Owner Approved before activation or scheduling."
            }
            require(paymentConfirmed && receiptId.isNotBlank()) {
                "Manual cash payment must be confirmed before activating or scheduling this ad."
            }
            require(AdDestinationValidator.isValidDestinationUrl(destUrl)) {
                "Destination URL must be a valid HTTPS URL or karobar:// action route."
            }
        }

        val clampedStartMin = dailyStartMinute.coerceIn(0, 1439)
        val clampedEndMin = dailyEndMinute.coerceIn(0, 1439)
        val clampedPriority = priority.coerceIn(1, 10)
        val clampedFreq = maxDailyFrequency.coerceIn(1, 100)
        val cleanTz = timezoneId.ifBlank { "Asia/Karachi" }
        val cleanAudience = audience.ifBlank { "ALL" }
        val cleanCity = targetCity.ifBlank { "All" }

        local?.let {
            dao.upsertAdCampaign(
                it.copy(
                    placement = placement.name,
                    format = format.name,
                    startAtEpochMs = startAtEpochMs,
                    expiresAtEpochMs = expiresAtEpochMs,
                    dailyStartMinute = clampedStartMin,
                    dailyEndMinute = clampedEndMin,
                    timezoneId = cleanTz,
                    audience = cleanAudience,
                    priority = clampedPriority,
                    maxDailyFrequency = clampedFreq,
                    targetCity = cleanCity,
                    status = newStatus.name,
                    updatedAtEpochMs = nowMs,
                    syncStatus = SyncStatus.SYNCED.name
                )
            )
        }

        val batch = db.batch()
        batch.set(
            db.collection("adCampaigns").document(campaignId),
            mapOf(
                "placement" to placement.name,
                "format" to format.name,
                "startAtEpochMs" to startAtEpochMs,
                "expiresAtEpochMs" to expiresAtEpochMs,
                "dailyStartMinute" to clampedStartMin,
                "dailyEndMinute" to clampedEndMin,
                "timezoneId" to cleanTz,
                "audience" to cleanAudience,
                "priority" to clampedPriority,
                "maxDailyFrequency" to clampedFreq,
                "targetCity" to cleanCity,
                "status" to newStatus.name,
                "updatedAtEpochMs" to nowMs
            ),
            SetOptions.merge()
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "AD_SCHEDULE_${newStatus.name}",
                "targetType" to "AD_CAMPAIGN",
                "targetId" to campaignId,
                "reason" to "${placement.name} (${format.name}) prio=$clampedPriority tz=$cleanTz",
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        if (ownerUid.isNotBlank()) {
            emitNotification(
                recipientUid = ownerUid,
                category = "AD_CAMPAIGN",
                title = "Campaign ${newStatus.name}",
                body = "$headline scheduled on ${placement.displayName}.",
                targetRoute = "advertise_with_us",
                dedupKey = "ad_sched_${campaignId}_${newStatus.name}_$nowMs"
            )
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun emitNotification(
        recipientUid: String,
        category: String,
        title: String,
        body: String,
        targetRoute: String,
        dedupKey: String,
        senderUid: String = "",
        sourceId: String = ""
    ) {
        if (recipientUid.isBlank()) return
        val eventId = newId("notif")
        val nowMs = System.currentTimeMillis()
        runCatching {
            dao.upsertNotificationEvent(
                com.example.data.local.NotificationEventEntity(
                    eventId = eventId,
                    recipientUid = recipientUid,
                    category = category,
                    title = title.take(120),
                    body = body.take(300),
                    targetRoute = targetRoute,
                    dedupKey = dedupKey,
                    readAtEpochMs = 0L,
                    deliveryStatus = "DELIVERED",
                    createdAtEpochMs = nowMs
                )
            )
            val payload = mutableMapOf<String, Any>(
                "recipientUid" to recipientUid,
                "category" to category,
                "title" to title.take(120),
                "body" to body.take(300),
                "targetRoute" to targetRoute,
                "dedupKey" to dedupKey,
                "readAtEpochMs" to 0L,
                "deliveryStatus" to "DELIVERED",
                "createdAtEpochMs" to nowMs
            )
            if (senderUid.isNotBlank()) payload["senderUid"] = senderUid
            if (sourceId.isNotBlank()) payload["sourceId"] = sourceId
            db.collection("notificationEvents").document(eventId).set(payload).await()
        }
    }

    private fun serializeSettings(s: PlatformSettings): String = JSONObject().apply {
        put("monthlySubscriptionFeePaisa", s.monthlySubscriptionFeePaisa)
        put("sponsorshipFeePaisa", s.sponsorshipFeePaisa)
        put("advertisementFeePaisa", s.advertisementFeePaisa)
        put("announcementDefaultDays", s.announcementDefaultDays)
        put("configurationVersion", s.configurationVersion)
        put("registrationEnabled", s.registrationEnabled)
        put("retailerEnabled", s.retailerEnabled)
        put("wholesalerSignupEnabled", s.wholesalerSignupEnabled)
        put("sponsorshipEnabled", s.sponsorshipEnabled)
        put("adsEnabled", s.adsEnabled)
        put("retailerBannerPlacementEnabled", s.retailerBannerPlacementEnabled)
        put("discoverPlacementEnabled", s.discoverPlacementEnabled)
        put("bestWholesalersPlacementEnabled", s.bestWholesalersPlacementEnabled)
        put("allowedAdFormats", JSONArray(s.allowedAdFormats))
        put("defaultTimezoneId", s.defaultTimezoneId)
        put("maxAdDurationDays", s.maxAdDurationDays)
        put("offlineSyncIntervalMinutes", s.offlineSyncIntervalMinutes)
        put("syncBatchLimit", s.syncBatchLimit)
        put("aiAdvisorEnabled", s.aiAdvisorEnabled)
        put("customerInsightsGateEnabled", s.customerInsightsGateEnabled)
        put("retailerRequireVerification", s.retailerRequireVerification)
        put("wholesalerRequireVerification", s.wholesalerRequireVerification)
        put("ownerSupportPhone", s.ownerSupportPhone)
        put("ownerSupportWhatsApp", s.ownerSupportWhatsApp)
        put("ownerSupportEmail", s.ownerSupportEmail)
        put("updatedByUid", s.updatedByUid)
        put("updatedAtEpochMs", s.updatedAtEpochMs)
    }.toString()

    private fun deserializeSettings(jsonStr: String): PlatformSettings = runCatching {
        val j = JSONObject(jsonStr)
        val formatsArr = j.optJSONArray("allowedAdFormats")
        val formats = if (formatsArr != null && formatsArr.length() > 0) {
            (0 until formatsArr.length()).map { formatsArr.getString(it) }
        } else listOf("BANNER", "VIDEO", "PROMO_CARD")
        PlatformSettings(
            monthlySubscriptionFeePaisa = j.optLong("monthlySubscriptionFeePaisa", 250000L),
            sponsorshipFeePaisa = j.optLong("sponsorshipFeePaisa", 500000L),
            advertisementFeePaisa = j.optLong("advertisementFeePaisa", 350000L),
            announcementDefaultDays = j.optInt("announcementDefaultDays", 3).coerceIn(1, 3),
            configurationVersion = j.optLong("configurationVersion", 1L).coerceAtLeast(1L),
            registrationEnabled = j.optBoolean("registrationEnabled", true),
            retailerEnabled = j.optBoolean("retailerEnabled", true),
            wholesalerSignupEnabled = j.optBoolean("wholesalerSignupEnabled", true),
            sponsorshipEnabled = j.optBoolean("sponsorshipEnabled", true),
            adsEnabled = j.optBoolean("adsEnabled", true),
            retailerBannerPlacementEnabled = j.optBoolean("retailerBannerPlacementEnabled", true),
            discoverPlacementEnabled = j.optBoolean("discoverPlacementEnabled", true),
            bestWholesalersPlacementEnabled = j.optBoolean("bestWholesalersPlacementEnabled", true),
            allowedAdFormats = formats,
            defaultTimezoneId = j.optString("defaultTimezoneId", "Asia/Karachi").ifBlank { "Asia/Karachi" },
            maxAdDurationDays = j.optInt("maxAdDurationDays", 90).coerceIn(1, 365),
            offlineSyncIntervalMinutes = j.optInt("offlineSyncIntervalMinutes", 15).coerceIn(5, 180),
            syncBatchLimit = j.optInt("syncBatchLimit", 50).coerceIn(10, 200),
            aiAdvisorEnabled = j.optBoolean("aiAdvisorEnabled", true),
            customerInsightsGateEnabled = j.optBoolean("customerInsightsGateEnabled", true),
            updatedByUid = j.optString("updatedByUid", ""),
            updatedAtEpochMs = j.optLong("updatedAtEpochMs", 0L),
            retailerRequireVerification = j.optBoolean("retailerRequireVerification", true),
            wholesalerRequireVerification = j.optBoolean("wholesalerRequireVerification", true),
            ownerSupportPhone = j.optString("ownerSupportPhone", ""),
            ownerSupportWhatsApp = j.optString("ownerSupportWhatsApp", ""),
            ownerSupportEmail = j.optString("ownerSupportEmail", "mypvtworkspace@gmail.com").ifBlank { "mypvtworkspace@gmail.com" }
        )
    }.getOrDefault(PlatformSettings())

    // --- PHASE 6: OWNER UNIFIED PROFILE SEARCH & VERIFICATION / FEE GOVERNANCE ---
    override suspend fun searchOwnerProfiles(
        query: String,
        typeFilter: String,
        statusFilter: String
    ): Result<List<OwnerProfileSearchResult>> = try {
        requireUserId()
        val raw = query.trim()
        val normalizedId = ProfileIdFormat.normalizeSearchQuery(raw)
        val matched = mutableListOf<BusinessProfile>()

        if (ProfileIdFormat.isValid(normalizedId)) {
            val idxSnap = db.collection("profileIdIndex").document(normalizedId).get().await()
            val bizId = idxSnap.getString("businessId").orEmpty()
            if (bizId.isNotBlank()) {
                val bizSnap = db.collection("businesses").document(bizId).get().await()
                bizSnap.toObject(FsBusiness::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.toDomain()?.let { matched += it }
            }
            if (matched.isEmpty()) {
                val directQuery = db.collection("businesses").whereEqualTo("profileId", normalizedId).limit(10).get().await()
                matched += directQuery.toObjects(FsBusiness::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).map { it.toDomain() }
            }
        } else {
            val allSnap = db.collection("businesses").limit(200).get().await()
            val allBiz = allSnap.toObjects(FsBusiness::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).map { it.toDomain() }
            val qLower = raw.lowercase(Locale.ROOT)
            matched += allBiz.filter { b ->
                qLower.isEmpty() ||
                    b.profileId.lowercase(Locale.ROOT).contains(qLower) ||
                    b.ownerUid.lowercase(Locale.ROOT).contains(qLower) ||
                    b.name.lowercase(Locale.ROOT).contains(qLower) ||
                    b.ownerName.lowercase(Locale.ROOT).contains(qLower) ||
                    b.ownerEmail.lowercase(Locale.ROOT).contains(qLower) ||
                    b.phone.lowercase(Locale.ROOT).contains(qLower) ||
                    b.city.lowercase(Locale.ROOT).contains(qLower)
            }
        }

        val nowMs = System.currentTimeMillis()
        val filtered = matched
            .distinctBy { it.id }
            .filter { b ->
                val typeOk = when (typeFilter.uppercase(Locale.ROOT)) {
                    "RETAILER" -> b.businessType == BusinessType.RETAILER
                    "WHOLESALER" -> b.businessType == BusinessType.WHOLESALER
                    else -> true
                }
                val statusOk = when (statusFilter.uppercase(Locale.ROOT)) {
                    "PENDING" -> b.verificationStatus == VerificationStatus.PENDING || b.verificationStatus == VerificationStatus.UNDER_REVIEW
                    "VERIFIED" -> b.verificationStatus == VerificationStatus.VERIFIED
                    "SUSPENDED" -> b.status == BusinessStatus.SUSPENDED || b.status == BusinessStatus.BLOCKED
                    "EXPIRED_FEE" -> b.businessType == BusinessType.WHOLESALER &&
                        (b.subscriptionStatus == SubscriptionStatus.EXPIRED ||
                            (b.subscriptionExpiresAtEpochMs > 0L && nowMs >= b.subscriptionExpiresAtEpochMs))
                    else -> true
                }
                typeOk && statusOk
            }
            .sortedByDescending { it.createdAtEpochMs }

        val results = filtered.map { biz -> OwnerProfileSearchResult(business = biz) }
        Result.success(results)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val localMatches = dao.searchBusinessesByQuery(query.trim()).map { biz ->
            OwnerProfileSearchResult(
                business = BusinessProfile(
                    id = biz.id,
                    ownerUid = biz.ownerUid,
                    name = biz.name,
                    businessType = BusinessType.fromRaw(biz.businessType),
                    status = BusinessStatus.fromRaw(biz.status),
                    city = biz.city,
                    phone = biz.phone,
                    category = biz.category,
                    taxRateBps = biz.taxRateBps,
                    allowNegativeStock = biz.allowNegativeStock,
                    subscriptionStatus = SubscriptionStatus.fromRaw(biz.subscriptionStatus),
                    subscriptionExpiresAtEpochMs = biz.subscriptionExpiresAtEpochMs,
                    statusReason = biz.statusReason,
                    createdAtEpochMs = biz.createdAtEpochMs,
                    profileId = biz.profileId,
                    ownerName = biz.ownerName,
                    ownerEmail = biz.ownerEmail,
                    verificationStatus = VerificationStatus.fromRaw(biz.verificationStatus),
                    verificationUpdatedAtEpochMs = biz.verificationUpdatedAtEpochMs,
                    verificationNote = biz.verificationNote,
                    ownerFeaturesUnlocked = biz.ownerFeaturesUnlocked
                )
            )
        }
        if (localMatches.isNotEmpty()) Result.success(localMatches) else Result.failure(e)
    }

    override suspend fun inspectBusinessProfileBundle(business: BusinessProfile): Result<OwnerProfileSearchResult> = try {
        requireUserId()
        val userSnap = runCatching { db.collection("users").document(business.ownerUid).get().await() }.getOrNull()
        val entSnap = runCatching { db.collection("businesses").document(business.id).collection("entitlements").get().await() }.getOrNull()
        val verSnap = runCatching {
            db.collection("verificationApplications").whereEqualTo("businessId", business.id).limit(5).get().await()
        }.getOrNull()

        val userProfile = userSnap?.takeIf { it.exists() }
            ?.toObject(FsUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDomain()
        val entitlements = entSnap?.toObjects(FsFeatureEntitlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.map { it.toDomain() }
            ?.associateBy { it.featureKey }
            .orEmpty()
        val latestVer = verSnap?.toObjects(FsVerificationApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.map { it.toDomain() }
            ?.maxByOrNull { it.submittedAtEpochMs }

        Result.success(
            OwnerProfileSearchResult(
                business = business,
                userProfile = userProfile,
                entitlements = entitlements,
                latestVerification = latestVer
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun reviewVerificationStatus(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        decision: VerificationStatus,
        reason: String,
        unlockAllFeatures: Boolean,
        applicationId: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val cleanReason = reason.trim().ifBlank { decision.name }.take(400)

        val targetAppId = applicationId.ifBlank { "ver_${business.id}" }
        val targetVerRef = db.collection("verificationApplications").document(targetAppId)
        val targetVerSnap = runCatching { targetVerRef.get().await() }.getOrNull()

        val batch = db.batch()
        val bizUpdate = mutableMapOf<String, Any>(
            "verificationStatus" to decision.name,
            "verificationUpdatedAtEpochMs" to nowMs,
            "verificationNote" to cleanReason,
            "ownerFeaturesUnlocked" to unlockAllFeatures,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (decision == VerificationStatus.VERIFIED && business.businessType == BusinessType.WHOLESALER &&
            business.status == BusinessStatus.PENDING_APPROVAL
        ) {
            bizUpdate["status"] = BusinessStatus.APPROVED.name
            batch.set(
                db.collection("publicWholesalers").document(business.id),
                mapOf("approvalStatus" to BusinessStatus.APPROVED.name, "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge()
            )
            val approvalId = newId("wapp")
            batch.set(
                db.collection("wholesalerApprovals").document(approvalId),
                mapOf(
                    "recordId" to approvalId,
                    "businessId" to business.id,
                    "profileId" to business.profileId,
                    "ownerUid" to business.ownerUid,
                    "businessName" to business.name.take(120),
                    "previousStatus" to business.status.name,
                    "newStatus" to BusinessStatus.APPROVED.name,
                    "reason" to cleanReason,
                    "actorUid" to currentUid,
                    "actorEmail" to cleanActorEmail,
                    "createdAtEpochMs" to nowMs
                )
            )
        }
        batch.update(db.collection("businesses").document(business.id), bizUpdate)

        if (targetVerSnap != null && targetVerSnap.exists()) {
            batch.update(
                targetVerRef,
                mapOf(
                    "profileId" to business.profileId,
                    "businessType" to business.businessType.name,
                    "businessName" to business.name.take(120),
                    "status" to decision.name,
                    "reviewNote" to cleanReason,
                    "reviewerUid" to currentUid,
                    "reviewedAtEpochMs" to nowMs,
                    "updatedAtEpochMs" to nowMs
                )
            )
        }
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "VERIFICATION_${decision.name}",
                "targetType" to business.businessType.name,
                "targetId" to business.id,
                "profileId" to business.profileId,
                "reason" to cleanReason,
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        emitNotification(
            recipientUid = business.ownerUid,
            category = "VERIFICATION",
            title = "Verification ${decision.name}: ${business.profileId.ifBlank { business.name }}",
            body = cleanReason,
            targetRoute = "my_profile",
            dedupKey = "ver_${business.id}_${decision.name}_$nowMs"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordWholesalerFeePayment(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        amountPaisa: Long,
        paymentMethod: String,
        paymentRef: String,
        periodDays: Int,
        note: String
    ): Result<WholesalerPaymentRecord> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        require(amountPaisa > 0L) { "Fee amount must be greater than zero." }
        val cleanDays = periodDays.coerceIn(1, 365)
        val nowMs = System.currentTimeMillis()
        val baseMs = maxOf(nowMs, business.subscriptionExpiresAtEpochMs)
        val newExpiresMs = baseMs + cleanDays * 86_400_000L
        val payId = newId("wpay")
        val cleanRef = paymentRef.trim().ifBlank { payId }.take(120)
        val cleanMethod = paymentMethod.trim().ifBlank { "CASH" }.take(40)
        val cleanNote = note.trim().ifBlank { "Monthly wholesaler fee recorded by Owner" }.take(300)

        val record = WholesalerPaymentRecord(
            paymentId = payId,
            businessId = business.id,
            profileId = business.profileId,
            ownerUid = business.ownerUid,
            amountPaisa = amountPaisa,
            paymentMethod = cleanMethod,
            paymentRef = cleanRef,
            periodDays = cleanDays,
            expiresAtEpochMs = newExpiresMs,
            receivedByUid = currentUid,
            confirmedAtEpochMs = nowMs,
            note = cleanNote
        )

        val batch = db.batch()
        batch.set(
            db.collection("wholesalerPayments").document(payId),
            mapOf(
                "paymentId" to record.paymentId,
                "businessId" to record.businessId,
                "profileId" to record.profileId,
                "ownerUid" to record.ownerUid,
                "businessName" to business.name.take(120),
                "amountPaisa" to record.amountPaisa,
                "paymentMethod" to record.paymentMethod,
                "paymentRef" to record.paymentRef,
                "periodDays" to record.periodDays,
                "effectiveFromEpochMs" to baseMs,
                "expiresAtEpochMs" to record.expiresAtEpochMs,
                "receivedByUid" to currentUid,
                "receivedByEmail" to cleanActorEmail,
                "confirmedAtEpochMs" to record.confirmedAtEpochMs,
                "note" to record.note
            )
        )
        batch.update(
            db.collection("businesses").document(business.id),
            mapOf(
                "subscriptionStatus" to SubscriptionStatus.ACTIVE.name,
                "subscriptionExpiresAtEpochMs" to newExpiresMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "WHOLESALER_FEE_PAID",
                "targetType" to "WHOLESALER",
                "targetId" to business.id,
                "profileId" to business.profileId,
                "reason" to "Ref=$cleanRef (${cleanDays}d) - $cleanNote",
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        dao.upsertWholesalerPayments(listOf(record.toRoomEntity()))
        emitNotification(
            recipientUid = business.ownerUid,
            category = "WHOLESALER_FEE",
            title = "Wholesaler Fee Confirmed (${cleanDays}d)",
            body = "Receipt $cleanRef verified for ${business.profileId.ifBlank { business.name }}.",
            targetRoute = "my_profile",
            dedupKey = "wpay_$payId"
        )
        Result.success(record)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun resolveTicketStatus(
        actorUid: String,
        actorEmail: String,
        ticketId: String,
        newStatus: TicketStatus,
        reply: String
    ): Result<Unit> = try {
        val currentUid = requireUserId()
        val cleanActorEmail = actorEmail.ifBlank { auth.currentUser?.email.orEmpty() }.ifBlank { "owner@karobar.app" }.take(200)
        val nowMs = System.currentTimeMillis()
        val cleanReply = reply.trim().take(1000)
        val batch = db.batch()
        batch.update(
            db.collection("supportTickets").document(ticketId),
            mapOf(
                "status" to newStatus.name,
                "ownerReply" to cleanReply,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("ownerAuditLogs").document(newId("audit")),
            mapOf(
                "actorUid" to currentUid,
                "actorEmail" to cleanActorEmail,
                "action" to "TICKET_${newStatus.name}",
                "targetType" to "SUPPORT_TICKET",
                "targetId" to ticketId,
                "reason" to cleanReply.ifBlank { newStatus.name }.take(300),
                "createdAtEpochMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

private fun VerificationApplicationItem.toVerificationRoomEntity() = VerificationApplicationEntity(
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

private fun VerificationApplicationEntity.toVerificationDomain() = VerificationApplicationItem(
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

private fun WholesalerApprovalRecord.toRoomEntity() = WholesalerApprovalEntity(
    recordId = recordId,
    businessId = businessId,
    profileId = profileId,
    decision = decision,
    reason = reason,
    decidedByUid = decidedByUid,
    decidedByEmail = decidedByEmail,
    createdAtEpochMs = createdAtEpochMs
)

private fun WholesalerApprovalEntity.toDomain() = WholesalerApprovalRecord(
    recordId = recordId,
    businessId = businessId,
    profileId = profileId,
    decision = decision,
    reason = reason,
    decidedByUid = decidedByUid,
    decidedByEmail = decidedByEmail,
    createdAtEpochMs = createdAtEpochMs
)

private fun WholesalerPaymentRecord.toRoomEntity() = WholesalerPaymentEntity(
    paymentId = paymentId,
    businessId = businessId,
    profileId = profileId,
    ownerUid = ownerUid,
    amountPaisa = amountPaisa,
    paymentMethod = paymentMethod,
    paymentRef = paymentRef,
    periodDays = periodDays,
    expiresAtEpochMs = expiresAtEpochMs,
    receivedByUid = receivedByUid,
    confirmedAtEpochMs = confirmedAtEpochMs,
    note = note
)

private fun WholesalerPaymentEntity.toDomain() = WholesalerPaymentRecord(
    paymentId = paymentId,
    businessId = businessId,
    profileId = profileId,
    ownerUid = ownerUid,
    amountPaisa = amountPaisa,
    paymentMethod = paymentMethod,
    paymentRef = paymentRef,
    periodDays = periodDays,
    expiresAtEpochMs = expiresAtEpochMs,
    receivedByUid = receivedByUid,
    confirmedAtEpochMs = confirmedAtEpochMs,
    note = note
)

private fun SponsorApplicationItem.toRoomEntity() = SponsorApplicationEntity(
    applicationId = applicationId,
    applicantUid = applicantUid,
    businessId = businessId,
    businessName = businessName,
    contactName = contactName,
    contactPhone = contactPhone,
    city = city,
    category = category,
    packageTier = packageTier,
    headline = headline,
    message = message,
    targetPlacement = targetPlacement.name,
    budgetPaisa = budgetPaisa,
    state = state.name,
    ownerNote = ownerNote,
    paymentReceiptId = paymentReceiptId,
    campaignId = campaignId,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    syncStatus = syncStatus.name
)

private fun SponsorApplicationEntity.toDomain() = SponsorApplicationItem(
    applicationId = applicationId,
    applicantUid = applicantUid,
    businessId = businessId,
    businessName = businessName,
    contactName = contactName,
    contactPhone = contactPhone,
    city = city,
    category = category,
    packageTier = packageTier,
    headline = headline,
    message = message,
    targetPlacement = AdPlacement.fromRaw(targetPlacement),
    budgetPaisa = budgetPaisa,
    state = SponsorLifecycleState.fromRaw(state),
    ownerNote = ownerNote,
    paymentReceiptId = paymentReceiptId,
    campaignId = campaignId,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun AdCampaignItem.toRoomEntity() = AdCampaignEntity(
    campaignId = campaignId,
    businessId = businessId,
    ownerUid = ownerUid,
    businessName = businessName,
    sponsorApplicationId = sponsorApplicationId,
    format = format.name,
    placement = placement.name,
    headline = headline,
    description = description,
    mediaUrl = mediaUrl,
    thumbnailUrl = thumbnailUrl,
    mediaDurationSec = mediaDurationSec,
    ctaAction = ctaAction.name,
    destinationUrl = destinationUrl,
    targetCity = targetCity,
    audience = audience,
    amountPaisa = amountPaisa,
    paymentRef = paymentRef,
    approvalStatus = approvalStatus,
    paymentConfirmed = paymentConfirmed,
    paymentReceiptId = paymentReceiptId,
    status = status.name,
    startAtEpochMs = startAtEpochMs,
    expiresAtEpochMs = expiresAtEpochMs,
    dailyStartMinute = dailyStartMinute,
    dailyEndMinute = dailyEndMinute,
    timezoneId = timezoneId,
    priority = priority,
    maxDailyFrequency = maxDailyFrequency,
    impressionsCount = impressionsCount,
    clicksCount = clicksCount,
    reviewReason = reviewReason,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    syncStatus = syncStatus.name
)

private fun AdCampaignEntity.toDomain() = AdCampaignItem(
    campaignId = campaignId,
    businessId = businessId,
    ownerUid = ownerUid,
    businessName = businessName,
    sponsorApplicationId = sponsorApplicationId,
    format = AdFormat.fromRaw(format),
    placement = AdPlacement.fromRaw(placement),
    headline = headline,
    description = description,
    mediaUrl = mediaUrl,
    thumbnailUrl = thumbnailUrl,
    mediaDurationSec = mediaDurationSec,
    ctaAction = AdCtaAction.fromRaw(ctaAction),
    destinationUrl = destinationUrl,
    targetCity = targetCity,
    audience = audience,
    amountPaisa = amountPaisa,
    paymentRef = paymentRef,
    approvalStatus = approvalStatus,
    paymentConfirmed = paymentConfirmed,
    paymentReceiptId = paymentReceiptId,
    status = AdCampaignStatus.fromRaw(status),
    startAtEpochMs = startAtEpochMs,
    expiresAtEpochMs = expiresAtEpochMs,
    dailyStartMinute = dailyStartMinute,
    dailyEndMinute = dailyEndMinute,
    timezoneId = timezoneId,
    priority = priority,
    maxDailyFrequency = maxDailyFrequency,
    impressionsCount = impressionsCount,
    clicksCount = clicksCount,
    reviewReason = reviewReason,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun AdPaymentRecord.toRoomEntity() = AdPaymentEntity(
    paymentId = paymentId,
    campaignId = campaignId,
    applicationId = applicationId,
    businessId = businessId,
    payerUid = payerUid,
    businessName = businessName,
    amountPaisa = amountPaisa,
    paymentMethod = paymentMethod,
    paymentRef = paymentRef,
    receivedByUid = receivedByUid,
    confirmedAtEpochMs = confirmedAtEpochMs,
    note = note
)

private fun AdPaymentEntity.toDomain() = AdPaymentRecord(
    paymentId = paymentId,
    campaignId = campaignId,
    applicationId = applicationId,
    businessId = businessId,
    payerUid = payerUid,
    businessName = businessName,
    amountPaisa = amountPaisa,
    paymentMethod = paymentMethod,
    paymentRef = paymentRef,
    receivedByUid = receivedByUid,
    confirmedAtEpochMs = confirmedAtEpochMs,
    note = note
)
