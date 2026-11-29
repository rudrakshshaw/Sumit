package com.example.data

import kotlin.math.roundToLong

data class ResolvedPrice(
    val unitPrice: Double,
    val source: String // DEFAULT, CUSTOM, DISCOUNT, BULK, MANUAL
)

data class BillTotals(
    val subtotal: Double,
    val discountAmount: Double,
    val deliveryCharges: Double,
    val otherCharges: Double,
    val grandTotal: Double,
    val totalCost: Double,
    val balanceDue: Double,
    val closingOutstanding: Double,
    val paymentStatus: PaymentStatus,
    val grossProfit: Double
)

object PricingEngine {

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun resolveUnitPrice(
        product: Product,
        customerPrice: CustomerPrice?,
        quantity: Double
    ): ResolvedPrice {
        if (customerPrice != null) {
            if (customerPrice.bulkMinQty > 0.0 &&
                quantity >= customerPrice.bulkMinQty &&
                customerPrice.bulkPrice > 0.0
            ) {
                return ResolvedPrice(round2(customerPrice.bulkPrice), "BULK")
            }
            if (customerPrice.customPrice > 0.0) {
                return ResolvedPrice(round2(customerPrice.customPrice), "CUSTOM")
            }
            if (customerPrice.discountPercent > 0.0) {
                val discounted = product.defaultSellingPrice * (1.0 - customerPrice.discountPercent / 100.0)
                return ResolvedPrice(round2(discounted.coerceAtLeast(0.0)), "DISCOUNT")
            }
        }
        return ResolvedPrice(round2(product.defaultSellingPrice), "DEFAULT")
    }

    fun calculateBillTotals(
        items: List<InvoiceLineItem>,
        discountAmount: Double,
        deliveryCharges: Double,
        otherCharges: Double,
        previousOutstanding: Double,
        amountReceived: Double
    ): BillTotals {
        val subtotal = round2(items.sumOf { it.lineTotal })
        val safeDiscount = round2(discountAmount.coerceIn(0.0, subtotal))
        val safeDelivery = round2(deliveryCharges.coerceAtLeast(0.0))
        val safeOther = round2(otherCharges.coerceAtLeast(0.0))
        val grandTotal = round2((subtotal - safeDiscount + safeDelivery + safeOther).coerceAtLeast(0.0))
        val totalCost = round2(items.sumOf { it.purchaseCost * it.quantity })
        val paid = round2(amountReceived.coerceAtLeast(0.0))
        val balanceDue = round2((grandTotal - paid).coerceAtLeast(0.0))
        val closingOutstanding = round2(previousOutstanding + grandTotal - paid)
        val status = when {
            grandTotal <= 0.0 -> PaymentStatus.PAID
            paid >= grandTotal - 0.01 -> PaymentStatus.PAID
            paid > 0.0 -> PaymentStatus.PARTIALLY_PAID
            else -> PaymentStatus.UNPAID
        }
        val grossProfit = round2((subtotal - safeDiscount) - totalCost)
        return BillTotals(
            subtotal = subtotal,
            discountAmount = safeDiscount,
            deliveryCharges = safeDelivery,
            otherCharges = safeOther,
            grandTotal = grandTotal,
            totalCost = totalCost,
            balanceDue = balanceDue,
            closingOutstanding = closingOutstanding,
            paymentStatus = status,
            grossProfit = grossProfit
        )
    }

    fun calculateClosingLedgerBalance(
        openingBalance: Double,
        newPurchases: Double,
        verifiedPayments: Double,
        applicableCredits: Double
    ): Double = round2(openingBalance + newPurchases - verifiedPayments - applicableCredits)
}
