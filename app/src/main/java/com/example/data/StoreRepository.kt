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

class StoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Owner must be signed in with Google before accessing Sumit Stores data.")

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

    fun observeSettings(): Flow<BusinessSettings> = flow {
        val uid = requireUserId()
        val path = "settings/$uid"
        emitAll(
            db.collection("settings").document(uid)
                .snapshots()
                .map { doc ->
                    if (doc.exists()) {
                        doc.toObject(BusinessSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: BusinessSettings(userId = uid)
                    } else {
                        BusinessSettings(userId = uid)
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val exceptionToLog = fsError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeCustomers(): Flow<List<Customer>> =
        observeCollection("customers") { docs ->
            docs.mapNotNull {
                it.toObject(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedBy { it.shopName.ifBlank { it.name }.lowercase() }
        }

    fun observeProducts(): Flow<List<Product>> =
        observeCollection("products") { docs ->
            docs.mapNotNull {
                it.toObject(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedBy { it.name.lowercase() }
        }

    fun observeCategories(): Flow<List<CategoryItem>> =
        observeCollection("categories") { docs ->
            docs.mapNotNull {
                it.toObject(CategoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedBy { it.sortOrder }
        }

    fun observeCustomerPrices(): Flow<List<CustomerPrice>> =
        observeCollection("customer_prices") { docs ->
            docs.mapNotNull {
                it.toObject(CustomerPrice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        }

    fun observeInventoryTransactions(): Flow<List<InventoryTransaction>> =
        observeCollection("inventory_transactions") { docs ->
            docs.mapNotNull {
                it.toObject(InventoryTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedByDescending { it.transactionDateMillis }
        }

    fun observeAuditLogs(): Flow<List<AuditLogEntry>> =
        observeCollection("audit_logs") { docs ->
            docs.mapNotNull {
                it.toObject(AuditLogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    suspend fun ensureOwnerBootstrapped(): Result<Unit> {
        var path = "admin_users"
        return try {
            val user = auth.currentUser ?: error("Owner must be signed in")
            val uid = user.uid
            val adminRef = db.collection("admin_users").document(uid)
            path = adminRef.path
            val adminSnap = adminRef.get().await()
            val email = (user.email ?: "owner@sumitstores.local").take(200)
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Sumit Stores Owner").take(120)
            if (!adminSnap.exists()) {
                adminRef.set(
                    mapOf(
                        "userId" to uid,
                        "email" to email,
                        "displayName" to displayName,
                        "role" to "OWNER",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                adminRef.update(
                    mapOf(
                        "email" to email,
                        "displayName" to displayName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val settingsRef = db.collection("settings").document(uid)
            path = settingsRef.path
            val settingsSnap = settingsRef.get().await()
            if (!settingsSnap.exists()) {
                settingsRef.set(
                    mapOf(
                        "userId" to uid,
                        "businessName" to "SUMIT STORES",
                        "tagline" to "WHOLESALE GROCERY SUPPLIER",
                        "phone" to "+91 98765 43210",
                        "address" to "Wholesale Grain & FMCG Market Yard",
                        "gstin" to "",
                        "upiId" to "sumitstores@upi",
                        "accountHolderName" to "Sumit Stores",
                        "qrImageUri" to "",
                        "includeQrOnInvoice" to true,
                        "stockDeductionPolicy" to StockDeductionPolicy.ON_SAVE.name,
                        "invoicePrefix" to "SS",
                        "nextInvoiceSeq" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(settings: BusinessSettings): Result<Unit> {
        var path = "settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("settings").document(uid)
            path = ref.path
            val snap = ref.get().await()
            val cleanName = settings.businessName.trim().ifBlank { "SUMIT STORES" }.take(120)
            val cleanTagline = settings.tagline.trim().take(160)
            val cleanPhone = settings.phone.trim().take(40)
            val cleanAddress = settings.address.trim().take(300)
            val cleanGstin = settings.gstin.trim().take(40)
            val cleanUpi = settings.upiId.trim().take(120)
            val cleanHolder = settings.accountHolderName.trim().take(120)
            val cleanQr = settings.qrImageUri.trim().take(500)
            val cleanPrefix = settings.invoicePrefix.trim().ifBlank { "SS" }.take(20)
            val seq = settings.nextInvoiceSeq.coerceAtLeast(1L)

            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "businessName" to cleanName,
                        "tagline" to cleanTagline,
                        "phone" to cleanPhone,
                        "address" to cleanAddress,
                        "gstin" to cleanGstin,
                        "upiId" to cleanUpi,
                        "accountHolderName" to cleanHolder,
                        "qrImageUri" to cleanQr,
                        "includeQrOnInvoice" to settings.includeQrOnInvoice,
                        "stockDeductionPolicy" to settings.stockDeductionPolicy,
                        "invoicePrefix" to cleanPrefix,
                        "nextInvoiceSeq" to seq,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "businessName" to cleanName,
                        "tagline" to cleanTagline,
                        "phone" to cleanPhone,
                        "address" to cleanAddress,
                        "gstin" to cleanGstin,
                        "upiId" to cleanUpi,
                        "accountHolderName" to cleanHolder,
                        "qrImageUri" to cleanQr,
                        "includeQrOnInvoice" to settings.includeQrOnInvoice,
                        "stockDeductionPolicy" to settings.stockDeductionPolicy,
                        "invoicePrefix" to cleanPrefix,
                        "nextInvoiceSeq" to seq,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCustomer(customer: Customer, existingCount: Int = 0): Result<String> {
        var path = "customers"
        return try {
            val uid = requireUserId()
            val name = customer.name.trim().take(120)
            val mobile = customer.mobile.trim().take(30)
            require(name.isNotBlank()) { "Customer name is required" }
            require(mobile.isNotBlank()) { "Mobile number is required" }

            val isNew = customer.id.isBlank()
            val ref = if (isNew) {
                db.collection("customers").document()
            } else {
                db.collection("customers").document(customer.id)
            }
            path = ref.path
            val code = customer.customerCode.trim()
                .ifBlank { "CUST-${(existingCount + 1).toString().padStart(3, '0')}" }
                .take(40)
            val shopName = customer.shopName.trim().take(140)
            val address = customer.address.trim().take(300)
            val notes = customer.notes.trim().take(500)
            val opening = PricingEngine.round2(customer.openingBalance)
            val creditLimit = PricingEngine.round2(customer.creditLimit.coerceAtLeast(0.0))

            if (isNew) {
                val batch = db.batch()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "customerCode" to code,
                        "name" to name,
                        "shopName" to shopName,
                        "mobile" to mobile,
                        "address" to address,
                        "openingBalance" to opening,
                        "creditLimit" to creditLimit,
                        "totalPurchases" to 0.0,
                        "totalPayments" to 0.0,
                        "totalCredits" to 0.0,
                        "outstandingBalance" to opening,
                        "lastPaymentDateMillis" to 0L,
                        "notes" to notes,
                        "archived" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (opening != 0.0) {
                    val ledgerRef = db.collection("customer_ledgers").document()
                    batch.set(
                        ledgerRef,
                        mapOf(
                            "userId" to uid,
                            "customerId" to ref.id,
                            "customerName" to name,
                            "entryType" to LedgerEntryType.OPENING_BALANCE.name,
                            "referenceId" to ref.id,
                            "referenceNumber" to code,
                            "debitAmount" to opening.coerceAtLeast(0.0),
                            "creditAmount" to (-opening).coerceAtLeast(0.0),
                            "balanceAfter" to opening,
                            "entryDateMillis" to System.currentTimeMillis(),
                            "notes" to "Initial opening balance",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            } else {
                ref.update(
                    mapOf(
                        "customerCode" to code,
                        "name" to name,
                        "shopName" to shopName,
                        "mobile" to mobile,
                        "address" to address,
                        "creditLimit" to creditLimit,
                        "notes" to notes,
                        "archived" to customer.archived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun archiveOrDeleteCustomer(customer: Customer, deletePermanently: Boolean): Result<Unit> {
        val path = "customers/${customer.id}"
        return try {
            requireUserId()
            require(customer.id.isNotBlank()) { "Customer ID required" }
            val ref = db.collection("customers").document(customer.id)
            if (deletePermanently) {
                require(customer.totalPurchases == 0.0 && customer.outstandingBalance == 0.0) {
                    "Cannot permanently delete a customer with purchase or balance history. Archive instead."
                }
                ref.delete().await()
            } else {
                ref.update(
                    mapOf(
                        "archived" to !customer.archived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveProduct(product: Product): Result<String> {
        var path = "products"
        return try {
            val uid = requireUserId()
            val name = product.name.trim().take(140)
            require(name.isNotBlank()) { "Product name is required" }
            val brand = product.brand.trim().take(100)
            val category = product.category.trim().ifBlank { "Other Grocery Items" }.take(80)
            val unit = product.unit.trim().ifBlank { "Kilogram" }.take(40)
            val purchaseCost = PricingEngine.round2(product.purchaseCost.coerceAtLeast(0.0))
            val sellingPrice = PricingEngine.round2(product.defaultSellingPrice.coerceAtLeast(0.0))
            val stock = PricingEngine.round2(product.currentStock)
            val minAlert = PricingEngine.round2(product.minStockAlert.coerceAtLeast(0.0))
            val moq = PricingEngine.round2(product.minOrderQuantity.coerceAtLeast(1.0))
            val imageUri = product.imageUri.trim().take(500)

            val isNew = product.id.isBlank()
            val ref = if (isNew) db.collection("products").document() else db.collection("products").document(product.id)
            path = ref.path

            if (isNew) {
                val batch = db.batch()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "name" to name,
                        "brand" to brand,
                        "category" to category,
                        "unit" to unit,
                        "purchaseCost" to purchaseCost,
                        "defaultSellingPrice" to sellingPrice,
                        "currentStock" to stock,
                        "minStockAlert" to minAlert,
                        "minOrderQuantity" to moq,
                        "imageUri" to imageUri,
                        "archived" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (stock != 0.0) {
                    val txRef = db.collection("inventory_transactions").document()
                    batch.set(
                        txRef,
                        mapOf(
                            "userId" to uid,
                            "productId" to ref.id,
                            "productName" to name,
                            "transactionType" to InventoryTransactionType.PURCHASE.name,
                            "quantityDelta" to stock,
                            "stockAfter" to stock,
                            "unitCost" to purchaseCost,
                            "referenceId" to ref.id,
                            "notes" to "Initial opening stock",
                            "transactionDateMillis" to System.currentTimeMillis(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            } else {
                ref.update(
                    mapOf(
                        "name" to name,
                        "brand" to brand,
                        "category" to category,
                        "unit" to unit,
                        "purchaseCost" to purchaseCost,
                        "defaultSellingPrice" to sellingPrice,
                        "currentStock" to stock,
                        "minStockAlert" to minAlert,
                        "minOrderQuantity" to moq,
                        "imageUri" to imageUri,
                        "archived" to product.archived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun archiveOrDeleteProduct(product: Product, deletePermanently: Boolean): Result<Unit> {
        val path = "products/${product.id}"
        return try {
            requireUserId()
            require(product.id.isNotBlank()) { "Product ID required" }
            val ref = db.collection("products").document(product.id)
            if (deletePermanently) {
                ref.delete().await()
            } else {
                ref.update(
                    mapOf(
                        "archived" to !product.archived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adjustProductStock(
        product: Product,
        quantityDelta: Double,
        transactionType: InventoryTransactionType,
        unitCost: Double,
        notes: String
    ): Result<Unit> {
        val path = "products/${product.id}"
        return try {
            val uid = requireUserId()
            require(product.id.isNotBlank()) { "Product ID required" }
            require(quantityDelta != 0.0) { "Quantity change must be non-zero" }

            val newStock = PricingEngine.round2(product.currentStock + quantityDelta)
            val safeCost = PricingEngine.round2(unitCost.coerceAtLeast(0.0))
            val batch = db.batch()
            val prodRef = db.collection("products").document(product.id)
            batch.update(
                prodRef,
                mapOf(
                    "currentStock" to newStock,
                    "purchaseCost" to safeCost,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val txRef = db.collection("inventory_transactions").document()
            batch.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "productId" to product.id,
                    "productName" to product.name.take(140),
                    "transactionType" to transactionType.name,
                    "quantityDelta" to PricingEngine.round2(quantityDelta),
                    "stockAfter" to newStock,
                    "unitCost" to safeCost,
                    "referenceId" to product.id,
                    "notes" to notes.trim().take(300),
                    "transactionDateMillis" to System.currentTimeMillis(),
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

    suspend fun saveCustomerPrice(price: CustomerPrice): Result<Unit> {
        val docId = "${price.customerId}_${price.productId}"
        val path = "customer_prices/$docId"
        return try {
            val uid = requireUserId()
            require(price.customerId.isNotBlank() && price.productId.isNotBlank()) {
                "Customer and product must be selected"
            }
            val ref = db.collection("customer_prices").document(docId)
            val snap = ref.get().await()
            val customPrice = PricingEngine.round2(price.customPrice.coerceAtLeast(0.0))
            val discount = PricingEngine.round2(price.discountPercent.coerceIn(0.0, 100.0))
            val bulkMin = PricingEngine.round2(price.bulkMinQty.coerceAtLeast(0.0))
            val bulkPrice = PricingEngine.round2(price.bulkPrice.coerceAtLeast(0.0))
            val notes = price.notes.trim().take(200)

            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "customerId" to price.customerId,
                        "productId" to price.productId,
                        "customPrice" to customPrice,
                        "discountPercent" to discount,
                        "bulkMinQty" to bulkMin,
                        "bulkPrice" to bulkPrice,
                        "notes" to notes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "customPrice" to customPrice,
                        "discountPercent" to discount,
                        "bulkMinQty" to bulkMin,
                        "bulkPrice" to bulkPrice,
                        "notes" to notes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomerPrice(priceId: String): Result<Unit> {
        val path = "customer_prices/$priceId"
        return try {
            requireUserId()
            require(priceId.isNotBlank()) { "Price ID required" }
            db.collection("customer_prices").document(priceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCustomCategory(name: String, sortOrder: Long): Result<Unit> {
        var path = "categories"
        return try {
            val uid = requireUserId()
            val clean = name.trim().take(80)
            require(clean.isNotBlank()) { "Category name cannot be empty" }
            val ref = db.collection("categories").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "name" to clean,
                    "description" to "",
                    "sortOrder" to sortOrder.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
