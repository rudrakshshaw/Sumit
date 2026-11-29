package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PricingEngine
import com.example.ui.StoreSnapshot
import com.example.ui.components.KpiCard
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.MonoFontFamily
import com.example.util.Formatters
import com.example.util.PdfAndShareHelper
import java.io.File

enum class ReportPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    ALL("All Time")
}

@Composable
fun ReportsScreen(snapshot: StoreSnapshot) {
    val context = LocalContext.current
    var period by remember { mutableStateOf(ReportPeriod.MONTHLY) }
    var pendingPdf by remember { mutableStateOf<File?>(null) }
    var pendingCsv by remember { mutableStateOf<String?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingPdf
        if (uri != null && src != null) PdfAndShareHelper.copyFileToUri(context, src, uri)
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val csv = pendingCsv
        if (uri != null && csv != null) PdfAndShareHelper.writeTextToUri(context, csv, uri)
    }

    val cutoffMillis = remember(period) {
        when (period) {
            ReportPeriod.DAILY -> Formatters.startOfTodayMillis()
            ReportPeriod.WEEKLY -> Formatters.startOfWeekMillis()
            ReportPeriod.MONTHLY -> Formatters.startOfMonthMillis()
            ReportPeriod.YEARLY -> Formatters.startOfYearMillis()
            ReportPeriod.ALL -> 0L
        }
    }

    val periodInvoices = remember(snapshot.activeInvoices, cutoffMillis) {
        snapshot.activeInvoices.filter { it.invoiceDateMillis >= cutoffMillis }
    }
    val periodPayments = remember(snapshot.payments, cutoffMillis) {
        snapshot.payments.filter { it.paymentDateMillis >= cutoffMillis }
    }

    val salesRevenue = PricingEngine.round2(periodInvoices.sumOf { it.grandTotal })
    val moneyCollected = PricingEngine.round2(periodPayments.sumOf { it.amount })
    val cogs = PricingEngine.round2(periodInvoices.sumOf { it.totalCost })
    val grossProfit = PricingEngine.round2(
        periodInvoices.sumOf { (it.subtotal - it.discountAmount) - it.totalCost }
    )
    val totalPending = snapshot.totalOutstandingPayments

    val customerSales = remember(periodInvoices) {
        periodInvoices.groupBy { it.shopName.ifBlank { it.customerName } }
            .mapValues { (_, list) -> PricingEngine.round2(list.sumOf { it.grandTotal }) }
            .entries.sortedByDescending { it.value }
    }

    val productSales = remember(periodInvoices) {
        periodInvoices.flatMap { it.items }
            .groupBy { it.productName }
            .mapValues { (_, items) ->
                val qty = PricingEngine.round2(items.sumOf { it.quantity })
                val rev = PricingEngine.round2(items.sumOf { it.lineTotal })
                val profit = PricingEngine.round2(items.sumOf { it.lineTotal - (it.purchaseCost * it.quantity) })
                Triple(qty, rev, profit)
            }
            .entries.sortedByDescending { it.value.second }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Owner Business & Profit Reports", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Private analytics: Sales revenue vs actual money collected, COGS & gross profit.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportPeriod.entries.forEach { p ->
                    FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiCard(
                    title = "${period.label} Sales Revenue",
                    value = Formatters.inr(salesRevenue, false),
                    icon = Icons.Default.TrendingUp,
                    highlightColor = ForestDeep,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Actual Collected",
                    value = Formatters.inr(moneyCollected, false),
                    icon = Icons.Default.AccountBalanceWallet,
                    highlightColor = EmeraldPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiCard(
                    title = "Gross Profit (Private)",
                    value = Formatters.inr(grossProfit, false),
                    icon = Icons.Default.MonetizationOn,
                    subtitle = "COGS: ${Formatters.inr(cogs, false)}",
                    highlightColor = ForestDeep,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Total Pending Dues",
                    value = Formatters.inr(totalPending, false),
                    icon = Icons.Default.PendingActions,
                    highlightColor = CrimsonDanger,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Canvas Comparison Chart: Revenue vs Collected vs COGS vs Profit
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Revenue vs Collection vs Profit (${period.label})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    val maxVal = maxOf(salesRevenue, moneyCollected, cogs, grossProfit.coerceAtLeast(0.0), 1.0)
                    val bars = listOf(
                        Triple("Sales", salesRevenue, ForestDeep),
                        Triple("Collected", moneyCollected, EmeraldPrimary),
                        Triple("COGS", cogs, CrimsonDanger),
                        Triple("Profit", grossProfit.coerceAtLeast(0.0), ForestDeep.copy(alpha = 0.7f))
                    )
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    ) {
                        val barWidth = size.width / (bars.size * 2f)
                        bars.forEachIndexed { idx, (_, value, color) ->
                            val ratio = (value / maxVal).toFloat().coerceIn(0f, 1f)
                            val h = size.height * ratio
                            val left = (idx * 2 + 0.5f) * barWidth
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(left, size.height - h),
                                size = Size(barWidth, h),
                                cornerRadius = CornerRadius(8f, 8f)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        bars.forEach { (label, valAmt, _) ->
                            Column {
                                Text(label, style = MaterialTheme.typography.labelSmall)
                                Text(Formatters.inr(valAmt, false), style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Export Buttons
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val lines = mutableListOf(
                            "${period.label} Sales Revenue" to Formatters.inr(salesRevenue),
                            "${period.label} Actual Money Collected" to Formatters.inr(moneyCollected),
                            "${period.label} Cost of Goods Sold (COGS)" to Formatters.inr(cogs),
                            "${period.label} Estimated Gross Profit" to Formatters.inr(grossProfit),
                            "Total Pending Customer Balances" to Formatters.inr(totalPending),
                            "Total Inventory Value (at Cost)" to Formatters.inr(snapshot.activeProducts.sumOf { it.stockValue })
                        )
                        customerSales.take(15).forEach { (cust, rev) ->
                            lines.add("Customer: $cust" to Formatters.inr(rev))
                        }
                        productSales.take(15).forEach { (prod, stats) ->
                            lines.add("Product: $prod (${Formatters.qty(stats.first)})" to "${Formatters.inr(stats.second)} | Profit ${Formatters.inr(stats.third)}")
                        }
                        val pdf = PdfAndShareHelper.generateReportPdf(context, "${period.label} Business Report", lines, snapshot.settings)
                        pendingPdf = pdf
                        savePdfLauncher.launch(pdf.name)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Export PDF")
                }
                OutlinedButton(
                    onClick = {
                        val csv = buildString {
                            appendLine("Section,Name,Quantity,Revenue_INR,Profit_Or_Balance_INR")
                            appendLine("Summary,${period.label} Totals,1,$salesRevenue,$grossProfit")
                            customerSales.forEach { (c, r) -> appendLine("Customer,\"$c\",1,$r,0") }
                            productSales.forEach { (p, s) -> appendLine("Product,\"$p\",${s.first},${s.second},${s.third}") }
                        }
                        pendingCsv = csv
                        saveCsvLauncher.launch("SumitStores_${period.name}_Report.csv")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Export CSV")
                }
            }
        }

        // Customer-wise Sales
        item {
            Text("Customer-Wise Sales (${customerSales.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (customerSales.isEmpty()) {
                Text("No sales recorded in this period.", style = MaterialTheme.typography.bodySmall)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    customerSales.forEach { (name, rev) ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.5f))
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(name, fontWeight = FontWeight.SemiBold)
                                Text(Formatters.inr(rev), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold, color = ForestDeep)
                            }
                        }
                    }
                }
            }
        }

        // Product-wise Sales & Profit
        item {
            Text("Product-Wise Sales & Profit (${productSales.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (productSales.isEmpty()) {
                Text("No product sales in this period.", style = MaterialTheme.typography.bodySmall)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    productSales.forEach { (name, stats) ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(0.5f))
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, fontWeight = FontWeight.SemiBold)
                                    Text("Qty Sold: ${Formatters.qty(stats.first)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                    Text(Formatters.inr(stats.second), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold)
                                    Text("Profit: ${Formatters.inr(stats.third)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = ForestDeep)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
