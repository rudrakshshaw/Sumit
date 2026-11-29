package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.Customer
import com.example.data.Invoice
import com.example.data.PaymentMethod
import com.example.data.PaymentStatus
import com.example.ui.StoreSnapshot
import com.example.ui.SumitStoresViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters
import com.example.util.PdfAndShareHelper
import java.io.File

@Composable
fun PaymentsScreen(
    snapshot: StoreSnapshot,
    viewModel: SumitStoresViewModel,
    openRecordModalInitially: Boolean = false
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, UNPAID, PARTIAL, OVERDUE, PAID
    var recordPaymentCustomer by remember {
        mutableStateOf<Customer?>(if (openRecordModalInitially) snapshot.activeCustomers.firstOrNull() else null)
    }
    var showSelectCustomerForPayment by remember { mutableStateOf(openRecordModalInitially && snapshot.activeCustomers.isNotEmpty()) }

    fun customerPaymentStatus(c: Customer): String {
        val hasOverdue = snapshot.activeInvoices.any {
            it.customerId == c.id && it.paymentStatus == PaymentStatus.OVERDUE.name
        }
        return when {
            c.outstandingBalance <= 0.01 -> "PAID"
            hasOverdue -> "OVERDUE"
            c.totalPayments > 0.0 -> "PARTIAL"
            else -> "UNPAID"
        }
    }

    val filteredCustomers = remember(snapshot.activeCustomers, snapshot.activeInvoices, search, statusFilter) {
        snapshot.activeCustomers.filter { c ->
            val st = customerPaymentStatus(c)
            val matchStatus = statusFilter == "ALL" || st == statusFilter
            val matchSearch = search.isBlank() || c.name.contains(search, true) || c.shopName.contains(search, true)
            matchStatus && matchSearch
        }.sortedByDescending { it.outstandingBalance }
    }

    Scaffold(
        floatingActionButton = {
            if (snapshot.activeCustomers.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showSelectCustomerForPayment = true },
                    containerColor = ForestDeep,
                    modifier = Modifier.testTag("record_payment_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Record Payment")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Customer Dues") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Payments (${snapshot.payments.size})") })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("UPI QR") })
            }

            when (tabIndex) {
                0 -> {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Search customer...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("ALL" to "All", "UNPAID" to "Unpaid", "PARTIAL" to "Partially Paid", "OVERDUE" to "Overdue", "PAID" to "Paid").forEach { (k, label) ->
                                FilterChip(selected = statusFilter == k, onClick = { statusFilter = k }, label = { Text(label) })
                            }
                        }
                        Spacer(Modifier.height(8.dp))

                        if (filteredCustomers.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Default.Payments,
                                title = "No Matching Customer Accounts",
                                message = "Customer balances and payment tracking appear here as you create bills and record collections."
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 88.dp)
                            ) {
                                items(filteredCustomers, key = { it.id }) { cust ->
                                    val st = customerPaymentStatus(cust)
                                    val (bg, fg, lbl) = when (st) {
                                        "PAID" -> Triple(MintContainer, ForestDeep, "Paid")
                                        "PARTIAL" -> Triple(AmberContainer, AmberWarning, "Partially Paid")
                                        "OVERDUE" -> Triple(CrimsonContainer, CrimsonDanger, "Overdue")
                                        else -> Triple(CrimsonContainer, CrimsonDanger, "Unpaid")
                                    }
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.6f))
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(cust.shopName.ifBlank { cust.name }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                                    Text("Last Paid: ${Formatters.dateDDMMYYYY(cust.lastPaymentDateMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                StatusPill(lbl, bg, fg)
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("Purchases: ${Formatters.inr(cust.totalPurchases, false)}", style = MaterialTheme.typography.bodySmall)
                                                Text("Paid: ${Formatters.inr(cust.totalPayments, false)}", style = MaterialTheme.typography.bodySmall, color = ForestDeep)
                                            }
                                            Text(
                                                "Outstanding: ${Formatters.inr(cust.outstandingBalance)}",
                                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                                color = if (cust.outstandingBalance > 0.01) CrimsonDanger else ForestDeep,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(Modifier.height(10.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = { recordPaymentCustomer = cust },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Record Payment")
                                                }
                                                if (cust.outstandingBalance > 0.01) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            val reminder = buildString {
                                                                append("Namaste ${cust.name} (${cust.shopName.ifBlank { cust.name }}),\n")
                                                                append("Gentle payment reminder from *${snapshot.settings.businessName}*.\n")
                                                                append("Current Outstanding Balance: *${Formatters.inr(cust.outstandingBalance)}*\n")
                                                                if (snapshot.settings.upiId.isNotBlank()) {
                                                                    append("UPI ID: ${snapshot.settings.upiId} (${snapshot.settings.accountHolderName})\n")
                                                                }
                                                                append("Please share confirmation once paid. Thank you!")
                                                            }
                                                            PdfAndShareHelper.shareTextOrWhatsApp(context, cust.mobile, reminder)
                                                        },
                                                        shape = RoundedCornerShape(10.dp)
                                                    ) {
                                                        Icon(Icons.Default.NotificationsActive, contentDescription = "Send Reminder", modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Remind")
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

                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(snapshot.payments, key = { it.id }) { pmt ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pmt.customerName, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${Formatters.dateDDMMYYYY(pmt.paymentDateMillis)} • ${PaymentMethod.fromRaw(pmt.paymentMethod).label} • ${pmt.invoiceNumber}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (pmt.transactionId.isNotBlank()) {
                                            Text("Ref: ${pmt.transactionId}", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Text(
                                        Formatters.inr(pmt.amount),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                        color = ForestDeep,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(snapshot.settings.businessName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ForestDeep)
                                Text("Official UPI Payment Details", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(16.dp))
                                if (snapshot.settings.qrImageUri.isNotBlank() && File(snapshot.settings.qrImageUri).exists()) {
                                    AsyncImage(
                                        model = File(snapshot.settings.qrImageUri),
                                        contentDescription = "Sumit Stores UPI QR Code",
                                        modifier = Modifier.size(210.dp)
                                    )
                                } else {
                                    Surface(
                                        color = MintContainer,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.size(160.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize().padding(16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(Icons.Default.QrCode2, contentDescription = null, tint = ForestDeep, modifier = Modifier.size(64.dp))
                                            Text("Upload QR in Settings", style = MaterialTheme.typography.labelSmall, color = ForestDeep)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Text("UPI ID: ${snapshot.settings.upiId}", style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold)
                                Text("Account Holder: ${snapshot.settings.accountHolderName}", style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(12.dp))
                                Surface(color = AmberContainer, shape = RoundedCornerShape(10.dp)) {
                                    Text(
                                        text = "Manual Verification Policy: Always verify received funds in your bank/UPI app before recording a payment.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AmberWarning,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = {
                                        val msg = "Pay to *${snapshot.settings.businessName}*\nAccount Holder: ${snapshot.settings.accountHolderName}\nUPI ID: ${snapshot.settings.upiId}"
                                        PdfAndShareHelper.shareTextOrWhatsApp(context, "", msg)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Share Payment Details")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSelectCustomerForPayment) {
        AlertDialog(
            onDismissRequest = { showSelectCustomerForPayment = false },
            title = { Text("Select Customer") },
            text = {
                Column(modifier = Modifier.height(260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snapshot.activeCustomers.forEach { cust ->
                        OutlinedButton(
                            onClick = {
                                showSelectCustomerForPayment = false
                                recordPaymentCustomer = cust
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${cust.shopName.ifBlank { cust.name }} (Bal: ${Formatters.inr(cust.outstandingBalance)})")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSelectCustomerForPayment = false }) { Text("Close") } }
        )
    }

    if (recordPaymentCustomer != null) {
        RecordPaymentDialog(
            customer = recordPaymentCustomer!!,
            openInvoices = snapshot.activeInvoices.filter {
                it.customerId == recordPaymentCustomer!!.id && it.balanceDue > 0.01
            },
            onDismiss = { recordPaymentCustomer = null },
            onSave = { invoice, amount, method, txnId, dateMillis, notes ->
                viewModel.recordPayment(
                    customer = recordPaymentCustomer!!,
                    invoice = invoice,
                    amount = amount,
                    method = method,
                    transactionId = txnId,
                    dateMillis = dateMillis,
                    notes = notes,
                    existingPayments = snapshot.payments
                ) {
                    recordPaymentCustomer = null
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordPaymentDialog(
    customer: Customer,
    openInvoices: List<Invoice>,
    onDismiss: () -> Unit,
    onSave: (invoice: Invoice?, amount: Double, method: PaymentMethod, txnId: String, dateMillis: Long, notes: String) -> Unit
) {
    var selectedInvoice by remember { mutableStateOf<Invoice?>(null) }
    var invExpanded by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf(if (customer.outstandingBalance > 0) Formatters.qty(customer.outstandingBalance) else "") }
    var method by remember { mutableStateOf(PaymentMethod.UPI) }
    var txnId by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(Formatters.dateDDMMYYYY(System.currentTimeMillis())) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Payment (${customer.shopName.ifBlank { customer.name }})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Current Outstanding: ${Formatters.inr(customer.outstandingBalance)}", fontWeight = FontWeight.Bold, color = ForestDeep)

                ExposedDropdownMenuBox(expanded = invExpanded, onExpandedChange = { invExpanded = !invExpanded }) {
                    OutlinedTextField(
                        value = selectedInvoice?.let { "${it.invoiceNumber} (Due ${Formatters.inr(it.balanceDue)})" } ?: "General Account Balance",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Apply To") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = invExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = invExpanded, onDismissRequest = { invExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("General Account Balance") },
                            onClick = {
                                selectedInvoice = null
                                invExpanded = false
                            }
                        )
                        openInvoices.forEach { inv ->
                            DropdownMenuItem(
                                text = { Text("${inv.invoiceNumber} • Due ${Formatters.inr(inv.balanceDue)}") },
                                onClick = {
                                    selectedInvoice = inv
                                    amountText = Formatters.qty(inv.balanceDue)
                                    invExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount Received (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("record_payment_amount")
                )

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.forEach { pm ->
                        FilterChip(selected = method == pm, onClick = { method = pm }, label = { Text(pm.label) })
                    }
                }

                OutlinedTextField(
                    value = txnId,
                    onValueChange = { txnId = it },
                    label = { Text("Transaction ID / Ref (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Payment Date (DD/MM/YYYY)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    val millis = Formatters.parseDDMMYYYY(dateText) ?: System.currentTimeMillis()
                    onSave(selectedInvoice, amt, method, txnId, millis, notes)
                },
                enabled = amt > 0.0,
                modifier = Modifier.testTag("confirm_record_payment")
            ) {
                Text("Save Payment")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
