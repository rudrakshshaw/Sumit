package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FulfilmentStatus
import com.example.data.FulfilmentType
import com.example.data.Invoice
import com.example.data.PaymentStatus
import com.example.ui.StoreSnapshot
import com.example.ui.SumitStoresViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FulfilmentStatusPill
import com.example.ui.components.PaymentStatusPill
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters
import com.example.util.PdfAndShareHelper
import java.io.File

@Composable
fun AllBillsScreen(
    snapshot: StoreSnapshot,
    viewModel: SumitStoresViewModel,
    onEditInvoice: (Invoice) -> Unit,
    onCopyInvoice: (Invoice) -> Unit,
    onGoToNewBill: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var selectedInvoice by remember { mutableStateOf<Invoice?>(null) }

    val filtered = remember(snapshot.invoices, search, statusFilter) {
        snapshot.invoices.filter { inv ->
            val matchesStatus = statusFilter == "ALL" || inv.paymentStatus == statusFilter
            val matchesSearch = search.isBlank() ||
                inv.invoiceNumber.contains(search, true) ||
                inv.customerName.contains(search, true) ||
                inv.shopName.contains(search, true)
            matchesStatus && matchesSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search invoice # or customer...") },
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
            FilterChip(selected = statusFilter == "ALL", onClick = { statusFilter = "ALL" }, label = { Text("All (${snapshot.invoices.size})") })
            PaymentStatus.entries.forEach { st ->
                FilterChip(
                    selected = statusFilter == st.name,
                    onClick = { statusFilter = st.name },
                    label = { Text(st.label) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.ReceiptLong,
                title = "No Bills Found",
                message = "Create your first wholesale bill to generate PDF invoices, track payments, and manage deliveries.",
                actionLabel = "Create New Bill",
                onAction = onGoToNewBill
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filtered, key = { it.id }) { inv ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { selectedInvoice = inv },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.6f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${inv.invoiceNumber} • ${inv.shopName.ifBlank { inv.customerName }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.dateDDMMYYYY(inv.invoiceDateMillis)} • ${inv.items.size} items • v${inv.version}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = Formatters.inr(inv.grandTotal),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (inv.balanceDue > 0.01) {
                                        Text(
                                            text = "Due: ${Formatters.inr(inv.balanceDue)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CrimsonDanger
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PaymentStatusPill(inv.paymentStatus)
                                FulfilmentStatusPill(inv.fulfilmentStatus)
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedInvoice != null) {
        InvoiceDetailDialog(
            invoice = selectedInvoice!!,
            snapshot = snapshot,
            viewModel = viewModel,
            onDismiss = { selectedInvoice = null },
            onEdit = {
                val inv = selectedInvoice!!
                selectedInvoice = null
                onEditInvoice(inv)
            },
            onCopy = {
                val inv = selectedInvoice!!
                selectedInvoice = null
                onCopyInvoice(inv)
            }
        )
    }
}

@Composable
private fun InvoiceDetailDialog(
    invoice: Invoice,
    snapshot: StoreSnapshot,
    viewModel: SumitStoresViewModel,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit
) {
    val context = LocalContext.current
    var pendingPdf by remember { mutableStateOf<File?>(null) }
    var showFulfilmentDialog by remember { mutableStateOf(false) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingPdf
        if (uri != null && src != null) PdfAndShareHelper.copyFileToUri(context, src, uri)
    }

    val isCancelled = invoice.paymentStatus == PaymentStatus.CANCELLED.name

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("${invoice.invoiceNumber} • ${invoice.shopName.ifBlank { invoice.customerName }}")
                Text("${Formatters.dateDDMMYYYY(invoice.invoiceDateMillis)} • Version ${invoice.version}", style = MaterialTheme.typography.bodySmall)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentStatusPill(invoice.paymentStatus)
                    FulfilmentStatusPill(invoice.fulfilmentStatus)
                }
                HorizontalDivider()
                invoice.items.forEach { item ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${item.productName} (${Formatters.qty(item.quantity)} ${item.unit})", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(Formatters.inr(item.lineTotal), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.SemiBold)
                    }
                }
                HorizontalDivider()
                Text("Grand Total: ${Formatters.inr(invoice.grandTotal)}", fontWeight = FontWeight.Bold)
                Text("Paid: ${Formatters.inr(invoice.amountPaid)}  |  Bill Due: ${Formatters.inr(invoice.balanceDue)}", style = MaterialTheme.typography.bodySmall)
                Text("Fulfilment: ${FulfilmentType.fromRaw(invoice.fulfilmentType).label} (Stock Deducted: ${if (invoice.stockDeducted) "Yes" else "Pending"})", style = MaterialTheme.typography.bodySmall)

                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        val pdf = PdfAndShareHelper.generateInvoicePdf(context, invoice, snapshot.settings)
                        pendingPdf = pdf
                        savePdfLauncher.launch(pdf.name)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Download PDF")
                }
                OutlinedButton(
                    onClick = {
                        val pdf = PdfAndShareHelper.generateInvoicePdf(context, invoice, snapshot.settings)
                        PdfAndShareHelper.printPdfFile(context, pdf, "Invoice_${invoice.invoiceNumber}")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Print Invoice")
                }
                OutlinedButton(
                    onClick = {
                        val pdf = PdfAndShareHelper.generateInvoicePdf(context, invoice, snapshot.settings)
                        PdfAndShareHelper.sharePdfFile(
                            context,
                            pdf,
                            "Invoice ${invoice.invoiceNumber}",
                            "Sumit Stores Invoice ${invoice.invoiceNumber} | Total ${Formatters.inr(invoice.grandTotal)} | Due ${Formatters.inr(invoice.balanceDue)}"
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Share PDF / WhatsApp")
                }
                OutlinedButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Reorder (Copy to New Bill)")
                }
                if (!isCancelled) {
                    OutlinedButton(onClick = { showFulfilmentDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.LocalShipping, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Update Delivery / Pickup Status")
                    }
                    OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Edit Saved Bill")
                    }
                    TextButton(
                        onClick = {
                            viewModel.cancelInvoice(invoice, snapshot)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, tint = CrimsonDanger)
                        Spacer(Modifier.width(8.dp))
                        Text("Cancel Bill & Restore Stock", color = CrimsonDanger)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )

    if (showFulfilmentDialog) {
        val options = if (FulfilmentType.fromRaw(invoice.fulfilmentType) == FulfilmentType.DELIVERY) {
            listOf(FulfilmentStatus.PENDING, FulfilmentStatus.DISPATCHED, FulfilmentStatus.DELIVERED)
        } else {
            listOf(FulfilmentStatus.PENDING, FulfilmentStatus.READY_FOR_PICKUP, FulfilmentStatus.PICKED_UP)
        }
        var chosen by remember { mutableStateOf(FulfilmentStatus.fromRaw(invoice.fulfilmentStatus)) }
        var notes by remember { mutableStateOf(invoice.fulfilmentNotes) }

        AlertDialog(
            onDismissRequest = { showFulfilmentDialog = false },
            title = { Text("Update Fulfilment (${invoice.invoiceNumber})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { st ->
                        FilterChip(
                            selected = chosen == st,
                            onClick = { chosen = st },
                            label = { Text(st.label) }
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Fulfilment Notes") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateFulfilment(invoice, chosen, snapshot.products, notes)
                    showFulfilmentDialog = false
                    onDismiss()
                }) { Text("Update") }
            },
            dismissButton = { TextButton(onClick = { showFulfilmentDialog = false }) { Text("Cancel") } }
        )
    }
}
