package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.Customer
import com.example.data.CustomerPrice
import com.example.data.InvoiceLineItem
import com.example.data.PaymentStatus
import com.example.data.PricingEngine
import com.example.data.Product
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Sumit Stores", appName)
    }

    @Test
    fun `end to end customer pricing billing partial payment and ledger balance workflow`() {
        // 1. Customer with Opening Balance ₹5,000 and Credit Limit ₹20,000
        val customer = Customer(
            id = "cust_abc",
            customerCode = "CUST-001",
            name = "Ramesh",
            shopName = "ABC Grocery Store",
            openingBalance = 5000.0,
            creditLimit = 20000.0,
            outstandingBalance = 5000.0
        )

        // 2. Product: Fortune Sunflower Oil (1 Litre), Cost ₹122, Default Price ₹140
        val oilProduct = Product(
            id = "prod_oil",
            name = "Fortune Sunflower Oil (1 Litre)",
            brand = "Fortune",
            category = "Cooking Oil",
            unit = "Litre",
            purchaseCost = 122.0,
            defaultSellingPrice = 140.0,
            currentStock = 100.0
        )

        // Customer-specific price: ₹137, Bulk 20+ @ ₹134
        val customPrice = CustomerPrice(
            customerId = "cust_abc",
            productId = "prod_oil",
            customPrice = 137.0,
            bulkMinQty = 20.0,
            bulkPrice = 134.0
        )

        val resolved10 = PricingEngine.resolveUnitPrice(oilProduct, customPrice, 10.0)
        assertEquals(137.0, resolved10.unitPrice, 0.001)
        assertEquals("CUSTOM", resolved10.source)

        val resolved25 = PricingEngine.resolveUnitPrice(oilProduct, customPrice, 25.0)
        assertEquals(134.0, resolved25.unitPrice, 0.001)
        assertEquals("BULK", resolved25.source)

        // 3. Create bill with 10 Litres @ ₹137 + ₹50 delivery, partial payment ₹500
        val lineItem = InvoiceLineItem(
            productId = oilProduct.id,
            productName = oilProduct.name,
            brand = oilProduct.brand,
            unit = oilProduct.unit,
            quantity = 10.0,
            unitPrice = resolved10.unitPrice,
            purchaseCost = oilProduct.purchaseCost,
            lineTotal = PricingEngine.round2(10.0 * resolved10.unitPrice),
            priceSource = resolved10.source
        )

        val totals = PricingEngine.calculateBillTotals(
            items = listOf(lineItem),
            discountAmount = 20.0,
            deliveryCharges = 50.0,
            otherCharges = 0.0,
            previousOutstanding = customer.outstandingBalance,
            amountReceived = 500.0
        )

        // Subtotal = 1370, Grand Total = 1370 - 20 + 50 = 1400
        assertEquals(1370.0, totals.subtotal, 0.001)
        assertEquals(1400.0, totals.grandTotal, 0.001)
        assertEquals(900.0, totals.balanceDue, 0.001)
        assertEquals(PaymentStatus.PARTIALLY_PAID, totals.paymentStatus)
        // Closing Outstanding = 5000 + 1400 - 500 = 5900
        assertEquals(5900.0, totals.closingOutstanding, 0.001)
        // Gross Profit = (1370 - 20) - (10 * 122) = 1350 - 1220 = 130
        assertEquals(130.0, totals.grossProfit, 0.001)

        // 4. Subsequent ledger closing formula check with ₹1,000 more payment and ₹100 credit
        val closingAfterMorePayments = PricingEngine.calculateClosingLedgerBalance(
            openingBalance = 5000.0,
            newPurchases = 1400.0,
            verifiedPayments = 500.0 + 1000.0,
            applicableCredits = 100.0
        )
        assertEquals(4800.0, closingAfterMorePayments, 0.001)

        // 5. INR & DD/MM/YYYY format check
        assertTrue(Formatters.inr(5900.0).contains("5,900.00"))
        val parsed = Formatters.parseDDMMYYYY("29/11/2026")
        assertTrue(parsed != null)
        assertEquals("29/11/2026", Formatters.dateDDMMYYYY(parsed!!))
    }
}
