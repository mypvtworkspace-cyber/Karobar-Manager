package com.example.domain.rules

import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AdDeliveryDiagnostic
import com.example.domain.model.AdFormat
import com.example.domain.model.AdPlacement
import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.AnnouncementStatus
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.CustomerItem
import com.example.domain.model.CustomerLoyaltyInsight
import com.example.domain.model.DashboardSummary
import com.example.domain.model.ExpenseRecord
import com.example.domain.model.FeatureAccessDecision
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.FeatureKey
import com.example.domain.model.LoyaltyTier
import com.example.domain.model.MessageReadStatus
import com.example.domain.model.OwnerMessageItem
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PlatformSettings
import com.example.domain.model.ProductItem
import com.example.domain.model.ProfitAndLossReport
import com.example.domain.model.PurchaseDraft
import com.example.domain.model.PurchaseRecord
import com.example.domain.model.PurchaseStatus
import com.example.domain.model.RegistrationState
import com.example.domain.model.SaleDraft
import com.example.domain.model.SaleRecord
import com.example.domain.model.SaleStatus
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupplierItem
import com.example.domain.model.TimeGreetingPeriod
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WholesalerListing
import com.example.domain.util.MoneyUtils
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val message: String) : ValidationResult
}

data class SaleComputation(
    val subtotalPaisa: Long,
    val discountPaisa: Long,
    val taxPaisa: Long,
    val totalPaisa: Long,
    val cogsPaisa: Long
)

object PosTransactionValidator {

    fun computeTotals(draft: SaleDraft): SaleComputation {
        val subtotal = draft.lines.sumOf { it.lineNetPaisa }
        val discount = draft.invoiceDiscountPaisa.coerceIn(0L, subtotal)
        val taxable = (subtotal - discount).coerceAtLeast(0L)
        val tax = MoneyUtils.calculateTaxPaisa(taxable, draft.taxRateBps)
        val total = taxable + tax
        val cogs = draft.lines.sumOf { it.lineCogsPaisa }
        return SaleComputation(
            subtotalPaisa = subtotal,
            discountPaisa = discount,
            taxPaisa = tax,
            totalPaisa = total,
            cogsPaisa = cogs
        )
    }

    fun validate(draft: SaleDraft): ValidationResult {
        if (draft.clientRequestId.isBlank()) {
            return ValidationResult.Invalid("Missing transaction idempotency key.")
        }
        if (draft.lines.isEmpty()) {
            return ValidationResult.Invalid("Add at least one product to the cart.")
        }
        for (line in draft.lines) {
            if (line.quantity <= 0L) {
                return ValidationResult.Invalid("Quantity must be greater than zero for ${line.product.name}.")
            }
            if (line.unitPricePaisa < 0L) {
                return ValidationResult.Invalid("Invalid price for ${line.product.name}.")
            }
            if (!draft.allowNegativeStock && line.baseUnitsRequested > line.product.stockBaseUnits) {
                return ValidationResult.Invalid(
                    "Insufficient stock for ${line.product.name} (available: ${line.product.stockBaseUnits} ${line.product.baseUnit})."
                )
            }
        }
        val totals = computeTotals(draft)
        if (draft.invoiceDiscountPaisa < 0L) {
            return ValidationResult.Invalid("Discount cannot be negative.")
        }
        if (draft.cashPaidPaisa < 0L || draft.digitalPaidPaisa < 0L || draft.creditPaisa < 0L) {
            return ValidationResult.Invalid("Payment amounts cannot be negative.")
        }
        val paymentSum = draft.cashPaidPaisa + draft.digitalPaidPaisa + draft.creditPaisa
        if (paymentSum != totals.totalPaisa) {
            return ValidationResult.Invalid(
                "Payment split (${MoneyUtils.formatPkr(paymentSum)}) must match total (${MoneyUtils.formatPkr(totals.totalPaisa)})."
            )
        }
        if (draft.creditPaisa > 0L && draft.customerId.isNullOrBlank()) {
            return ValidationResult.Invalid("Credit (Udhaar/Karz) requires selecting a registered customer.")
        }
        if (draft.paymentMethod == PaymentMethod.KARZ && draft.creditPaisa == 0L && totals.totalPaisa > 0L) {
            return ValidationResult.Invalid("Karz payment must allocate balance to credit.")
        }
        return ValidationResult.Valid
    }
}

