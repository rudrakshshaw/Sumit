package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class BillingLedgerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Owner must be signed in with Google before billing.")

    private fun <T> observeCollection(
        collection: String,
        mapper: (List<DocumentSnapshot>) -> List<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(collection)
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snapshot -> mapper(snapshot.documents) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val exceptionToLog = fsError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collection)
                    }
                    throw error
                }
        )
    }

    fun observeInvoices(): Flow<List<Invoice>> =
        observeCollection("invoices") { docs ->
            docs.mapNotNull {
                it.toObject(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedByDescending { it.invoiceDateMillis }
        }

    fun observePayments(): Flow<List<PaymentRecord>> =
        observeCollection("payments") { docs ->
            docs.mapNotNull {
                it.toObject(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedByDescending { it.paymentDateMillis }
        }

    fun observeLedgerEntries(): Flow<List<CustomerLedgerEntry>> =
        observeCollection("customer_ledgers") { docs ->
            docs.mapNotNull {
                it.toObject(CustomerLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedByDescending { it.entryDateMillis }
        }

    private fun InvoiceLineItem.toFirestoreMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productName" to productName.take(140),
        "brand" to brand.take(100),
        "unit" to unit.take(40),
        "quantity" to PricingEngine.round2(quantity),
        "unitPrice" to PricingEngine.round2(unitPrice),
        "purchaseCost" to PricingEngine.round2(purchaseCost),
        "lineTotal" to PricingEngine.round2(lineTotal),
        "priceSource" to priceSource
    )

    suspend fun createInvoice(
        customer: Customer,
        items: List<InvoiceLineItem>,
        productsSnapshot: List<Product>,
        settings: BusinessSettings,
        discountAmount: Double,
        deliveryCharges: Double,
        otherCharges: Double,
        amountReceived: Double,
        paymentMethod: PaymentMethod,
        transactionId: String,
        paymentDateMillis: Long,
        paymentNotes: String,
        fulfilmentType: FulfilmentType,
        fulfilmentStatus: FulfilmentStatus,
        deliveryAddress: String,
        fulfilmentDateMillis: Long,
        fulfilmentNotes: String,
        invoiceNotes: String,
        invoiceDateMillis: Long
    ): Result<Invoice> {
        var path = "invoices"
        return try {
            val uid = requireUserId()
            require(customer.id.isNotBlank()) { "Please select a customer" }
            require(items.isNotEmpty() && items.size <= 100) { "Bill must contain 1 to 100 items" }

            val totals = PricingEngine.calculateBillTotals(
                items = items,
                discountAmount = discountAmount,
                deliveryCharges = deliveryCharges,
                otherCharges = otherCharges,
                previousOutstanding = customer.outstandingBalance,
                amountReceived = amountReceived
            )

            val invoiceRef = db.collection("invoices").document()
            path = invoiceRef.path
            val seq = settings.nextInvoiceSeq.coerceAtLeast(1L)
            val prefix = settings.invoicePrefix.trim().ifBlank { "SS" }.take(20)
            val invoiceNumber = "$prefix-${seq.toString().padStart(4, '0')}"

            val policy = StockDeductionPolicy.fromRaw(settings.stockDeductionPolicy)
            val shouldDeductStock = policy == StockDeductionPolicy.ON_SAVE ||
                fulfilmentStatus == FulfilmentStatus.DELIVERED ||
                fulfilmentStatus == FulfilmentStatus.PICKED_UP

            val paidAmount = PricingEngine.round2(amountReceived.coerceAtLeast(0.0))
            val batch = db.batch()

            val invoiceMap = mapOf(
                "userId" to uid,
                "invoiceNumber" to invoiceNumber,
                "invoiceDateMillis" to invoiceDateMillis,
                "customerId" to customer.id,
                "customerName" to customer.name.take(120),
                "shopName" to customer.shopName.take(140),
                "customerMobile" to customer.mobile.take(30),
                "customerAddress" to customer.address.take(300),
                "items" to items.map { it.toFirestoreMap() },
                "subtotal" to totals.subtotal,
                "discountAmount" to totals.discountAmount,
                "deliveryCharges" to totals.deliveryCharges,
                "otherCharges" to totals.otherCharges,
                "grandTotal" to totals.grandTotal,
                "totalCost" to totals.totalCost,
                "previousOutstanding" to PricingEngine.round2(customer.outstandingBalance),
                "amountPaid" to paidAmount,
                "balanceDue" to totals.balanceDue,
                "closingOutstanding" to totals.closingOutstanding,
                "paymentStatus" to totals.paymentStatus.name,
                "fulfilmentType" to fulfilmentType.name,
                "fulfilmentStatus" to fulfilmentStatus.name,
                "deliveryAddress" to deliveryAddress.trim().take(300),
                "fulfilmentDateMillis" to fulfilmentDateMillis.coerceAtLeast(0L),
                "fulfilmentNotes" to fulfilmentNotes.trim().take(300),
                "stockDeducted" to shouldDeductStock,
                "version" to 1L,
                "notes" to invoiceNotes.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(invoiceRef, invoiceMap)

            // Increment invoice sequence
            val settingsRef = db.collection("settings").document(uid)
            batch.update(
                settingsRef,
                mapOf(
                    "nextInvoiceSeq" to (seq + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Update customer financials
            val custRef = db.collection("customers").document(customer.id)
            val newPurchases = PricingEngine.round2(customer.totalPurchases + totals.grandTotal)
            val newPayments = PricingEngine.round2(customer.totalPayments + paidAmount)
            val newLastPayment = if (paidAmount > 0.0) paymentDateMillis else customer.lastPaymentDateMillis
            batch.update(
                custRef,
                mapOf(
                    "openingBalance" to customer.openingBalance,
                    "totalPurchases" to newPurchases,
                    "totalPayments" to newPayments,
                    "totalCredits" to customer.totalCredits,
                    "outstandingBalance" to totals.closingOutstanding,
                    "lastPaymentDateMillis" to newLastPayment,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Ledger entry for invoice purchase
            val balanceAfterInvoice = PricingEngine.round2(customer.outstandingBalance + totals.grandTotal)
            val invLedgerRef = db.collection("customer_ledgers").document()
            batch.set(
                invLedgerRef,
                mapOf(
                    "userId" to uid,
                    "customerId" to customer.id,
                    "customerName" to customer.name.take(120),
                    "entryType" to LedgerEntryType.INVOICE.name,
                    "referenceId" to invoiceRef.id,
                    "referenceNumber" to invoiceNumber,
                    "debitAmount" to totals.grandTotal,
                    "creditAmount" to 0.0,
                    "balanceAfter" to balanceAfterInvoice,
                    "entryDateMillis" to invoiceDateMillis,
                    "notes" to "Wholesale bill (${items.size} items)",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Optional initial payment record + ledger entry
            if (paidAmount > 0.0) {
                val payRef = db.collection("payments").document()
                batch.set(
                    payRef,
                    mapOf(
                        "userId" to uid,
                        "customerId" to customer.id,
                        "customerName" to customer.name.take(120),
                        "invoiceId" to invoiceRef.id,
                        "invoiceNumber" to invoiceNumber,
                        "amount" to paidAmount,
                        "paymentMethod" to paymentMethod.name,
                        "transactionId" to transactionId.trim().take(120),
                        "paymentDateMillis" to paymentDateMillis,
                        "notes" to paymentNotes.trim().take(300),
                        "idempotencyKey" to "inv_${invoiceRef.id}_init",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val payLedgerRef = db.collection("customer_ledgers").document()
                batch.set(
                    payLedgerRef,
                    mapOf(
                        "userId" to uid,
                        "customerId" to customer.id,
                        "customerName" to customer.name.take(120),
                        "entryType" to LedgerEntryType.PAYMENT.name,
                        "referenceId" to payRef.id,
                        "referenceNumber" to invoiceNumber,
                        "debitAmount" to 0.0,
                        "creditAmount" to paidAmount,
                        "balanceAfter" to totals.closingOutstanding,
                        "entryDateMillis" to paymentDateMillis + 1L,
                        "notes" to "Payment via ${paymentMethod.label}${if (transactionId.isNotBlank()) " ($transactionId)" else ""}",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Stock deduction
            if (shouldDeductStock) {
                val qtyByProduct = items.groupBy { it.productId }.mapValues { (_, list) -> list.sumOf { it.quantity } }
                val prodMap = productsSnapshot.associateBy { it.id }
                for ((productId, qty) in qtyByProduct) {
                    val prod = prodMap[productId] ?: continue
                    val newStock = PricingEngine.round2(prod.currentStock - qty)
                    batch.update(
                        db.collection("products").document(productId),
                        mapOf(
                            "currentStock" to newStock,
                            "purchaseCost" to prod.purchaseCost,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val txRef = db.collection("inventory_transactions").document()
                    batch.set(
                        txRef,
                        mapOf(
                            "userId" to uid,
                            "productId" to productId,
                            "productName" to prod.name.take(140),
                            "transactionType" to InventoryTransactionType.SALE_DEDUCTION.name,
                            "quantityDelta" to -PricingEngine.round2(qty),
                            "stockAfter" to newStock,
                            "unitCost" to prod.purchaseCost,
                            "referenceId" to invoiceRef.id,
                            "notes" to "Invoice $invoiceNumber",
                            "transactionDateMillis" to invoiceDateMillis,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            // Audit log
            val auditRef = db.collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "entityType" to "INVOICE",
                    "entityId" to invoiceRef.id,
                    "action" to "CREATE",
                    "summary" to "Created $invoiceNumber for ${customer.shopName.ifBlank { customer.name }} | Total ₹${totals.grandTotal} | Paid ₹$paidAmount",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()

            val createdInvoice = Invoice(
                id = invoiceRef.id,
                userId = uid,
                invoiceNumber = invoiceNumber,
                invoiceDateMillis = invoiceDateMillis,
                customerId = customer.id,
                customerName = customer.name,
                shopName = customer.shopName,
                customerMobile = customer.mobile,
                customerAddress = customer.address,
                items = items,
                subtotal = totals.subtotal,
                discountAmount = totals.discountAmount,
                deliveryCharges = totals.deliveryCharges,
                otherCharges = totals.otherCharges,
                grandTotal = totals.grandTotal,
                totalCost = totals.totalCost,
                previousOutstanding = PricingEngine.round2(customer.outstandingBalance),
                amountPaid = paidAmount,
                balanceDue = totals.balanceDue,
                closingOutstanding = totals.closingOutstanding,
                paymentStatus = totals.paymentStatus.name,
                fulfilmentType = fulfilmentType.name,
                fulfilmentStatus = fulfilmentStatus.name,
                deliveryAddress = deliveryAddress.trim(),
                fulfilmentDateMillis = fulfilmentDateMillis,
                fulfilmentNotes = fulfilmentNotes.trim(),
                stockDeducted = shouldDeductStock,
                version = 1L,
                notes = invoiceNotes.trim()
            )
            Result.success(createdInvoice)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun editSavedInvoice(
        original: Invoice,
        customer: Customer,
        newItems: List<InvoiceLineItem>,
        productsSnapshot: List<Product>,
        discountAmount: Double,
        deliveryCharges: Double,
        otherCharges: Double,
        fulfilmentType: FulfilmentType,
        fulfilmentStatus: FulfilmentStatus,
        deliveryAddress: String,
        fulfilmentDateMillis: Long,
        fulfilmentNotes: String,
        notes: String
    ): Result<Invoice> {
        val path = "invoices/${original.id}"
        return try {
            val uid = requireUserId()
            require(original.id.isNotBlank()) { "Invoice ID required" }
            require(original.paymentStatus != PaymentStatus.CANCELLED.name) {
                "Cancelled invoices cannot be edited"
            }
            require(newItems.isNotEmpty() && newItems.size <= 100) { "Bill must contain 1 to 100 items" }

            val totals = PricingEngine.calculateBillTotals(
                items = newItems,
                discountAmount = discountAmount,
                deliveryCharges = deliveryCharges,
                otherCharges = otherCharges,
                previousOutstanding = original.previousOutstanding,
                amountReceived = original.amountPaid
            )

            val deltaGrandTotal = PricingEngine.round2(totals.grandTotal - original.grandTotal)
            val newCustomerPurchases = PricingEngine.round2((customer.totalPurchases + deltaGrandTotal).coerceAtLeast(0.0))
            val newCustomerOutstanding = PricingEngine.round2(customer.outstandingBalance + deltaGrandTotal)

            val batch = db.batch()
            val invRef = db.collection("invoices").document(original.id)
            val newVersion = original.version + 1L
            batch.update(
                invRef,
                mapOf(
                    "items" to newItems.map { it.toFirestoreMap() },
                    "subtotal" to totals.subtotal,
                    "discountAmount" to totals.discountAmount,
                    "deliveryCharges" to totals.deliveryCharges,
                    "otherCharges" to totals.otherCharges,
                    "grandTotal" to totals.grandTotal,
                    "totalCost" to totals.totalCost,
                    "amountPaid" to original.amountPaid,
                    "balanceDue" to totals.balanceDue,
                    "closingOutstanding" to totals.closingOutstanding,
                    "paymentStatus" to totals.paymentStatus.name,
                    "fulfilmentType" to fulfilmentType.name,
                    "fulfilmentStatus" to fulfilmentStatus.name,
                    "deliveryAddress" to deliveryAddress.trim().take(300),
                    "fulfilmentDateMillis" to fulfilmentDateMillis.coerceAtLeast(0L),
                    "fulfilmentNotes" to fulfilmentNotes.trim().take(300),
                    "stockDeducted" to original.stockDeducted,
                    "version" to newVersion,
                    "notes" to notes.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (deltaGrandTotal != 0.0) {
                batch.update(
                    db.collection("customers").document(customer.id),
                    mapOf(
                        "openingBalance" to customer.openingBalance,
                        "totalPurchases" to newCustomerPurchases,
                        "totalPayments" to customer.totalPayments,
                        "totalCredits" to customer.totalCredits,
                        "outstandingBalance" to newCustomerOutstanding,
                        "lastPaymentDateMillis" to customer.lastPaymentDateMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val ledgerRef = db.collection("customer_ledgers").document()
                batch.set(
                    ledgerRef,
                    mapOf(
                        "userId" to uid,
                        "customerId" to customer.id,
                        "customerName" to customer.name.take(120),
                        "entryType" to LedgerEntryType.BILL_EDIT.name,
                        "referenceId" to original.id,
                        "referenceNumber" to original.invoiceNumber,
                        "debitAmount" to deltaGrandTotal.coerceAtLeast(0.0),
                        "creditAmount" to (-deltaGrandTotal).coerceAtLeast(0.0),
                        "balanceAfter" to newCustomerOutstanding,
                        "entryDateMillis" to System.currentTimeMillis(),
                        "notes" to "Bill edited (v$newVersion): prev ₹${original.grandTotal} -> ₹${totals.grandTotal}",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (original.stockDeducted) {
                val oldQty = original.items.groupBy { it.productId }.mapValues { (_, l) -> l.sumOf { it.quantity } }
                val newQty = newItems.groupBy { it.productId }.mapValues { (_, l) -> l.sumOf { it.quantity } }
                val allProductIds = (oldQty.keys + newQty.keys).distinct()
                val prodMap = productsSnapshot.associateBy { it.id }
                val now = System.currentTimeMillis()
                for (pid in allProductIds) {
                    val prod = prodMap[pid] ?: continue
                    val oldQ = oldQty[pid] ?: 0.0
                    val newQ = newQty[pid] ?: 0.0
                    val stockDelta = PricingEngine.round2(oldQ - newQ)
                    if (stockDelta != 0.0) {
                        val updatedStock = PricingEngine.round2(prod.currentStock + stockDelta)
                        batch.update(
                            db.collection("products").document(pid),
                            mapOf(
                                "currentStock" to updatedStock,
                                "purchaseCost" to prod.purchaseCost,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batch.set(
                            db.collection("inventory_transactions").document(),
                            mapOf(
                                "userId" to uid,
                                "productId" to pid,
                                "productName" to prod.name.take(140),
                                "transactionType" to InventoryTransactionType.BILL_EDIT_ADJUST.name,
                                "quantityDelta" to stockDelta,
                                "stockAfter" to updatedStock,
                                "unitCost" to prod.purchaseCost,
                                "referenceId" to original.id,
                                "notes" to "Edited ${original.invoiceNumber} (v$newVersion)",
                                "transactionDateMillis" to now,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }

            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "userId" to uid,
                    "entityType" to "INVOICE",
                    "entityId" to original.id,
                    "action" to "EDIT_V$newVersion",
                    "summary" to "Edited ${original.invoiceNumber}: ₹${original.grandTotal} -> ₹${totals.grandTotal}",
                    "previousSnapshot" to "v${original.version} | Total=₹${original.grandTotal} | Items=${original.items.size}".take(2000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                original.copy(
                    items = newItems,
                    subtotal = totals.subtotal,
                    discountAmount = totals.discountAmount,
                    deliveryCharges = totals.deliveryCharges,
                    otherCharges = totals.otherCharges,
                    grandTotal = totals.grandTotal,
                    totalCost = totals.totalCost,
                    balanceDue = totals.balanceDue,
                    closingOutstanding = totals.closingOutstanding,
                    paymentStatus = totals.paymentStatus.name,
                    fulfilmentType = fulfilmentType.name,
                    fulfilmentStatus = fulfilmentStatus.name,
                    deliveryAddress = deliveryAddress.trim(),
                    fulfilmentDateMillis = fulfilmentDateMillis,
                    fulfilmentNotes = fulfilmentNotes.trim(),
                    version = newVersion,
                    notes = notes.trim()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelInvoice(
        invoice: Invoice,
        customer: Customer?,
        productsSnapshot: List<Product>
    ): Result<Unit> {
        val path = "invoices/${invoice.id}"
        return try {
            val uid = requireUserId()
            require(invoice.paymentStatus != PaymentStatus.CANCELLED.name) { "Invoice is already cancelled" }

            val batch = db.batch()
            batch.update(
                db.collection("invoices").document(invoice.id),
                mapOf(
                    "amountPaid" to invoice.amountPaid,
                    "balanceDue" to 0.0,
                    "closingOutstanding" to invoice.closingOutstanding,
                    "paymentStatus" to PaymentStatus.CANCELLED.name,
                    "fulfilmentStatus" to FulfilmentStatus.CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (customer != null) {
                val newPurchases = PricingEngine.round2((customer.totalPurchases - invoice.grandTotal).coerceAtLeast(0.0))
                val newOutstanding = PricingEngine.round2(customer.outstandingBalance - invoice.grandTotal)
                batch.update(
                    db.collection("customers").document(customer.id),
                    mapOf(
                        "openingBalance" to customer.openingBalance,
                        "totalPurchases" to newPurchases,
                        "totalPayments" to customer.totalPayments,
                        "totalCredits" to customer.totalCredits,
                        "outstandingBalance" to newOutstanding,
                        "lastPaymentDateMillis" to customer.lastPaymentDateMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("customer_ledgers").document(),
                    mapOf(
                        "userId" to uid,
                        "customerId" to customer.id,
                        "customerName" to customer.name.take(120),
                        "entryType" to LedgerEntryType.BILL_CANCEL.name,
                        "referenceId" to invoice.id,
                        "referenceNumber" to invoice.invoiceNumber,
                        "debitAmount" to 0.0,
                        "creditAmount" to invoice.grandTotal,
                        "balanceAfter" to newOutstanding,
                        "entryDateMillis" to System.currentTimeMillis(),
                        "notes" to "Cancelled invoice ${invoice.invoiceNumber}",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (invoice.stockDeducted) {
                val qtyByProduct = invoice.items.groupBy { it.productId }.mapValues { (_, l) -> l.sumOf { it.quantity } }
                val prodMap = productsSnapshot.associateBy { it.id }
                val now = System.currentTimeMillis()
                for ((pid, qty) in qtyByProduct) {
                    val prod = prodMap[pid] ?: continue
                    val restored = PricingEngine.round2(prod.currentStock + qty)
                    batch.update(
                        db.collection("products").document(pid),
                        mapOf(
                            "currentStock" to restored,
                            "purchaseCost" to prod.purchaseCost,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.set(
                        db.collection("inventory_transactions").document(),
                        mapOf(
                            "userId" to uid,
                            "productId" to pid,
                            "productName" to prod.name.take(140),
                            "transactionType" to InventoryTransactionType.CANCEL_RESTORE.name,
                            "quantityDelta" to PricingEngine.round2(qty),
                            "stockAfter" to restored,
                            "unitCost" to prod.purchaseCost,
                            "referenceId" to invoice.id,
                            "notes" to "Restored on cancelling ${invoice.invoiceNumber}",
                            "transactionDateMillis" to now,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "userId" to uid,
                    "entityType" to "INVOICE",
                    "entityId" to invoice.id,
                    "action" to "CANCEL",
                    "summary" to "Cancelled ${invoice.invoiceNumber} (₹${invoice.grandTotal}); stock restored=${invoice.stockDeducted}",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFulfilmentStatus(
        invoice: Invoice,
        newStatus: FulfilmentStatus,
        productsSnapshot: List<Product>,
        notes: String
    ): Result<Unit> {
        val path = "invoices/${invoice.id}"
        return try {
            val uid = requireUserId()
            require(invoice.paymentStatus != PaymentStatus.CANCELLED.name) { "Cannot update cancelled bill" }
            val deductNow = !invoice.stockDeducted &&
                (newStatus == FulfilmentStatus.DELIVERED || newStatus == FulfilmentStatus.PICKED_UP)

            val batch = db.batch()
            val now = System.currentTimeMillis()
            batch.update(
                db.collection("invoices").document(invoice.id),
                mapOf(
                    "fulfilmentStatus" to newStatus.name,
                    "fulfilmentDateMillis" to now,
                    "fulfilmentNotes" to notes.trim().take(300),
                    "stockDeducted" to (invoice.stockDeducted || deductNow),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (deductNow) {
                val qtyByProduct = invoice.items.groupBy { it.productId }.mapValues { (_, l) -> l.sumOf { it.quantity } }
                val prodMap = productsSnapshot.associateBy { it.id }
                for ((pid, qty) in qtyByProduct) {
                    val prod = prodMap[pid] ?: continue
                    val updatedStock = PricingEngine.round2(prod.currentStock - qty)
                    batch.update(
                        db.collection("products").document(pid),
                        mapOf(
                            "currentStock" to updatedStock,
                            "purchaseCost" to prod.purchaseCost,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.set(
                        db.collection("inventory_transactions").document(),
                        mapOf(
                            "userId" to uid,
                            "productId" to pid,
                            "productName" to prod.name.take(140),
                            "transactionType" to InventoryTransactionType.SALE_DEDUCTION.name,
                            "quantityDelta" to -PricingEngine.round2(qty),
                            "stockAfter" to updatedStock,
                            "unitCost" to prod.purchaseCost,
                            "referenceId" to invoice.id,
                            "notes" to "Deducted on fulfilment (${newStatus.label}) for ${invoice.invoiceNumber}",
                            "transactionDateMillis" to now,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordPayment(
        customer: Customer,
        invoice: Invoice?,
        amount: Double,
        paymentMethod: PaymentMethod,
        transactionId: String,
        paymentDateMillis: Long,
        notes: String,
        existingPayments: List<PaymentRecord>,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<Unit> {
        var path = "payments"
        return try {
            val uid = requireUserId()
            val cleanAmount = PricingEngine.round2(amount)
            require(cleanAmount > 0.0) { "Payment amount must be greater than ₹0" }
            val cleanTxnId = transactionId.trim().take(120)

            // Prevent duplicate payment entry
            if (existingPayments.any { it.idempotencyKey == idempotencyKey }) {
                return Result.failure(IllegalStateException("Duplicate payment submission prevented."))
            }
            if (cleanTxnId.isNotBlank() && existingPayments.any {
                    it.customerId == customer.id && it.transactionId.equals(cleanTxnId, ignoreCase = true)
                }
            ) {
                return Result.failure(
                    IllegalStateException("A payment with Transaction ID '$cleanTxnId' already exists for this customer.")
                )
            }

            val batch = db.batch()
            val payRef = db.collection("payments").document()
            path = payRef.path
            batch.set(
                payRef,
                mapOf(
                    "userId" to uid,
                    "customerId" to customer.id,
                    "customerName" to customer.name.take(120),
                    "invoiceId" to (invoice?.id ?: ""),
                    "invoiceNumber" to (invoice?.invoiceNumber ?: "General Balance"),
                    "amount" to cleanAmount,
                    "paymentMethod" to paymentMethod.name,
                    "transactionId" to cleanTxnId,
                    "paymentDateMillis" to paymentDateMillis,
                    "notes" to notes.trim().take(300),
                    "idempotencyKey" to idempotencyKey.take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val newOutstanding = PricingEngine.round2(customer.outstandingBalance - cleanAmount)
            val newTotalPayments = PricingEngine.round2(customer.totalPayments + cleanAmount)
            batch.update(
                db.collection("customers").document(customer.id),
                mapOf(
                    "openingBalance" to customer.openingBalance,
                    "totalPurchases" to customer.totalPurchases,
                    "totalPayments" to newTotalPayments,
                    "totalCredits" to customer.totalCredits,
                    "outstandingBalance" to newOutstanding,
                    "lastPaymentDateMillis" to maxOf(customer.lastPaymentDateMillis, paymentDateMillis),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (invoice != null && invoice.paymentStatus != PaymentStatus.CANCELLED.name) {
                val newPaid = PricingEngine.round2(invoice.amountPaid + cleanAmount)
                val newDue = PricingEngine.round2((invoice.grandTotal - newPaid).coerceAtLeast(0.0))
                val newStatus = when {
                    newDue <= 0.01 -> PaymentStatus.PAID
                    newPaid > 0.0 -> PaymentStatus.PARTIALLY_PAID
                    else -> PaymentStatus.UNPAID
                }
                batch.update(
                    db.collection("invoices").document(invoice.id),
                    mapOf(
                        "amountPaid" to newPaid,
                        "balanceDue" to newDue,
                        "closingOutstanding" to newOutstanding,
                        "paymentStatus" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                db.collection("customer_ledgers").document(),
                mapOf(
                    "userId" to uid,
                    "customerId" to customer.id,
                    "customerName" to customer.name.take(120),
                    "entryType" to LedgerEntryType.PAYMENT.name,
                    "referenceId" to payRef.id,
                    "referenceNumber" to (invoice?.invoiceNumber ?: cleanTxnId.ifBlank { "PMT" }),
                    "debitAmount" to 0.0,
                    "creditAmount" to cleanAmount,
                    "balanceAfter" to newOutstanding,
                    "entryDateMillis" to paymentDateMillis,
                    "notes" to "Received via ${paymentMethod.label}${if (notes.isNotBlank()) " - $notes" else ""}".take(400),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "userId" to uid,
                    "entityType" to "PAYMENT",
                    "entityId" to payRef.id,
                    "action" to "RECORD",
                    "summary" to "Recorded ₹$cleanAmount (${paymentMethod.label}) from ${customer.shopName.ifBlank { customer.name }}",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun postCreditAdjustmentOrOpeningBalance(
        customer: Customer,
        isOpeningBalanceUpdate: Boolean,
        amount: Double,
        notes: String
    ): Result<Unit> {
        val path = "customers/${customer.id}"
        return try {
            val uid = requireUserId()
            val cleanAmount = PricingEngine.round2(amount)
            require(cleanAmount != 0.0) { "Amount cannot be zero" }
            val now = System.currentTimeMillis()
            val batch = db.batch()

            if (isOpeningBalanceUpdate) {
                val delta = PricingEngine.round2(cleanAmount - customer.openingBalance)
                val newOutstanding = PricingEngine.round2(customer.outstandingBalance + delta)
                batch.update(
                    db.collection("customers").document(customer.id),
                    mapOf(
                        "openingBalance" to cleanAmount,
                        "totalPurchases" to customer.totalPurchases,
                        "totalPayments" to customer.totalPayments,
                        "totalCredits" to customer.totalCredits,
                        "outstandingBalance" to newOutstanding,
                        "lastPaymentDateMillis" to customer.lastPaymentDateMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("customer_ledgers").document(),
                    mapOf(
                        "userId" to uid,
                        "customerId" to customer.id,
                        "customerName" to customer.name.take(120),
                        "entryType" to LedgerEntryType.OPENING_BALANCE.name,
                        "referenceId" to customer.id,
                        "referenceNumber" to customer.customerCode,
                        "debitAmount" to delta.coerceAtLeast(0.0),
                        "creditAmount" to (-delta).coerceAtLeast(0.0),
                        "balanceAfter" to newOutstanding,
                        "entryDateMillis" to now,
                        "notes" to (notes.ifBlank { "Opening balance adjusted to ₹$cleanAmount" }).take(400),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                require(cleanAmount > 0.0) { "Credit adjustment must be greater than ₹0" }
                val newCredits = PricingEngine.round2(customer.totalCredits + cleanAmount)
                val newOutstanding = PricingEngine.round2(customer.outstandingBalance - cleanAmount)
                batch.update(
                    db.collection("customers").document(customer.id),
                    mapOf(
                        "openingBalance" to customer.openingBalance,
                        "totalPurchases" to customer.totalPurchases,
                        "totalPayments" to customer.totalPayments,
                        "totalCredits" to newCredits,
                        "outstandingBalance" to newOutstanding,
                        "lastPaymentDateMillis" to customer.lastPaymentDateMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("customer_ledgers").document(),
                    mapOf(
                        "userId" to uid,
                        "customerId" to customer.id,
                        "customerName" to customer.name.take(120),
                        "entryType" to LedgerEntryType.CREDIT_ADJUSTMENT.name,
                        "referenceId" to customer.id,
                        "referenceNumber" to "CR-${now % 10000}",
                        "debitAmount" to 0.0,
                        "creditAmount" to cleanAmount,
                        "balanceAfter" to newOutstanding,
                        "entryDateMillis" to now,
                        "notes" to (notes.ifBlank { "Authorized credit / rebate adjustment" }).take(400),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "userId" to uid,
                    "entityType" to "LEDGER",
                    "entityId" to customer.id,
                    "action" to if (isOpeningBalanceUpdate) "OPENING_BALANCE" else "CREDIT_ADJUSTMENT",
                    "summary" to "Updated ledger for ${customer.shopName.ifBlank { customer.name }}: ₹$cleanAmount ($notes)",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
