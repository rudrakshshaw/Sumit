package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.StoreSnapshot
import com.example.ui.components.KpiCard
import com.example.ui.components.PaymentStatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ForestDark
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    snapshot: StoreSnapshot,
    onCreateNewBill: () -> Unit,
    onAddCustomer: () -> Unit,
    onAddProduct: () -> Unit,
    onRecordPayment: () -> Unit,
    onViewPendingPayments: () -> Unit,
    onViewReports: () -> Unit,
    onViewAllBills: () -> Unit,
    onViewInventory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Branded Daily Business Summary Hero
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(listOf(ForestDark, ForestDeep, EmeraldPrimary))
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_sumit_logo_1795961887955),
                                    contentDescription = "Sumit Stores Logo",
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = snapshot.settings.businessName.ifBlank { "SUMIT STORES" },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Daily Summary • ${Formatters.dateDDMMYYYY(System.currentTimeMillis())}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFFBBF7D0)
                                    )
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "OWNER PORTAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HeroMetricTile(
                                label = "Today's Sales",
                                value = Formatters.inr(snapshot.todaysSales, showDecimals = false),
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricTile(
                                label = "Collected Today",
                                value = Formatters.inr(snapshot.todaysCollected, showDecimals = false),
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricTile(
                                label = "Orders",
                                value = snapshot.todaysOrdersCount.toString(),
                                modifier = Modifier.weight(0.7f)
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions (6 Required Large Buttons)
        item {
            Text(
                text = "Quick Actions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onCreateNewBill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("quick_create_bill"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ForestDeep)
            ) {
                Icon(Icons.Default.AddShoppingCart, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Create New Bill",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 2
            ) {
                QuickActionTile(
                    label = "Add Customer",
                    icon = Icons.Default.PersonAdd,
                    onClick = onAddCustomer,
                    modifier = Modifier.weight(1f).testTag("quick_add_customer")
                )
                QuickActionTile(
                    label = "Add Product",
                    icon = Icons.Default.PostAdd,
                    onClick = onAddProduct,
                    modifier = Modifier.weight(1f).testTag("quick_add_product")
                )
                QuickActionTile(
                    label = "Record Payment",
                    icon = Icons.Default.Payments,
                    onClick = onRecordPayment,
                    modifier = Modifier.weight(1f).testTag("quick_record_payment")
                )
                QuickActionTile(
                    label = "Pending Dues",
                    icon = Icons.Default.PendingActions,
                    onClick = onViewPendingPayments,
                    modifier = Modifier.weight(1f).testTag("quick_pending_payments")
                )
                QuickActionTile(
                    label = "Sales Reports",
                    icon = Icons.Default.Assessment,
                    onClick = onViewReports,
                    modifier = Modifier.weight(1f).testTag("quick_sales_reports")
                )
                QuickActionTile(
                    label = "Inventory",
                    icon = Icons.Default.Inventory2,
                    onClick = onViewInventory,
                    modifier = Modifier.weight(1f).testTag("quick_inventory")
                )
            }
        }

        // All 9 Financial & Business KPIs
        item {
            Text(
                text = "Business Overview",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = "Total Customers",
                        value = snapshot.activeCustomers.size.toString(),
                        icon = Icons.Default.Groups,
                        modifier = Modifier.weight(1f),
                        highlightColor = ForestDeep
                    )
                    KpiCard(
                        title = "Total Products",
                        value = snapshot.activeProducts.size.toString(),
                        icon = Icons.Default.ShoppingBag,
                        modifier = Modifier.weight(1f),
                        highlightColor = EmeraldPrimary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = "Today's Orders",
                        value = snapshot.todaysOrdersCount.toString(),
                        icon = Icons.Default.Today,
                        modifier = Modifier.weight(1f),
                        highlightColor = ForestDeep
                    )
                    KpiCard(
                        title = "Today's Sales",
                        value = Formatters.inr(snapshot.todaysSales, showDecimals = false),
                        icon = Icons.Default.TrendingUp,
                        modifier = Modifier.weight(1f),
                        highlightColor = EmeraldPrimary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = "Monthly Sales",
                        value = Formatters.inr(snapshot.monthlySales, showDecimals = false),
                        icon = Icons.Default.CalendarMonth,
                        modifier = Modifier.weight(1f),
                        highlightColor = ForestDeep
                    )
                    KpiCard(
                        title = "Total Received",
                        value = Formatters.inr(snapshot.totalAmountReceived, showDecimals = false),
                        icon = Icons.Default.AccountBalanceWallet,
                        modifier = Modifier.weight(1f),
                        highlightColor = EmeraldPrimary
                    )
                }
                KpiCard(
                    title = "Total Outstanding Payments",
                    value = Formatters.inr(snapshot.totalOutstandingPayments),
                    icon = Icons.Default.ErrorOutline,
                    subtitle = "Across ${snapshot.activeCustomers.count { it.outstandingBalance > 0.01 }} customer accounts",
                    highlightColor = CrimsonDanger,
                    containerColor = CrimsonContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        title = "Unpaid Bills",
                        value = snapshot.unpaidBillsCount.toString(),
                        icon = Icons.Default.ReceiptLong,
                        modifier = Modifier.weight(1f),
                        highlightColor = CrimsonDanger
                    )
                    KpiCard(
                        title = "Partially Paid Bills",
                        value = snapshot.partiallyPaidBillsCount.toString(),
                        icon = Icons.Default.PendingActions,
                        modifier = Modifier.weight(1f),
                        highlightColor = AmberWarning
                    )
                }
            }
        }

        // Low stock alert banner
        if (snapshot.lowStockProducts.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onViewInventory() },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = AmberContainer),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = "Low Stock Warning",
                            tint = AmberWarning,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${snapshot.lowStockProducts.size} Products Low or Out of Stock",
                                style = MaterialTheme.typography.titleSmall,
                                color = AmberWarning,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = snapshot.lowStockProducts.take(3).joinToString(", ") { it.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF78350F),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Recent Bills Preview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Bills",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(onClick = onViewAllBills, shape = RoundedCornerShape(50)) {
                    Text("View All")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (snapshot.invoices.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.5f))
                ) {
                    Text(
                        text = "No bills generated yet. Tap 'Create New Bill' to bill your first wholesale order.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.invoices.take(5).forEach { inv ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onViewAllBills() },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.5f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${inv.invoiceNumber} • ${inv.shopName.ifBlank { inv.customerName }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.dateDDMMYYYY(inv.invoiceDateMillis)} • ${inv.items.size} items",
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
                                    Spacer(modifier = Modifier.height(4.dp))
                                    PaymentStatusPill(inv.paymentStatus)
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
private fun HeroMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.13f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFDCFCE7),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MintContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = ForestDeep, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
