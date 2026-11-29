package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuditLogEntry
import com.example.data.BillingLedgerRepository
import com.example.data.BusinessSettings
import com.example.data.CategoryItem
import com.example.data.Customer
import com.example.data.CustomerLedgerEntry
import com.example.data.CustomerPrice
import com.example.data.DefaultCategories
import com.example.data.FulfilmentStatus
import com.example.data.FulfilmentType
import com.example.data.InventoryTransaction
import com.example.data.InventoryTransactionType
import com.example.data.Invoice
import com.example.data.InvoiceLineItem
import com.example.data.PaymentMethod
import com.example.data.PaymentRecord
import com.example.data.PaymentStatus
import com.example.data.PricingEngine
import com.example.data.Product
import com.example.data.StoreRepository
import com.example.data.UiState
import com.example.data.unwrapFirestoreMessage
import com.example.util.Formatters
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StoreSnapshot(
    val settings: BusinessSettings = BusinessSettings(),
    val customers: List<Customer> = emptyList(),
    val products: List<Product> = emptyList(),
    val categories: List<CategoryItem> = emptyList(),
    val customerPrices: List<CustomerPrice> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val ledgerEntries: List<CustomerLedgerEntry> = emptyList(),
    val inventoryTransactions: List<InventoryTransaction> = emptyList(),
    val auditLogs: List<AuditLogEntry> = emptyList()
) {
    val allCategoryNames: List<String>
        get() = (DefaultCategories.list + categories.map { it.name }).distinct()

    val activeCustomers: List<Customer>
        get() = customers.filter { !it.archived }

    val activeProducts: List<Product>
        get() = products.filter { !it.archived }

    val activeInvoices: List<Invoice>
        get() = invoices.filter { it.paymentStatus != PaymentStatus.CANCELLED.name }

    val todayStart: Long get() = Formatters.startOfTodayMillis()
    val monthStart: Long get() = Formatters.startOfMonthMillis()

    val todaysOrdersCount: Int
        get() = activeInvoices.count { it.invoiceDateMillis >= todayStart }

    val todaysSales: Double
        get() = PricingEngine.round2(
            activeInvoices.filter { it.invoiceDateMillis >= todayStart }.sumOf { it.grandTotal }
        )

    val todaysCollected: Double
        get() = PricingEngine.round2(
            payments.filter { it.paymentDateMillis >= todayStart }.sumOf { it.amount }
        )

    val monthlySales: Double
        get() = PricingEngine.round2(
            activeInvoices.filter { it.invoiceDateMillis >= monthStart }.sumOf { it.grandTotal }
        )

    val totalAmountReceived: Double
        get() = PricingEngine.round2(customers.sumOf { it.totalPayments })

    val totalOutstandingPayments: Double
        get() = PricingEngine.round2(customers.sumOf { it.outstandingBalance.coerceAtLeast(0.0) })

    val unpaidBillsCount: Int
        get() = activeInvoices.count {
            it.paymentStatus == PaymentStatus.UNPAID.name || it.paymentStatus == PaymentStatus.OVERDUE.name
        }

    val partiallyPaidBillsCount: Int
        get() = activeInvoices.count { it.paymentStatus == PaymentStatus.PARTIALLY_PAID.name }

    val lowStockProducts: List<Product>
        get() = activeProducts.filter { it.lowStock || it.outOfStock }
}

data class DraftLineItem(
    val productId: String,
    val productName: String,
    val brand: String,
    val unit: String,
    val quantity: Double,
    val unitPrice: Double,
    val purchaseCost: Double,
    val priceSource: String,
    val manualOverride: Boolean = false
) {
    fun toInvoiceLineItem(): InvoiceLineItem = InvoiceLineItem(
        productId = productId,
        productName = productName,
        brand = brand,
        unit = unit,
        quantity = PricingEngine.round2(quantity),
        unitPrice = PricingEngine.round2(unitPrice),
        purchaseCost = PricingEngine.round2(purchaseCost),
        lineTotal = PricingEngine.round2(quantity * unitPrice),
        priceSource = priceSource
    )
}

