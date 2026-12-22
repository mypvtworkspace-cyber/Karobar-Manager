package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.CartLine
import com.example.domain.model.CustomerItem
import com.example.domain.model.CustomerLoyaltyInsight
import com.example.domain.model.ExpenseRecord
import com.example.domain.model.InventoryMovementRecord
import com.example.domain.model.LedgerEntryRecord
import com.example.domain.model.MovementReason
import com.example.domain.model.PaymentMethod
import com.example.domain.model.ProductItem
import com.example.domain.model.ProfitAndLossReport
import com.example.domain.model.PurchaseDraft
import com.example.domain.model.PurchaseLine
import com.example.domain.model.PurchaseRecord
import com.example.domain.model.SaleDraft
import com.example.domain.model.SaleRecord
import com.example.domain.model.SupplierItem
import com.example.domain.repository.OperationsRepository
import com.example.domain.rules.FinancialAnalyticsEngine
import com.example.domain.rules.LoyaltyCalculator
import com.example.domain.rules.PosTransactionValidator
import com.example.domain.rules.SaleComputation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class PosCartState(
    val lines: List<CartLine> = emptyList(),
    val selectedCustomer: CustomerItem? = null,
    val invoiceDiscountPaisa: Long = 0L,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val splitCashPaisa: Long = 0L,
    val splitDigitalPaisa: Long = 0L,
    val splitCreditPaisa: Long = 0L,
    val clientRequestId: String = UUID.randomUUID().toString()
)

data class OperationsUiState(
    val products: List<ProductItem> = emptyList(),
    val customers: List<CustomerItem> = emptyList(),
    val suppliers: List<SupplierItem> = emptyList(),
    val sales: List<SaleRecord> = emptyList(),
    val purchases: List<PurchaseRecord> = emptyList(),
    val ledgerEntries: List<LedgerEntryRecord> = emptyList(),
    val movements: List<InventoryMovementRecord> = emptyList(),
    val expenses: List<ExpenseRecord> = emptyList(),
    val loyaltyInsights: List<CustomerLoyaltyInsight> = emptyList()
)

