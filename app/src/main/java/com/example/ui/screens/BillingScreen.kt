package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.Customer
import com.example.data.FulfilmentStatus
import com.example.data.FulfilmentType
import com.example.data.Invoice
import com.example.data.PaymentMethod
import com.example.data.PricingEngine
import com.example.data.Product
import com.example.ui.BillDraft
import com.example.ui.DraftLineItem
import com.example.ui.StoreSnapshot
import com.example.ui.SumitStoresViewModel
import com.example.ui.components.ProductThumbnail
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
fun BillingScreen(
    snapshot: StoreSnapshot,
    draft: BillDraft,
    lastSavedInvoice: Invoice?,
    isMutating: Boolean,
    viewModel: SumitStoresViewModel,
    onDismissSavedInvoice: () -> Unit
) {
    val context = LocalContext.current
    var customerSearch by remember { mutableStateOf("") }
    var productSearch by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showAddCustomerDialog by remember { mutableStateOf(false) }
    var editingLineItem by remember { mutableStateOf<DraftLineItem?>(null) }
    var pendingPdfFile by remember { mutableStateOf<File?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingPdfFile
        if (uri != null && src != null) {
            PdfAndShareHelper.copyFileToUri(context, src, uri)
        }
    }

    val selectedCustomer = remember(snapshot.customers, draft.selectedCustomerId) {
        snapshot.customers.firstOrNull { it.id == draft.selectedCustomerId }
    }

    val customerPricesMap = remember(snapshot.customerPrices, selectedCustomer?.id) {
        if (selectedCustomer == null) emptyMap()
        else snapshot.customerPrices.filter { it.customerId == selectedCustomer.id }.associateBy { it.productId }
    }

    val matchingCustomers = remember(snapshot.activeCustomers, customerSearch) {
        snapshot.activeCustomers.filter {
            customerSearch.isBlank() ||
                it.name.contains(customerSearch, true) ||
                it.shopName.contains(customerSearch, true) ||
                it.mobile.contains(customerSearch, true) ||
                it.customerCode.contains(customerSearch, true)
        }
    }

    val matchingProducts = remember(snapshot.activeProducts, productSearch, selectedCategory) {
        snapshot.activeProducts.filter { p ->
            (selectedCategory == "All" || p.category == selectedCategory) &&
                (productSearch.isBlank() || p.name.contains(productSearch, true) || p.brand.contains(productSearch, true))
        }
    }

    val lineItems = remember(draft.lineItems) { draft.lineItems.map { it.toInvoiceLineItem() } }
    val totals = remember(
        lineItems,
        draft.discountText,
        draft.deliveryChargeText,
        draft.otherChargeText,
        selectedCustomer?.outstandingBalance,
        draft.amountReceivedText,
        draft.editingInvoice
    ) {
        val prevOut = draft.editingInvoice?.previousOutstanding ?: (selectedCustomer?.outstandingBalance ?: 0.0)
        PricingEngine.calculateBillTotals(
            items = lineItems,
            discountAmount = draft.discountText.toDoubleOrNull() ?: 0.0,
            deliveryCharges = draft.deliveryChargeText.toDoubleOrNull() ?: 0.0,
            otherCharges = draft.otherChargeText.toDoubleOrNull() ?: 0.0,
            previousOutstanding = prevOut,
            amountReceived = draft.amountReceivedText.toDoubleOrNull() ?: 0.0
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header banner when editing
        if (draft.editingInvoice != null) {
            item {
                Surface(color = AmberContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Editing ${draft.editingInvoice.invoiceNumber}", fontWeight = FontWeight.Bold, color = AmberWarning)
                            Text("Original version v${draft.editingInvoice.version} will be preserved in audit history.", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { viewModel.resetBillDraft() }) { Text("Cancel Edit") }
                    }
                }
            }
        }

        // STEP 1: SELECT CUSTOMER
        item {
            StepSectionHeader(step = "STEP 1", title = "Select Wholesale Customer")
            Spacer(Modifier.height(8.dp))
            if (selectedCustomer == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customerSearch,
                        onValueChange = { customerSearch = it },
                        placeholder = { Text("Search customer, shop or mobile...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("bill_customer_search")
                    )
                    OutlinedButton(
                        onClick = { showAddCustomerDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(54.dp).testTag("bill_inline_add_customer")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = "New Customer")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    matchingCustomers.take(5).forEach { cust ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.selectCustomerForBill(cust, snapshot) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cust.shopName.ifBlank { cust.name }, fontWeight = FontWeight.Bold)
                                    Text("${cust.name} • ${cust.mobile}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = "Bal: ${Formatters.inr(cust.outstandingBalance)}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                                    color = if (cust.outstandingBalance > 0) CrimsonDanger else ForestDeep
                                )
                            }
                        }
                    }
                    if (matchingCustomers.isEmpty()) {
                        Text("No customers found. Tap the + button to add a customer right here.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MintContainer),
                    border = BorderStroke(1.dp, ForestDeep.copy(0.3f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(selectedCustomer.shopName.ifBlank { selectedCustomer.name }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ForestDeep)
                                Text("${selectedCustomer.customerCode} • ${selectedCustomer.name} • ${selectedCustomer.mobile}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (draft.editingInvoice == null) {
                                TextButton(onClick = { viewModel.resetBillDraft() }) { Text("Change") }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatusPill("Prev Bal: ${Formatters.inr(selectedCustomer.outstandingBalance)}", Color.White, CrimsonDanger)
                            StatusPill("${customerPricesMap.size} Custom Rates", Color.White, ForestDeep)
                        }
                        if (selectedCustomer.creditLimit > 0.0 && totals.closingOutstanding > selectedCustomer.creditLimit) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonDanger, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Warning: Closing balance (${Formatters.inr(totals.closingOutstanding)}) exceeds credit limit (${Formatters.inr(selectedCustomer.creditLimit)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonDanger,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // STEP 2: SELECT PRODUCTS
        item {
            StepSectionHeader(step = "STEP 2", title = "Select Products")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = productSearch,
                onValueChange = { productSearch = it },
                placeholder = { Text("Search product or brand...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("bill_product_search")
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (listOf("All") + snapshot.allCategoryNames).forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
        }

        items(matchingProducts.take(25), key = { it.id }) { prod ->
            val customRule = customerPricesMap[prod.id]
            val qtyInCart = draft.lineItems.firstOrNull { it.productId == prod.id }?.quantity ?: 0.0
            val previewQty = if (qtyInCart > 0) qtyInCart else prod.minOrderQuantity.coerceAtLeast(1.0)
            val resolved = PricingEngine.resolveUnitPrice(prod, customRule, previewQty)

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.6f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProductThumbnail(product = prod, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(prod.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${Formatters.inr(resolved.unitPrice)}/${prod.unit}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                                color = ForestDeep,
                                fontWeight = FontWeight.Bold
                            )
                            if (resolved.source != "DEFAULT") {
                                StatusPill(resolved.source, MintContainer, ForestDeep)
                            }
                        }
                        Text(
                            text = "Stock: ${Formatters.qty(prod.currentStock)} ${prod.unit} • MOQ ${Formatters.qty(prod.minOrderQuantity)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (prod.outOfStock) CrimsonDanger else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (qtyInCart <= 0.0) {
                        Button(
                            onClick = { viewModel.addOrIncrementProductInDraft(prod, snapshot) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_item_${prod.id}")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { viewModel.addOrIncrementProductInDraft(prod, snapshot, -1.0) }) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease")
                            }
                            Text(
                                text = Formatters.qty(qtyInCart),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { viewModel.addOrIncrementProductInDraft(prod, snapshot, 1.0) }) {
                                Icon(Icons.Default.Add, contentDescription = "Increase")
                            }
                        }
                    }
                }
            }
        }

        // Current Bill Items Cart
        if (draft.lineItems.isNotEmpty()) {
            item {
                StepSectionHeader(step = "ITEMS", title = "Bill Line Items (${draft.lineItems.size})")
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    draft.lineItems.forEach { item ->
                        val invItem = item.toInvoiceLineItem()
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ForestDeep.copy(0.25f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${Formatters.qty(item.quantity)} ${item.unit} × ${Formatters.inr(item.unitPrice)} (${item.priceSource})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    Formatters.inr(invItem.lineTotal),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(onClick = { editingLineItem = item }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Qty/Price", tint = ForestDeep)
                                }
                                IconButton(onClick = { viewModel.removeDraftItem(item.productId) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove Item", tint = CrimsonDanger)
                                }
                            }
                        }
                    }
                }
            }
        }

        // STEP 3: AUTOMATIC BILL CALCULATION & FULFILMENT
        item {
            StepSectionHeader(step = "STEP 3", title = "Bill Summary & Delivery / Pickup")
            Spacer(Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft.discountText,
                            onValueChange = { txt -> viewModel.updateDraftFields { it.copy(discountText = txt) } },
                            label = { Text("Discount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = draft.deliveryChargeText,
                            onValueChange = { txt -> viewModel.updateDraftFields { it.copy(deliveryChargeText = txt) } },
                            label = { Text("Delivery (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = draft.otherChargeText,
                            onValueChange = { txt -> viewModel.updateDraftFields { it.copy(otherChargeText = txt) } },
                            label = { Text("Other (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Fulfilment selection
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FulfilmentType.entries.forEach { ft ->
                            FilterChip(
                                selected = draft.fulfilmentType == ft,
                                onClick = {
                                    val defStatus = if (ft == FulfilmentType.DELIVERY) FulfilmentStatus.PENDING else FulfilmentStatus.READY_FOR_PICKUP
                                    viewModel.updateDraftFields { it.copy(fulfilmentType = ft, fulfilmentStatus = defStatus) }
                                },
                                label = { Text(ft.label) }
                            )
                        }
                    }

                    if (draft.fulfilmentType == FulfilmentType.DELIVERY) {
                        OutlinedTextField(
                            value = draft.deliveryAddress,
                            onValueChange = { txt -> viewModel.updateDraftFields { it.copy(deliveryAddress = txt) } },
                            label = { Text("Delivery Address") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OutlinedTextField(
                            value = draft.fulfilmentDateText,
                            onValueChange = { txt -> viewModel.updateDraftFields { it.copy(fulfilmentDateText = txt) } },
                            label = { Text("Pickup Date (DD/MM/YYYY)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = draft.fulfilmentNotes,
                        onValueChange = { txt -> viewModel.updateDraftFields { it.copy(fulfilmentNotes = txt) } },
                        label = { Text("Delivery / Pickup Instructions") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider()
                    SummaryRow("Subtotal", Formatters.inr(totals.subtotal))
                    SummaryRow("Discount", "-${Formatters.inr(totals.discountAmount)}")
                    SummaryRow("Delivery + Other", Formatters.inr(totals.deliveryCharges + totals.otherCharges))
                    SummaryRow("Final Bill Grand Total", Formatters.inr(totals.grandTotal), bold = true, color = ForestDeep)
                }
            }
        }

        // STEP 4: PAYMENT ENTRY
        item {
            StepSectionHeader(step = "STEP 4", title = "Payment Entry (Manual Verification)")
            Spacer(Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (draft.editingInvoice == null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.amountReceivedText,
                                onValueChange = { txt -> viewModel.updateDraftFields { it.copy(amountReceivedText = txt) } },
                                label = { Text("Amount Received (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("bill_amount_received")
                            )
                            OutlinedButton(
                                onClick = {
                                    viewModel.updateDraftFields { it.copy(amountReceivedText = Formatters.qty(totals.grandTotal)) }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("Full") }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PaymentMethod.entries.forEach { method ->
                                FilterChip(
                                    selected = draft.paymentMethod == method,
                                    onClick = { viewModel.updateDraftFields { it.copy(paymentMethod = method) } },
                                    label = { Text(method.label) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = draft.transactionId,
                                onValueChange = { txt -> viewModel.updateDraftFields { it.copy(transactionId = txt) } },
                                label = { Text("Txn / Ref ID") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draft.paymentDateText,
                                onValueChange = { txt -> viewModel.updateDraftFields { it.copy(paymentDateText = txt) } },
                                label = { Text("Date (DD/MM/YYYY)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (draft.paymentMethod == PaymentMethod.UPI && snapshot.settings.upiId.isNotBlank()) {
                            Surface(color = MintContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (snapshot.settings.qrImageUri.isNotBlank() && File(snapshot.settings.qrImageUri).exists()) {
                                        AsyncImage(
                                            model = File(snapshot.settings.qrImageUri),
                                            contentDescription = "Sumit Stores UPI QR",
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column {
                                        Text("Sumit Stores UPI: ${snapshot.settings.upiId}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                        Text("Confirm payment received in bank/UPI app before saving.", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Payments already recorded: ${Formatters.inr(draft.editingInvoice.amountPaid)}. Record additional payments from the Payments screen.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    HorizontalDivider()
                    SummaryRow("Previous Outstanding", Formatters.inr(draft.editingInvoice?.previousOutstanding ?: (selectedCustomer?.outstandingBalance ?: 0.0)))
                    SummaryRow("Bill Balance Due", Formatters.inr(totals.balanceDue))
                    SummaryRow(
                        "New Closing Outstanding",
                        Formatters.inr(totals.closingOutstanding),
                        bold = true,
                        color = if (totals.closingOutstanding > 0.01) CrimsonDanger else ForestDeep
                    )
                }
            }
        }

        // STEP 5: SAVE BILL
        item {
            Button(
                onClick = { viewModel.saveBill(snapshot) },
                enabled = !isMutating && selectedCustomer != null && draft.lineItems.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("save_bill_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ForestDeep)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (draft.editingInvoice != null) "Update Bill & Recalculate Ledger" else "Save Bill & Generate Invoice",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showAddCustomerDialog) {
        CustomerEditDialog(
            initial = Customer(),
            onDismiss = { showAddCustomerDialog = false },
            onSave = { newCust ->
                viewModel.saveCustomer(newCust, snapshot.customers.size) { savedId ->
                    showAddCustomerDialog = false
                    viewModel.updateDraftFields {
                        it.copy(
                            selectedCustomerId = savedId,
                            deliveryAddress = newCust.address
                        )
                    }
                }
            }
        )
    }

    if (editingLineItem != null) {
        EditBillLineItemDialog(
            item = editingLineItem!!,
            onDismiss = { editingLineItem = null },
            onSave = { qty, price, manual ->
                viewModel.updateDraftLineItem(
                    productId = editingLineItem!!.productId,
                    newQty = qty,
                    newPrice = price,
                    manualPriceOverride = manual,
                    snapshot = snapshot
                )
                editingLineItem = null
            }
        )
    }

    if (lastSavedInvoice != null) {
        AlertDialog(
            onDismissRequest = onDismissSavedInvoice,
            title = { Text("Invoice ${lastSavedInvoice.invoiceNumber} Saved") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Grand Total: ${Formatters.inr(lastSavedInvoice.grandTotal)} | Paid: ${Formatters.inr(lastSavedInvoice.amountPaid)}",
                        fontWeight = FontWeight.Bold
                    )
                    Text("Closing Balance: ${Formatters.inr(lastSavedInvoice.closingOutstanding)}")
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            val pdf = PdfAndShareHelper.generateInvoicePdf(context, lastSavedInvoice, snapshot.settings)
                            pendingPdfFile = pdf
                            savePdfLauncher.launch(pdf.name)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Download PDF Invoice")
                    }
                    OutlinedButton(
                        onClick = {
                            val pdf = PdfAndShareHelper.generateInvoicePdf(context, lastSavedInvoice, snapshot.settings)
                            PdfAndShareHelper.printPdfFile(context, pdf, "Invoice_${lastSavedInvoice.invoiceNumber}")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Print Invoice")
                    }
                    OutlinedButton(
                        onClick = {
                            val pdf = PdfAndShareHelper.generateInvoicePdf(context, lastSavedInvoice, snapshot.settings)
                            PdfAndShareHelper.sharePdfFile(
                                context,
                                pdf,
                                "Invoice ${lastSavedInvoice.invoiceNumber} - Sumit Stores",
                                "Invoice ${lastSavedInvoice.invoiceNumber} | Total: ${Formatters.inr(lastSavedInvoice.grandTotal)} | Balance: ${Formatters.inr(lastSavedInvoice.closingOutstanding)}"
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Share PDF")
                    }
                    Button(
                        onClick = {
                            val msg = buildString {
                                append("*${snapshot.settings.businessName}*\n")
                                append("Invoice: ${lastSavedInvoice.invoiceNumber} (${Formatters.dateDDMMYYYY(lastSavedInvoice.invoiceDateMillis)})\n")
                                append("Bill Total: ${Formatters.inr(lastSavedInvoice.grandTotal)}\n")
                                append("Received: ${Formatters.inr(lastSavedInvoice.amountPaid)}\n")
                                append("Total Outstanding: ${Formatters.inr(lastSavedInvoice.closingOutstanding)}\n")
                                if (snapshot.settings.upiId.isNotBlank()) {
                                    append("UPI ID: ${snapshot.settings.upiId}")
                                }
                            }
                            PdfAndShareHelper.shareTextOrWhatsApp(context, lastSavedInvoice.customerMobile, msg)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Share on WhatsApp")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissSavedInvoice) { Text("Done") }
            }
        )
    }
}

@Composable
private fun StepSectionHeader(step: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .background(ForestDeep, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(step, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SummaryRow(label: String, value: String, bold: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, style = (if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium).copy(fontFamily = MonoFontFamily), fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, color = color)
    }
}

@Composable
private fun EditBillLineItemDialog(
    item: DraftLineItem,
    onDismiss: () -> Unit,
    onSave: (qty: Double, price: Double, manualPrice: Boolean) -> Unit
) {
    var qtyText by remember { mutableStateOf(Formatters.qty(item.quantity)) }
    var priceText by remember { mutableStateOf(Formatters.qty(item.unitPrice)) }
    var manualPrice by remember { mutableStateOf(item.manualOverride) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${item.productName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Quantity (${item.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = {
                        priceText = it
                        manualPrice = true
                    },
                    label = { Text("Unit Price (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    qtyText.toDoubleOrNull() ?: item.quantity,
                    priceText.toDoubleOrNull() ?: item.unitPrice,
                    manualPrice
                )
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
