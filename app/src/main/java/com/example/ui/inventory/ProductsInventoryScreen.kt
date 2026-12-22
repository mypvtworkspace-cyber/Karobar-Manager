package com.example.ui.inventory

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.MovementReason
import com.example.domain.model.ProductItem
import com.example.domain.util.MoneyUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.MoneyTextStyle
import com.example.ui.viewmodel.OperationsUiState
import com.example.ui.viewmodel.OperationsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductsInventoryScreen(
    opsState: OperationsUiState,
    viewModel: OperationsViewModel
) {
    val extended = LocalKarobarColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var lowStockOnly by remember { mutableStateOf(false) }
    var categoryFilter by remember { mutableStateOf("All") }
    var editingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var adjustingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var deletingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var showUnitCalculator by remember { mutableStateOf(false) }

    val categories = remember(opsState.products) {
        listOf("All") + opsState.products.map { it.category }.distinct().sorted()
    }
    val filtered = remember(opsState.products, search, lowStockOnly, categoryFilter) {
        val q = search.trim().lowercase()
        opsState.products.filter { p ->
            (q.isEmpty() || p.name.lowercase().contains(q) || p.sku.lowercase().contains(q)) &&
                (!lowStockOnly || p.stockBaseUnits <= p.lowStockThreshold) &&
                (categoryFilter == "All" || p.category == categoryFilter)
        }
    }

    Scaffold(
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { isCreatingNew = true },
                    modifier = Modifier.testTag("add_product_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Product")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("products_inventory_screen")
        ) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Inventory (${opsState.products.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Stock Log (${opsState.movements.size})") })
            }

            if (selectedTab == 0) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            placeholder = { Text("Search items...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { showUnitCalculator = true }) {
                            Icon(Icons.Filled.Calculate, contentDescription = "Unit Converter", modifier = Modifier.size(18.dp))
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = lowStockOnly,
                                onClick = { lowStockOnly = !lowStockOnly },
                                label = { Text("Low Stock") }
                            )
                        }
                        items(categories) { cat ->
                            FilterChip(
                                selected = categoryFilter == cat,
                                onClick = { categoryFilter = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    BoxPaddingWrapper {
                        EmptyStateCard(
                            icon = Icons.Filled.Inventory2,
                            title = "No Inventory Items",
                            description = "Tap + to add your products with base units (KG/Piece) and pack units (Bori/Carton).",
                            action = { Button(onClick = { isCreatingNew = true }) { Text("Add First Product") } }
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { prod ->
                            val isLow = prod.stockBaseUnits <= prod.lowStockThreshold
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, if (isLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (prod.photoUri.isNotBlank()) {
                                        AsyncImage(
                                            model = prod.photoUri,
                                            contentDescription = prod.name,
                                            modifier = Modifier.size(52.dp).padding(end = 10.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${prod.category} • SKU: ${prod.sku.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "Cost ${MoneyUtils.formatPkr(prod.costPricePaisa)} • Sell ${MoneyUtils.formatPkr(prod.sellingPricePaisa)}/${prod.baseUnit}",
                                            style = MoneyTextStyle
                                        )
                                        Text(
                                            text = "Stock: ${MoneyUtils.formatStockDisplay(prod.stockBaseUnits, prod.baseUnit, prod.packUnit, prod.packToBaseMultiplier)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isLow) MaterialTheme.colorScheme.error else extended.success,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Column {
                                        IconButton(onClick = { adjustingProduct = prod }) {
                                            Icon(Icons.Filled.SwapVert, contentDescription = "Adjust Stock")
                                        }
                                        IconButton(onClick = { editingProduct = prod }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit Product")
                                        }
                                        IconButton(onClick = { deletingProduct = prod }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete Product", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(opsState.movements, key = { it.id }) { mov ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mov.productName, style = MaterialTheme.typography.titleSmall)
                                    Text("${mov.reason.name} • ${mov.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = if (mov.deltaBaseUnits >= 0) "+${mov.deltaBaseUnits}" else "${mov.deltaBaseUnits}",
                                    style = MoneyTextStyle,
                                    color = if (mov.deltaBaseUnits >= 0) extended.success else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isCreatingNew || editingProduct != null) {
        ProductEditorDialog(
            initial = editingProduct,
            onSave = { prod ->
                viewModel.saveProduct(prod) {
                    isCreatingNew = false
                    editingProduct = null
                }
            },
            onDismiss = {
                isCreatingNew = false
                editingProduct = null
            }
        )
    }

    adjustingProduct?.let { prod ->
        StockAdjustDialog(
            product = prod,
            onConfirm = { delta, reason, note ->
                viewModel.adjustStock(prod.id, delta, reason, note)
                adjustingProduct = null
            },
            onDismiss = { adjustingProduct = null }
        )
    }

    if (showUnitCalculator) {
        UnitConversionCalculatorDialog(onDismiss = { showUnitCalculator = false })
    }

    deletingProduct?.let { prod ->
        AlertDialog(
            onDismissRequest = { deletingProduct = null },
            title = { Text("Archive ${prod.name}?") },
            text = { Text("This soft-deletes the product offline-first and propagates the tombstone on next sync.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteProduct(prod.id)
                    deletingProduct = null
                }) { Text("Archive") }
            },
            dismissButton = { TextButton(onClick = { deletingProduct = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BoxPaddingWrapper(content: @Composable () -> Unit) {
    Column(modifier = Modifier.padding(14.dp)) { content() }
}

@Composable
private fun ProductEditorDialog(
    initial: ProductItem?,
    onSave: (ProductItem) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "Grocery") }
    var sku by remember { mutableStateOf(initial?.sku ?: "") }
    var baseUnit by remember { mutableStateOf(initial?.baseUnit ?: "KG") }
    var packUnit by remember { mutableStateOf(initial?.packUnit ?: "Bori") }
    var multiplierStr by remember { mutableStateOf((initial?.packToBaseMultiplier ?: 50).toString()) }
    var costStr by remember { mutableStateOf(initial?.let { (it.costPricePaisa / 100L).toString() } ?: "") }
    var sellStr by remember { mutableStateOf(initial?.let { (it.sellingPricePaisa / 100L).toString() } ?: "") }
    var stockStr by remember { mutableStateOf((initial?.stockBaseUnits ?: 0L).toString()) }
    var lowThresholdStr by remember { mutableStateOf((initial?.lowStockThreshold ?: 10L).toString()) }
    var photoUri by remember { mutableStateOf(initial?.photoUri ?: "") }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Product" else "Edit Product") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (photoUri.isBlank()) "Pick Product Photo (Zero Permission)" else "Photo Selected")
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name *") }, singleLine = true, modifier = Modifier.testTag("product_name_input"))
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU / Barcode") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = baseUnit, onValueChange = { baseUnit = it }, label = { Text("Base Unit") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = packUnit, onValueChange = { packUnit = it }, label = { Text("Pack Unit") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = multiplierStr, onValueChange = { multiplierStr = it }, label = { Text("Base Units per Pack (e.g. 50 KG per Bori)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = costStr, onValueChange = { costStr = it }, label = { Text("Cost (PKR)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = sellStr, onValueChange = { sellStr = it }, label = { Text("Sell (PKR)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = stockStr, onValueChange = { stockStr = it }, label = { Text("Stock (${baseUnit})") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = lowThresholdStr, onValueChange = { lowThresholdStr = it }, label = { Text("Alert <= ") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val costPaisa = MoneyUtils.rupeesToPaisa(costStr) ?: 0L
                    val sellPaisa = MoneyUtils.rupeesToPaisa(sellStr) ?: 0L
                    if (name.isNotBlank()) {
                        onSave(
                            ProductItem(
                                id = initial?.id ?: "",
                                userId = initial?.userId ?: "",
                                businessId = initial?.businessId ?: "",
                                name = name.trim(),
                                category = category.trim().ifBlank { "General" },
                                sku = sku.trim(),
                                baseUnit = baseUnit.trim().ifBlank { "Piece" },
                                packUnit = packUnit.trim(),
                                packToBaseMultiplier = multiplierStr.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                costPricePaisa = costPaisa,
                                sellingPricePaisa = sellPaisa,
                                stockBaseUnits = stockStr.toLongOrNull() ?: 0L,
                                lowStockThreshold = lowThresholdStr.toLongOrNull()?.coerceAtLeast(0L) ?: 5L,
                                photoUri = photoUri
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_product_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun StockAdjustDialog(
    product: ProductItem,
    onConfirm: (Long, MovementReason, String) -> Unit,
    onDismiss: () -> Unit
) {
    var deltaStr by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf(MovementReason.RESTOCK) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Stock: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Current: ${product.stockBaseUnits} ${product.baseUnit}")
                OutlinedTextField(
                    value = deltaStr,
                    onValueChange = { deltaStr = it },
                    label = { Text("Change (+ or - ${product.baseUnit})") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(MovementReason.RESTOCK, MovementReason.DAMAGE, MovementReason.AUDIT).forEach { r ->
                        FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r.name, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Audit Reason / Note") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                val delta = deltaStr.toLongOrNull() ?: 0L
                if (delta != 0L) onConfirm(delta, reason, note)
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun UnitConversionCalculatorDialog(onDismiss: () -> Unit) {
    var packs by remember { mutableStateOf("10") }
    var mult by remember { mutableStateOf("50") }
    var packPrice by remember { mutableStateOf("7500") }

    val p = packs.toLongOrNull() ?: 0L
    val m = mult.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
    val totalBase = p * m
    val packPaisa = MoneyUtils.rupeesToPaisa(packPrice) ?: 0L
    val perBasePaisa = if (m > 0L) packPaisa / m else 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pack ↔ Base Unit Converter") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = packs, onValueChange = { packs = it }, label = { Text("Packs (e.g. Bori / Carton)") }, singleLine = true)
                OutlinedTextField(value = mult, onValueChange = { mult = it }, label = { Text("Base Units per Pack (e.g. KG / Pieces)") }, singleLine = true)
                OutlinedTextField(value = packPrice, onValueChange = { packPrice = it }, label = { Text("Pack Price (PKR)") }, singleLine = true)
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Total Base Units: $totalBase", style = MaterialTheme.typography.titleSmall)
                        Text("Cost / Base Unit: ${MoneyUtils.formatPkr(perBasePaisa, showDecimals = true)}", style = MoneyTextStyle)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } }
    )
}
