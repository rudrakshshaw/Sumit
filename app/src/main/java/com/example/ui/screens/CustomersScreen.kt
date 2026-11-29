package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Customer
import com.example.data.CustomerPrice
import com.example.data.Invoice
import com.example.data.Product
import com.example.ui.StoreSnapshot
import com.example.ui.SumitStoresViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters
import com.example.util.PdfAndShareHelper
import java.io.File

@Composable
fun CustomersScreen(
    snapshot: StoreSnapshot,
    viewModel: SumitStoresViewModel,
    openAddDialogInitially: Boolean = false,
    onCreateBillForCustomer: (Customer) -> Unit,
    onCopyBillToNew: (Invoice) -> Unit,
    onOpenLedgerForCustomer: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<Customer?>(if (openAddDialogInitially) Customer() else null) }
    var selectedCustomerId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(snapshot.customers, search, showArchived) {
        snapshot.customers.filter { c ->
            (showArchived || !c.archived) &&
                (search.isBlank() ||
                    c.name.contains(search, true) ||
                    c.shopName.contains(search, true) ||
                    c.mobile.contains(search, true) ||
                    c.customerCode.contains(search, true))
        }
    }

    val selectedCustomer = selectedCustomerId?.let { id -> snapshot.customers.firstOrNull { it.id == id } }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingCustomer = Customer() },
                containerColor = ForestDeep,
                modifier = Modifier.testTag("add_customer_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Customer")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search name, shop, mobile or ID...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("customer_search_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showArchived,
                    onClick = { showArchived = false },
                    label = { Text("Active (${snapshot.activeCustomers.size})") }
                )
                FilterChip(
                    selected = showArchived,
                    onClick = { showArchived = true },
                    label = { Text("Include Archived (${snapshot.customers.size})") }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Groups,
                    title = "No Wholesale Customers Found",
                    message = "Add your retail store buyers manually to track custom wholesale prices, credit limits, and running ledgers.",
                    actionLabel = "Add New Customer",
                    onAction = { editingCustomer = Customer() }
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(filtered, key = { it.id }) { customer ->
                        val customPriceCount = snapshot.customerPrices.count { it.customerId == customer.id }
                        CustomerCard(
                            customer = customer,
                            customPriceCount = customPriceCount,
                            onClick = { selectedCustomerId = customer.id },
                            onNewBill = { onCreateBillForCustomer(customer) }
                        )
                    }
                }
            }
        }
    }

    if (editingCustomer != null) {
        CustomerEditDialog(
            initial = editingCustomer!!,
            onDismiss = { editingCustomer = null },
            onSave = { updated ->
                viewModel.saveCustomer(updated, snapshot.customers.size) {
                    editingCustomer = null
                }
            }
        )
    }

    if (selectedCustomer != null) {
        CustomerDetailDialog(
            customer = selectedCustomer,
            snapshot = snapshot,
            viewModel = viewModel,
            onDismiss = { selectedCustomerId = null },
            onEdit = {
                selectedCustomerId = null
                editingCustomer = selectedCustomer
            },
            onNewBill = {
                selectedCustomerId = null
                onCreateBillForCustomer(selectedCustomer)
            },
            onCopyBill = { inv ->
                selectedCustomerId = null
                onCopyBillToNew(inv)
            },
            onOpenLedger = {
                selectedCustomerId = null
                onOpenLedgerForCustomer(selectedCustomer.id)
            }
        )
    }
}

