package com.example.ui.purchases

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.ProductItem
import com.example.domain.model.PurchaseLine
import com.example.domain.model.PurchaseStatus
import com.example.domain.model.SupplierItem
import com.example.domain.util.MoneyUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.MoneyTextStyle
import com.example.ui.viewmodel.OperationsUiState
import com.example.ui.viewmodel.OperationsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchasesReportsScreen(
    opsState: OperationsUiState,
    viewModel: OperationsViewModel
) {
    val extended = LocalKarobarColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var daysRange by remember { mutableIntStateOf(30) }
    var showNewPurchase by remember { mutableStateOf(false) }
    var showNewExpense by remember { mutableStateOf(false) }

    val pnl = remember(opsState.sales, opsState.purchases, opsState.expenses, daysRange) {
        viewModel.buildProfitAndLoss(daysRange)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("purchases_reports_screen")
    ) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("P&L Report") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Purchases (${opsState.purchases.size})") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Expenses (${opsState.expenses.size})") })
        }

        when (selectedTab) {
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7 to "7 Days", 30 to "30 Days", 0 to "All Time").forEach { (days, label) ->
                            FilterChip(selected = daysRange == days, onClick = { daysRange = days }, label = { Text(label) })
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Profit & Loss Statement (Observed)", style = MaterialTheme.typography.titleLarge)
                            ReportLine("Gross Sales", MoneyUtils.formatPkr(pnl.grossRevenuePaisa))
                            ReportLine("Sales Returns", "-${MoneyUtils.formatPkr(pnl.returnsPaisa)}")
                            ReportLine("Net Revenue", MoneyUtils.formatPkr(pnl.netRevenuePaisa), bold = true)
                            ReportLine("Cost of Goods Sold (COGS)", "-${MoneyUtils.formatPkr(pnl.cogsPaisa)}")
                            HorizontalDivider()
                            ReportLine("Gross Profit", MoneyUtils.formatPkr(pnl.grossProfitPaisa), bold = true)
                            ReportLine("Operating Expenses", "-${MoneyUtils.formatPkr(pnl.expensesPaisa)}")
                            HorizontalDivider()
                            ReportLine(
                                "Net Profit",
                                MoneyUtils.formatPkr(pnl.netProfitPaisa),
                                bold = true,
                                highlight = true
                            )
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Collections & Purchases", style = MaterialTheme.typography.titleMedium)
                            ReportLine("Cash Collected", MoneyUtils.formatPkr(pnl.cashCollectedPaisa))
                            ReportLine("Digital Collected", MoneyUtils.formatPkr(pnl.digitalCollectedPaisa))
                            ReportLine("Credit / Udhaar Issued", MoneyUtils.formatPkr(pnl.creditIssuedPaisa))
                            ReportLine("Stock Purchases", MoneyUtils.formatPkr(pnl.totalPurchasesPaisa))
                        }
                    }
                }
            }

            1 -> {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { showNewPurchase = true },
                        modifier = Modifier.fillMaxWidth().testTag("new_purchase_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Record Supplier Purchase")
                    }
                    if (opsState.purchases.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Filled.ShoppingBag,
                            title = "No Purchases Recorded",
                            description = "Record stock purchases from suppliers to auto-increment inventory and supplier payables."
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(opsState.purchases, key = { it.id }) { pur ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pur.supplierName, style = MaterialTheme.typography.titleSmall)
                                            Text(pur.itemsSummary, style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                "Paid ${MoneyUtils.formatPkr(pur.paidPaisa)} • Credit ${MoneyUtils.formatPkr(pur.creditPayablePaisa)} • ${pur.status.name}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (pur.status == PurchaseStatus.RETURNED) MaterialTheme.colorScheme.error else extended.success
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(MoneyUtils.formatPkr(pur.totalPaisa), style = MoneyTextStyle)
                                            if (pur.status == PurchaseStatus.COMPLETED) {
                                                TextButton(onClick = { viewModel.returnPurchase(pur.id) }) {
                                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Return", modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Return")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { showNewExpense = true },
                        modifier = Modifier.fillMaxWidth().testTag("new_expense_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Record Operating Expense")
                    }
                    if (opsState.expenses.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Filled.Payments,
                            title = "No Operating Expenses",
                            description = "Track rent, electricity, transport, and wages for accurate Net Profit."
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(opsState.expenses, key = { it.id }) { exp ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(exp.category, style = MaterialTheme.typography.titleSmall)
                                            Text(exp.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(MoneyUtils.formatPkr(exp.amountPaisa), style = MoneyTextStyle, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewPurchase) {
        NewPurchaseDialog(
            suppliers = opsState.suppliers,
            products = opsState.products,
            onCommit = { sup, lines, paid, credit ->
                viewModel.commitPurchase(sup, lines, paid, credit) { showNewPurchase = false }
            },
            onDismiss = { showNewPurchase = false }
        )
    }

    if (showNewExpense) {
        var category by remember { mutableStateOf("Rent & Utilities") }
        var amountStr by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewExpense = false },
            title = { Text("Record Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("Amount (PKR) *") }, singleLine = true)
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyUtils.rupeesToPaisa(amountStr) ?: 0L
                    if (amt > 0L) viewModel.recordExpense(category, amt, note) { showNewExpense = false }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNewExpense = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun NewPurchaseDialog(
    suppliers: List<SupplierItem>,
    products: List<ProductItem>,
    onCommit: (SupplierItem, List<PurchaseLine>, Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSupplier by remember { mutableStateOf(suppliers.firstOrNull()) }
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var qtyStr by remember { mutableStateOf("10") }
    var unitCostStr by remember { mutableStateOf(selectedProduct?.let { (it.costPricePaisa / 100L).toString() } ?: "100") }
    var paidStr by remember { mutableStateOf("") }

    val qty = qtyStr.toLongOrNull() ?: 0L
    val unitCostPaisa = MoneyUtils.rupeesToPaisa(unitCostStr) ?: 0L
    val totalPaisa = qty * unitCostPaisa
    val paidPaisa = (MoneyUtils.rupeesToPaisa(paidStr) ?: totalPaisa).coerceIn(0L, totalPaisa)
    val creditPaisa = (totalPaisa - paidPaisa).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Stock Purchase") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (suppliers.isEmpty() || products.isEmpty()) {
                    Text("Please add at least one Supplier in Khata and one Product in Inventory first.")
                } else {
                    Text("Supplier: ${selectedSupplier?.name ?: ""}", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suppliers.take(3).forEach { s ->
                            FilterChip(selected = selectedSupplier?.id == s.id, onClick = { selectedSupplier = s }, label = { Text(s.name) })
                        }
                    }
                    Text("Product: ${selectedProduct?.name ?: ""}", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        products.take(3).forEach { p ->
                            FilterChip(
                                selected = selectedProduct?.id == p.id,
                                onClick = {
                                    selectedProduct = p
                                    unitCostStr = (p.costPricePaisa / 100L).toString()
                                },
                                label = { Text(p.name) }
                            )
                        }
                    }
                    OutlinedTextField(value = qtyStr, onValueChange = { qtyStr = it }, label = { Text("Quantity (${selectedProduct?.baseUnit ?: "Units"})") }, singleLine = true)
                    OutlinedTextField(value = unitCostStr, onValueChange = { unitCostStr = it }, label = { Text("Cost per Base Unit (PKR)") }, singleLine = true)
                    Text("Purchase Total: ${MoneyUtils.formatPkr(totalPaisa)}", style = MoneyTextStyle)
                    OutlinedTextField(value = paidStr, onValueChange = { paidStr = it }, label = { Text("Cash Paid Now (blank = full paid)") }, singleLine = true)
                    Text("Credit Payable Added: ${MoneyUtils.formatPkr(creditPaisa)}", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedSupplier != null && selectedProduct != null && qty > 0L,
                onClick = {
                    val sup = selectedSupplier ?: return@Button
                    val prod = selectedProduct ?: return@Button
                    onCommit(sup, listOf(PurchaseLine(prod, qty, false, unitCostPaisa)), paidPaisa, creditPaisa)
                }
            ) { Text("Record Purchase") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ReportLine(label: String, value: String, bold: Boolean = false, highlight: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(
            value,
            style = MoneyTextStyle,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}
