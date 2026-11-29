package com.example.ui.screens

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
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.InventoryTransactionType
import com.example.data.PricingEngine
import com.example.data.Product
import com.example.ui.StoreSnapshot
import com.example.ui.SumitStoresViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters

@Composable
fun InventoryScreen(
    snapshot: StoreSnapshot,
    viewModel: SumitStoresViewModel
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") } // ALL, LOW, OUT
    var stockActionProduct by remember { mutableStateOf<Pair<Product, Boolean>?>(null) } // Product, isPurchase

    val totalStockValue = remember(snapshot.activeProducts) {
        PricingEngine.round2(snapshot.activeProducts.sumOf { it.stockValue })
    }

    val filteredProducts = remember(snapshot.activeProducts, search, filterMode) {
        snapshot.activeProducts.filter { p ->
            val matchesFilter = when (filterMode) {
                "LOW" -> p.lowStock
                "OUT" -> p.outOfStock
                else -> true
            }
            matchesFilter && (search.isBlank() || p.name.contains(search, true) || p.category.contains(search, true))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Stock Levels (${snapshot.activeProducts.size})") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Stock History (${snapshot.inventoryTransactions.size})") })
        }

        if (tabIndex == 0) {
            Column(modifier = Modifier.padding(16.dp)) {
                KpiCard(
                    title = "Total Inventory Valuation (at Cost)",
                    value = Formatters.inr(totalStockValue),
                    icon = Icons.Default.Inventory2,
                    subtitle = "${snapshot.lowStockProducts.size} items need restocking",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search product inventory...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = filterMode == "ALL", onClick = { filterMode = "ALL" }, label = { Text("All") })
                    FilterChip(selected = filterMode == "LOW", onClick = { filterMode = "LOW" }, label = { Text("Low Stock") })
                    FilterChip(selected = filterMode == "OUT", onClick = { filterMode = "OUT" }, label = { Text("Out of Stock") })
                }
                Spacer(Modifier.height(8.dp))

                if (filteredProducts.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Default.Inventory2,
                        title = "No Inventory Items Match",
                        message = "Add products in the Products tab to manage wholesale stock levels and purchase costs."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(filteredProducts, key = { it.id }) { prod ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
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
                                            Text(prod.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text("${prod.category} • Unit: ${prod.unit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        val (bg, fg, label) = when {
                                            prod.outOfStock -> Triple(CrimsonContainer, CrimsonDanger, "Out of Stock")
                                            prod.lowStock -> Triple(AmberContainer, AmberWarning, "Low Stock")
                                            else -> Triple(MintContainer, ForestDeep, "In Stock")
                                        }
                                        StatusPill(label, bg, fg)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Qty: ${Formatters.qty(prod.currentStock)} ${prod.unit}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily))
                                        Text("Value: ${Formatters.inr(prod.stockValue)}", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily), color = ForestDeep)
                                    }
                                    Text(
                                        "Purchase Cost: ${Formatters.inr(prod.purchaseCost)}  |  Wholesale Price: ${Formatters.inr(prod.defaultSellingPrice)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { stockActionProduct = prod to true },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.AddBox, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Stock")
                                        }
                                        OutlinedButton(
                                            onClick = { stockActionProduct = prod to false },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Tune, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Adjust")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(snapshot.inventoryTransactions, key = { it.id }) { tx ->
                    val type = InventoryTransactionType.fromRaw(tx.transactionType)
                    val isPositive = tx.quantityDelta >= 0.0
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
                                Text(tx.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text("${type.label} • ${Formatters.dateDDMMYYYY(tx.transactionDateMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (tx.notes.isNotBlank()) {
                                    Text(tx.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${if (isPositive) "+" else ""}${Formatters.qty(tx.quantityDelta)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                    color = if (isPositive) ForestDeep else CrimsonDanger,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Bal: ${Formatters.qty(tx.stockAfter)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (stockActionProduct != null) {
        val (prod, isPurchase) = stockActionProduct!!
        StockAdjustDialog(
            product = prod,
            isPurchase = isPurchase,
            onDismiss = { stockActionProduct = null },
            onConfirm = { delta, cost, notes ->
                viewModel.adjustStock(
                    product = prod,
                    delta = delta,
                    type = if (isPurchase) InventoryTransactionType.PURCHASE else InventoryTransactionType.ADJUSTMENT,
                    unitCost = cost,
                    notes = notes
                )
                stockActionProduct = null
            }
        )
    }
}

@Composable
private fun StockAdjustDialog(
    product: Product,
    isPurchase: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (delta: Double, unitCost: Double, notes: String) -> Unit
) {
    var qtyText by remember { mutableStateOf("") }
    var costText by remember { mutableStateOf(Formatters.qty(product.purchaseCost)) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isPurchase) "Add Stock Purchase: ${product.name}" else "Adjust Stock: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Current Stock: ${Formatters.qty(product.currentStock)} ${product.unit}", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text(if (isPurchase) "Quantity Purchased (+)" else "Quantity Delta (+ or -)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it },
                    label = { Text("Purchase Cost per ${product.unit} (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Reason / Supplier Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val delta = qtyText.toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    val finalDelta = if (isPurchase) kotlin.math.abs(delta) else delta
                    onConfirm(finalDelta, costText.toDoubleOrNull() ?: product.purchaseCost, notes)
                },
                enabled = delta != 0.0
            ) {
                Text("Update Stock")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