object PurchaseTransactionValidator {
    fun computeTotalPaisa(draft: PurchaseDraft): Long =
        draft.lines.sumOf { it.lineTotalPaisa }

    fun validate(draft: PurchaseDraft): ValidationResult {
        if (draft.clientRequestId.isBlank()) {
            return ValidationResult.Invalid("Missing purchase idempotency key.")
        }
        if (draft.supplierId.isBlank()) {
            return ValidationResult.Invalid("Please select or create a supplier.")
        }
        if (draft.lines.isEmpty()) {
            return ValidationResult.Invalid("Add at least one purchased item.")
        }
        for (line in draft.lines) {
            if (line.quantity <= 0L || line.baseUnitCostPaisa < 0L) {
                return ValidationResult.Invalid("Invalid quantity or cost for ${line.product.name}.")
            }
        }
        val total = computeTotalPaisa(draft)
        if (draft.paidPaisa < 0L || draft.creditPayablePaisa < 0L) {
            return ValidationResult.Invalid("Payment amounts cannot be negative.")
        }
        if (draft.paidPaisa + draft.creditPayablePaisa != total) {
            return ValidationResult.Invalid(
                "Paid + Payable (${MoneyUtils.formatPkr(draft.paidPaisa + draft.creditPayablePaisa)}) must equal purchase total (${MoneyUtils.formatPkr(total)})."
            )
        }
        return ValidationResult.Valid
    }
}

object WholesalerRankingPolicy {
    fun rankBestWholesalers(
        listings: List<WholesalerListing>,
        nowMs: Long
    ): List<WholesalerListing> {
        return listings
            .filter { it.approvalStatus == BusinessStatus.APPROVED }
            .sortedWith(
                compareByDescending<WholesalerListing> { it.isActivelySponsored(nowMs) }
                    .thenByDescending { it.ratingAvg }
                    .thenByDescending { it.ratingCount }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
    }

    fun filterApprovedDirectory(
        listings: List<WholesalerListing>,
        query: String,
        cityFilter: String,
        categoryFilter: String
    ): List<WholesalerListing> {
        val q = query.trim().lowercase(Locale.ROOT)
        return listings
            .filter { it.approvalStatus == BusinessStatus.APPROVED }
            .filter { w ->
                (q.isEmpty() || w.name.lowercase(Locale.ROOT).contains(q) ||
                    w.catalogSummary.lowercase(Locale.ROOT).contains(q) ||
                    w.city.lowercase(Locale.ROOT).contains(q)) &&
                (cityFilter == "All" || w.city.equals(cityFilter, ignoreCase = true)) &&
                (categoryFilter == "All" || w.category.equals(categoryFilter, ignoreCase = true))
            }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }
}

object AnnouncementPolicy {
    const val THREE_DAYS_MS: Long = 3L * 24L * 60L * 60L * 1000L

    fun selectActiveBanner(
        announcements: List<AnnouncementBanner>,
        businessType: BusinessType,
        nowMs: Long
    ): AnnouncementBanner? {
        return announcements
            .filter { ann ->
                ann.status == AnnouncementStatus.ACTIVE &&
                    ann.expiresAtEpochMs > nowMs &&
                    ann.publishedAtEpochMs <= nowMs + 60_000L &&
                    (ann.expiresAtEpochMs - ann.publishedAtEpochMs) <= THREE_DAYS_MS &&
                    (ann.audience == AnnouncementAudience.ALL ||
                        (ann.audience == AnnouncementAudience.RETAILERS && businessType == BusinessType.RETAILER) ||
                        (ann.audience == AnnouncementAudience.WHOLESALERS && businessType == BusinessType.WHOLESALER))
            }
            .maxByOrNull { it.publishedAtEpochMs }
    }

    fun greetingForLocalTime(hourOfDay: Int): TimeGreetingPeriod = when (hourOfDay) {
        in 5..11 -> TimeGreetingPeriod.MORNING
        in 12..16 -> TimeGreetingPeriod.AFTERNOON
        in 17..21 -> TimeGreetingPeriod.EVENING
        else -> TimeGreetingPeriod.NIGHT
    }
}

object ProfileIdFormat {
    private val KMR_REGEX = Regex("^KMR-\\d{5,}$")
    private val KMW_REGEX = Regex("^KMW-\\d{5,}$")
    private val NORMALIZE_REGEX = Regex("^(KMR|KMW)\\s*-?\\s*(\\d+)$")

    fun prefix(businessType: BusinessType): String =
        if (businessType == BusinessType.WHOLESALER) "KMW" else "KMR"

