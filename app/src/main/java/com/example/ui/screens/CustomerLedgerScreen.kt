package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.LedgerEntryType
import com.example.data.PricingEngine
import com.example.ui.StoreSnapshot
import com.example.ui.SumitStoresViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters
import com.example.util.PdfAndShareHelper
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerLedgerScreen(
    snapshot: StoreSnapshot,
    viewModel: SumitStoresViewModel,
    initialCustomerId: String? = null
) {
    val context = LocalContext.current
    var selectedCustomerId by remember(initialCustomerId, snapshot.activeCustomers) {
        mutableStateOf(initialCustomerId ?: snapshot.activeCustomers.firstOrNull()?.id)
    }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showAdjustmentDialog by remember { mutableStateOf<Boolean?>(null) } // true = opening balance, false = credit adj
    var pendingPdf by remember { mutableStateOf<File?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingPdf
        if (uri != null && src != null) PdfAndShareHelper.copyFileToUri(context, src, uri)
    }

    val customer = snapshot.customers.firstOrNull { it.id == selectedCustomerId }
    val entries = remember(snapshot.ledgerEntries, customer?.id) {
        if (customer == null) emptyList()
        else snapshot.ledgerEntries.filter { it.customerId == customer.id }.sortedByDescending { it.entryDateMillis }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        if (snapshot.customers.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.AccountBalance,
                title = "No Customer Ledgers",
                message = "Add a customer first to maintain opening balances, invoices, verified payments, credit adjustments, and printable statements."
            )
            return@Column
        }

        ExposedDropdownMenuBox(expanded = dropdownExpanded, onExpandedChange = { dropdownExpanded = !dropdownExpanded }) {
            OutlinedTextField(
                value = customer?.let { "${it.shopName.ifBlank { it.name }} (${it.customerCode})" } ?: "Select Customer",
                onValueChange = {},
                readOnly = true,
                label = { Text("Customer Account") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = dropdownExpanded, onDismissRequest = { dropdownExpanded = false }) {
                snapshot.customers.forEach { c ->
                    DropdownMenuItem(
                        text = { Text("${c.shopName.ifBlank { c.name }} • Bal: ${Formatters.inr(c.outstandingBalance)}") },
                        onClick = {
                            selectedCustomerId = c.id
                            dropdownExpanded = false
                        }
                    )
                }
            }
        }

        if (customer != null) {
            Spacer(Modifier.height(12.dp))
            val computedClosing = PricingEngine.calculateClosingLedgerBalance(
                customer.openingBalance,
                customer.totalPurchases,
                customer.totalPayments,
                customer.totalCredits
            )
            Surface(color = MintContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Opening Balance", style = MaterialTheme.typography.bodySmall)
                        Text(Formatters.inr(customer.openingBalance), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("+ New Purchases", style = MaterialTheme.typography.bodySmall)
                        Text(Formatters.inr(customer.totalPurchases), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("- Payments Received", style = MaterialTheme.typography.bodySmall)
                        Text(Formatters.inr(customer.totalPayments), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = ForestDeep)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("- Discounts & Credits", style = MaterialTheme.typography.bodySmall)
                        Text(Formatters.inr(customer.totalCredits), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily))
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Closing Outstanding", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            Formatters.inr(computedClosing),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                            color = if (computedClosing > 0.01) CrimsonDanger else ForestDeep,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { showPaymentDialog = true }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text("Record Payment")
                }
                OutlinedButton(onClick = { showAdjustmentDialog = false }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text("Credit Adj.")
                }
                OutlinedButton(onClick = { showAdjustmentDialog = true }, shape = RoundedCornerShape(10.dp)) {
                    Text("Opening")
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val pdf = PdfAndShareHelper.generateStatementPdf(context, customer, entries, snapshot.settings)
                        pendingPdf = pdf
                        savePdfLauncher.launch(pdf.name)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
                OutlinedButton(
                    onClick = {
                        val pdf = PdfAndShareHelper.generateStatementPdf(context, customer, entries, snapshot.settings)
                        PdfAndShareHelper.printPdfFile(context, pdf, "Statement_${customer.customerCode}")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Print")
                }
                OutlinedButton(
                    onClick = {
                        val pdf = PdfAndShareHelper.generateStatementPdf(context, customer, entries, snapshot.settings)
                        PdfAndShareHelper.sharePdfFile(
                            context,
                            pdf,
                            "Statement - ${customer.shopName.ifBlank { customer.name }}",
                            "Sumit Stores Statement | Outstanding: ${Formatters.inr(customer.outstandingBalance)}"
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Transaction History (${entries.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    val type = LedgerEntryType.fromRaw(entry.entryType)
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
                                Text("${type.label} (${entry.referenceNumber})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text(Formatters.dateDDMMYYYY(entry.entryDateMillis), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (entry.notes.isNotBlank()) {
                                    Text(entry.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (entry.debitAmount > 0.0) {
                                    Text("+${Formatters.inr(entry.debitAmount)}", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily), color = CrimsonDanger, fontWeight = FontWeight.Bold)
                                }
                                if (entry.creditAmount > 0.0) {
                                    Text("-${Formatters.inr(entry.creditAmount)}", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily), color = ForestDeep, fontWeight = FontWeight.Bold)
                                }
                                Text("Bal: ${Formatters.inr(entry.balanceAfter)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPaymentDialog && customer != null) {
        RecordPaymentDialog(
            customer = customer,
            openInvoices = snapshot.activeInvoices.filter { it.customerId == customer.id && it.balanceDue > 0.01 },
            onDismiss = { showPaymentDialog = false },
            onSave = { inv, amt, method, txnId, dateMillis, notes ->
                viewModel.recordPayment(customer, inv, amt, method, txnId, dateMillis, notes, snapshot.payments) {
                    showPaymentDialog = false
                }
            }
        )
    }

    if (showAdjustmentDialog != null && customer != null) {
        val isOpening = showAdjustmentDialog!!
        var amountText by remember { mutableStateOf(if (isOpening) Formatters.qty(customer.openingBalance) else "") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAdjustmentDialog = null },
            title = { Text(if (isOpening) "Update Opening Balance" else "Authorized Credit Adjustment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text(if (isOpening) "New Opening Balance (₹)" else "Credit / Rebate Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Reason / Authorization Note *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                Button(
                    onClick = {
                        viewModel.postLedgerAdjustment(customer, isOpening, amt, notes)
                        showAdjustmentDialog = null
                    },
                    enabled = amt != 0.0 && notes.isNotBlank()
                ) { Text("Post to Ledger") }
            },
            dismissButton = { TextButton(onClick = { showAdjustmentDialog = null }) { Text("Cancel") } }
        )
    }
}