@Composable
private fun CustomerCard(
    customer: Customer,
    customPriceCount: Int,
    onClick: () -> Unit,
    onNewBill: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.6f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = customer.shopName.ifBlank { customer.name },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (customer.archived) {
                            Spacer(modifier = Modifier.width(6.dp))
                            StatusPill("Archived", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        text = "${customer.customerCode} • ${customer.name} • ${customer.mobile}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.inr(customer.outstandingBalance),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                        color = if (customer.outstandingBalance > 0.01) CrimsonDanger else ForestDeep,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Outstanding",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (customer.creditLimitExceeded) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(color = CrimsonContainer, shape = RoundedCornerShape(8.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonDanger, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Credit limit (${Formatters.inr(customer.creditLimit, false)}) exceeded",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonDanger
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        text = "$customPriceCount Custom Rates",
                        bgColor = MintContainer,
                        textColor = ForestDeep
                    )
                    if (customer.creditLimit > 0.0) {
                        StatusPill(
                            text = "Limit ${Formatters.inr(customer.creditLimit, false)}",
                            bgColor = MaterialTheme.colorScheme.surfaceVariant,
                            textColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = onNewBill,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("New Bill")
                }
            }
        }
    }
}

@Composable
fun CustomerEditDialog(
    initial: Customer,
    onDismiss: () -> Unit,
    onSave: (Customer) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var shopName by remember { mutableStateOf(initial.shopName) }
    var mobile by remember { mutableStateOf(initial.mobile) }
    var address by remember { mutableStateOf(initial.address) }
    var customerCode by remember { mutableStateOf(initial.customerCode) }
    var openingBal by remember { mutableStateOf(if (initial.id.isBlank()) "0" else Formatters.qty(initial.openingBalance)) }
    var creditLimit by remember { mutableStateOf(Formatters.qty(initial.creditLimit)) }
    var notes by remember { mutableStateOf(initial.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Add New Customer" else "Edit Customer") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Customer Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_name_field")
                )
                OutlinedTextField(
                    value = shopName,
                    onValueChange = { shopName = it },
                    label = { Text("Shop / Business Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_shop_field")
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Mobile Number *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_mobile_field")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customerCode,
                        onValueChange = { customerCode = it },
                        label = { Text("Customer ID") },
                        placeholder = { Text("Auto") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = creditLimit,
                        onValueChange = { creditLimit = it },
                        label = { Text("Credit Limit (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (initial.id.isBlank()) {
                    OutlinedTextField(
                        value = openingBal,
                        onValueChange = { openingBal = it },
                        label = { Text("Opening Balance (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name,
                            shopName = shopName,
                            mobile = mobile,
                            address = address,
                            customerCode = customerCode,
                            openingBalance = openingBal.toDoubleOrNull() ?: 0.0,
                            creditLimit = creditLimit.toDoubleOrNull() ?: 0.0,
                            notes = notes
                        )
                    )
                },
                enabled = name.isNotBlank() && mobile.isNotBlank(),
                modifier = Modifier.testTag("save_customer_button")
            ) {
                Text("Save Customer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CustomerDetailDialog(
    customer: Customer,
    snapshot: StoreSnapshot,
    viewModel: SumitStoresViewModel,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onNewBill: () -> Unit,
    onCopyBill: (Invoice) -> Unit,
    onOpenLedger: () -> Unit
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var showAddPriceDialog by remember { mutableStateOf(false) }
    var pendingPdfFile by remember { mutableStateOf<File?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingPdfFile
        if (uri != null && src != null) {
            PdfAndShareHelper.copyFileToUri(context, src, uri)
        }
    }

    val customerBills = remember(snapshot.invoices, customer.id) {
        snapshot.invoices.filter { it.customerId == customer.id }
    }
    val customPrices = remember(snapshot.customerPrices, customer.id) {
        snapshot.customerPrices.filter { it.customerId == customer.id }
    }
    val customerLedger = remember(snapshot.ledgerEntries, customer.id) {
        snapshot.ledgerEntries.filter { it.customerId == customer.id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = customer.shopName.ifBlank { customer.name },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${customer.customerCode} • ${customer.mobile}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Balance summary strip
                Surface(color = MintContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Purchases", style = MaterialTheme.typography.bodySmall)
                            Text(Formatters.inr(customer.totalPurchases), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Payments", style = MaterialTheme.typography.bodySmall)
                            Text(Formatters.inr(customer.totalPayments), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Outstanding Balance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                Formatters.inr(customer.outstandingBalance),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                color = if (customer.outstandingBalance > 0.01) CrimsonDanger else ForestDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (customer.creditLimit > 0.0) {
                            Text(
                                text = "Available Credit: ${Formatters.inr(customer.availableCredit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (customer.creditLimitExceeded) CrimsonDanger else ForestDeep
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TabRow(selectedTabIndex = tabIndex) {
                    Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Bills (${customerBills.size})") })
                    Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Prices (${customPrices.size})") })
                    Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Actions") })
                }
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .height(250.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (tabIndex) {
                        0 -> {
                            if (customerBills.isEmpty()) {
                                Text("No bills recorded for this customer yet.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                customerBills.forEach { inv ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(inv.invoiceNumber, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                Text("${Formatters.dateDDMMYYYY(inv.invoiceDateMillis)} • ${Formatters.inr(inv.grandTotal)}", style = MaterialTheme.typography.bodySmall)
                                                PaymentStatusPill(inv.paymentStatus)
                                            }
                                            IconButton(onClick = { onCopyBill(inv) }) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy to New Bill", tint = ForestDeep)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            Button(
                                onClick = { showAddPriceDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.LocalOffer, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Set Custom Product Price")
                            }
                            if (customPrices.isEmpty()) {
                                Text("Uses default wholesale prices for all products.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                customPrices.forEach { cp ->
                                    val prod = snapshot.products.firstOrNull { it.id == cp.productId }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(prod?.name ?: "Product", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                                val details = buildString {
                                                    if (cp.customPrice > 0) append("Custom: ${Formatters.inr(cp.customPrice)} ")
                                                    if (cp.discountPercent > 0) append("Disc: ${Formatters.qty(cp.discountPercent)}% ")
                                                    if (cp.bulkMinQty > 0 && cp.bulkPrice > 0) append("| ${Formatters.qty(cp.bulkMinQty)}+ @ ${Formatters.inr(cp.bulkPrice)}")
                                                }
                                                Text(details, style = MaterialTheme.typography.bodySmall, color = ForestDeep)
                                            }
                                            IconButton(onClick = { viewModel.deleteCustomerPrice(cp.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete Custom Price", tint = CrimsonDanger)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Edit, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Edit Customer Details")
                            }
                            OutlinedButton(onClick = onOpenLedger, modifier = Modifier.fillMaxWidth()) {
                                Text("Open Full Account Ledger")
                            }
                            OutlinedButton(
                                onClick = {
                                    val pdf = PdfAndShareHelper.generateStatementPdf(context, customer, customerLedger, snapshot.settings)
                                    pendingPdfFile = pdf
                                    savePdfLauncher.launch(pdf.name)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Download Account Statement (PDF)")
                            }
                            OutlinedButton(
                                onClick = {
                                    val pdf = PdfAndShareHelper.generateStatementPdf(context, customer, customerLedger, snapshot.settings)
                                    PdfAndShareHelper.sharePdfFile(
                                        context,
                                        pdf,
                                        "Account Statement - ${customer.shopName.ifBlank { customer.name }}",
                                        "Sumit Stores Account Statement. Outstanding: ${Formatters.inr(customer.outstandingBalance)}"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Share Statement")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.archiveOrDeleteCustomer(customer, deletePermanently = false)
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(if (customer.archived) Icons.Default.Unarchive else Icons.Default.Archive, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (customer.archived) "Restore Customer" else "Archive Customer")
                            }
                            if (customer.totalPurchases == 0.0 && customer.outstandingBalance == 0.0) {
                                TextButton(
                                    onClick = {
                                        viewModel.archiveOrDeleteCustomer(customer, deletePermanently = true)
                                        onDismiss()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Delete Permanently", color = CrimsonDanger)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onNewBill) {
                Text("Create Bill")
            }
        }
    )

    if (showAddPriceDialog) {
        CustomerCustomPriceDialog(
            customer = customer,
            products = snapshot.activeProducts,
            onDismiss = { showAddPriceDialog = false },
            onSave = { cp ->
                viewModel.saveCustomerPrice(cp)
                showAddPriceDialog = false
            }
        )
    }
}

@Composable
private fun CustomerCustomPriceDialog(
    customer: Customer,
    products: List<Product>,
    onDismiss: () -> Unit,
    onSave: (CustomerPrice) -> Unit
) {
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var customPriceText by remember { mutableStateOf(selectedProduct?.let { Formatters.qty(it.defaultSellingPrice) } ?: "") }
    var discountPctText by remember { mutableStateOf("0") }
    var bulkMinQtyText by remember { mutableStateOf("0") }
    var bulkPriceText by remember { mutableStateOf("0") }
    var search by remember { mutableStateOf("") }

    val matchingProducts = remember(products, search) {
        products.filter { search.isBlank() || it.name.contains(search, true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Pricing for ${customer.shopName.ifBlank { customer.name }}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Filter Product") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Column(modifier = Modifier.height(120.dp).verticalScroll(rememberScrollState())) {
                    matchingProducts.forEach { prod ->
                        val isSel = selectedProduct?.id == prod.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clickable {
                                    selectedProduct = prod
                                    customPriceText = Formatters.qty(prod.defaultSellingPrice)
                                },
                            color = if (isSel) MintContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(prod.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(Formatters.inr(prod.defaultSellingPrice), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = customPriceText,
                    onValueChange = { customPriceText = it },
                    label = { Text("Customer Wholesale Price (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = discountPctText,
                    onValueChange = { discountPctText = it },
                    label = { Text("Or Discount % (if custom price = 0)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bulkMinQtyText,
                        onValueChange = { bulkMinQtyText = it },
                        label = { Text("Bulk Min Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bulkPriceText,
                        onValueChange = { bulkPriceText = it },
                        label = { Text("Bulk Price (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val prod = selectedProduct ?: return@Button
                    onSave(
                        CustomerPrice(
                            customerId = customer.id,
                            productId = prod.id,
                            customPrice = customPriceText.toDoubleOrNull() ?: 0.0,
                            discountPercent = discountPctText.toDoubleOrNull() ?: 0.0,
                            bulkMinQty = bulkMinQtyText.toDoubleOrNull() ?: 0.0,
                            bulkPrice = bulkPriceText.toDoubleOrNull() ?: 0.0
                        )
                    )
                },
                enabled = selectedProduct != null
            ) {
                Text("Save Rate")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