    fun format(businessType: BusinessType, sequenceNumber: Long): String {
        val p = prefix(businessType)
        val digits = sequenceNumber.coerceAtLeast(1L).toString().padStart(5, '0')
        return "$p-$digits"
    }

    fun isValid(profileId: String): Boolean {
        val normalized = profileId.trim().uppercase(Locale.ROOT)
        return KMR_REGEX.matches(normalized) || KMW_REGEX.matches(normalized)
    }

    fun isValidForType(profileId: String, businessType: BusinessType): Boolean {
        val normalized = profileId.trim().uppercase(Locale.ROOT)
        return if (businessType == BusinessType.WHOLESALER) KMW_REGEX.matches(normalized) else KMR_REGEX.matches(normalized)
    }

    fun normalizeSearchQuery(rawQuery: String): String {
        val upper = rawQuery.trim().uppercase(Locale.ROOT)
        val match = NORMALIZE_REGEX.matchEntire(upper) ?: return rawQuery.trim()
        val p = match.groupValues[1]
        val digits = match.groupValues[2].padStart(5, '0')
        return "$p-$digits"
    }
}

object RoleAndEntitlementPolicy {
    fun canShowPromoteMyBusinessOnHome(businessType: BusinessType): Boolean =
        businessType == BusinessType.WHOLESALER

    fun isWholesalerDashboardActive(business: BusinessProfile): Boolean =
        business.businessType == BusinessType.WHOLESALER

    fun hasCustomerInsightsAccess(
        entitlement: FeatureEntitlementItem?,
        isOwnerAdmin: Boolean
    ): Boolean = isOwnerAdmin || (entitlement?.featureKey == "customer_insights" && entitlement.enabled)

