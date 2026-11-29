package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.BusinessSettings
import com.example.data.Customer
import com.example.data.CustomerLedgerEntry
import com.example.data.FulfilmentStatus
import com.example.data.FulfilmentType
import com.example.data.Invoice
import com.example.data.LedgerEntryType
import com.example.data.PaymentStatus
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfAndShareHelper {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val GREEN_PRIMARY = 0xFF0D4A2E.toInt()
    private const val GREEN_LIGHT_BG = 0xFFECFDF5.toInt()
    private const val SLATE_DARK = 0xFF0F1F17.toInt()
    private const val SLATE_MUTED = 0xFF4B6355.toInt()
    private const val BORDER_COLOR = 0xFFD1DDD5.toInt()

    fun generateInvoicePdf(
        context: Context,
        invoice: Invoice,
        settings: BusinessSettings
    ): File {
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val safeNum = invoice.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Invoice_${safeNum}.pdf")

        val doc = PdfDocument()
        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFBBF7D0.toInt()
            textSize = 9.5f
        }
        val whiteBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GREEN_PRIMARY
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_DARK
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_DARK
            textSize = 9.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_MUTED
            textSize = 9f
        }
        val rightBoldPaint = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightTextPaint = Paint(textPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply {
            color = BORDER_COLOR
            strokeWidth = 1f
        }
        val headerBgPaint = Paint().apply { color = GREEN_PRIMARY }
        val lightBgPaint = Paint().apply { color = GREEN_LIGHT_BG }

        // Header banner
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 96f, headerBgPaint)
        canvas.drawText(settings.businessName.ifBlank { "SUMIT STORES" }, MARGIN, 34f, titlePaint)
        canvas.drawText(
            settings.tagline.ifBlank { "WHOLESALE GROCERY SUPPLIER" },
            MARGIN,
            49f,
            subtitlePaint
        )
        canvas.drawText("Phone: ${settings.phone}  |  ${settings.address}", MARGIN, 66f, whiteBodyPaint)
        if (settings.gstin.isNotBlank()) {
            canvas.drawText("GSTIN: ${settings.gstin}", MARGIN, 80f, whiteBodyPaint)
        }

        val invRightPaint = Paint(titlePaint).apply {
            textAlign = Paint.Align.RIGHT
            textSize = 15f
        }
        val invSubRightPaint = Paint(whiteBodyPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("TAX / WHOLESALE INVOICE", PAGE_WIDTH - MARGIN, 34f, invRightPaint)
        canvas.drawText("Invoice #: ${invoice.invoiceNumber}", PAGE_WIDTH - MARGIN, 52f, invSubRightPaint)
        canvas.drawText(
            "Date: ${Formatters.dateDDMMYYYY(invoice.invoiceDateMillis)}",
            PAGE_WIDTH - MARGIN,
            66f,
            invSubRightPaint
        )
        canvas.drawText(
            "Status: ${PaymentStatus.fromRaw(invoice.paymentStatus).label}",
            PAGE_WIDTH - MARGIN,
            80f,
            invSubRightPaint
        )

        var y = 118f

        // Customer & Fulfilment Card
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 76f, lightBgPaint)
        canvas.drawText("BILL TO", MARGIN + 10f, y + 16f, headingPaint)
        canvas.drawText(
            "${invoice.shopName.ifBlank { invoice.customerName }} (${invoice.customerName})",
            MARGIN + 10f,
            y + 32f,
            boldPaint
        )
        canvas.drawText("Mobile: ${invoice.customerMobile}", MARGIN + 10f, y + 46f, textPaint)
        canvas.drawText(
            "Address: ${invoice.customerAddress.take(54)}",
            MARGIN + 10f,
            y + 60f,
            mutedPaint
        )

        val rightColX = PAGE_WIDTH / 2f + 20f
        canvas.drawText("FULFILMENT", rightColX, y + 16f, headingPaint)
        canvas.drawText(
            FulfilmentType.fromRaw(invoice.fulfilmentType).label,
            rightColX,
            y + 32f,
            boldPaint
        )
        canvas.drawText(
            "Status: ${FulfilmentStatus.fromRaw(invoice.fulfilmentStatus).label}",
            rightColX,
            y + 46f,
            textPaint
        )
        if (invoice.deliveryAddress.isNotBlank()) {
            canvas.drawText(
                "Drop: ${invoice.deliveryAddress.take(36)}",
                rightColX,
                y + 60f,
                mutedPaint
            )
        }

        y += 96f

        // Table Header
        fun drawTableHeader(c: Canvas, topY: Float): Float {
            c.drawRect(MARGIN, topY, PAGE_WIDTH - MARGIN, topY + 24f, headerBgPaint)
            val thPaint = Paint(boldPaint).apply { color = Color.WHITE; textSize = 9.5f }
            val thRight = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }
            c.drawText("PRODUCT", MARGIN + 8f, topY + 16f, thPaint)
            c.drawText("QUANTITY", 340f, topY + 16f, thRight)
            c.drawText("UNIT PRICE", 440f, topY + 16f, thRight)
            c.drawText("TOTAL", PAGE_WIDTH - MARGIN - 8f, topY + 16f, thRight)
            return topY + 28f
        }

        y = drawTableHeader(canvas, y)

        for (item in invoice.items) {
            if (y > PAGE_HEIGHT - 180f) {
                doc.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
                page = doc.startPage(pageInfo)
                canvas = page.canvas
                y = drawTableHeader(canvas, MARGIN)
            }
            val title = if (item.brand.isNotBlank()) "${item.productName} (${item.brand})" else item.productName
            canvas.drawText(title.take(38), MARGIN + 8f, y + 12f, boldPaint)
            canvas.drawText("${Formatters.qty(item.quantity)} ${item.unit}", 340f, y + 12f, rightTextPaint)
            canvas.drawText(Formatters.inr(item.unitPrice), 440f, y + 12f, rightTextPaint)
            canvas.drawText(Formatters.inr(item.lineTotal), PAGE_WIDTH - MARGIN - 8f, y + 12f, rightBoldPaint)
            y += 20f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 4f
        }

        y += 12f
        if (y > PAGE_HEIGHT - 190f) {
            doc.finishPage(page)
            pageNum++
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            page = doc.startPage(pageInfo)
            canvas = page.canvas
            y = MARGIN
        }

        // Totals + QR Code side by side
        val summaryStartX = 320f
        val valX = PAGE_WIDTH - MARGIN - 4f

        if (settings.includeQrOnInvoice) {
            canvas.drawText("PAYMENT DETAILS", MARGIN, y + 12f, headingPaint)
            canvas.drawText("UPI ID: ${settings.upiId}", MARGIN, y + 28f, boldPaint)
            canvas.drawText("Payee: ${settings.accountHolderName}", MARGIN, y + 42f, textPaint)
            if (settings.qrImageUri.isNotBlank()) {
                try {
                    val qrFile = File(settings.qrImageUri)
                    if (qrFile.exists()) {
                        val bmp = BitmapFactory.decodeFile(qrFile.absolutePath)
                        if (bmp != null) {
                            val dst = Rect(MARGIN.toInt(), (y + 50f).toInt(), (MARGIN + 92f).toInt(), (y + 142f).toInt())
                            canvas.drawBitmap(bmp, null, dst, null)
                            bmp.recycle()
                        }
                    }
                } catch (_: Exception) { }
            }
        }

        fun drawSummaryRow(label: String, value: String, bold: Boolean = false) {
            val lp = if (bold) boldPaint else textPaint
            val rp = if (bold) rightBoldPaint else rightTextPaint
            canvas.drawText(label, summaryStartX, y + 12f, lp)
            canvas.drawText(value, valX, y + 12f, rp)
            y += 17f
        }

        drawSummaryRow("Subtotal:", Formatters.inr(invoice.subtotal))
        if (invoice.discountAmount > 0.0) {
            drawSummaryRow("Discount:", "-${Formatters.inr(invoice.discountAmount)}")
        }
        if (invoice.deliveryCharges > 0.0) {
            drawSummaryRow("Delivery Charges:", Formatters.inr(invoice.deliveryCharges))
        }
        if (invoice.otherCharges > 0.0) {
            drawSummaryRow("Other Charges:", Formatters.inr(invoice.otherCharges))
        }
        canvas.drawLine(summaryStartX, y, valX, y, linePaint)
        y += 4f
        drawSummaryRow("Grand Total:", Formatters.inr(invoice.grandTotal), bold = true)
        drawSummaryRow("Previous Outstanding:", Formatters.inr(invoice.previousOutstanding))
        drawSummaryRow("Amount Received:", Formatters.inr(invoice.amountPaid))
        canvas.drawRect(summaryStartX - 6f, y, valX + 4f, y + 22f, lightBgPaint)
        canvas.drawText("Total Outstanding Balance:", summaryStartX, y + 15f, headingPaint)
        canvas.drawText(
            Formatters.inr(invoice.closingOutstanding),
            valX,
            y + 15f,
            Paint(headingPaint).apply { textAlign = Paint.Align.RIGHT }
        )

        canvas.drawText(
            "Thank you for your wholesale business with ${settings.businessName.ifBlank { "SUMIT STORES" }}.",
            MARGIN,
            PAGE_HEIGHT - 28f,
            mutedPaint
        )

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateStatementPdf(
        context: Context,
        customer: Customer,
        entries: List<CustomerLedgerEntry>,
        settings: BusinessSettings
    ): File {
        val dir = File(context.cacheDir, "statements").apply { mkdirs() }
        val safeCode = customer.customerCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "Statement_${safeCode}.pdf")

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        val headerBg = Paint().apply { color = GREEN_PRIMARY }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 9.5f }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_DARK; textSize = 9.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SLATE_DARK; textSize = 9f }
        val rightPaint = Paint(textPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightBold = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply { color = BORDER_COLOR; strokeWidth = 1f }

        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 84f, headerBg)
        canvas.drawText("${settings.businessName} - ACCOUNT STATEMENT", MARGIN, 32f, titlePaint)
        canvas.drawText("Customer: ${customer.shopName.ifBlank { customer.name }} (${customer.customerCode})  |  Ph: ${customer.mobile}", MARGIN, 52f, subPaint)
        canvas.drawText("Generated: ${Formatters.dateDDMMYYYY(System.currentTimeMillis())}  |  Closing Balance: ${Formatters.inr(customer.outstandingBalance)}", MARGIN, 68f, subPaint)

        var y = 104f
        canvas.drawText("Opening Balance: ${Formatters.inr(customer.openingBalance)}   |   Purchases: ${Formatters.inr(customer.totalPurchases)}   |   Payments: ${Formatters.inr(customer.totalPayments)}   |   Credits: ${Formatters.inr(customer.totalCredits)}", MARGIN, y, boldPaint)
        y += 18f

        fun drawHeader(c: Canvas, topY: Float): Float {
            c.drawRect(MARGIN, topY, PAGE_WIDTH - MARGIN, topY + 22f, headerBg)
            val th = Paint(boldPaint).apply { color = Color.WHITE }
            val thr = Paint(th).apply { textAlign = Paint.Align.RIGHT }
            c.drawText("DATE", MARGIN + 6f, topY + 15f, th)
            c.drawText("PARTICULARS", MARGIN + 72f, topY + 15f, th)
            c.drawText("DEBIT (+)", 375f, topY + 15f, thr)
            c.drawText("CREDIT (-)", 455f, topY + 15f, thr)
            c.drawText("BALANCE", PAGE_WIDTH - MARGIN - 6f, topY + 15f, thr)
            return topY + 26f
        }

        y = drawHeader(canvas, y)
        for (entry in entries.sortedBy { it.entryDateMillis }) {
            if (y > PAGE_HEIGHT - 48f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = drawHeader(canvas, MARGIN)
            }
            val desc = "${LedgerEntryType.fromRaw(entry.entryType).label} ${entry.referenceNumber}".trim()
            canvas.drawText(Formatters.dateDDMMYYYY(entry.entryDateMillis), MARGIN + 6f, y + 12f, textPaint)
            canvas.drawText(desc.take(32), MARGIN + 72f, y + 12f, textPaint)
            canvas.drawText(if (entry.debitAmount > 0) Formatters.inr(entry.debitAmount) else "—", 375f, y + 12f, rightPaint)
            canvas.drawText(if (entry.creditAmount > 0) Formatters.inr(entry.creditAmount) else "—", 455f, y + 12f, rightPaint)
            canvas.drawText(Formatters.inr(entry.balanceAfter), PAGE_WIDTH - MARGIN - 6f, y + 12f, rightBold)
            y += 18f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 3f
        }

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateReportPdf(
        context: Context,
        title: String,
        lines: List<Pair<String, String>>,
        settings: BusinessSettings
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "SumitStores_Report_${System.currentTimeMillis()}.pdf")
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        val headerBg = Paint().apply { color = GREEN_PRIMARY }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 16f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 9.5f }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SLATE_DARK; textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightPaint = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply { color = BORDER_COLOR; strokeWidth = 1f }

        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 74f, headerBg)
        canvas.drawText("${settings.businessName} — $title", MARGIN, 32f, titlePaint)
        canvas.drawText("Generated: ${Formatters.dateTimeDDMMYYYY(System.currentTimeMillis())}", MARGIN, 52f, subPaint)

        var y = 98f
        for ((k, v) in lines) {
            if (y > PAGE_HEIGHT - 44f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN
            }
            canvas.drawText(k.take(48), MARGIN, y + 12f, boldPaint)
            canvas.drawText(v, PAGE_WIDTH - MARGIN, y + 12f, rightPaint)
            y += 18f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 6f
        }
        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun getShareUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun sharePdfFile(context: Context, file: File, subject: String, text: String) {
        val uri = getShareUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    fun shareTextOrWhatsApp(context: Context, phone: String, message: String) {
        val cleanPhone = phone.filter { it.isDigit() }.let {
            if (it.length == 10) "91$it" else it
        }
        val waIntent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("https://wa.me/$cleanPhone?text=${Uri.encode(message)}")
        }
        try {
            if (cleanPhone.isNotBlank()) {
                context.startActivity(waIntent)
                return
            }
        } catch (_: Exception) { }

        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        context.startActivity(Intent.createChooser(fallback, "Share via"))
    }

    fun printPdfFile(context: Context, file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination?.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }

    fun copyFileToUri(context: Context, source: File, destinationUri: Uri): Boolean {
        return try {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                FileInputStream(source).use { inp -> inp.copyTo(out) }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun writeTextToUri(context: Context, text: String, destinationUri: Uri): Boolean {
        return try {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
