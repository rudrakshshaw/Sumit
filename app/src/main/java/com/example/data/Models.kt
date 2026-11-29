package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    CASH("Cash"),
    BANK_TRANSFER("Bank Transfer"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

enum class PaymentStatus(val label: String) {
    PAID("Paid"),
    PARTIALLY_PAID("Partially Paid"),
    UNPAID("Unpaid"),
    OVERDUE("Overdue"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

enum class FulfilmentType(val label: String) {
    DELIVERY("Home/Shop Delivery"),
    PICKUP("Self Pickup");

    companion object {
        fun fromRaw(raw: String?): FulfilmentType =
            entries.firstOrNull { it.name == raw } ?: DELIVERY
    }
}

enum class FulfilmentStatus(val label: String) {
    PENDING("Pending"),
    DISPATCHED("Dispatched"),
    READY_FOR_PICKUP("Ready for Pickup"),
    DELIVERED("Delivered"),
    PICKED_UP("Picked Up"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): FulfilmentStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class StockDeductionPolicy(val label: String) {
    ON_SAVE("Deduct stock when bill is saved"),
    ON_FULFILMENT("Deduct stock when delivered / picked up");

    companion object {
        fun fromRaw(raw: String?): StockDeductionPolicy =
            entries.firstOrNull { it.name == raw } ?: ON_SAVE
    }
}

enum class LedgerEntryType(val label: String) {
    OPENING_BALANCE("Opening Balance"),
    INVOICE("New Purchase"),
    PAYMENT("Payment Received"),
    CREDIT_ADJUSTMENT("Credit / Discount"),
    BILL_EDIT("Bill Edit Adjustment"),
    BILL_CANCEL("Bill Cancelled");

    companion object {
        fun fromRaw(raw: String?): LedgerEntryType =
            entries.firstOrNull { it.name == raw } ?: INVOICE
    }
}

enum class InventoryTransactionType(val label: String) {
    PURCHASE("Stock Purchase"),
    SALE_DEDUCTION("Bill Stock Deduction"),
    ADJUSTMENT("Manual Adjustment"),
    CANCEL_RESTORE("Bill Cancel Restore"),
    BILL_EDIT_ADJUST("Bill Edit Adjustment");

    companion object {
        fun fromRaw(raw: String?): InventoryTransactionType =
            entries.firstOrNull { it.name == raw } ?: ADJUSTMENT
    }
}

enum class ProductUnit(val label: String) {
    KILOGRAM("Kilogram"),
    GRAM("Gram"),
    LITRE("Litre"),
    MILLILITRE("Millilitre"),
    PACKET("Packet"),
    BOX("Box"),
    PIECE("Piece"),
    BAG("Bag"),
    CARTON("Carton");

    companion object {
        val allLabels: List<String> = entries.map { it.label }
    }
}

object DefaultCategories {
    val list: List<String> = listOf(
        "Rice and Grains",
        "Pulses and Dal",
        "Flour and Atta",
        "Cooking Oil",
        "Sugar and Salt",
        "Spices and Masala",
        "Biscuits and Snacks",
        "Tea and Coffee",
        "Beverages",
        "Dairy Products",
        "Cleaning Products",
        "Personal Care",
        "Other Grocery Items"
    )
}

@Keep
@IgnoreExtraProperties
data class AdminUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "OWNER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusinessSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "SUMIT STORES",
    val tagline: String = "WHOLESALE GROCERY SUPPLIER",
    val phone: String = "+91 98765 43210",
    val address: String = "Wholesale Grain & FMCG Market Yard",
    val gstin: String = "",
    val upiId: String = "sumitstores@upi",
    val accountHolderName: String = "Sumit Stores",
    val qrImageUri: String = "",
    val includeQrOnInvoice: Boolean = true,
    val stockDeductionPolicy: String = StockDeductionPolicy.ON_SAVE.name,
    val invoicePrefix: String = "SS",
    val nextInvoiceSeq: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CategoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerCode: String = "",
    val name: String = "",
    val shopName: String = "",
    val mobile: String = "",
    val address: String = "",
    val openingBalance: Double = 0.0,
    val creditLimit: Double = 0.0,
    val totalPurchases: Double = 0.0,
    val totalPayments: Double = 0.0,
    val totalCredits: Double = 0.0,
    val outstandingBalance: Double = 0.0,
    val lastPaymentDateMillis: Long = 0L,
    val notes: String = "",
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val availableCredit: Double
        get() = if (creditLimit <= 0.0) 0.0 else (creditLimit - outstandingBalance)
    val creditLimitExceeded: Boolean
        get() = creditLimit > 0.0 && outstandingBalance > creditLimit
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val brand: String = "",
    val category: String = "Other Grocery Items",
    val unit: String = "Kilogram",
    val purchaseCost: Double = 0.0,
    val defaultSellingPrice: Double = 0.0,
    val currentStock: Double = 0.0,
    val minStockAlert: Double = 10.0,
    val minOrderQuantity: Double = 1.0,
    val imageUri: String = "",
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val stockValue: Double
        get() = (currentStock.coerceAtLeast(0.0)) * purchaseCost
    val lowStock: Boolean
        get() = currentStock > 0.0 && currentStock <= minStockAlert
    val outOfStock: Boolean
        get() = currentStock <= 0.0
}

@Keep
@IgnoreExtraProperties
data class CustomerPrice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val productId: String = "",
    val customPrice: Double = 0.0,
    val discountPercent: Double = 0.0,
    val bulkMinQty: Double = 0.0,
    val bulkPrice: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InvoiceLineItem(
    val productId: String = "",
    val productName: String = "",
    val brand: String = "",
    val unit: String = "",
    val quantity: Double = 0.0,
    val unitPrice: Double = 0.0,
    val purchaseCost: Double = 0.0,
    val lineTotal: Double = 0.0,
    val priceSource: String = "DEFAULT" // DEFAULT, CUSTOM, DISCOUNT, BULK, MANUAL
)

@Keep
@IgnoreExtraProperties
data class Invoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val invoiceNumber: String = "",
    val invoiceDateMillis: Long = 0L,
    val customerId: String = "",
    val customerName: String = "",
    val shopName: String = "",
    val customerMobile: String = "",
    val customerAddress: String = "",
    val items: List<InvoiceLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val deliveryCharges: Double = 0.0,
    val otherCharges: Double = 0.0,
    val grandTotal: Double = 0.0,
    val totalCost: Double = 0.0,
    val previousOutstanding: Double = 0.0,
    val amountPaid: Double = 0.0,
    val balanceDue: Double = 0.0,
    val closingOutstanding: Double = 0.0,
    val paymentStatus: String = PaymentStatus.UNPAID.name,
    val fulfilmentType: String = FulfilmentType.DELIVERY.name,
    val fulfilmentStatus: String = FulfilmentStatus.PENDING.name,
    val deliveryAddress: String = "",
    val fulfilmentDateMillis: Long = 0L,
    val fulfilmentNotes: String = "",
    val stockDeducted: Boolean = false,
    val version: Long = 1L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val grossProfit: Double
        get() = grandTotal - deliveryCharges - otherCharges - totalCost
}

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val transactionId: String = "",
    val paymentDateMillis: Long = 0L,
    val notes: String = "",
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomerLedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val entryType: String = LedgerEntryType.INVOICE.name,
    val referenceId: String = "",
    val referenceNumber: String = "",
    val debitAmount: Double = 0.0,
    val creditAmount: Double = 0.0,
    val balanceAfter: Double = 0.0,
    val entryDateMillis: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InventoryTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productId: String = "",
    val productName: String = "",
    val transactionType: String = InventoryTransactionType.PURCHASE.name,
    val quantityDelta: Double = 0.0,
    val stockAfter: Double = 0.0,
    val unitCost: Double = 0.0,
    val referenceId: String = "",
    val notes: String = "",
    val transactionDateMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val action: String = "",
    val summary: String = "",
    val previousSnapshot: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