    fun canRateWholesaler(wholesaler: WholesalerListing, currentUid: String): Boolean =
        wholesaler.approvalStatus == BusinessStatus.APPROVED && wholesaler.ownerUid != currentUid
}

object FeatureAccessPolicy {
    fun evaluate(
        business: BusinessProfile?,
        entitlement: FeatureEntitlementItem?,
        settings: PlatformSettings,
        featureKey: String,
        nowMs: Long = System.currentTimeMillis(),
        isOwnerAdmin: Boolean = false
    ): FeatureAccessDecision {
        if (isOwnerAdmin) {
            return FeatureAccessDecision(
                allowed = true,
                featureKey = featureKey,
                reasonCode = "OWNER_ADMIN",
                reasonMessageEn = "Platform Owner administrative access granted.",
                reasonMessageUr = "پلیٹ فارم اونر کے طور پر مکمل رسائی حاصل ہے۔"
            )
        }
        if (business == null) {
            return FeatureAccessDecision(
                allowed = false,
                featureKey = featureKey,
                reasonCode = "NO_BUSINESS_PROFILE",
                reasonMessageEn = "Create your Retailer or Wholesaler business profile to unlock workspace features.",
                reasonMessageUr = "فیچرز استعمال کرنے کے لیے پہلے اپنا ریٹیلر یا ہول سیلر پروفائل بنائیں۔"
            )
        }
        if (business.status == BusinessStatus.SUSPENDED || business.status == BusinessStatus.BLOCKED) {
            val detail = business.statusReason.ifBlank { "Account access paused by Platform Owner." }
            return FeatureAccessDecision(
                allowed = false,
                featureKey = featureKey,
                reasonCode = "ACCOUNT_SUSPENDED",
                reasonMessageEn = detail,
                reasonMessageUr = "آپ کا اکاؤنٹ فی الحال معطل ہے۔ تفصیل کے لیے اونر سے رابطہ کریں۔ ($detail)"
            )
        }

        if (entitlement != null && entitlement.featureKey == featureKey) {
            if (!entitlement.enabled) {
                return FeatureAccessDecision(
                    allowed = false,
                    featureKey = featureKey,
                    reasonCode = "EXPLICITLY_LOCKED",
                    reasonMessageEn = entitlement.note.ifBlank { "This feature is currently locked by the Platform Owner." },
                    reasonMessageUr = entitlement.note.ifBlank { "یہ فیچر فی الحال پلیٹ فارم اونر کی طرف سے لاک ہے۔" }
                )
            }
            if (entitlement.expiresAtEpochMs > 0L && nowMs >= entitlement.expiresAtEpochMs) {
                return FeatureAccessDecision(
                    allowed = false,
                    featureKey = featureKey,
                    reasonCode = "ENTITLEMENT_EXPIRED",
                    reasonMessageEn = "Your temporary feature access has expired. Contact the Platform Owner to renew.",
                    reasonMessageUr = "اس فیچر کی عارضی مدت ختم ہو چکی ہے۔ تجدید کے لیے اونر سے رابطہ کریں۔"
                )
            }
            return FeatureAccessDecision(
                allowed = true,
                featureKey = featureKey,
                reasonCode = "EXPLICIT_ENTITLEMENT",
                reasonMessageEn = "Enabled by Platform Owner.",
                reasonMessageUr = "پلیٹ فارم اونر کی طرف سے فعال ہے۔"
            )
        }

        if (featureKey == FeatureKey.CUSTOMER_INSIGHTS.key && settings.customerInsightsGateEnabled) {
            return FeatureAccessDecision(
                allowed = false,
                featureKey = featureKey,
                reasonCode = "OWNER_APPROVAL_REQUIRED",
                reasonMessageEn = "Customer Loyalty Insights requires Owner feature unlock. View your profile ID and contact the Owner.",
                reasonMessageUr = "کسٹمر وفاداری رپورٹ کے لیے اونر کی منظوری درکار ہے۔ اپنا آئی ڈی دیکھیں اور اونر سے رابطہ کریں۔"
            )
        }

        val requiresVerification = if (business.businessType == BusinessType.WHOLESALER) {
            settings.wholesalerRequireVerification
        } else {
            settings.retailerRequireVerification
        }

        if (requiresVerification &&
            business.verificationStatus != VerificationStatus.VERIFIED &&
            !business.ownerFeaturesUnlocked
        ) {
            val idLabel = business.profileId.ifBlank { "Pending Allocation" }
            return FeatureAccessDecision(
                allowed = false,
                featureKey = featureKey,
                reasonCode = "VERIFICATION_PENDING",
                reasonMessageEn = "Your profile ($idLabel) is created, but this feature unlocks after Platform Owner verification (${business.verificationStatus.name}).",
                reasonMessageUr = "آپ کا پروفائل ($idLabel) بن چکا ہے، تاہم یہ فیچر اونر کی تصدیق کے بعد کھلے گا۔"
            )
        }

        if (business.businessType == BusinessType.WHOLESALER) {
            if (business.status == BusinessStatus.PENDING_APPROVAL) {
                return FeatureAccessDecision(
                    allowed = false,
                    featureKey = featureKey,
                    reasonCode = "WHOLESALER_APPROVAL_PENDING",
                    reasonMessageEn = "Wholesaler profile approval by the Platform Owner is still pending.",
                    reasonMessageUr = "ہول سیلر پروفائل کی اونر منظوری ابھی زیرِ التواء ہے۔"
                )
            }
            val requiresPaidTier = featureKey in setOf(
                FeatureKey.WHOLESALER_QUOTES.key,
                FeatureKey.SPONSORSHIP_ADS.key,
                FeatureKey.WHOLESALER_MARKETPLACE.key
            )
            if (requiresPaidTier) {
                val subExpired = business.subscriptionStatus == SubscriptionStatus.EXPIRED ||
                    (business.subscriptionStatus == SubscriptionStatus.ACTIVE &&
                        business.subscriptionExpiresAtEpochMs > 0L &&
                        nowMs >= business.subscriptionExpiresAtEpochMs)
                if (subExpired) {
                    return FeatureAccessDecision(
                        allowed = false,
                        featureKey = featureKey,
                        reasonCode = "WHOLESALER_FEE_EXPIRED",
                        reasonMessageEn = "Your monthly Wholesaler fee period has expired. Please contact the Platform Owner to record renewal.",
                        reasonMessageUr = "آپ کی ہول سیلر ماہانہ فیس کی مدت ختم ہو چکی ہے۔ تجدید کے لیے اونر سے رابطہ کریں۔"
                    )
                }
                if (business.subscriptionStatus == SubscriptionStatus.NONE && !business.ownerFeaturesUnlocked) {
                    return FeatureAccessDecision(
                        allowed = false,
                        featureKey = featureKey,
                        reasonCode = "WHOLESALER_FEE_REQUIRED",
                        reasonMessageEn = "Wholesaler marketplace features unlock after Platform Owner confirms your monthly access fee.",
                        reasonMessageUr = "ہول سیلر مارکیٹ فیچرز ماہانہ فیس کی تصدیق کے بعد کھلتے ہیں۔"
                    )
                }
            }
        }

        return FeatureAccessDecision(
            allowed = true,
            featureKey = featureKey,
            reasonCode = "VERIFIED_AND_ACTIVE",
            reasonMessageEn = "Feature active.",
            reasonMessageUr = "فیچر فعال ہے۔"
        )
    }