data class BillDraft(
    val editingInvoice: Invoice? = null,
    val selectedCustomerId: String? = null,
    val lineItems: List<DraftLineItem> = emptyList(),
    val discountText: String = "0",
    val deliveryChargeText: String = "0",
    val otherChargeText: String = "0",
    val amountReceivedText: String = "0",
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val transactionId: String = "",
    val paymentDateText: String = Formatters.dateDDMMYYYY(System.currentTimeMillis()),
    val paymentNotes: String = "",
    val fulfilmentType: FulfilmentType = FulfilmentType.DELIVERY,
    val fulfilmentStatus: FulfilmentStatus = FulfilmentStatus.PENDING,
    val deliveryAddress: String = "",
    val fulfilmentDateText: String = Formatters.dateDDMMYYYY(System.currentTimeMillis()),
    val fulfilmentNotes: String = "",
    val invoiceNotes: String = "",
    val invoiceDateText: String = Formatters.dateDDMMYYYY(System.currentTimeMillis())
)

data class FeedbackMessage(
    val text: String,
    val isError: Boolean = false,
    val id: Long = System.currentTimeMillis()
)

class SumitStoresViewModel(
    private val storeRepo: StoreRepository,
    private val billingRepo: BillingLedgerRepository,
    val currentUserId: String
) : ViewModel() {

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _feedback = MutableStateFlow<FeedbackMessage?>(null)
    val feedback: StateFlow<FeedbackMessage?> = _feedback.asStateFlow()

    private val _billDraft = MutableStateFlow(BillDraft())
    val billDraft: StateFlow<BillDraft> = _billDraft.asStateFlow()

    private val _lastSavedInvoice = MutableStateFlow<Invoice?>(null)
    val lastSavedInvoice: StateFlow<Invoice?> = _lastSavedInvoice.asStateFlow()

    init {
        viewModelScope.launch {
            storeRepo.ensureOwnerBootstrapped()
        }
    }

    private val coreMasterFlow: Flow<StoreSnapshot> = combine(
        storeRepo.observeSettings(),
        storeRepo.observeCustomers(),
        storeRepo.observeProducts(),
        storeRepo.observeCategories(),
        storeRepo.observeCustomerPrices()
    ) { settings, customers, products, categories, prices ->
        StoreSnapshot(
            settings = settings,
            customers = customers,
            products = products,
            categories = categories,
            customerPrices = prices
        )
    }

    private val operationsFlow: Flow<StoreSnapshot> = combine(
        billingRepo.observeInvoices(),
        billingRepo.observePayments(),
        billingRepo.observeLedgerEntries(),
        storeRepo.observeInventoryTransactions(),
        storeRepo.observeAuditLogs()
    ) { invoices, payments, ledgers, invTx, audits ->
        StoreSnapshot(
            invoices = invoices,
            payments = payments,
            ledgerEntries = ledgers,
            inventoryTransactions = invTx,
            auditLogs = audits
        )
    }

    val uiState: StateFlow<UiState<StoreSnapshot>> = combine(coreMasterFlow, operationsFlow) { master, ops ->
        master.copy(
            invoices = ops.invoices,
            payments = ops.payments,
            ledgerEntries = ops.ledgerEntries,
            inventoryTransactions = ops.inventoryTransactions,
            auditLogs = ops.auditLogs
        )
    }
        .map<StoreSnapshot, UiState<StoreSnapshot>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error(error.unwrapFirestoreMessage("Failed to load Sumit Stores data")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun clearFeedback() {
        _feedback.value = null
    }

    fun clearLastSavedInvoice() {
        _lastSavedInvoice.value = null
    }

    private fun postFeedback(text: String, isError: Boolean = false) {
        _feedback.value = FeedbackMessage(text, isError)
    }

    // --- BILL DRAFT ACTIONS ---

    fun resetBillDraft(preselectedCustomerId: String? = null, snapshot: StoreSnapshot? = null) {
        val cust = preselectedCustomerId?.let { id -> snapshot?.customers?.firstOrNull { it.id == id } }
        val today = Formatters.dateDDMMYYYY(System.currentTimeMillis())
        _billDraft.value = BillDraft(
            selectedCustomerId = preselectedCustomerId,
            deliveryAddress = cust?.address ?: "",
            paymentDateText = today,
            fulfilmentDateText = today,
            invoiceDateText = today
        )
    }

    fun selectCustomerForBill(customer: Customer, snapshot: StoreSnapshot) {
        _billDraft.update { draft ->
            val customMap = snapshot.customerPrices
                .filter { it.customerId == customer.id }
                .associateBy { it.productId }
            val prodMap = snapshot.products.associateBy { it.id }
            val repriced = draft.lineItems.map { item ->
                if (item.manualOverride) item
                else {
                    val prod = prodMap[item.productId]
                    if (prod != null) {
                        val resolved = PricingEngine.resolveUnitPrice(prod, customMap[prod.id], item.quantity)
                        item.copy(unitPrice = resolved.unitPrice, priceSource = resolved.source)
                    } else item
                }
            }
            draft.copy(
                selectedCustomerId = customer.id,
                deliveryAddress = draft.deliveryAddress.ifBlank { customer.address },
                lineItems = repriced
            )
        }
    }

    fun addOrIncrementProductInDraft(
        product: Product,
        snapshot: StoreSnapshot,
        deltaQty: Double = product.minOrderQuantity.coerceAtLeast(1.0)
    ) {
        _billDraft.update { draft ->
            val customerId = draft.selectedCustomerId
            val customPrice = if (customerId != null) {
                snapshot.customerPrices.firstOrNull {
                    it.customerId == customerId && it.productId == product.id
                }
            } else null

            val existingIdx = draft.lineItems.indexOfFirst { it.productId == product.id }
            val updated = draft.lineItems.toMutableList()
            if (existingIdx >= 0) {
                val cur = updated[existingIdx]
                val newQty = PricingEngine.round2((cur.quantity + deltaQty).coerceAtLeast(0.0))
                if (newQty <= 0.0) {
                    updated.removeAt(existingIdx)
                } else {
                    val resolved = if (cur.manualOverride) null else PricingEngine.resolveUnitPrice(product, customPrice, newQty)
                    updated[existingIdx] = cur.copy(
                        quantity = newQty,
                        unitPrice = resolved?.unitPrice ?: cur.unitPrice,
                        priceSource = resolved?.source ?: cur.priceSource
                    )
                }
            } else if (deltaQty > 0.0) {
                val resolved = PricingEngine.resolveUnitPrice(product, customPrice, deltaQty)
                updated.add(
                    DraftLineItem(
                        productId = product.id,
                        productName = product.name,
                        brand = product.brand,
                        unit = product.unit,
                        quantity = PricingEngine.round2(deltaQty),
                        unitPrice = resolved.unitPrice,
                        purchaseCost = product.purchaseCost,
                        priceSource = resolved.source
                    )
                )
            }
            draft.copy(lineItems = updated)
        }
    }

    fun updateDraftLineItem(
        productId: String,
        newQty: Double,
        newPrice: Double,
        manualPriceOverride: Boolean,
        snapshot: StoreSnapshot
    ) {
        _billDraft.update { draft ->
            val customerId = draft.selectedCustomerId
            val customPrice = if (customerId != null) {
                snapshot.customerPrices.firstOrNull {
                    it.customerId == customerId && it.productId == productId
                }
            } else null
            val product = snapshot.products.firstOrNull { it.id == productId }
            val updated = draft.lineItems.mapNotNull { item ->
                if (item.productId != productId) item
                else if (newQty <= 0.0) null
                else if (manualPriceOverride) {
                    item.copy(
                        quantity = PricingEngine.round2(newQty),
                        unitPrice = PricingEngine.round2(newPrice.coerceAtLeast(0.0)),
                        priceSource = "MANUAL",
                        manualOverride = true
                    )
                } else {
                    val resolved = product?.let { PricingEngine.resolveUnitPrice(it, customPrice, newQty) }
                    item.copy(
                        quantity = PricingEngine.round2(newQty),
                        unitPrice = resolved?.unitPrice ?: newPrice,
                        priceSource = resolved?.source ?: item.priceSource,
                        manualOverride = false
                    )
                }
            }
            draft.copy(lineItems = updated)
        }
    }

    fun removeDraftItem(productId: String) {
        _billDraft.update { draft ->
            draft.copy(lineItems = draft.lineItems.filterNot { it.productId == productId })
        }
    }

    fun updateDraftFields(transform: (BillDraft) -> BillDraft) {
        _billDraft.update(transform)
    }

    fun loadInvoiceForEdit(invoice: Invoice, snapshot: StoreSnapshot) {
        _billDraft.value = BillDraft(
            editingInvoice = invoice,
            selectedCustomerId = invoice.customerId,
            lineItems = invoice.items.map {
                val liveCost = snapshot.products.firstOrNull { p -> p.id == it.productId }?.purchaseCost ?: it.purchaseCost
                DraftLineItem(
                    productId = it.productId,
                    productName = it.productName,
                    brand = it.brand,
                    unit = it.unit,
                    quantity = it.quantity,
                    unitPrice = it.unitPrice,
                    purchaseCost = liveCost,
                    priceSource = it.priceSource,
                    manualOverride = true
                )
            },
            discountText = Formatters.qty(invoice.discountAmount),
            deliveryChargeText = Formatters.qty(invoice.deliveryCharges),
            otherChargeText = Formatters.qty(invoice.otherCharges),
            amountReceivedText = Formatters.qty(invoice.amountPaid),
            fulfilmentType = FulfilmentType.fromRaw(invoice.fulfilmentType),
            fulfilmentStatus = FulfilmentStatus.fromRaw(invoice.fulfilmentStatus),
            deliveryAddress = invoice.deliveryAddress,
            fulfilmentDateText = Formatters.dateDDMMYYYY(invoice.fulfilmentDateMillis),
            fulfilmentNotes = invoice.fulfilmentNotes,
            invoiceNotes = invoice.notes,
            invoiceDateText = Formatters.dateDDMMYYYY(invoice.invoiceDateMillis)
        )
    }

    fun copyPreviousBillIntoNewDraft(previousInvoice: Invoice, snapshot: StoreSnapshot) {
        val customer = snapshot.customers.firstOrNull { it.id == previousInvoice.customerId }
        val customMap = snapshot.customerPrices
            .filter { it.customerId == previousInvoice.customerId }
            .associateBy { it.productId }
        val prodMap = snapshot.products.associateBy { it.id }

        // Always apply current customer-specific prices when copying a previous bill!
        val repricedItems = previousInvoice.items.mapNotNull { oldItem ->
            val currentProd = prodMap[oldItem.productId]
            if (currentProd != null && !currentProd.archived) {
                val resolved = PricingEngine.resolveUnitPrice(
                    currentProd,
                    customMap[currentProd.id],
                    oldItem.quantity
                )
                DraftLineItem(
                    productId = currentProd.id,
                    productName = currentProd.name,
                    brand = currentProd.brand,
                    unit = currentProd.unit,
                    quantity = oldItem.quantity,
                    unitPrice = resolved.unitPrice,
                    purchaseCost = currentProd.purchaseCost,
                    priceSource = resolved.source,
                    manualOverride = false
                )
            } else null
        }

        val today = Formatters.dateDDMMYYYY(System.currentTimeMillis())
        _billDraft.value = BillDraft(
            editingInvoice = null,
            selectedCustomerId = previousInvoice.customerId,
            lineItems = repricedItems,
            deliveryAddress = customer?.address ?: previousInvoice.deliveryAddress,
            fulfilmentType = FulfilmentType.fromRaw(previousInvoice.fulfilmentType),
            paymentDateText = today,
            fulfilmentDateText = today,
            invoiceDateText = today
        )
        postFeedback("Copied ${previousInvoice.items.size} items with current customer prices")
    }

    // --- MUTATIONS ---

    fun saveBill(snapshot: StoreSnapshot, onSaved: (Invoice) -> Unit = {}) {
        val draft = _billDraft.value
        val customer = snapshot.customers.firstOrNull { it.id == draft.selectedCustomerId }
        if (customer == null) {
            postFeedback("Please select a customer first", isError = true)
            return
        }
        if (draft.lineItems.isEmpty()) {
            postFeedback("Please add at least one product to the bill", isError = true)
            return
        }
        val discount = draft.discountText.toDoubleOrNull() ?: 0.0
        val delivery = draft.deliveryChargeText.toDoubleOrNull() ?: 0.0
        val other = draft.otherChargeText.toDoubleOrNull() ?: 0.0
        val received = draft.amountReceivedText.toDoubleOrNull() ?: 0.0
        val invoiceMillis = Formatters.parseDDMMYYYY(draft.invoiceDateText) ?: System.currentTimeMillis()
        val paymentMillis = Formatters.parseDDMMYYYY(draft.paymentDateText) ?: System.currentTimeMillis()
        val fulfilmentMillis = Formatters.parseDDMMYYYY(draft.fulfilmentDateText) ?: System.currentTimeMillis()
        val lineItems = draft.lineItems.map { it.toInvoiceLineItem() }

        viewModelScope.launch {
            _isMutating.value = true
            val editing = draft.editingInvoice
            val result = if (editing != null) {
                billingRepo.editSavedInvoice(
                    original = editing,
                    customer = customer,
                    newItems = lineItems,
                    productsSnapshot = snapshot.products,
                    discountAmount = discount,
                    deliveryCharges = delivery,
                    otherCharges = other,
                    fulfilmentType = draft.fulfilmentType,
                    fulfilmentStatus = draft.fulfilmentStatus,
                    deliveryAddress = draft.deliveryAddress,
                    fulfilmentDateMillis = fulfilmentMillis,
                    fulfilmentNotes = draft.fulfilmentNotes,
                    notes = draft.invoiceNotes
                )
            } else {
                billingRepo.createInvoice(
                    customer = customer,
                    items = lineItems,
                    productsSnapshot = snapshot.products,
                    settings = snapshot.settings,
                    discountAmount = discount,
                    deliveryCharges = delivery,
                    otherCharges = other,
                    amountReceived = received,
                    paymentMethod = draft.paymentMethod,
                    transactionId = draft.transactionId,
                    paymentDateMillis = paymentMillis,
                    paymentNotes = draft.paymentNotes,
                    fulfilmentType = draft.fulfilmentType,
                    fulfilmentStatus = draft.fulfilmentStatus,
                    deliveryAddress = draft.deliveryAddress,
                    fulfilmentDateMillis = fulfilmentMillis,
                    fulfilmentNotes = draft.fulfilmentNotes,
                    invoiceNotes = draft.invoiceNotes,
                    invoiceDateMillis = invoiceMillis
                )
            }
            _isMutating.value = false
            result.onSuccess { inv ->
                _lastSavedInvoice.value = inv
                resetBillDraft()
                postFeedback("Invoice ${inv.invoiceNumber} saved successfully")
                onSaved(inv)
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to save invoice"), isError = true)
            }
        }
    }

    fun saveCustomer(
        customer: Customer,
        existingCount: Int,
        onSavedId: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = storeRepo.saveCustomer(customer, existingCount)
            _isMutating.value = false
            res.onSuccess { id ->
                postFeedback("Customer ${customer.shopName.ifBlank { customer.name }} saved")
                onSavedId(id)
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to save customer"), isError = true)
            }
        }
    }

    fun archiveOrDeleteCustomer(customer: Customer, deletePermanently: Boolean) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = storeRepo.archiveOrDeleteCustomer(customer, deletePermanently)
            _isMutating.value = false
            res.onSuccess {
                postFeedback(if (deletePermanently) "Customer deleted" else if (customer.archived) "Customer restored" else "Customer archived")
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Action failed"), isError = true)
            }
        }
    }

    fun saveProduct(product: Product, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = storeRepo.saveProduct(product)
            _isMutating.value = false
            res.onSuccess {
                postFeedback("Product ${product.name} saved")
                onSaved()
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to save product"), isError = true)
            }
        }
    }

    fun archiveOrDeleteProduct(product: Product, deletePermanently: Boolean) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = storeRepo.archiveOrDeleteProduct(product, deletePermanently)
            _isMutating.value = false
            res.onSuccess {
                postFeedback(if (deletePermanently) "Product deleted" else if (product.archived) "Product restored" else "Product archived")
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Action failed"), isError = true)
            }
        }
    }

    fun adjustStock(
        product: Product,
        delta: Double,
        type: InventoryTransactionType,
        unitCost: Double,
        notes: String
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = storeRepo.adjustProductStock(product, delta, type, unitCost, notes)
            _isMutating.value = false
            res.onSuccess {
                postFeedback("Stock updated for ${product.name}")
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to update stock"), isError = true)
            }
        }
    }

    fun saveCustomerPrice(price: CustomerPrice) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = storeRepo.saveCustomerPrice(price)
            _isMutating.value = false
            res.onSuccess {
                postFeedback("Custom pricing rule saved")
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to save custom price"), isError = true)
            }
        }
    }

    fun deleteCustomerPrice(priceId: String) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = storeRepo.deleteCustomerPrice(priceId)
            _isMutating.value = false
            res.onSuccess { postFeedback("Custom price removed") }
                .onFailure { err -> postFeedback(err.unwrapFirestoreMessage("Failed to remove price"), isError = true) }
        }
    }

    fun recordPayment(
        customer: Customer,
        invoice: Invoice?,
        amount: Double,
        method: PaymentMethod,
        transactionId: String,
        dateMillis: Long,
        notes: String,
        existingPayments: List<PaymentRecord>,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = billingRepo.recordPayment(
                customer = customer,
                invoice = invoice,
                amount = amount,
                paymentMethod = method,
                transactionId = transactionId,
                paymentDateMillis = dateMillis,
                notes = notes,
                existingPayments = existingPayments
            )
            _isMutating.value = false
            res.onSuccess {
                postFeedback("Payment of ${Formatters.inr(amount)} recorded")
                onSuccess()
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to record payment"), isError = true)
            }
        }
    }

    fun postLedgerAdjustment(
        customer: Customer,
        isOpeningBalanceUpdate: Boolean,
        amount: Double,
        notes: String
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = billingRepo.postCreditAdjustmentOrOpeningBalance(
                customer = customer,
                isOpeningBalanceUpdate = isOpeningBalanceUpdate,
                amount = amount,
                notes = notes
            )
            _isMutating.value = false
            res.onSuccess {
                postFeedback("Ledger updated for ${customer.shopName.ifBlank { customer.name }}")
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to update ledger"), isError = true)
            }
        }
    }

    fun updateFulfilment(
        invoice: Invoice,
        newStatus: FulfilmentStatus,
        productsSnapshot: List<Product>,
        notes: String
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = billingRepo.updateFulfilmentStatus(invoice, newStatus, productsSnapshot, notes)
            _isMutating.value = false
            res.onSuccess {
                postFeedback("${invoice.invoiceNumber} marked ${newStatus.label}")
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to update fulfilment"), isError = true)
            }
        }
    }

    fun cancelInvoice(invoice: Invoice, snapshot: StoreSnapshot) {
        val cust = snapshot.customers.firstOrNull { it.id == invoice.customerId }
        viewModelScope.launch {
            _isMutating.value = true
            val res = billingRepo.cancelInvoice(invoice, cust, snapshot.products)
            _isMutating.value = false
            res.onSuccess {
                postFeedback("Invoice ${invoice.invoiceNumber} cancelled & stock restored")
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to cancel invoice"), isError = true)
            }
        }
    }

    fun saveSettings(settings: BusinessSettings) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = storeRepo.saveSettings(settings)
            _isMutating.value = false
            res.onSuccess {
                postFeedback("Business settings saved")
            }.onFailure { err ->
                postFeedback(err.unwrapFirestoreMessage("Failed to save settings"), isError = true)
            }
        }
    }

    fun addCustomCategory(name: String, nextSortOrder: Long) {
        viewModelScope.launch {
            _isMutating.value = true
            val res = storeRepo.saveCustomCategory(name, nextSortOrder)
            _isMutating.value = false
            res.onSuccess { postFeedback("Category '$name' added") }
                .onFailure { err -> postFeedback(err.unwrapFirestoreMessage("Failed to add category"), isError = true) }
        }
    }
}
