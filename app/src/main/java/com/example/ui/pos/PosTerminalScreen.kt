package com.example.ui.pos

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.BusinessProfile
import com.example.domain.model.CustomerItem
import com.example.domain.model.PaymentMethod
import com.example.domain.model.ProductItem
import com.example.domain.model.SaleRecord
import com.example.domain.model.SaleStatus
import com.example.domain.util.MoneyUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.theme.MoneyTextStyle
import com.example.ui.viewmodel.OperationsUiState
import com.example.ui.viewmodel.OperationsViewModel
import com.example.ui.viewmodel.PosCartState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosTerminalScreen(
    business: BusinessProfile,
    opsState: OperationsUiState,
    cart: PosCartState,
    lastCompletedSale: SaleRecord?,
    isBusy: Boolean,
    viewModel: OperationsViewModel,
    onNavigateToProducts: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var phoneTab by remember { mutableIntStateOf(0) }
    var showCustomerPicker by remember { mutableStateOf(false) }

    val filteredProducts = remember(opsState.products, searchQuery) {
        val q = searchQuery.trim().lowercase()
        opsState.products.filter {
            q.isEmpty() || it.name.lowercase().contains(q) || it.category.lowercase().contains(q) || it.sku.lowercase().contains(q)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pos_terminal_screen")
    ) {
        val isWideTablet = maxWidth >= 720.dp

        if (isWideTablet) {
            Row(modifier = Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1.35f).fillMaxHeight()) {
                    PosCatalogPane(
                        products = filteredProducts,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        onAddProduct = { p, pack -> viewModel.addProductToCart(p, pack) },
                        onNavigateToProducts = onNavigateToProducts
                    )
                }
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    PosCartCheckoutPane(
                        business = business,
                        cart = cart,
                        isBusy = isBusy,
                        viewModel = viewModel,
                        onPickCustomer = { showCustomerPicker = true }
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                val tabs = listOf("Catalog", "Cart (${cart.lines.sumOf { it.quantity }})", "Receipts")
                SecondaryTabRow(selectedTabIndex = phoneTab) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = phoneTab == idx,
                            onClick = { phoneTab = idx },
                            text = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("pos_tab_$idx")
                        )
                    }
                }
                when (phoneTab) {
                    0 -> PosCatalogPane(
                        products = filteredProducts,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        onAddProduct = { p, pack -> viewModel.addProductToCart(p, pack) },
                        onNavigateToProducts = onNavigateToProducts,
                        modifier = Modifier.padding(12.dp)
                    )
                    1 -> PosCartCheckoutPane(
                        business = business,
                        cart = cart,
                        isBusy = isBusy,
                        viewModel = viewModel,
                        onPickCustomer = { showCustomerPicker = true },
                        modifier = Modifier.padding(12.dp)
                    )
                    else -> PosSalesHistoryPane(
                        sales = opsState.sales,
                        onReturnSale = { viewModel.returnSale(it) }
                    )
                }
            }
        }
    }

    if (showCustomerPicker) {
        CustomerPickerDialog(
            customers = opsState.customers,
            onSelect = {
                viewModel.selectCartCustomer(it)
                showCustomerPicker = false
            },
            onDismiss = { showCustomerPicker = false }
        )
    }

    lastCompletedSale?.let { sale ->
        ThermalReceiptDialog(
            business = business,
            sale = sale,
            onDismiss = { viewModel.dismissReceipt() }
        )
    }
}