    fun evaluateAll(
        business: BusinessProfile?,
        entitlements: Map<String, FeatureEntitlementItem>,
        settings: PlatformSettings,
        nowMs: Long = System.currentTimeMillis(),
        isOwnerAdmin: Boolean = false
    ): List<FeatureAccessDecision> = FeatureKey.entries.map { fk ->
        evaluate(
            business = business,
            entitlement = entitlements[fk.key],
            settings = settings,
            featureKey = fk.key,
            nowMs = nowMs,
            isOwnerAdmin = isOwnerAdmin
        )
    }
}

object LoyaltyCalculator {
    fun computeInsights(
        customers: List<CustomerItem>,
        sales: List<SaleRecord>
    ): List<CustomerLoyaltyInsight> {
        val completedSales = sales.filter { it.status == SaleStatus.COMPLETED }
        val maxSpend = customers.maxOfOrNull { it.totalSpendPaisa }?.coerceAtLeast(1L) ?: 1L
        val maxVisits = customers.maxOfOrNull { it.visitCount }?.coerceAtLeast(1) ?: 1

        return customers.map { customer ->
            val customerSales = completedSales.filter { it.customerId == customer.id }
            val avgTicket = if (customerSales.isNotEmpty()) {
                customerSales.sumOf { it.totalPaisa } / customerSales.size
            } else if (customer.visitCount > 0) {
                customer.totalSpendPaisa / customer.visitCount
            } else 0L

            val visitScore = ((customer.visitCount.toDouble() / maxVisits.toDouble()) * 40.0).toInt()
            val spendScore = ((customer.totalSpendPaisa.toDouble() / maxSpend.toDouble()) * 40.0).toInt()
            val punctualityScore = (customer.onTimePayments * 5).coerceAtMost(20)
            val totalScore = (visitScore + spendScore + punctualityScore).coerceIn(0, 100)
            val tier = when {
                totalScore >= 80 -> LoyaltyTier.PLATINUM
                totalScore >= 55 -> LoyaltyTier.GOLD
                totalScore >= 30 -> LoyaltyTier.SILVER
                else -> LoyaltyTier.BRONZE
            }
            CustomerLoyaltyInsight(
                customer = customer,
                score = totalScore,
                tier = tier,
                averageTicketPaisa = avgTicket
            )
        }.sortedByDescending { it.score }
    }
}

object FinancialAnalyticsEngine {
    fun buildDashboardSummary(
        products: List<ProductItem>,
        customers: List<CustomerItem>,
        suppliers: List<SupplierItem>,
        sales: List<SaleRecord>,
        purchases: List<PurchaseRecord>,
        expenses: List<ExpenseRecord>,
        nowMs: Long
    ): DashboardSummary {
        val startOfToday = startOfDayMs(nowMs)
        val completedSales = sales.filter { it.status == SaleStatus.COMPLETED }
        val todaySales = completedSales.filter { it.createdAtEpochMs >= startOfToday }
        val todayPurchases = purchases.filter { it.status == PurchaseStatus.COMPLETED && it.createdAtEpochMs >= startOfToday }
        val todayExpenses = expenses.filter { it.createdAtEpochMs >= startOfToday }

        val todayRevenue = todaySales.sumOf { it.totalPaisa }
        val todayCash = todaySales.sumOf { it.cashPaidPaisa }
        val todayDigital = todaySales.sumOf { it.digitalPaidPaisa }
        val todayCredit = todaySales.sumOf { it.creditPaisa }
        val todayCogs = todaySales.sumOf { it.cogsPaisa }
        val todayGrossProfit = todayRevenue - todayCogs
        val todayExpenseTotal = todayExpenses.sumOf { it.amountPaisa }
        val todayNetProfit = todayGrossProfit - todayExpenseTotal

        val dayFormat = SimpleDateFormat("EEE", Locale.US)
        val trend = (6 downTo 0).map { daysAgo ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = startOfToday
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val dayStart = cal.timeInMillis
            val dayEnd = dayStart + 86_400_000L
            val dayRevenue = completedSales
                .filter { it.createdAtEpochMs in dayStart until dayEnd }
                .sumOf { it.totalPaisa }
            dayFormat.format(Date(dayStart)) to dayRevenue
        }

        val topProducts = products
            .sortedByDescending { it.sellingPricePaisa * it.stockBaseUnits }
            .take(5)
            .map { it.name to it.stockBaseUnits }

        return DashboardSummary(
            todaySalesCount = todaySales.size,
            todayRevenuePaisa = todayRevenue,
            todayCashPaisa = todayCash,
            todayDigitalPaisa = todayDigital,
            todayCreditPaisa = todayCredit,
            todayPurchasesPaisa = todayPurchases.sumOf { it.totalPaisa },
            todayGrossProfitPaisa = todayGrossProfit,
            todayNetProfitPaisa = todayNetProfit,
            totalReceivablePaisa = customers.sumOf { it.balancePaisa.coerceAtLeast(0L) },
            totalPayablePaisa = suppliers.sumOf { it.payablePaisa.coerceAtLeast(0L) },
            lowStockCount = products.count { it.stockBaseUnits <= it.lowStockThreshold },
            inventoryCostValuePaisa = products.sumOf { it.stockBaseUnits.coerceAtLeast(0L) * it.costPricePaisa },
            inventoryRetailValuePaisa = products.sumOf { it.stockBaseUnits.coerceAtLeast(0L) * it.sellingPricePaisa },
            dailyTrendPaisa = trend,
            topProducts = topProducts
        )
    }

