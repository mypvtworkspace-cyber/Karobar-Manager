package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface KarobarDao {

    // --- OBSERVE STREAMS ---
    @Query("SELECT * FROM products WHERE businessId = :businessId AND isDeleted = 0 ORDER BY name ASC")
    fun observeProducts(businessId: String): Flow<List<ProductEntity>>

    @Query("SELECT * FROM customers WHERE businessId = :businessId AND isDeleted = 0 ORDER BY balancePaisa DESC, name ASC")
    fun observeCustomers(businessId: String): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM suppliers WHERE businessId = :businessId AND isDeleted = 0 ORDER BY payablePaisa DESC, name ASC")
    fun observeSuppliers(businessId: String): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM sales WHERE businessId = :businessId ORDER BY createdAtEpochMs DESC")
    fun observeSales(businessId: String): Flow<List<SaleEntity>>

    @Query("SELECT * FROM purchases WHERE businessId = :businessId ORDER BY createdAtEpochMs DESC")
    fun observePurchases(businessId: String): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM ledger_entries WHERE businessId = :businessId ORDER BY createdAtEpochMs DESC")
    fun observeLedgerEntries(businessId: String): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM inventory_movements WHERE businessId = :businessId ORDER BY createdAtEpochMs DESC")
    fun observeInventoryMovements(businessId: String): Flow<List<InventoryMovementEntity>>

    @Query("SELECT * FROM expenses WHERE businessId = :businessId ORDER BY createdAtEpochMs DESC")
    fun observeExpenses(businessId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM support_tickets WHERE userId = :userId ORDER BY createdAtEpochMs DESC")
    fun observeSupportTickets(userId: String): Flow<List<SupportTicketEntity>>

    @Query("SELECT * FROM pending_sync_ops WHERE businessId = :businessId AND status != 'SYNCED' ORDER BY createdAtEpochMs ASC")
    fun observePendingSyncOps(businessId: String): Flow<List<PendingSyncOpEntity>>

    @Query("SELECT * FROM pending_sync_ops WHERE userId = :userId AND status != 'SYNCED' ORDER BY createdAtEpochMs ASC")
    fun observePendingSyncOpsForUser(userId: String): Flow<List<PendingSyncOpEntity>>

    @Query("SELECT * FROM pending_sync_ops WHERE businessId = :businessId AND status != 'SYNCED' ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingSyncOps(businessId: String): List<PendingSyncOpEntity>

    @Query("SELECT * FROM pending_sync_ops WHERE businessId = :businessId AND status NOT IN ('SYNCED', 'PERMANENT_FAILURE', 'CONFLICT') ORDER BY createdAtEpochMs ASC LIMIT :limit")
    suspend fun getActionableSyncOpsForBusiness(businessId: String, limit: Int): List<PendingSyncOpEntity>

    @Query("SELECT * FROM pending_sync_ops WHERE userId = :userId AND status NOT IN ('SYNCED', 'PERMANENT_FAILURE', 'CONFLICT') ORDER BY createdAtEpochMs ASC")
    suspend fun getActionableSyncOpsForUser(userId: String): List<PendingSyncOpEntity>

    @Query("SELECT * FROM pending_sync_ops WHERE status NOT IN ('SYNCED', 'PERMANENT_FAILURE', 'CONFLICT') ORDER BY createdAtEpochMs ASC LIMIT :limit")
    suspend fun getNextSyncBatch(limit: Int): List<PendingSyncOpEntity>

    // --- PHASE 5 OBSERVE STREAMS & POINT LOOKUPS ---
    @Query("SELECT * FROM user_profiles WHERE uid = :uid LIMIT 1")
    fun observeUserProfile(uid: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE uid = :uid LIMIT 1")
    suspend fun getUserProfile(uid: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserProfile(entity: UserProfileEntity)

    @Query("SELECT * FROM businesses WHERE ownerUid = :ownerUid ORDER BY createdAtEpochMs ASC")
    fun observeBusinessesForOwner(ownerUid: String): Flow<List<BusinessEntity>>

    @Query("SELECT * FROM businesses WHERE ownerUid = :ownerUid ORDER BY createdAtEpochMs ASC")
    suspend fun getBusinessesForOwner(ownerUid: String): List<BusinessEntity>

    @Query("SELECT * FROM businesses WHERE id = :businessId LIMIT 1")
    suspend fun getBusinessById(businessId: String): BusinessEntity?

    @Query("SELECT * FROM businesses WHERE UPPER(profileId) = UPPER(:profileId) AND profileId != '' LIMIT 1")
    suspend fun getBusinessByProfileId(profileId: String): BusinessEntity?

    @Query(
        """
        SELECT * FROM businesses
        WHERE (:query = '' OR UPPER(profileId) LIKE '%' || UPPER(:query) || '%'
            OR UPPER(ownerUid) LIKE '%' || UPPER(:query) || '%'
            OR LOWER(name) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(ownerName) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(ownerEmail) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(phone) LIKE '%' || LOWER(:query) || '%')
        ORDER BY createdAtEpochMs DESC LIMIT 200
        """
    )
    suspend fun searchBusinessesByQuery(query: String): List<BusinessEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBusiness(entity: BusinessEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBusinesses(entities: List<BusinessEntity>)

    @Query("SELECT * FROM feature_entitlements WHERE businessId = :businessId")
    fun observeEntitlementsForBusiness(businessId: String): Flow<List<FeatureEntitlementEntity>>

    @Query("SELECT * FROM feature_entitlements WHERE businessId = :businessId AND featureKey = :featureKey LIMIT 1")
    fun observeFeatureEntitlement(businessId: String, featureKey: String): Flow<FeatureEntitlementEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeatureEntitlement(entity: FeatureEntitlementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeatureEntitlements(entities: List<FeatureEntitlementEntity>)

    @Query("SELECT * FROM verification_applications WHERE businessId = :businessId ORDER BY submittedAtEpochMs DESC")
    fun observeVerificationApplicationsForBusiness(businessId: String): Flow<List<VerificationApplicationEntity>>

    @Query("SELECT * FROM verification_applications ORDER BY submittedAtEpochMs DESC LIMIT 200")
    fun observeAllVerificationApplications(): Flow<List<VerificationApplicationEntity>>

    @Query("SELECT * FROM verification_applications WHERE applicationId = :applicationId LIMIT 1")
    suspend fun getVerificationApplicationById(applicationId: String): VerificationApplicationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVerificationApplication(entity: VerificationApplicationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVerificationApplications(entities: List<VerificationApplicationEntity>)

    @Query("SELECT * FROM wholesaler_approvals WHERE businessId = :businessId ORDER BY createdAtEpochMs DESC")
    fun observeWholesalerApprovalsForBusiness(businessId: String): Flow<List<WholesalerApprovalEntity>>

    @Query("SELECT * FROM wholesaler_approvals ORDER BY createdAtEpochMs DESC LIMIT 200")
    fun observeAllWholesalerApprovals(): Flow<List<WholesalerApprovalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWholesalerApprovals(entities: List<WholesalerApprovalEntity>)

    @Query("SELECT * FROM wholesaler_payments WHERE businessId = :businessId ORDER BY confirmedAtEpochMs DESC")
    fun observeWholesalerPaymentsForBusiness(businessId: String): Flow<List<WholesalerPaymentEntity>>

    @Query("SELECT * FROM wholesaler_payments ORDER BY confirmedAtEpochMs DESC LIMIT 200")
    fun observeAllWholesalerPayments(): Flow<List<WholesalerPaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWholesalerPayments(entities: List<WholesalerPaymentEntity>)

    @Query("SELECT * FROM platform_config WHERE id = 'settings' LIMIT 1")
    fun observePlatformConfig(): Flow<PlatformConfigEntity?>

    @Query("SELECT * FROM platform_config WHERE id = 'settings' LIMIT 1")
    suspend fun getPlatformConfig(): PlatformConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlatformConfig(entity: PlatformConfigEntity)

    @Query("SELECT * FROM announcements WHERE status = 'ACTIVE' AND expiresAtEpochMs > :nowMs ORDER BY publishedAtEpochMs DESC LIMIT 20")
    fun observeActiveAnnouncements(nowMs: Long): Flow<List<AnnouncementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnouncements(entities: List<AnnouncementEntity>)

    /**
     * NON-NEGOTIABLE RETENTION RULE:
     * UNREAD Owner Messages MUST NEVER be hidden or deleted after any elapsed time (including 9+ hours).
     */
    @Query(
        """
        SELECT * FROM owner_messages
        WHERE (recipientUid = :recipientUid OR recipientScope = 'ALL' OR recipientScope = :businessScope)
          AND (readStatus = 'UNREAD' OR deletedAtEpochMs = 0)
        ORDER BY CASE WHEN readStatus = 'UNREAD' THEN 0 ELSE 1 END, createdAtEpochMs DESC
        """
    )
    fun observeOwnerInboxMessages(recipientUid: String, businessScope: String): Flow<List<OwnerMessageEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM owner_messages m
        WHERE (m.recipientUid = :recipientUid OR m.recipientScope = 'ALL' OR m.recipientScope = :businessScope)
          AND m.readStatus = 'UNREAD'
          AND NOT EXISTS (
            SELECT 1 FROM message_receipts r
            WHERE r.messageId = m.messageId AND r.userId = :recipientUid AND r.readStatus = 'READ'
          )
        """
    )
    fun observeUnreadOwnerMessageCount(recipientUid: String, businessScope: String): Flow<Int>

    @Query("SELECT * FROM message_receipts WHERE userId = :userId AND readStatus = 'READ'")
    fun observeReadReceiptsForUser(userId: String): Flow<List<MessageReceiptEntity>>

    @Query("SELECT * FROM message_receipts WHERE userId = :userId AND messageId = :messageId LIMIT 1")
    suspend fun getMessageReceipt(userId: String, messageId: String): MessageReceiptEntity?

    @Query("SELECT * FROM message_receipts WHERE id = :id LIMIT 1")
    suspend fun getMessageReceiptById(id: String): MessageReceiptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessageReceipt(entity: MessageReceiptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessageReceipts(entities: List<MessageReceiptEntity>)

    @Query("UPDATE message_receipts SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markMessageReceiptSyncStatus(id: String, syncStatus: String)

    @Query("SELECT * FROM owner_messages WHERE messageId = :messageId LIMIT 1")
    suspend fun getOwnerMessageById(messageId: String): OwnerMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOwnerMessage(entity: OwnerMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOwnerMessages(entities: List<OwnerMessageEntity>)

    @Query("UPDATE owner_messages SET readStatus = 'READ', readAtEpochMs = CASE WHEN readAtEpochMs > 0 THEN readAtEpochMs ELSE :readAtMs END, syncStatus = :syncStatus WHERE messageId = :messageId")
    suspend fun markOwnerMessageRead(messageId: String, readAtMs: Long, syncStatus: String)

    @Query("DELETE FROM owner_messages WHERE readStatus = 'READ' AND expiresAtEpochMs > 0 AND expiresAtEpochMs <= :nowMs")
    suspend fun cleanupExpiredReadMessagesOnly(nowMs: Long)

    @Query("SELECT * FROM notification_events WHERE recipientUid = :recipientUid ORDER BY createdAtEpochMs DESC LIMIT 100")
    fun observeNotifications(recipientUid: String): Flow<List<NotificationEventEntity>>

    @Query("SELECT COUNT(*) FROM notification_events WHERE recipientUid = :recipientUid AND readAtEpochMs = 0")
    fun observeUnreadNotificationCount(recipientUid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotificationEvent(entity: NotificationEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotificationEvents(entities: List<NotificationEventEntity>)

    @Query("UPDATE notification_events SET readAtEpochMs = :readAtMs WHERE eventId = :eventId AND readAtEpochMs = 0")
    suspend fun markNotificationRead(eventId: String, readAtMs: Long)

    @Query("SELECT * FROM sponsor_applications WHERE applicantUid = :uid ORDER BY createdAtEpochMs DESC")
    fun observeSponsorApplicationsForUser(uid: String): Flow<List<SponsorApplicationEntity>>

    @Query("SELECT * FROM sponsor_applications ORDER BY createdAtEpochMs DESC LIMIT 200")
    fun observeAllSponsorApplications(): Flow<List<SponsorApplicationEntity>>

    @Query("SELECT * FROM sponsor_applications WHERE applicationId = :applicationId LIMIT 1")
    suspend fun getSponsorApplicationById(applicationId: String): SponsorApplicationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSponsorApplication(entity: SponsorApplicationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSponsorApplications(entities: List<SponsorApplicationEntity>)

    @Query("SELECT * FROM ad_campaigns WHERE status IN ('ACTIVE', 'SCHEDULED') ORDER BY priority DESC, createdAtEpochMs DESC LIMIT 100")
    fun observeDeliverableAdCampaigns(): Flow<List<AdCampaignEntity>>

    @Query("SELECT * FROM ad_campaigns WHERE ownerUid = :uid ORDER BY createdAtEpochMs DESC")
    fun observeMyAdCampaigns(uid: String): Flow<List<AdCampaignEntity>>

    @Query("SELECT * FROM ad_campaigns ORDER BY createdAtEpochMs DESC LIMIT 200")
    fun observeAllAdCampaigns(): Flow<List<AdCampaignEntity>>

    @Query("SELECT * FROM ad_campaigns WHERE campaignId = :campaignId LIMIT 1")
    suspend fun getAdCampaignById(campaignId: String): AdCampaignEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdCampaign(entity: AdCampaignEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdCampaigns(entities: List<AdCampaignEntity>)

    @Query("UPDATE ad_campaigns SET impressionsCount = impressionsCount + 1, updatedAtEpochMs = :nowMs WHERE campaignId = :campaignId")
    suspend fun incrementAdImpressionLocal(campaignId: String, nowMs: Long)

    @Query("UPDATE ad_campaigns SET clicksCount = clicksCount + 1, updatedAtEpochMs = :nowMs WHERE campaignId = :campaignId")
    suspend fun incrementAdClickLocal(campaignId: String, nowMs: Long)

    @Query("SELECT * FROM ad_payments WHERE campaignId = :campaignId ORDER BY confirmedAtEpochMs DESC")
    fun observeAdPaymentsForCampaign(campaignId: String): Flow<List<AdPaymentEntity>>

    @Query("SELECT * FROM ad_payments ORDER BY confirmedAtEpochMs DESC LIMIT 200")
    fun observeAllAdPayments(): Flow<List<AdPaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdPayment(entity: AdPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdPayments(entities: List<AdPaymentEntity>)

    // --- POINT LOOKUPS ---
    @Query("SELECT * FROM products WHERE id = :productId LIMIT 1")
    suspend fun getProductById(productId: String): ProductEntity?

    @Query("SELECT * FROM customers WHERE id = :customerId LIMIT 1")
    suspend fun getCustomerById(customerId: String): CustomerEntity?

    @Query("SELECT * FROM suppliers WHERE id = :supplierId LIMIT 1")
    suspend fun getSupplierById(supplierId: String): SupplierEntity?

    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    suspend fun getSaleById(saleId: String): SaleEntity?

    @Query("SELECT * FROM sales WHERE clientRequestId = :clientRequestId LIMIT 1")
    suspend fun getSaleByClientRequestId(clientRequestId: String): SaleEntity?

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getSaleItemsBySaleId(saleId: String): List<SaleItemEntity>

    @Query("SELECT * FROM purchases WHERE id = :purchaseId LIMIT 1")
    suspend fun getPurchaseById(purchaseId: String): PurchaseEntity?

    @Query("SELECT * FROM purchases WHERE clientRequestId = :clientRequestId LIMIT 1")
    suspend fun getPurchaseByClientRequestId(clientRequestId: String): PurchaseEntity?

    @Query("SELECT * FROM purchase_items WHERE purchaseId = :purchaseId")
    suspend fun getPurchaseItemsByPurchaseId(purchaseId: String): List<PurchaseItemEntity>

    @Query("SELECT * FROM ledger_entries WHERE id = :entryId LIMIT 1")
    suspend fun getLedgerEntryById(entryId: String): LedgerEntryEntity?

    @Query("SELECT * FROM inventory_movements WHERE id = :movementId LIMIT 1")
    suspend fun getInventoryMovementById(movementId: String): InventoryMovementEntity?

    @Query("SELECT * FROM expenses WHERE id = :expenseId LIMIT 1")
    suspend fun getExpenseById(expenseId: String): ExpenseEntity?

    @Query("SELECT * FROM support_tickets WHERE id = :ticketId LIMIT 1")
    suspend fun getSupportTicketById(ticketId: String): SupportTicketEntity?

    // --- UPSERTS & DIRECT MUTATIONS ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(entity: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(entities: List<ProductEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomer(entity: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomers(entities: List<CustomerEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupplier(entity: SupplierEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSuppliers(entities: List<SupplierEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSale(entity: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSales(entities: List<SaleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPurchase(entity: PurchaseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPurchases(entities: List<PurchaseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPurchaseItems(items: List<PurchaseItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgerEntry(entity: LedgerEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgerEntries(entities: List<LedgerEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInventoryMovement(entity: InventoryMovementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInventoryMovements(entities: List<InventoryMovementEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(entity: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(entities: List<ExpenseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupportTicket(entity: SupportTicketEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupportTickets(entities: List<SupportTicketEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingSyncOp(op: PendingSyncOpEntity)

    @Query("DELETE FROM pending_sync_ops WHERE id = :opId")
    suspend fun deletePendingSyncOp(opId: String)

    @Query("UPDATE products SET isDeleted = 1, deletedAtEpochMs = :nowMs, updatedAtEpochMs = :nowMs, syncStatus = :syncStatus WHERE id = :productId")
    suspend fun softDeleteProduct(productId: String, nowMs: Long, syncStatus: String)

    @Query("UPDATE customers SET isDeleted = 1, deletedAtEpochMs = :nowMs, updatedAtEpochMs = :nowMs, syncStatus = :syncStatus WHERE id = :customerId")
    suspend fun softDeleteCustomer(customerId: String, nowMs: Long, syncStatus: String)

    @Query("UPDATE suppliers SET isDeleted = 1, deletedAtEpochMs = :nowMs, updatedAtEpochMs = :nowMs, syncStatus = :syncStatus WHERE id = :supplierId")
    suspend fun softDeleteSupplier(supplierId: String, nowMs: Long, syncStatus: String)

    @Query("UPDATE products SET stockBaseUnits = stockBaseUnits + :delta, updatedAtEpochMs = :nowMs, syncStatus = :syncStatus WHERE id = :productId")
    suspend fun updateProductStock(productId: String, delta: Long, nowMs: Long, syncStatus: String)

    @Query("UPDATE customers SET balancePaisa = balancePaisa + :balanceDelta, totalSpendPaisa = totalSpendPaisa + :spendDelta, visitCount = visitCount + :visitDelta, onTimePayments = onTimePayments + :onTimeDelta, updatedAtEpochMs = :nowMs, syncStatus = :syncStatus WHERE id = :customerId")
    suspend fun updateCustomerMetrics(
        customerId: String,
        balanceDelta: Long,
        spendDelta: Long,
        visitDelta: Int,
        onTimeDelta: Int,
        nowMs: Long,
        syncStatus: String
    )

    @Query("UPDATE suppliers SET payablePaisa = payablePaisa + :payableDelta, updatedAtEpochMs = :nowMs, syncStatus = :syncStatus WHERE id = :supplierId")
    suspend fun updateSupplierPayable(supplierId: String, payableDelta: Long, nowMs: Long, syncStatus: String)

    @Query("UPDATE sales SET status = :status, updatedAtEpochMs = :nowMs, syncStatus = :syncStatus WHERE id = :saleId")
    suspend fun updateSaleStatus(saleId: String, status: String, nowMs: Long, syncStatus: String)

    @Query("UPDATE purchases SET status = :status, updatedAtEpochMs = :nowMs, syncStatus = :syncStatus WHERE id = :purchaseId")
    suspend fun updatePurchaseStatus(purchaseId: String, status: String, nowMs: Long, syncStatus: String)

    @Query("UPDATE products SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markProductSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE customers SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markCustomerSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE suppliers SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markSupplierSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE sales SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markSaleSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE purchases SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markPurchaseSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE ledger_entries SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markLedgerSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE inventory_movements SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markMovementSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE expenses SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markExpenseSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE support_tickets SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markTicketSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE businesses SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun markBusinessSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE owner_messages SET syncStatus = :syncStatus WHERE messageId = :id")
    suspend fun markOwnerMessageSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE sponsor_applications SET syncStatus = :syncStatus WHERE applicationId = :id")
    suspend fun markSponsorAppSyncStatus(id: String, syncStatus: String)

    @Query("UPDATE ad_campaigns SET syncStatus = :syncStatus WHERE campaignId = :id")
    suspend fun markAdCampaignSyncStatus(id: String, syncStatus: String)

    // --- ATOMIC BUSINESS TRANSACTIONS ---
    @Transaction
    suspend fun commitSaleAtomically(
        sale: SaleEntity,
        items: List<SaleItemEntity>,
        movements: List<InventoryMovementEntity>,
        ledgerEntry: LedgerEntryEntity?,
        syncOps: List<PendingSyncOpEntity>
    ): SaleEntity {
        val existing = getSaleByClientRequestId(sale.clientRequestId)
        if (existing != null) return existing

        upsertSale(sale)
        insertSaleItems(items)
        for (item in items) {
            updateProductStock(
                productId = item.productId,
                delta = -item.baseUnits,
                nowMs = sale.updatedAtEpochMs,
                syncStatus = "PENDING_SYNC"
            )
        }
        insertInventoryMovements(movements)
        if (sale.customerId != null) {
            updateCustomerMetrics(
                customerId = sale.customerId,
                balanceDelta = sale.creditPaisa,
                spendDelta = sale.totalPaisa,
                visitDelta = 1,
                onTimeDelta = if (sale.creditPaisa == 0L) 1 else 0,
                nowMs = sale.updatedAtEpochMs,
                syncStatus = "PENDING_SYNC"
            )
        }
        if (ledgerEntry != null) {
            insertLedgerEntry(ledgerEntry)
        }
        for (op in syncOps) {
            upsertPendingSyncOp(op)
        }
        return sale
    }

    @Transaction
    suspend fun returnSaleAtomically(
        saleId: String,
        userId: String,
        businessId: String,
        nowMs: Long,
        reversalLedgerId: String,
        movementIdPrefix: String,
        syncOpsOut: MutableList<PendingSyncOpEntity>
    ): Boolean {
        val sale = getSaleById(saleId) ?: return false
        if (sale.status != "COMPLETED") return false
        updateSaleStatus(saleId, "RETURNED", nowMs, "PENDING_SYNC")
        syncOpsOut.add(PendingSyncOpEntity("op_sale_ret_$saleId", userId, businessId, "SALE", saleId, "UPSERT", "PENDING_SYNC", 0, "", nowMs))

        val items = getSaleItemsBySaleId(saleId)
        items.forEachIndexed { idx, item ->
            updateProductStock(item.productId, item.baseUnits, nowMs, "PENDING_SYNC")
            val movId = "${movementIdPrefix}_$idx"
            insertInventoryMovement(
                InventoryMovementEntity(
                    id = movId,
                    userId = userId,
                    businessId = businessId,
                    productId = item.productId,
                    productName = item.productName,
                    deltaBaseUnits = item.baseUnits,
                    reason = "SALE_RETURN",
                    sourceId = saleId,
                    note = "Return of sale $saleId",
                    syncStatus = "PENDING_SYNC",
                    createdAtEpochMs = nowMs
                )
            )
            syncOpsOut.add(PendingSyncOpEntity("op_prod_ret_${item.productId}_$idx", userId, businessId, "PRODUCT", item.productId, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
            syncOpsOut.add(PendingSyncOpEntity("op_mov_ret_$movId", userId, businessId, "MOVEMENT", movId, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
        }

        if (sale.customerId != null && sale.creditPaisa > 0L) {
            updateCustomerMetrics(sale.customerId, -sale.creditPaisa, 0L, 0, 0, nowMs, "PENDING_SYNC")
            insertLedgerEntry(
                LedgerEntryEntity(
                    id = reversalLedgerId,
                    userId = userId,
                    businessId = businessId,
                    partyType = "CUSTOMER",
                    partyId = sale.customerId,
                    partyName = sale.customerName,
                    entryType = "REVERSAL",
                    amountPaisa = -sale.creditPaisa,
                    sourceId = saleId,
                    note = "Credit reversed on sale return",
                    syncStatus = "PENDING_SYNC",
                    createdAtEpochMs = nowMs
                )
            )
            syncOpsOut.add(PendingSyncOpEntity("op_cust_ret_${sale.customerId}", userId, businessId, "CUSTOMER", sale.customerId, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
            syncOpsOut.add(PendingSyncOpEntity("op_led_ret_$reversalLedgerId", userId, businessId, "LEDGER", reversalLedgerId, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
        }
        syncOpsOut.forEach { upsertPendingSyncOp(it) }
        return true
    }

    @Transaction
    suspend fun commitPurchaseAtomically(
        purchase: PurchaseEntity,
        items: List<PurchaseItemEntity>,
        movements: List<InventoryMovementEntity>,
        ledgerEntry: LedgerEntryEntity?,
        syncOps: List<PendingSyncOpEntity>
    ): PurchaseEntity {
        val existing = getPurchaseByClientRequestId(purchase.clientRequestId)
        if (existing != null) return existing

        upsertPurchase(purchase)
        insertPurchaseItems(items)
        for (item in items) {
            updateProductStock(
                productId = item.productId,
                delta = item.baseUnits,
                nowMs = purchase.updatedAtEpochMs,
                syncStatus = "PENDING_SYNC"
            )
        }
        insertInventoryMovements(movements)
        if (purchase.creditPayablePaisa > 0L) {
            updateSupplierPayable(purchase.supplierId, purchase.creditPayablePaisa, purchase.updatedAtEpochMs, "PENDING_SYNC")
        }
        if (ledgerEntry != null) {
            insertLedgerEntry(ledgerEntry)
        }
        for (op in syncOps) {
            upsertPendingSyncOp(op)
        }
        return purchase
    }
}
