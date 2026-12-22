package com.example

import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.AnnouncementStatus
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.CartLine
import com.example.domain.model.CustomerItem
import com.example.domain.model.ExpenseRecord
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.LoyaltyTier
import com.example.domain.model.PaymentMethod
import com.example.domain.model.ProductItem
import com.example.domain.model.PurchaseDraft
import com.example.domain.model.PurchaseLine
import com.example.domain.model.PurchaseRecord
import com.example.domain.model.PurchaseStatus
import com.example.domain.model.SaleDraft
import com.example.domain.model.SaleRecord
import com.example.domain.model.SaleStatus
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupplierItem
import com.example.domain.model.SyncStatus
import com.example.domain.model.TimeGreetingPeriod
import com.example.domain.model.WholesalerListing
import com.example.domain.rules.AnnouncementPolicy
import com.example.domain.rules.FinancialAnalyticsEngine
import com.example.domain.rules.LoyaltyCalculator
import com.example.domain.rules.PosTransactionValidator
import com.example.domain.rules.PurchaseTransactionValidator
import com.example.domain.rules.RoleAndEntitlementPolicy
import com.example.domain.rules.ValidationResult
import com.example.domain.rules.WholesalerRankingPolicy
import com.example.domain.util.MoneyUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainAndFinancialUnitTest {

    private val sampleProduct = ProductItem(
        id = "p1",
        userId = "u1",
        businessId = "b1",
        name = "Basmati Rice",
        category = "Grocery",
        sku = "RICE-50",
        baseUnit = "KG",
        packUnit = "Bori",
        packToBaseMultiplier = 50,
        costPricePaisa = 25000L, // Rs. 250/kg
        sellingPricePaisa = 30000L, // Rs. 300/kg
        stockBaseUnits = 100L,
        lowStockThreshold = 20L
    )

    @Test
    fun `money utils convert rupees to paisa and format PKR accurately`() {
        assertEquals(125050L, MoneyUtils.rupeesToPaisa("1,250.50"))
        assertEquals("Rs. 1,250.50", MoneyUtils.formatPkr(125050L))
        assertEquals("Rs. 5,000", MoneyUtils.formatPkr(500000L))
        assertEquals("-Rs. 250", MoneyUtils.formatPkr(-25000L))
        assertNull(MoneyUtils.rupeesToPaisa("-10"))
        assertEquals(1700L, MoneyUtils.calculateTaxPaisa(10000L, 1700)) // 17% on Rs. 100 = Rs. 17
        assertEquals("2 Bori + 5 KG (105 KG)", MoneyUtils.formatStockDisplay(105L, "KG", "Bori", 50))
    }

    @Test
    fun `pos validator computes pack multiplier totals and blocks credit without customer`() {
        val packLine = CartLine(
            product = sampleProduct,
            quantity = 1L,
            usePackUnit = true, // 50 KG
            unitPricePaisa = 30000L
        )
        val noCustCredit = SaleDraft(
            clientRequestId = "req-1",
            businessId = "b1",
            customerId = null,
            customerName = "Walk-in",
            lines = listOf(packLine),
            invoiceDiscountPaisa = 0L,
            taxRateBps = 0,
            paymentMethod = PaymentMethod.KARZ,
            cashPaidPaisa = 0L,
            digitalPaidPaisa = 0L,
            creditPaisa = 1_500_000L,
            allowNegativeStock = false
        )
        val invalidRes = PosTransactionValidator.validate(noCustCredit)
        assertTrue(invalidRes is ValidationResult.Invalid)

        val validCredit = noCustCredit.copy(customerId = "cust-1", customerName = "Bilal")
        assertTrue(PosTransactionValidator.validate(validCredit) is ValidationResult.Valid)
        val totals = PosTransactionValidator.computeTotals(validCredit)
        assertEquals(1_500_000L, totals.totalPaisa) // Rs. 15,000
        assertEquals(1_250_000L, totals.cogsPaisa) // Rs. 12,500
    }

    @Test
    fun `pos validator blocks insufficient stock unless allowNegativeStock enabled`() {
        val overStockLine = CartLine(
            product = sampleProduct,
            quantity = 3L,
            usePackUnit = true, // 150 KG > 100 KG available
            unitPricePaisa = 30000L
        )
        val draft = SaleDraft(
            clientRequestId = "req-2",
            businessId = "b1",
            customerId = null,
            customerName = "Walk-in",
            lines = listOf(overStockLine),
            invoiceDiscountPaisa = 0L,
            taxRateBps = 0,
            paymentMethod = PaymentMethod.CASH,
            cashPaidPaisa = 4_500_000L,
            digitalPaidPaisa = 0L,
            creditPaisa = 0L,
            allowNegativeStock = false
        )
        assertTrue(PosTransactionValidator.validate(draft) is ValidationResult.Invalid)
        assertTrue(PosTransactionValidator.validate(draft.copy(allowNegativeStock = true)) is ValidationResult.Valid)
    }

    @Test
    fun `purchase validator checks supplier, lines, and payment balance`() {
        val line = PurchaseLine(sampleProduct, 2L, usePackUnit = true, baseUnitCostPaisa = 24000L) // 100 KG * 240 = Rs. 24,000
        val valid = PurchaseDraft("pur-1", "b1", "sup-1", "Mandi Co", listOf(line), 1_000_000L, 1_400_000L)
        assertEquals(2_400_000L, PurchaseTransactionValidator.computeTotalPaisa(valid))
        assertTrue(PurchaseTransactionValidator.validate(valid) is ValidationResult.Valid)
        assertTrue(PurchaseTransactionValidator.validate(valid.copy(paidPaisa = 500_000L)) is ValidationResult.Invalid)
    }

    @Test
    fun `wholesaler ranking orders active sponsored first, then organic rating, excluding pending`() {
        val now = 1_000_000_000L
        val pending = WholesalerListing("w0", "u0", "Pending Co", "Lahore", "Food", BusinessStatus.PENDING_APPROVAL, "", "", 5.0, 99, now + 99999)
        val organicHigh = WholesalerListing("w1", "u1", "Organic Best", "Lahore", "Food", BusinessStatus.APPROVED, "", "", 4.9, 50, 0L)
        val sponsored = WholesalerListing("w2", "u2", "Sponsored Mart", "Karachi", "Food", BusinessStatus.APPROVED, "", "", 4.1, 10, now + 86400000L)
        val expiredSpons = WholesalerListing("w3", "u3", "Expired Spons", "Multan", "Food", BusinessStatus.APPROVED, "", "", 4.3, 12, now - 1000L)

        val ranked = WholesalerRankingPolicy.rankBestWholesalers(listOf(pending, organicHigh, sponsored, expiredSpons), now)
        assertEquals(listOf("w2", "w1", "w3"), ranked.map { it.businessId })
    }

    @Test
    fun `announcement policy enforces 3-day max duration and falls back to local time greeting`() {
        val now = 1_700_000_000_000L
        val tooLong = AnnouncementBanner("a1", "Too Long", "msg", AnnouncementAudience.ALL, AnnouncementStatus.ACTIVE, now - 1000, now + AnnouncementPolicy.THREE_DAYS_MS + 100000, "admin")
        val validRetail = AnnouncementBanner("a2", "Eid Sale", "msg", AnnouncementAudience.RETAILERS, AnnouncementStatus.ACTIVE, now - 1000, now + 86_400_000L, "admin")
        val selectedForRetail = AnnouncementPolicy.selectActiveBanner(listOf(tooLong, validRetail), BusinessType.RETAILER, now)
        val selectedForWholesaler = AnnouncementPolicy.selectActiveBanner(listOf(tooLong, validRetail), BusinessType.WHOLESALER, now)

        assertEquals("a2", selectedForRetail?.id)
        assertNull(selectedForWholesaler)
        assertEquals(TimeGreetingPeriod.MORNING, AnnouncementPolicy.greetingForLocalTime(9))
        assertEquals(TimeGreetingPeriod.AFTERNOON, AnnouncementPolicy.greetingForLocalTime(14))
        assertEquals(TimeGreetingPeriod.EVENING, AnnouncementPolicy.greetingForLocalTime(21))
    }

    @Test
    fun `role policy blocks retailer promote CTA and gates customer insights strictly`() {
        assertFalse(RoleAndEntitlementPolicy.canShowPromoteMyBusinessOnHome(BusinessType.RETAILER))
        assertTrue(RoleAndEntitlementPolicy.canShowPromoteMyBusinessOnHome(BusinessType.WHOLESALER))

        val biz = BusinessProfile("b1", "u1", "Shop", BusinessType.RETAILER, BusinessStatus.ACTIVE, "Lahore", "", "Grocery", 0, false, SubscriptionStatus.NONE, 0L)
        assertTrue(RoleAndEntitlementPolicy.isWholesalerDashboardActive(biz.copy(businessType = BusinessType.WHOLESALER)))
        assertFalse(RoleAndEntitlementPolicy.hasCustomerInsightsAccess(null, isOwnerAdmin = false))
        assertTrue(RoleAndEntitlementPolicy.hasCustomerInsightsAccess(FeatureEntitlementItem("b1", "u1", "customer_insights", true, "admin", "ok"), isOwnerAdmin = false))
        assertTrue(RoleAndEntitlementPolicy.hasCustomerInsightsAccess(null, isOwnerAdmin = true))
    }

    @Test
    fun `loyalty calculator and financial analytics compute exact profit and P&L`() {
        val now = System.currentTimeMillis()
        val c1 = CustomerItem("c1", "u1", "b1", "Tariq", "0300", 50000L, 1_000_000L, 10, 4)
        val c2 = CustomerItem("c2", "u1", "b1", "Aslam", "0301", 0L, 100_000L, 1, 0)
        val saleCompleted = SaleRecord("s1", "b1", "r1", "c1", "Tariq", 500_000L, 0L, 0L, 500_000L, 350_000L, 300_000L, 200_000L, 0L, PaymentMethod.SPLIT, SaleStatus.COMPLETED, "Rice", now, SyncStatus.SYNCED)
        val saleReturned = SaleRecord("s2", "b1", "r2", "c2", "Aslam", 100_000L, 0L, 0L, 100_000L, 70_000L, 100_000L, 0L, 0L, PaymentMethod.CASH, SaleStatus.RETURNED, "Sugar", now, SyncStatus.SYNCED)
        val exp = ExpenseRecord("e1", "b1", "Rent", 50_000L, "Shop rent", now, SyncStatus.SYNCED)
        val pur = PurchaseRecord("pu1", "b1", "pr1", "sup1", "Supplier", 400_000L, 200_000L, 200_000L, PurchaseStatus.COMPLETED, "Rice", now, SyncStatus.SYNCED)
        val sup = SupplierItem("sup1", "u1", "b1", "Supplier", "0321", 200_000L)

        val insights = LoyaltyCalculator.computeInsights(listOf(c1, c2), listOf(saleCompleted))
        assertEquals(LoyaltyTier.PLATINUM, insights.first().tier)

        val dash = FinancialAnalyticsEngine.buildDashboardSummary(listOf(sampleProduct), listOf(c1, c2), listOf(sup), listOf(saleCompleted, saleReturned), listOf(pur), listOf(exp), now)
        assertEquals(1, dash.todaySalesCount)
        assertEquals(500_000L, dash.todayRevenuePaisa)
        assertEquals(150_000L, dash.todayGrossProfitPaisa)
        assertEquals(100_000L, dash.todayNetProfitPaisa)
        assertEquals(50_000L, dash.totalReceivablePaisa)
        assertEquals(200_000L, dash.totalPayablePaisa)

        val pnl = FinancialAnalyticsEngine.buildProfitAndLoss(listOf(saleCompleted, saleReturned), listOf(pur), listOf(exp), 0L)
        assertEquals(600_000L, pnl.grossRevenuePaisa)
        assertEquals(100_000L, pnl.returnsPaisa)
        assertEquals(500_000L, pnl.netRevenuePaisa)
        assertEquals(100_000L, pnl.netProfitPaisa)
    }
}
