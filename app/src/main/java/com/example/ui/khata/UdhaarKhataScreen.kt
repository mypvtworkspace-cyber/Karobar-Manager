package com.example.ui.khata

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.CustomerItem
import com.example.domain.model.SupplierItem
import com.example.domain.util.MoneyUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.MoneyTextStyle
import com.example.ui.viewmodel.OperationsUiState
import com.example.ui.viewmodel.OperationsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UdhaarKhataScreen(
    businessName: String,
    opsState: OperationsUiState,
    viewModel: OperationsViewModel
) {
    val context = LocalContext.current
    val extended = LocalKarobarColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddParty by remember { mutableStateOf(false) }
    var payCustomer by remember { mutableStateOf<CustomerItem?>(null) }
    var paySupplier by remember { mutableStateOf<SupplierItem?>(null) }
    var deleteCustomerTarget by remember { mutableStateOf<CustomerItem?>(null) }
    var deleteSupplierTarget by remember { mutableStateOf<SupplierItem?>(null) }

    Scaffold(
        floatingActionButton = {
            if (selectedTab < 2) {
                FloatingActionButton(
                    onClick = { showAddParty = true },
                    modifier = Modifier.testTag("add_party_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Party")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("udhaar_khata_screen")
        ) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Customers (${opsState.customers.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Suppliers (${opsState.suppliers.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Ledger (${opsState.ledgerEntries.size})") })
            }

            when (selectedTab) {
                0 -> {
                    if (opsState.customers.isEmpty()) {
                        Column(Modifier.padding(16.dp)) {
                            EmptyStateCard(
                                icon = Icons.Filled.People,
                                title = "No Customers Yet",
                                description = "Add customers to track Udhaar/Karz balances, on-time payments, and POS loyalty.",
                                action = { Button(onClick = { showAddParty = true }) { Text("Add Customer") } }
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(opsState.customers, key = { it.id }) { cust ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(cust.name, style = MaterialTheme.typography.titleMedium)
                                            Text("${cust.phone.ifBlank { "No phone" }} • Visits: ${cust.visitCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = "Receivable: ${MoneyUtils.formatPkr(cust.balancePaisa)}",
                                                style = MoneyTextStyle,
                                                color = if (cust.balancePaisa > 0L) extended.warning else extended.success
                                            )
                                        }
                                        Row {
                                            IconButton(onClick = {
                                                val msg = "$businessName Khata Reminder\nCustomer: ${cust.name}\nBalance Due: ${MoneyUtils.formatPkr(cust.balancePaisa)}"
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, msg)
                                                }
                                                runCatching {
                                                    context.startActivity(Intent.createChooser(intent, "Share Khata Reminder"))
                                                }.onFailure {
                                                    android.widget.Toast.makeText(context, "No share app available on this device.", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }) {
                                                Icon(Icons.Filled.Share, contentDescription = "Share Khata")
                                            }
                                            IconButton(onClick = { deleteCustomerTarget = cust }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Archive Customer", tint = MaterialTheme.colorScheme.error)
                                            }
                                            Button(onClick = { payCustomer = cust }) {
                                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Receive")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (opsState.suppliers.isEmpty()) {
                        Column(Modifier.padding(16.dp)) {
                            EmptyStateCard(
                                icon = Icons.Filled.People,
                                title = "No Suppliers Yet",
                                description = "Add wholesale suppliers to track purchases and outstanding payables.",
                                action = { Button(onClick = { showAddParty = true }) { Text("Add Supplier") } }
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(opsState.suppliers, key = { it.id }) { sup ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sup.name, style = MaterialTheme.typography.titleMedium)
                                            Text(sup.phone.ifBlank { "No phone" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = "Payable: ${MoneyUtils.formatPkr(sup.payablePaisa)}",
                                                style = MoneyTextStyle,
                                                color = if (sup.payablePaisa > 0L) MaterialTheme.colorScheme.error else extended.success
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { deleteSupplierTarget = sup }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Archive Supplier", tint = MaterialTheme.colorScheme.error)
                                            }
                                            Button(onClick = { paySupplier = sup }) {
                                                Text("Pay")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(opsState.ledgerEntries, key = { it.id }) { entry ->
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
                                        Text("${entry.partyName} (${entry.partyType.name})", style = MaterialTheme.typography.titleSmall)
                                        Text("${entry.entryType.name} • ${entry.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(MoneyUtils.formatPkr(entry.amountPaisa), style = MoneyTextStyle)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddParty) {
        val isCustomer = selectedTab == 0
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var opening by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddParty = false },
            title = { Text(if (isCustomer) "Add Customer" else "Add Supplier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.testTag("party_name_input"))
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true)
                    OutlinedTextField(value = opening, onValueChange = { opening = it }, label = { Text("Opening Balance (PKR)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val bal = MoneyUtils.rupeesToPaisa(opening) ?: 0L
                    if (name.isNotBlank()) {
                        if (isCustomer) viewModel.saveCustomer(name, phone, bal) { showAddParty = false }
                        else viewModel.saveSupplier(name, phone, bal) { showAddParty = false }
                    }
                }, modifier = Modifier.testTag("save_party_button")) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddParty = false }) { Text("Cancel") } }
        )
    }

    payCustomer?.let { cust ->
        RecordPaymentDialog(
            title = "Receive from ${cust.name}",
            currentBalancePaisa = cust.balancePaisa,
            onConfirm = { amt, note ->
                viewModel.recordCustomerPayment(cust.id, amt, note)
                payCustomer = null
            },
            onDismiss = { payCustomer = null }
        )
    }

    paySupplier?.let { sup ->
        RecordPaymentDialog(
            title = "Pay to ${sup.name}",
            currentBalancePaisa = sup.payablePaisa,
            onConfirm = { amt, note ->
                viewModel.recordSupplierPayment(sup.id, amt, note)
                paySupplier = null
            },
            onDismiss = { paySupplier = null }
        )
    }

    deleteCustomerTarget?.let { cust ->
        AlertDialog(
            onDismissRequest = { deleteCustomerTarget = null },
            title = { Text("Archive ${cust.name}?") },
            text = { Text("Soft-deletes customer offline-first and syncs tombstone when connected.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteCustomer(cust.id)
                    deleteCustomerTarget = null
                }) { Text("Archive") }
            },
            dismissButton = { TextButton(onClick = { deleteCustomerTarget = null }) { Text("Cancel") } }
        )
    }

    deleteSupplierTarget?.let { sup ->
        AlertDialog(
            onDismissRequest = { deleteSupplierTarget = null },
            title = { Text("Archive ${sup.name}?") },
            text = { Text("Soft-deletes supplier offline-first and syncs tombstone when connected.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteSupplier(sup.id)
                    deleteSupplierTarget = null
                }) { Text("Archive") }
            },
            dismissButton = { TextButton(onClick = { deleteSupplierTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun RecordPaymentDialog(
    title: String,
    currentBalancePaisa: Long,
    onConfirm: (Long, String) -> Unit,
    onDismiss: () -> Unit
) {
    var amountStr by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Current Balance: ${MoneyUtils.formatPkr(currentBalancePaisa)}", style = MoneyTextStyle)
                OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("Amount (PKR) *") }, singleLine = true)
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Payment Reference / Note") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = MoneyUtils.rupeesToPaisa(amountStr) ?: 0L
                if (amt > 0L) onConfirm(amt, note)
            }) { Text("Record") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