@Composable
private fun PosCatalogPane(
    products: List<ProductItem>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onAddProduct: (ProductItem, Boolean) -> Unit,
    onNavigateToProducts: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
            placeholder = { Text("Search product, SKU, category...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("pos_search_input")
        )
        if (products.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Filled.PointOfSale,
                title = "No Products Found",
                description = "Add inventory items to start billing customers in PKR.",
                action = {
                    Button(onClick = onNavigateToProducts) { Text("Add Products") }
                }
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(products, key = { it.id }) { prod ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prod.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${MoneyUtils.formatPkr(prod.sellingPricePaisa)} / ${prod.baseUnit} • Stock: ${prod.stockBaseUnits} ${prod.baseUnit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (prod.stockBaseUnits <= prod.lowStockThreshold) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (prod.packUnit.isNotBlank() && prod.packToBaseMultiplier > 1) {
                                    OutlinedButton(
                                        onClick = { onAddProduct(prod, true) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("+1 ${prod.packUnit}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Button(
                                    onClick = { onAddProduct(prod, false) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("pos_add_${prod.id}")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Add ${prod.name}", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosCartCheckoutPane(
    business: BusinessProfile,
    cart: PosCartState,
    isBusy: Boolean,
    viewModel: OperationsViewModel,
    onPickCustomer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalKarobarStrings.current
    val totals = viewModel.previewTotals(business.taxRateBps, business.allowNegativeStock)
    var discountInput by remember(cart.invoiceDiscountPaisa) {
        mutableStateOf(if (cart.invoiceDiscountPaisa == 0L) "" else (cart.invoiceDiscountPaisa / 100L).toString())
    }
    var splitCashStr by remember { mutableStateOf("") }
    var splitDigitalStr by remember { mutableStateOf("") }
    var splitCreditStr by remember { mutableStateOf("") }

    Card(
        modifier = modifier.fillMaxSize(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Current Bill", style = MaterialTheme.typography.titleMedium)
                Row {
                    TextButton(onClick = onPickCustomer, modifier = Modifier.testTag("pos_pick_customer_btn")) {
                        Text(cart.selectedCustomer?.name ?: "Walk-in Customer")
                    }
                    if (cart.lines.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearCart() }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Clear Cart")
                        }
                    }
                }
            }

            if (cart.lines.isEmpty()) {
                Text("Tap products in Catalog to add items.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                cart.lines.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(line.product.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${line.quantity} ${if (line.usePackUnit) line.product.packUnit else line.product.baseUnit} (${line.baseUnitsRequested} ${line.product.baseUnit})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (line.product.packUnit.isNotBlank() && line.product.packToBaseMultiplier > 1) {
                            TextButton(onClick = { viewModel.toggleCartLinePackUnit(line.product.id, line.usePackUnit) }) {
                                Text(if (line.usePackUnit) line.product.baseUnit else line.product.packUnit, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        IconButton(onClick = { viewModel.updateCartLineQuantity(line.product.id, line.usePackUnit, line.quantity - 1L) }) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease")
                        }
                        Text("${line.quantity}", style = MoneyTextStyle)
                        IconButton(onClick = { viewModel.updateCartLineQuantity(line.product.id, line.usePackUnit, line.quantity + 1L) }) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase")
                        }
                        Text(MoneyUtils.formatPkr(line.lineNetPaisa), style = MoneyTextStyle)
                    }
                }
            }

            HorizontalDivider()

            OutlinedTextField(
                value = discountInput,
                onValueChange = {
                    discountInput = it
                    val paisa = MoneyUtils.rupeesToPaisa(it) ?: 0L
                    viewModel.setInvoiceDiscountPaisa(paisa)
                },
                label = { Text("Discount (PKR)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = cart.paymentMethod == method,
                        onClick = { viewModel.setPaymentMethod(method) },
                        label = { Text(method.name, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("pos_pay_${method.name.lowercase()}")
                    )
                }
            }

            if (cart.paymentMethod == PaymentMethod.SPLIT) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = splitCashStr,
                        onValueChange = {
                            splitCashStr = it
                            viewModel.setSplitAmounts(
                                MoneyUtils.rupeesToPaisa(it) ?: 0L,
                                MoneyUtils.rupeesToPaisa(splitDigitalStr) ?: 0L,
                                MoneyUtils.rupeesToPaisa(splitCreditStr) ?: 0L
                            )
                        },
                        label = { Text("Cash") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = splitDigitalStr,
                        onValueChange = {
                            splitDigitalStr = it
                            viewModel.setSplitAmounts(
                                MoneyUtils.rupeesToPaisa(splitCashStr) ?: 0L,
                                MoneyUtils.rupeesToPaisa(it) ?: 0L,
                                MoneyUtils.rupeesToPaisa(splitCreditStr) ?: 0L
                            )
                        },
                        label = { Text("Digital") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = splitCreditStr,
                        onValueChange = {
                            splitCreditStr = it
                            viewModel.setSplitAmounts(
                                MoneyUtils.rupeesToPaisa(splitCashStr) ?: 0L,
                                MoneyUtils.rupeesToPaisa(splitDigitalStr) ?: 0L,
                                MoneyUtils.rupeesToPaisa(it) ?: 0L
                            )
                        },
                        label = { Text("Karz") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (cart.paymentMethod == PaymentMethod.KARZ && cart.selectedCustomer == null) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = "Udhaar / Karz requires selecting a registered customer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            HorizontalDivider()
            TotalRow("Subtotal", MoneyUtils.formatPkr(totals.subtotalPaisa))
            if (totals.taxPaisa > 0L) TotalRow("Tax (${business.taxRateBps / 100.0}%)", MoneyUtils.formatPkr(totals.taxPaisa))
            TotalRow("Total Payable", MoneyUtils.formatPkr(totals.totalPaisa), bold = true)

            Button(
                onClick = { viewModel.checkoutSale(business.taxRateBps, business.allowNegativeStock) },
                enabled = cart.lines.isNotEmpty() && !isBusy,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("pos_checkout_button")
            ) {
                Text(strings.checkout, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PosSalesHistoryPane(
    sales: List<SaleRecord>,
    onReturnSale: (String) -> Unit
) {
    val extended = LocalKarobarColors.current
    if (sales.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Filled.Receipt,
            title = "No Sales Recorded",
            description = "Completed POS invoices will appear here with return & receipt options."
        )
    } else {
        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(sales, key = { it.id }) { sale ->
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
                            Text("${sale.customerName} • ${sale.paymentMethod.name}", style = MaterialTheme.typography.titleSmall)
                            Text(sale.itemsSummary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "Status: ${sale.status.name} • ${sale.syncStatus.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sale.status == SaleStatus.RETURNED) MaterialTheme.colorScheme.error else extended.success
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(MoneyUtils.formatPkr(sale.totalPaisa), style = MoneyTextStyle)
                            if (sale.status == SaleStatus.COMPLETED) {
                                TextButton(onClick = { onReturnSale(sale.id) }) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Return Sale", modifier = Modifier.size(16.dp))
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

@Composable
private fun CustomerPickerDialog(
    customers: List<CustomerItem>,
    onSelect: (CustomerItem?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Customer") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(null) }
                ) {
                    Text("Walk-in Customer (Cash / Digital only)", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.titleSmall)
                }
                customers.forEach { c ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(c) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(c.name, style = MaterialTheme.typography.titleSmall)
                                Text(c.phone, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(MoneyUtils.formatPkr(c.balancePaisa), style = MoneyTextStyle)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun ThermalReceiptDialog(
    business: BusinessProfile,
    sale: SaleRecord,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val receiptText = remember(sale.id) {
        buildString {
            appendLine("=== ${business.name} ===")
            appendLine("${business.city} | ${business.phone}")
            appendLine("Invoice: ${sale.id}")
            appendLine("Customer: ${sale.customerName}")
            appendLine("Items: ${sale.itemsSummary}")
            appendLine("Subtotal: ${MoneyUtils.formatPkr(sale.subtotalPaisa)}")
            if (sale.discountPaisa > 0L) appendLine("Discount: -${MoneyUtils.formatPkr(sale.discountPaisa)}")
            if (sale.taxPaisa > 0L) appendLine("Tax: ${MoneyUtils.formatPkr(sale.taxPaisa)}")
            appendLine("TOTAL: ${MoneyUtils.formatPkr(sale.totalPaisa)}")
            appendLine("Paid (${sale.paymentMethod.name}): Cash ${MoneyUtils.formatPkr(sale.cashPaidPaisa)} | Digital ${MoneyUtils.formatPkr(sale.digitalPaidPaisa)} | Credit ${MoneyUtils.formatPkr(sale.creditPaisa)}")
            appendLine("Thank you for shopping!")
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Receipt Ready") },
        text = { Text(receiptText, style = MoneyTextStyle) },
        confirmButton = {
            Button(
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, receiptText)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, "Share Receipt"))
                    }.onFailure {
                        android.widget.Toast.makeText(context, "No share app available on this device.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun TotalRow(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            value,
            style = MoneyTextStyle.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium),
            color = if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}