    fun buildProfitAndLoss(
        sales: List<SaleRecord>,
        purchases: List<PurchaseRecord>,
        expenses: List<ExpenseRecord>,
        fromEpochMs: Long
    ): ProfitAndLossReport {
        val scopedSales = sales.filter { it.createdAtEpochMs >= fromEpochMs }
        val completed = scopedSales.filter { it.status == SaleStatus.COMPLETED }
        val returned = scopedSales.filter { it.status == SaleStatus.RETURNED }
        val grossRevenue = completed.sumOf { it.totalPaisa } + returned.sumOf { it.totalPaisa }
        val returnsTotal = returned.sumOf { it.totalPaisa }
        val netRevenue = completed.sumOf { it.totalPaisa }
        val cogs = completed.sumOf { it.cogsPaisa }
        val grossProfit = netRevenue - cogs
        val expTotal = expenses.filter { it.createdAtEpochMs >= fromEpochMs }.sumOf { it.amountPaisa }
        val netProfit = grossProfit - expTotal
        val purchasesTotal = purchases
            .filter { it.createdAtEpochMs >= fromEpochMs && it.status == PurchaseStatus.COMPLETED }
            .sumOf { it.totalPaisa }

        return ProfitAndLossReport(
            grossRevenuePaisa = grossRevenue,
            returnsPaisa = returnsTotal,
            netRevenuePaisa = netRevenue,
            cogsPaisa = cogs,
            grossProfitPaisa = grossProfit,
            expensesPaisa = expTotal,
            netProfitPaisa = netProfit,
            cashCollectedPaisa = completed.sumOf { it.cashPaidPaisa },
            digitalCollectedPaisa = completed.sumOf { it.digitalPaidPaisa },
            creditIssuedPaisa = completed.sumOf { it.creditPaisa },
            totalPurchasesPaisa = purchasesTotal
        )
    }

    private fun startOfDayMs(nowMs: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}

object MessageRetentionPolicy {
    /**
     * NON-NEGOTIABLE INVARIANT:
     * Unread Owner Messages must NEVER be deleted, hidden, or auto-archived due to time,
     * 9-hour elapsed durations, restarts, sign-outs, or offline periods.
     */
    fun isMessageVisibleInInbox(message: OwnerMessageItem, nowMs: Long): Boolean {
        if (message.readStatus == MessageReadStatus.UNREAD) return true
        if (message.deletedAtEpochMs > 0L) return false
        return message.expiresAtEpochMs <= 0L || message.expiresAtEpochMs > nowMs
    }

    fun canCleanupExpiredMessage(message: OwnerMessageItem, nowMs: Long): Boolean {
        return message.readStatus == MessageReadStatus.READ &&
            message.expiresAtEpochMs > 0L &&
            nowMs >= message.expiresAtEpochMs
    }