class OperationsViewModel(
    private val userId: String,
    private val businessId: String,
    private val operationsRepository: OperationsRepository
) : ViewModel() {

    private val _cart = MutableStateFlow(PosCartState())
    val cart: StateFlow<PosCartState> = _cart.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastCompletedSale = MutableStateFlow<SaleRecord?>(null)
    val lastCompletedSale: StateFlow<SaleRecord?> = _lastCompletedSale.asStateFlow()

    val uiState: StateFlow<OperationsUiState> = combine(
        operationsRepository.observeProducts(businessId),
        operationsRepository.observeCustomers(businessId),
        operationsRepository.observeSuppliers(businessId),
        operationsRepository.observeSales(businessId),
        operationsRepository.observePurchases(businessId),
        operationsRepository.observeLedgerEntries(businessId),
        operationsRepository.observeInventoryMovements(businessId),
        operationsRepository.observeExpenses(businessId)
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val products = arr[0] as List<ProductItem>
        @Suppress("UNCHECKED_CAST")
        val customers = arr[1] as List<CustomerItem>
        @Suppress("UNCHECKED_CAST")
        val suppliers = arr[2] as List<SupplierItem>
        @Suppress("UNCHECKED_CAST")
        val sales = arr[3] as List<SaleRecord>
        @Suppress("UNCHECKED_CAST")
        val purchases = arr[4] as List<PurchaseRecord>
        @Suppress("UNCHECKED_CAST")
        val ledgers = arr[5] as List<LedgerEntryRecord>
        @Suppress("UNCHECKED_CAST")
        val movements = arr[6] as List<InventoryMovementRecord>
        @Suppress("UNCHECKED_CAST")
        val expenses = arr[7] as List<ExpenseRecord>

        OperationsUiState(
            products = products,
            customers = customers,
            suppliers = suppliers,
            sales = sales,
            purchases = purchases,
            ledgerEntries = ledgers,
            movements = movements,
            expenses = expenses,
            loyaltyInsights = LoyaltyCalculator.computeInsights(customers, sales)
        )
    }.flowOn(Dispatchers.Default).catch { err ->
        if (err is CancellationException) throw err
        _message.value = err.message ?: "Failed to load business operations"
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = OperationsUiState()
    )

    fun buildProfitAndLoss(daysBack: Int): ProfitAndLossReport {
        val state = uiState.value
        val fromMs = if (daysBack <= 0) 0L else System.currentTimeMillis() - daysBack * 86_400_000L
        return FinancialAnalyticsEngine.buildProfitAndLoss(
            sales = state.sales,
            purchases = state.purchases,
            expenses = state.expenses,
            fromEpochMs = fromMs
        )
    }

    fun addProductToCart(product: ProductItem, usePackUnit: Boolean = false) {
        val cur = _cart.value
        val existingIdx = cur.lines.indexOfFirst { it.product.id == product.id && it.usePackUnit == usePackUnit }
        val updated = if (existingIdx >= 0) {
            cur.lines.toMutableList().apply {
                val line = this[existingIdx]
                this[existingIdx] = line.copy(quantity = line.quantity + 1L)
            }
        } else {
            cur.lines + CartLine(
                product = product,
                quantity = 1L,
                usePackUnit = usePackUnit,
                unitPricePaisa = product.sellingPricePaisa
            )
        }
        _cart.value = cur.copy(lines = updated)
    }

    fun updateCartLineQuantity(productId: String, usePackUnit: Boolean, newQty: Long) {
        val cur = _cart.value
        val updated = if (newQty <= 0L) {
            cur.lines.filterNot { it.product.id == productId && it.usePackUnit == usePackUnit }
        } else {
            cur.lines.map {
                if (it.product.id == productId && it.usePackUnit == usePackUnit) it.copy(quantity = newQty) else it
            }
        }
        _cart.value = cur.copy(lines = updated)
    }

    fun toggleCartLinePackUnit(productId: String, currentUsePack: Boolean) {
        val cur = _cart.value
        val target = cur.lines.firstOrNull { it.product.id == productId && it.usePackUnit == currentUsePack } ?: return
        if (target.product.packUnit.isBlank() || target.product.packToBaseMultiplier <= 1) return
        val toggled = cur.lines.map {
            if (it.product.id == productId && it.usePackUnit == currentUsePack) {
                it.copy(usePackUnit = !currentUsePack)
            } else it
        }
        _cart.value = cur.copy(lines = toggled)
    }

    fun selectCartCustomer(customer: CustomerItem?) {
        _cart.value = _cart.value.copy(selectedCustomer = customer)
    }

    fun setInvoiceDiscountPaisa(discountPaisa: Long) {
        _cart.value = _cart.value.copy(invoiceDiscountPaisa = discountPaisa.coerceAtLeast(0L))
    }

    fun setPaymentMethod(method: PaymentMethod) {
        _cart.value = _cart.value.copy(paymentMethod = method)
    }

    fun setSplitAmounts(cashPaisa: Long, digitalPaisa: Long, creditPaisa: Long) {
        _cart.value = _cart.value.copy(
            splitCashPaisa = cashPaisa.coerceAtLeast(0L),
            splitDigitalPaisa = digitalPaisa.coerceAtLeast(0L),
            splitCreditPaisa = creditPaisa.coerceAtLeast(0L)
        )
    }

    fun clearCart() {
        _cart.value = PosCartState()
    }

    fun previewTotals(taxRateBps: Int, allowNegativeStock: Boolean): SaleComputation {
        val draft = buildSaleDraft(taxRateBps, allowNegativeStock)
        return PosTransactionValidator.computeTotals(draft)
    }

    private fun buildSaleDraft(taxRateBps: Int, allowNegativeStock: Boolean): SaleDraft {
        val c = _cart.value
        val baseDraft = SaleDraft(
            clientRequestId = c.clientRequestId,
            businessId = businessId,
            customerId = c.selectedCustomer?.id,
            customerName = c.selectedCustomer?.name ?: "Walk-in Customer",
            lines = c.lines,
            invoiceDiscountPaisa = c.invoiceDiscountPaisa,
            taxRateBps = taxRateBps,
            paymentMethod = c.paymentMethod,
            cashPaidPaisa = 0L,
            digitalPaidPaisa = 0L,
            creditPaisa = 0L,
            allowNegativeStock = allowNegativeStock
        )
        val total = PosTransactionValidator.computeTotals(baseDraft).totalPaisa
        return when (c.paymentMethod) {
            PaymentMethod.CASH -> baseDraft.copy(cashPaidPaisa = total)
            PaymentMethod.DIGITAL -> baseDraft.copy(digitalPaidPaisa = total)
            PaymentMethod.KARZ -> baseDraft.copy(creditPaisa = total)
            PaymentMethod.SPLIT -> baseDraft.copy(
                cashPaidPaisa = c.splitCashPaisa,
                digitalPaidPaisa = c.splitDigitalPaisa,
                creditPaisa = c.splitCreditPaisa
            )
        }
    }

    fun checkoutSale(taxRateBps: Int, allowNegativeStock: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            _message.value = null
            val draft = buildSaleDraft(taxRateBps, allowNegativeStock)
            val res = operationsRepository.commitSale(userId, draft)
            res.onSuccess { sale ->
                _lastCompletedSale.value = sale
                _cart.value = PosCartState()
                _message.value = "Sale recorded successfully."
            }.onFailure { err ->
                _message.value = err.message ?: "Could not complete sale."
            }
            _isBusy.value = false
        }
    }

    fun dismissReceipt() {
        _lastCompletedSale.value = null
    }

    fun returnSale(saleId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.returnSale(userId, businessId, saleId)
            res.onSuccess { _message.value = "Sale returned & stock/khata reversed." }
                .onFailure { _message.value = it.message ?: "Failed to return sale." }
            _isBusy.value = false
        }
    }

    fun saveProduct(product: ProductItem, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.saveProduct(userId, product.copy(userId = userId, businessId = businessId))
            res.onSuccess {
                _message.value = "Product saved."
                onSaved()
            }.onFailure { _message.value = it.message ?: "Failed to save product." }
            _isBusy.value = false
        }
    }

    fun adjustStock(productId: String, deltaBaseUnits: Long, reason: MovementReason, note: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.adjustStock(userId, businessId, productId, deltaBaseUnits, reason, note)
            res.onSuccess { _message.value = "Stock updated." }
                .onFailure { _message.value = it.message ?: "Stock adjustment failed." }
            _isBusy.value = false
        }
    }

    fun saveCustomer(name: String, phone: String, openingBalancePaisa: Long = 0L, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.saveCustomer(
                userId,
                CustomerItem(
                    id = "",
                    userId = userId,
                    businessId = businessId,
                    name = name,
                    phone = phone,
                    balancePaisa = openingBalancePaisa,
                    totalSpendPaisa = 0L,
                    visitCount = 0,
                    onTimePayments = 0
                )
            )
            res.onSuccess {
                _message.value = "Customer saved."
                onSaved()
            }.onFailure { _message.value = it.message ?: "Failed to save customer." }
            _isBusy.value = false
        }
    }

    fun recordCustomerPayment(customerId: String, amountPaisa: Long, note: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.recordCustomerPayment(userId, businessId, customerId, amountPaisa, note)
            res.onSuccess { _message.value = "Customer payment recorded." }
                .onFailure { _message.value = it.message ?: "Payment failed." }
            _isBusy.value = false
        }
    }

    fun saveSupplier(name: String, phone: String, openingPayablePaisa: Long = 0L, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.saveSupplier(
                userId,
                SupplierItem(
                    id = "",
                    userId = userId,
                    businessId = businessId,
                    name = name,
                    phone = phone,
                    payablePaisa = openingPayablePaisa
                )
            )
            res.onSuccess {
                _message.value = "Supplier saved."
                onSaved()
            }.onFailure { _message.value = it.message ?: "Failed to save supplier." }
            _isBusy.value = false
        }
    }

    fun recordSupplierPayment(supplierId: String, amountPaisa: Long, note: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.recordSupplierPayment(userId, businessId, supplierId, amountPaisa, note)
            res.onSuccess { _message.value = "Supplier payment recorded." }
                .onFailure { _message.value = it.message ?: "Payment failed." }
            _isBusy.value = false
        }
    }

    fun commitPurchase(
        supplier: SupplierItem,
        lines: List<PurchaseLine>,
        paidPaisa: Long,
        creditPayablePaisa: Long,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val draft = PurchaseDraft(
                clientRequestId = UUID.randomUUID().toString(),
                businessId = businessId,
                supplierId = supplier.id,
                supplierName = supplier.name,
                lines = lines,
                paidPaisa = paidPaisa,
                creditPayablePaisa = creditPayablePaisa
            )
            val res = operationsRepository.commitPurchase(userId, draft)
            res.onSuccess {
                _message.value = "Purchase recorded & inventory updated."
                onDone()
            }.onFailure { _message.value = it.message ?: "Purchase failed." }
            _isBusy.value = false
        }
    }

    fun returnPurchase(purchaseId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.returnPurchase(userId, businessId, purchaseId)
            res.onSuccess { _message.value = "Purchase returned." }
                .onFailure { _message.value = it.message ?: "Failed to return purchase." }
            _isBusy.value = false
        }
    }

    fun recordExpense(category: String, amountPaisa: Long, note: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.recordExpense(userId, businessId, category, amountPaisa, note)
            res.onSuccess {
                _message.value = "Expense recorded."
                onDone()
            }.onFailure { _message.value = it.message ?: "Failed to record expense." }
            _isBusy.value = false
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            operationsRepository.deleteProduct(userId, businessId, productId)
                .onSuccess { _message.value = "Product archived & queued for sync." }
                .onFailure { _message.value = it.message ?: "Failed to remove product." }
            _isBusy.value = false
        }
    }

    fun deleteCustomer(customerId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            operationsRepository.deleteCustomer(userId, businessId, customerId)
                .onSuccess { _message.value = "Customer archived & queued for sync." }
                .onFailure { _message.value = it.message ?: "Failed to remove customer." }
            _isBusy.value = false
        }
    }

    fun deleteSupplier(supplierId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            operationsRepository.deleteSupplier(userId, businessId, supplierId)
                .onSuccess { _message.value = "Supplier archived & queued for sync." }
                .onFailure { _message.value = it.message ?: "Failed to remove supplier." }
            _isBusy.value = false
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
