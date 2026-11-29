package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.StockDeductionPolicy
import com.example.ui.StoreSnapshot
import com.example.ui.SumitStoresViewModel
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.ForestDeep
import com.example.util.Formatters
import java.io.File

@Composable
fun SettingsScreen(
    snapshot: StoreSnapshot,
    ownerEmail: String,
    viewModel: SumitStoresViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val initial = snapshot.settings

    var businessName by remember(initial.businessName) { mutableStateOf(initial.businessName) }
    var tagline by remember(initial.tagline) { mutableStateOf(initial.tagline) }
    var phone by remember(initial.phone) { mutableStateOf(initial.phone) }
    var address by remember(initial.address) { mutableStateOf(initial.address) }
    var gstin by remember(initial.gstin) { mutableStateOf(initial.gstin) }
    var invoicePrefix by remember(initial.invoicePrefix) { mutableStateOf(initial.invoicePrefix) }
    var stockPolicy by remember(initial.stockDeductionPolicy) {
        mutableStateOf(StockDeductionPolicy.fromRaw(initial.stockDeductionPolicy))
    }
    var upiId by remember(initial.upiId) { mutableStateOf(initial.upiId) }
    var accountHolder by remember(initial.accountHolderName) { mutableStateOf(initial.accountHolderName) }
    var qrImageUri by remember(initial.qrImageUri) { mutableStateOf(initial.qrImageUri) }
    var includeQrOnInvoice by remember(initial.includeQrOnInvoice) { mutableStateOf(initial.includeQrOnInvoice) }

    val qrPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val saved = Formatters.copyPickedImageToInternal(context, uri, "qr_images", "upi_qr")
            if (saved != null) qrImageUri = saved
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Business Profile & Invoice Header", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = businessName, onValueChange = { businessName = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Business Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Wholesale Address") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("GSTIN (Optional)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = invoicePrefix, onValueChange = { invoicePrefix = it }, label = { Text("Invoice Prefix") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("UPI Payment QR Code", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("Official UPI ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = accountHolder, onValueChange = { accountHolder = it }, label = { Text("Account Holder Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (qrImageUri.isNotBlank() && File(qrImageUri).exists()) {
                            AsyncImage(
                                model = File(qrImageUri),
                                contentDescription = "UPI QR Preview",
                                modifier = Modifier.size(72.dp)
                            )
                        } else {
                            Icon(Icons.Default.QrCode2, contentDescription = null, tint = ForestDeep, modifier = Modifier.size(48.dp))
                        }
                        OutlinedButton(
                            onClick = {
                                qrPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (qrImageUri.isBlank()) "Upload UPI QR Image" else "Change QR Image")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Include UPI QR & ID on PDF Invoices", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = includeQrOnInvoice, onCheckedChange = { includeQrOnInvoice = it })
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Inventory Stock Deduction Policy", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    StockDeductionPolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = stockPolicy == policy,
                            onClick = { stockPolicy = policy },
                            label = { Text(policy.label) }
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    viewModel.saveSettings(
                        initial.copy(
                            businessName = businessName,
                            tagline = tagline,
                            phone = phone,
                            address = address,
                            gstin = gstin,
                            invoicePrefix = invoicePrefix,
                            stockDeductionPolicy = stockPolicy.name,
                            upiId = upiId,
                            accountHolderName = accountHolder,
                            qrImageUri = qrImageUri,
                            includeQrOnInvoice = includeQrOnInvoice
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save Business Settings")
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Authorized Owner Account", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Signed in as: $ownerEmail", style = MaterialTheme.typography.bodyMedium)
                    Text("Audit Log Entries Recorded: ${snapshot.auditLogs.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonDanger),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