    fun countUnread(messages: List<OwnerMessageItem>): Int =
        messages.count { it.readStatus == MessageReadStatus.UNREAD }
}

object AdDestinationValidator {
    private val ALLOWED_INTERNAL_ROUTES = setOf(
        "karobar://discover_wholesalers",
        "karobar://best_wholesalers",
        "karobar://advertise",
        "karobar://sponsor",
        "karobar://contact_owner"
    )

    fun isValidDestinationUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.contains(" ") || trimmed.contains("\n")) return false
        if (trimmed.lowercase(Locale.ROOT) in ALLOWED_INTERNAL_ROUTES) return true
        return try {
            val uri = URI(trimmed)
            uri.scheme?.equals("https", ignoreCase = true) == true &&
                !uri.host.isNullOrBlank() &&
                uri.host.contains(".")
        } catch (_: Exception) {
            false
        }
    }

    fun isValidMediaUrl(rawUrl: String, required: Boolean): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return !required
        if (trimmed.startsWith("content://") || trimmed.startsWith("file://")) return true
        return try {
            val uri = URI(trimmed)
            uri.scheme?.equals("https", ignoreCase = true) == true && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }
}

object AdDeliveryEngine {
    fun evaluateDiagnostic(
        campaign: AdCampaignItem,
        settings: PlatformSettings,
        placement: AdPlacement,
        viewerBusinessType: BusinessType,
        viewerCity: String,
        dailyImpressionCountForCampaign: Int,
        nowMs: Long
    ): AdDeliveryDiagnostic {
        val reasons = mutableListOf<String>()

        if (!settings.adsEnabled) {
            reasons += "GLOBAL_ADS_DISABLED"
        }
        if (campaign.placement != placement) {
            reasons += "PLACEMENT_MISMATCH"
        } else if (!settings.isPlacementEnabled(placement)) {
            reasons += "PLACEMENT_DISABLED"
        }
        if (!settings.isFormatAllowed(campaign.format)) {
            reasons += "FORMAT_DISABLED"
        }
        if (campaign.approvalStatus != "APPROVED") {
            reasons += "NOT_APPROVED"
        }
        if (!campaign.paymentConfirmed || campaign.paymentReceiptId.isBlank()) {
            reasons += "CASH_NOT_CONFIRMED"
        }
        if (campaign.status != AdCampaignStatus.ACTIVE && campaign.status != AdCampaignStatus.SCHEDULED) {
            reasons += "STATUS_NOT_ACTIVE:${campaign.status.name}"
        }
        if (campaign.startAtEpochMs > 0L && nowMs < campaign.startAtEpochMs) {
            reasons += "BEFORE_START_DATE"
        }
        if (campaign.expiresAtEpochMs <= 0L || nowMs > campaign.expiresAtEpochMs) {
            reasons += "EXPIRED_END_DATE"
        }
        if (!isWithinDailyOperatingHours(campaign, settings.defaultTimezoneId, nowMs)) {
            reasons += "OUTSIDE_DAILY_HOURS"
        }
        if (!AdDestinationValidator.isValidDestinationUrl(campaign.destinationUrl)) {
            reasons += "INVALID_DESTINATION_URL"
        }
        val mediaRequired = campaign.format == AdFormat.BANNER || campaign.format == AdFormat.VIDEO
        if (!AdDestinationValidator.isValidMediaUrl(campaign.mediaUrl, required = mediaRequired)) {
            reasons += "MISSING_MEDIA"
        }
        val aud = campaign.audience.uppercase(Locale.ROOT)
        val audMatches = aud == "ALL" ||
            (aud == "RETAILERS" && viewerBusinessType == BusinessType.RETAILER) ||
            (aud == "WHOLESALERS" && viewerBusinessType == BusinessType.WHOLESALER)
        if (!audMatches) {
            reasons += "AUDIENCE_MISMATCH"
        }
        val cityFilter = campaign.targetCity.trim()
        if (cityFilter.isNotEmpty() && !cityFilter.equals("All", ignoreCase = true) &&
            viewerCity.isNotBlank() && !cityFilter.equals(viewerCity.trim(), ignoreCase = true)
        ) {
            reasons += "CITY_MISMATCH"
        }
        if (campaign.maxDailyFrequency > 0 && dailyImpressionCountForCampaign >= campaign.maxDailyFrequency) {
            reasons += "DAILY_FREQUENCY_CAP_REACHED"
        }

        return AdDeliveryDiagnostic(
            campaignId = campaign.campaignId,
            headline = campaign.headline,
            placement = campaign.placement,
            isEligible = reasons.isEmpty(),
            reasons = reasons
        )
    }

    fun isWithinDailyOperatingHours(
        campaign: AdCampaignItem,
        fallbackTimezoneId: String,
        nowMs: Long
    ): Boolean {
        val startMin = campaign.dailyStartMinute.coerceIn(0, 1439)
        val endMin = campaign.dailyEndMinute.coerceIn(0, 1439)
        if (startMin == 0 && endMin == 1439) return true
        val tzId = campaign.timezoneId.ifBlank { fallbackTimezoneId.ifBlank { "Asia/Karachi" } }
        val tz = TimeZone.getTimeZone(tzId)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (startMin <= endMin) {
            minuteOfDay in startMin..endMin
        } else {
            minuteOfDay >= startMin || minuteOfDay <= endMin
        }
    }

    fun selectEligibleAds(
        campaigns: List<AdCampaignItem>,
        settings: PlatformSettings,
        placement: AdPlacement,
        viewerBusinessType: BusinessType,
        viewerCity: String,
        dailyImpressionCounts: Map<String, Int>,
        nowMs: Long
    ): List<AdCampaignItem> {
        return campaigns
            .filter {
                evaluateDiagnostic(
                    campaign = it,
                    settings = settings,
                    placement = placement,
                    viewerBusinessType = viewerBusinessType,
                    viewerCity = viewerCity,
                    dailyImpressionCountForCampaign = dailyImpressionCounts[it.campaignId] ?: 0,
                    nowMs = nowMs
                ).isEligible
            }
            .sortedWith(
                compareByDescending<AdCampaignItem> { it.priority }
                    .thenByDescending { it.createdAtEpochMs }
            )
    }
}

object RegistrationStateMachine {
    fun deriveState(
        isSignedIn: Boolean,
        isAuthenticating: Boolean,
        hasUserProfile: Boolean,
        activeBusiness: BusinessProfile?
    ): RegistrationState = when {
        isAuthenticating -> RegistrationState.GOOGLE_AUTHENTICATING
        !isSignedIn -> RegistrationState.UNAUTHENTICATED
        !hasUserProfile -> RegistrationState.USER_PROFILE_PENDING
        activeBusiness == null -> RegistrationState.BUSINESS_REGISTRATION_PENDING
        activeBusiness.businessType == BusinessType.WHOLESALER &&
            activeBusiness.status == BusinessStatus.PENDING_APPROVAL -> RegistrationState.OWNER_REVIEW_REQUIRED
        activeBusiness.status == BusinessStatus.ACTIVE || activeBusiness.status == BusinessStatus.APPROVED ->
            RegistrationState.DASHBOARD_OPERATIONAL
        else -> RegistrationState.ACTIVE
    }
}

enum class ConflictResolutionOutcome {
    APPLY_REMOTE,
    KEEP_LOCAL_AND_RETRY,
    CONFLICT_NEEDS_REVIEW
}

object SyncConflictResolver {
    /**
     * Financial records (Sale, Purchase, Ledger, Movement, Expense) are append-only/idempotent.
     * Editable entities (Product, Customer, Supplier) resolve deterministically without silent data loss.
     */
    fun resolveEditableEntityConflict(
        localUpdatedAtMs: Long,
        remoteUpdatedAtMs: Long,
        hasPendingLocalMutation: Boolean
    ): ConflictResolutionOutcome = when {
        !hasPendingLocalMutation -> ConflictResolutionOutcome.APPLY_REMOTE
        localUpdatedAtMs >= remoteUpdatedAtMs -> ConflictResolutionOutcome.KEEP_LOCAL_AND_RETRY
        else -> ConflictResolutionOutcome.CONFLICT_NEEDS_REVIEW
    }
}

object AdSessionCooldownGuard {
    const val DEFAULT_COOLDOWN_MS: Long = 60_000L
    private val lastRecordedByCampaign = ConcurrentHashMap<String, Long>()

    fun shouldRecordImpression(
        campaignId: String,
        nowMs: Long = System.currentTimeMillis(),
        cooldownMs: Long = DEFAULT_COOLDOWN_MS
    ): Boolean {
        val key = campaignId.trim()
        if (key.isEmpty()) return false
        val prev = lastRecordedByCampaign[key]
        if (prev != null && (nowMs - prev) < cooldownMs) {
            return false
        }
        lastRecordedByCampaign[key] = nowMs
        return true
    }

    fun clear() {
        lastRecordedByCampaign.clear()
    }
}
