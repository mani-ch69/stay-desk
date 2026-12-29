package com.example.staydesk.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
import android.util.Base64
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.staydesk.data.HotelSession
import com.example.staydesk.data.model.Booking
import com.example.staydesk.data.model.BusinessDetails
import com.example.staydesk.screens.FinanceCalculations
import com.example.staydesk.screens.FinanceSettingsData
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object ReceiptHelper {

    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val PAGE_MARGIN = 36f
    private const val CONTENT_WIDTH = A4_WIDTH - (PAGE_MARGIN * 2f) // 523f
    private const val SAFE_BOTTOM_Y = A4_HEIGHT - 44f // 798f

    data class BillBreakdown(
        val nights: Int,
        val roomQuantity: Int,
        val perNightRent: Double,
        val baseRoomTotal: Double,
        val extraServicesTotal: Double,
        val discount: Double,
        val totalAmount: Double,
        val gstRatePct: Double,
        val halfGstRatePct: Double,
        val gstAmount: Double,
        val taxableValue: Double,
        val cgstAmount: Double,
        val sgstAmount: Double,
        val amountPaid: Double,
        val balanceDue: Double,
        val bookingNumber: String,
        val invoiceNumber: String
    )

    data class GeneratedPdf(
        val uri: Uri,
        val pageCount: Int,
        val jobName: String
    )

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun sanitizeFileToken(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        return cleaned.ifBlank { "BILL" }
    }

    /**
     * Exact parity with Admin Web window.printBookingBill() & FinanceCalculations:
     * - IST-aware night count via PmsDateUtils
     * - Per room, per night GST slab (default <= 7500 -> 5%, > 7500 -> 18%)
     * - GST is strictly INCLUDED in totalAmount (never added separately)
     */
    fun calculateBillBreakdown(
        booking: Booking,
        businessDetails: BusinessDetails
    ): BillBreakdown {
        val (ciKey, coKey) = PmsDateUtils.getBookingDateRange(booking)
        val nights = PmsDateUtils.getNightCount(ciKey, coKey).coerceAtLeast(1)
        val qty = booking.roomQuantity.coerceAtLeast(1)
        val baseRoomTotal = round2(booking.roomRent.coerceAtLeast(0.0) * nights * qty)
        val extraServicesTotal = round2(booking.extraServices.sumOf { it.amount.coerceAtLeast(0.0) })
        val effectiveDiscount = round2(
            if (booking.discountAmount > 0.0) booking.discountAmount else booking.discount.coerceAtLeast(0.0)
        )
        val totalAmount = round2(
            if (booking.totalAmount > 0.0 && booking.totalAmount >= baseRoomTotal) {
                booking.totalAmount
            } else {
                (baseRoomTotal + extraServicesTotal - effectiveDiscount).coerceAtLeast(0.0)
            }
        )
        val perNightRent = if (booking.roomRent > 0.0) {
            booking.roomRent
        } else {
            totalAmount / (nights * qty).coerceAtLeast(1)
        }

        val lowRate = if (businessDetails.gstSlabLowPercent > 0.0) businessDetails.gstSlabLowPercent else 5.0
        val highRate = if (businessDetails.gstSlabHighPercent > 0.0) businessDetails.gstSlabHighPercent else 18.0
        val threshold = if (businessDetails.gstThresholdAmount > 0.0) businessDetails.gstThresholdAmount else 7500.0
        val gstRatePct = if (perNightRent <= threshold) lowRate else highRate

        val gstAmount = round2((totalAmount * gstRatePct) / (100.0 + gstRatePct))
        val taxableValue = round2((totalAmount - gstAmount).coerceAtLeast(0.0))
        val cgstAmount = round2(gstAmount / 2.0)
        val sgstAmount = round2((gstAmount - cgstAmount).coerceAtLeast(0.0))
        val halfGstRatePct = gstRatePct / 2.0

        val amountPaid = round2(booking.advancePaid.coerceAtLeast(0.0))
        val balanceDue = round2((totalAmount - amountPaid).coerceAtLeast(0.0))

        val bookingNo = booking.bookingNumber.ifBlank { booking.id.take(8).uppercase(Locale.ROOT) }.trim()
        val invoiceNo = booking.invoiceNumber.ifBlank { "INV-${bookingNo.takeLast(6).uppercase(Locale.ROOT)}" }.trim()

        return BillBreakdown(
            nights = nights,
            roomQuantity = qty,
            perNightRent = perNightRent,
            baseRoomTotal = baseRoomTotal,
            extraServicesTotal = extraServicesTotal,
            discount = effectiveDiscount,
            totalAmount = totalAmount,
            gstRatePct = gstRatePct,
            halfGstRatePct = halfGstRatePct,
            gstAmount = gstAmount,
            taxableValue = taxableValue,
            cgstAmount = cgstAmount,
            sgstAmount = sgstAmount,
            amountPaid = amountPaid,
            balanceDue = balanceDue,
            bookingNumber = bookingNo,
            invoiceNumber = invoiceNo
        )
    }

    private fun formatInr(amount: Double): String {
        val nf = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return "₹${nf.format(amount)}"
    }

    private fun formatRate(rate: Double): String {
        return if (rate % 1.0 == 0.0) "${rate.toInt()}%" else String.format(Locale.US, "%.1f%%", rate)
    }

    fun generatePaymentUpiQrCode(
        upiId: String,
        payeeName: String,
        amount: Double? = null,
        size: Int = 220
    ): Bitmap? {
        val cleanUpi = upiId.trim()
        if (cleanUpi.isEmpty()) return null
        return try {
            val cleanPayee = payeeName.trim().ifEmpty { "StayDesk Property" }
            val upiUri = if (amount != null && amount > 0.0) {
                "upi://pay?pa=${Uri.encode(cleanUpi)}&pn=${Uri.encode(cleanPayee)}&am=${String.format(Locale.US, "%.2f", amount)}&cu=INR"
            } else {
                "upi://pay?pa=${Uri.encode(cleanUpi)}&pn=${Uri.encode(cleanPayee)}&cu=INR"
            }
            val writer = QRCodeWriter()
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1
            )
            val bitMatrix = writer.encode(upiUri, BarcodeFormat.QR_CODE, size, size, hints)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bmp
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun decodePaymentQrBitmap(
        financeSettings: FinanceSettingsData?,
        fallbackPayeeName: String,
        pendingAmount: Double,
        size: Int = 220
    ): Bitmap? {
        if (financeSettings == null || !financeSettings.showOnInvoice) return null
        val customQr = financeSettings.customQrDataUrl.trim()
        if (customQr.isNotEmpty()) {
            val decoded = runCatching {
                val base64Part = customQr.substringAfter("base64,", customQr)
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
            if (decoded != null) return decoded
        }
        val upiId = financeSettings.upiId.trim()
        if (upiId.isNotEmpty()) {
            val payee = financeSettings.upiName.trim()
                .ifEmpty { financeSettings.accountHolder.trim() }
                .ifEmpty { fallbackPayeeName.trim() }
                .ifEmpty { "StayDesk Property" }
            return generatePaymentUpiQrCode(
                upiId = upiId,
                payeeName = payee,
                amount = if (pendingAmount > 0.0) pendingAmount else null,
                size = size
            )
        }
        return null
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        for (paragraph in clean.split("\n")) {
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            var current = words[0]
            for (i in 1 until words.size) {
                val candidate = "$current ${words[i]}"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    result.add(current)
                    current = words[i]
                }
            }
            result.add(current)
        }
        return result
    }

    private fun drawWrappedLines(
        canvas: Canvas,
        lines: List<String>,
        x: Float,
        startY: Float,
        lineHeight: Float,
        paint: Paint
    ): Float {
        var y = startY
        for (line in lines) {
            canvas.drawText(line, x, y, paint)
            y += lineHeight
        }
        return y
    }

    fun generateA4TaxInvoicePdf(
        context: Context,
        booking: Booking,
        businessDetails: BusinessDetails,
        roomType: String,
        financeSettings: FinanceSettingsData? = null
    ): GeneratedPdf? {
        val pdfDocument = PdfDocument()
        return try {
            val bd = calculateBillBreakdown(booking, businessDetails)
            val hotelName = businessDetails.hotelName.ifBlank { businessDetails.propertyName.ifBlank { "StayDesk Property" } }
            val hotelAddr = listOf(
                businessDetails.address,
                businessDetails.city,
                businessDetails.state,
                businessDetails.pinCode
            ).filter { it.isNotBlank() }.joinToString(", ")

            val dfDate = SimpleDateFormat("dd MMM yyyy", Locale("en", "IN"))
            val invDateStr = dfDate.format(Date(if (booking.timestamp > 0L) booking.timestamp else System.currentTimeMillis()))
            val ciDateStr = if (booking.checkInDate > 0L) dfDate.format(Date(booking.checkInDate)) else "—"
            val coDateStr = if (booking.checkOutDate > 0L) dfDate.format(Date(booking.checkOutDate)) else "—"

            val displayRoomType = roomType.ifBlank { booking.roomType.ifBlank { "Room" } }
            val cleanRoomNo = booking.roomNumber.removePrefix("Room ").trim()
            val roomLabel = if (cleanRoomNo.isNotBlank()) "Room $cleanRoomNo ($displayRoomType)" else displayRoomType

            // Colors matching Admin Web printBookingBill
            val navy = Color.parseColor("#1E3A8A")
            val slate900 = Color.parseColor("#0F172A")
            val slate600 = Color.parseColor("#475569")
            val slate500 = Color.parseColor("#64748B")
            val slate200 = Color.parseColor("#E2E8F0")
            val slate300 = Color.parseColor("#CBD5E1")
            val slate100 = Color.parseColor("#F1F5F9")
            val slate50 = Color.parseColor("#F8FAFC")
            val blue50 = Color.parseColor("#EFF6FF")
            val blue200 = Color.parseColor("#BFDBFE")
            val green700 = Color.parseColor("#15803D")
            val red700 = Color.parseColor("#B91C1C")

            // Reusable paints
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = navy
                textSize = 18f
                isFakeBoldText = true
            }
            val invTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate900
                textSize = 16f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val metaTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate600
                textSize = 9.5f
            }
            val metaRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate600
                textSize = 9.5f
                textAlign = Paint.Align.RIGHT
            }
            val metaRightBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate900
                textSize = 9.5f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val boxLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate500
                textSize = 8f
                isFakeBoldText = true
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate900
                textSize = 9.5f
            }
            val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate900
                textSize = 9.5f
                isFakeBoldText = true
            }
            val bodyRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate900
                textSize = 9.5f
                textAlign = Paint.Align.RIGHT
            }
            val bodyRightBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate900
                textSize = 9.5f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate500
                textSize = 8f
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                color = slate300
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate900
                strokeWidth = 1.6f
            }

            var pageCount = 0
            lateinit var currentPage: PdfDocument.Page
            lateinit var canvas: Canvas
            var y = PAGE_MARGIN

            fun drawFooter() {
                val footerY = A4_HEIGHT - 22f
                val centerFooterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = slate500
                    textSize = 8.5f
                    textAlign = Paint.Align.CENTER
                }
                val brandFooterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = slate500
                    textSize = 8f
                    isFakeBoldText = true
                    textAlign = Paint.Align.RIGHT
                }
                val thinLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = slate200
                    strokeWidth = 0.7f
                }
                canvas.drawLine(PAGE_MARGIN, footerY - 12f, A4_WIDTH - PAGE_MARGIN, footerY - 12f, thinLine)
                canvas.drawText("Thank you for staying with $hotelName!", A4_WIDTH / 2f, footerY, centerFooterPaint)
                canvas.drawText("Powered by StayDesk", A4_WIDTH - PAGE_MARGIN, footerY, brandFooterPaint)
            }

            fun startNewPage(isContinuation: Boolean) {
                if (pageCount > 0) {
                    drawFooter()
                    pdfDocument.finishPage(currentPage)
                }
                pageCount++
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageCount).create()
                currentPage = pdfDocument.startPage(pageInfo)
                canvas = currentPage.canvas
                y = PAGE_MARGIN

                if (isContinuation) {
                    canvas.drawText("${hotelName.uppercase(Locale.getDefault())} — TAX INVOICE (CONT.)", PAGE_MARGIN, y + 12f, bodyBoldPaint)
                    canvas.drawText("Invoice #: ${bd.invoiceNumber}", A4_WIDTH - PAGE_MARGIN, y + 12f, metaRightBoldPaint)
                    y += 22f
                    canvas.drawLine(PAGE_MARGIN, y, A4_WIDTH - PAGE_MARGIN, y, dividerPaint)
                    y += 18f
                }
            }

            fun ensureSpace(neededHeight: Float) {
                if (y + neededHeight > SAFE_BOTTOM_Y) {
                    startNewPage(isContinuation = true)
                }
            }

            // Page 1 start
            startNewPage(isContinuation = false)

            // 1. HEADER
            val leftColWidth = 320f
            val rightX = A4_WIDTH - PAGE_MARGIN
            var leftY = y + 16f
            val hotelNameLines = wrapText(hotelName, brandPaint, leftColWidth)
            leftY = drawWrappedLines(canvas, hotelNameLines, PAGE_MARGIN, leftY, 21f, brandPaint)
            if (hotelAddr.isNotEmpty()) {
                val addrLines = wrapText(hotelAddr, metaTextPaint, leftColWidth)
                leftY = drawWrappedLines(canvas, addrLines, PAGE_MARGIN, leftY - 2f, 13f, metaTextPaint)
            }
            if (businessDetails.phone.isNotBlank()) {
                canvas.drawText("Phone: ${businessDetails.phone}", PAGE_MARGIN, leftY, metaTextPaint)
                leftY += 13f
            }
            if (businessDetails.email.isNotBlank()) {
                canvas.drawText("Email: ${businessDetails.email}", PAGE_MARGIN, leftY, metaTextPaint)
                leftY += 13f
            }
            if (businessDetails.gstNumber.isNotBlank()) {
                val gstBold = Paint(metaTextPaint).apply {
                    isFakeBoldText = true
                    color = slate900
                }
                canvas.drawText("GSTIN: ${businessDetails.gstNumber}", PAGE_MARGIN, leftY, gstBold)
                leftY += 13f
            }

            var rightY = y + 15f
            canvas.drawText("TAX INVOICE", rightX, rightY, invTitlePaint)
            rightY += 16f
            canvas.drawText("Invoice #: ${bd.invoiceNumber}", rightX, rightY, metaRightBoldPaint)
            rightY += 13f
            canvas.drawText("Booking #: BK#${bd.bookingNumber}", rightX, rightY, metaRightPaint)
            rightY += 13f
            canvas.drawText("Date: $invDateStr", rightX, rightY, metaRightPaint)
            rightY += 13f
            canvas.drawText("Status: ${booking.effectiveStatus}", rightX, rightY, metaRightPaint)
            rightY += 13f

            y = maxOf(leftY, rightY) + 4f
            canvas.drawLine(PAGE_MARGIN, y, rightX, y, dividerPaint)
            y += 16f

            // 2. TWO-COLUMN INFO BOXES (GUEST DETAILS | STAY DETAILS)
            val gap = 14f
            val boxWidth = (CONTENT_WIDTH - gap) / 2f
            val guestLines = buildList {
                add(booking.guestName.ifBlank { "Guest" } to true)
                if (booking.guestPhone.isNotBlank()) add(booking.guestPhone to false)
                if (booking.guestEmail.isNotBlank()) add(booking.guestEmail to false)
                if (booking.guestAddress.isNotBlank()) {
                    wrapText(booking.guestAddress, bodyPaint, boxWidth - 20f).forEach { add(it to false) }
                }
            }
            val stayLines = buildList {
                add("Room: $roomLabel (Qty: ${bd.roomQuantity})" to true)
                val ciTime = booking.checkInTimeLabel.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                val coTime = booking.checkOutTimeLabel.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                add("Check-in: $ciDateStr$ciTime" to false)
                val nightWord = if (bd.nights == 1) "Night" else "Nights"
                add("Check-out: $coDateStr$coTime (${bd.nights} $nightWord)" to false)
                if (booking.paymentMode.isNotBlank()) {
                    add("Payment Mode: ${booking.paymentMode}" to false)
                }
            }

            val boxPaddingTop = 24f
            val boxLineH = 13.5f
            val infoBoxHeight = maxOf(guestLines.size, stayLines.size) * boxLineH + boxPaddingTop + 8f

            val leftRect = RectF(PAGE_MARGIN, y, PAGE_MARGIN + boxWidth, y + infoBoxHeight)
            val rightRect = RectF(PAGE_MARGIN + boxWidth + gap, y, rightX, y + infoBoxHeight)
            fillPaint.color = slate50
            strokePaint.color = slate200
            canvas.drawRoundRect(leftRect, 5f, 5f, fillPaint)
            canvas.drawRoundRect(leftRect, 5f, 5f, strokePaint)
            canvas.drawRoundRect(rightRect, 5f, 5f, fillPaint)
            canvas.drawRoundRect(rightRect, 5f, 5f, strokePaint)

            canvas.drawText("GUEST DETAILS", leftRect.left + 10f, leftRect.top + 14f, boxLabelPaint)
            var gy = leftRect.top + boxPaddingTop + 3f
            guestLines.forEach { (txt, isBold) ->
                canvas.drawText(txt, leftRect.left + 10f, gy, if (isBold) bodyBoldPaint else metaTextPaint)
                gy += boxLineH
            }

            canvas.drawText("STAY DETAILS", rightRect.left + 10f, rightRect.top + 14f, boxLabelPaint)
            var sy = rightRect.top + boxPaddingTop + 3f
            stayLines.forEach { (txt, isBold) ->
                val wrapped = wrapText(txt, if (isBold) bodyBoldPaint else metaTextPaint, boxWidth - 20f)
                canvas.drawText(wrapped.firstOrNull().orEmpty(), rightRect.left + 10f, sy, if (isBold) bodyBoldPaint else metaTextPaint)
                sy += boxLineH
            }

            y += infoBoxHeight + 18f

            // 3. LINE ITEMS TABLE
            val colDescX = PAGE_MARGIN
            val colRateX = PAGE_MARGIN + 258f
            val colQtyX = PAGE_MARGIN + 345f
            val colAmtX = PAGE_MARGIN + 415f
            val tableRightX = rightX

            fun drawTableHeader() {
                val h = 24f
                fillPaint.color = slate100
                strokePaint.color = slate300
                val headerRect = RectF(colDescX, y, tableRightX, y + h)
                canvas.drawRect(headerRect, fillPaint)
                canvas.drawRect(headerRect, strokePaint)
                canvas.drawLine(colRateX, y, colRateX, y + h, strokePaint)
                canvas.drawLine(colQtyX, y, colQtyX, y + h, strokePaint)
                canvas.drawLine(colAmtX, y, colAmtX, y + h, strokePaint)

                val ty = y + 15.5f
                canvas.drawText("Description", colDescX + 8f, ty, bodyBoldPaint)
                canvas.drawText("Per Room/Night", colQtyX - 8f, ty, bodyRightBoldPaint)
                canvas.drawText("Rooms × Nights", colAmtX - 8f, ty, bodyRightBoldPaint)
                canvas.drawText("Amount (Incl. Tax)", tableRightX - 8f, ty, bodyRightBoldPaint)
                y += h
            }

            fun drawTableRow(
                title: String,
                subtitle: String? = null,
                rateText: String = "—",
                qtyText: String = "—",
                amountText: String
            ) {
                val maxDescWidth = (colRateX - colDescX) - 16f
                val titleLines = wrapText(title, bodyPaint, maxDescWidth)
                val subLines = if (!subtitle.isNullOrBlank()) wrapText(subtitle, subPaint, maxDescWidth) else emptyList()
                val rowHeight = maxOf(
                    28f,
                    12f + (titleLines.size * 12.5f) + (subLines.size * 10.5f) + 6f
                )

                if (y + rowHeight > SAFE_BOTTOM_Y) {
                    startNewPage(isContinuation = true)
                    drawTableHeader()
                }

                strokePaint.color = slate300
                canvas.drawRect(colDescX, y, tableRightX, y + rowHeight, strokePaint)
                canvas.drawLine(colRateX, y, colRateX, y + rowHeight, strokePaint)
                canvas.drawLine(colQtyX, y, colQtyX, y + rowHeight, strokePaint)
                canvas.drawLine(colAmtX, y, colAmtX, y + rowHeight, strokePaint)

                var ry = y + 15f
                for (line in titleLines) {
                    canvas.drawText(line, colDescX + 8f, ry, bodyPaint)
                    ry += 12.5f
                }
                for (line in subLines) {
                    canvas.drawText(line, colDescX + 8f, ry - 1f, subPaint)
                    ry += 10.5f
                }

                val midY = y + 16f
                canvas.drawText(rateText, colQtyX - 8f, midY, bodyRightPaint)
                canvas.drawText(qtyText, colAmtX - 8f, midY, bodyRightPaint)
                canvas.drawText(amountText, tableRightX - 8f, midY, bodyRightBoldPaint)
                y += rowHeight
            }

            drawTableHeader()

            val itcLabel = if (bd.gstRatePct >= 18.0) "ITC Available" else "No ITC"
            drawTableRow(
                title = "Room Accommodation — $roomLabel",
                subtitle = "GST ${formatRate(bd.gstRatePct)} included in tariff ($itcLabel)",
                rateText = formatInr(bd.perNightRent),
                qtyText = "${bd.roomQuantity} × ${bd.nights}",
                amountText = formatInr(if (bd.baseRoomTotal > 0.0) bd.baseRoomTotal else bd.totalAmount)
            )

            booking.extraServices.forEach { svc ->
                val svcTitle = buildString {
                    if (svc.category.isNotBlank()) append("${svc.category}: ")
                    append(svc.title.ifBlank { "Additional Service" })
                }
                drawTableRow(
                    title = svcTitle,
                    subtitle = "Extra service / folio charge",
                    rateText = formatInr(svc.amount),
                    qtyText = "1",
                    amountText = formatInr(svc.amount)
                )
            }

            if (bd.discount > 0.0) {
                drawTableRow(
                    title = "Discount Applied",
                    subtitle = "Adjusted in total bill amount",
                    rateText = "—",
                    qtyText = "—",
                    amountText = "-${formatInr(bd.discount)}"
                )
            }

            y += 16f

            // 4. TAX INCLUDED NOTE BOX
            val noteText = "Tax Included Note: Total bill amount includes ${formatRate(bd.gstRatePct)} GST (${formatInr(bd.gstAmount)}) — CGST ${formatRate(bd.halfGstRatePct)} (${formatInr(bd.cgstAmount)}) + SGST ${formatRate(bd.halfGstRatePct)} (${formatInr(bd.sgstAmount)}). Tax is not added separately."
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = navy
                textSize = 8.8f
            }
            val noteLines = wrapText(noteText, notePaint, CONTENT_WIDTH - 24f)
            val noteHeight = (noteLines.size * 12.5f) + 14f
            ensureSpace(noteHeight + 12f)
            val noteRect = RectF(PAGE_MARGIN, y, rightX, y + noteHeight)
            fillPaint.color = blue50
            strokePaint.color = blue200
            canvas.drawRoundRect(noteRect, 5f, 5f, fillPaint)
            canvas.drawRoundRect(noteRect, 5f, 5f, strokePaint)
            drawWrappedLines(canvas, noteLines, noteRect.left + 12f, noteRect.top + 15.5f, 12.5f, notePaint)
            y += noteHeight + 16f

            // 5. RIGHT-ALIGNED SUMMARY BLOCK
            val summaryWidth = 258f
            val sumLeft = rightX - summaryWidth
            ensureSpace(130f)

            val subRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate600
                textSize = 9.2f
            }
            val subRowRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate600
                textSize = 9.2f
                textAlign = Paint.Align.RIGHT
            }
            val thinDivider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate200
                strokeWidth = 0.8f
            }

            fun drawSummaryRow(label: String, value: String, leftP: Paint, rightP: Paint, rowH: Float = 19f) {
                canvas.drawText(label, sumLeft + 4f, y + 12f, leftP)
                canvas.drawText(value, rightX - 4f, y + 12f, rightP)
                y += rowH
                canvas.drawLine(sumLeft, y, rightX, y, thinDivider)
            }

            drawSummaryRow("Taxable Value (Excl. GST)", formatInr(bd.taxableValue), subRowPaint, subRowRightPaint)
            drawSummaryRow("CGST (${formatRate(bd.halfGstRatePct)}) — included", formatInr(bd.cgstAmount), subRowPaint, subRowRightPaint)
            drawSummaryRow("SGST (${formatRate(bd.halfGstRatePct)}) — included", formatInr(bd.sgstAmount), subRowPaint, subRowRightPaint)

            // Grand total row
            canvas.drawLine(sumLeft, y, rightX, y, dividerPaint)
            val grandLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate900
                textSize = 11.5f
                isFakeBoldText = true
            }
            val grandRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = slate900
                textSize = 12f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("Total Amount (Incl. Tax)", sumLeft + 4f, y + 17f, grandLeftPaint)
            canvas.drawText(formatInr(bd.totalAmount), rightX - 4f, y + 17f, grandRightPaint)
            y += 24f
            canvas.drawLine(sumLeft, y, rightX, y, dividerPaint)

            val paidRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = green700
                textSize = 10f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            drawSummaryRow("Amount Paid", formatInr(bd.amountPaid), bodyPaint, paidRightPaint, rowH = 20f)

            val balColor = if (bd.balanceDue > 0.0) red700 else green700
            val balRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = balColor
                textSize = 11f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            drawSummaryRow("Balance Due", formatInr(bd.balanceDue), bodyBoldPaint, balRightPaint, rowH = 22f)

            y += 20f

            // 6. PAYMENT DETAILS (BANK / UPI / QR) FROM FIREBASE financeSettings
            val fs = financeSettings
            if (fs != null && fs.showOnInvoice) {
                val hasBank = fs.bankName.isNotBlank() || fs.accountNumber.isNotBlank() || fs.ifscCode.isNotBlank() || fs.accountHolder.isNotBlank()
                val hasUpi = fs.upiId.isNotBlank()
                val qrBitmap = decodePaymentQrBitmap(
                    financeSettings = fs,
                    fallbackPayeeName = hotelName,
                    pendingAmount = bd.balanceDue,
                    size = 240
                )

                if (hasBank || hasUpi || qrBitmap != null) {
                    val paymentLines = buildList {
                        if (fs.accountHolder.isNotBlank()) add("A/C Holder: ${fs.accountHolder}")
                        if (fs.bankName.isNotBlank()) {
                            val typeSuffix = if (fs.accountType.isNotBlank()) " (${fs.accountType})" else ""
                            add("Bank: ${fs.bankName}$typeSuffix")
                        }
                        if (fs.accountNumber.isNotBlank()) add("A/C No.: ${fs.accountNumber}")
                        if (fs.ifscCode.isNotBlank()) {
                            val brSuffix = if (fs.branchName.isNotBlank()) " · ${fs.branchName}" else ""
                            add("IFSC: ${fs.ifscCode}$brSuffix")
                        } else if (fs.branchName.isNotBlank()) {
                            add("Branch: ${fs.branchName}")
                        }
                        if (hasUpi) {
                            val nameSuffix = if (fs.upiName.isNotBlank()) " (${fs.upiName})" else ""
                            add("UPI ID: ${fs.upiId}$nameSuffix")
                        }
                    }

                    val textColW = if (qrBitmap != null) CONTENT_WIDTH - 140f else CONTENT_WIDTH - 28f
                    val wrappedPayLines = paymentLines.flatMap { wrapText(it, metaTextPaint, textColW) }
                    val payTextHeight = 28f + wrappedPayLines.size * 13.5f + 10f
                    val qrBlockHeight = if (qrBitmap != null) 118f else 0f
                    val payBoxHeight = maxOf(payTextHeight, qrBlockHeight)

                    ensureSpace(payBoxHeight + 12f)
                    val payRect = RectF(PAGE_MARGIN, y, rightX, y + payBoxHeight)
                    fillPaint.color = slate50
                    strokePaint.color = slate300
                    canvas.drawRoundRect(payRect, 6f, 6f, fillPaint)
                    canvas.drawRoundRect(payRect, 6f, 6f, strokePaint)

                    val payTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = navy
                        textSize = 9f
                        isFakeBoldText = true
                    }
                    canvas.drawText("PAYMENT DETAILS (BANK / UPI)", payRect.left + 12f, payRect.top + 17f, payTitlePaint)
                    drawWrappedLines(canvas, wrappedPayLines, payRect.left + 12f, payRect.top + 33f, 13.5f, metaTextPaint)

                    if (qrBitmap != null) {
                        val qrSize = 84f
                        val qrLeft = payRect.right - qrSize - 16f
                        val qrTop = payRect.top + 10f
                        val qrFrame = RectF(qrLeft - 4f, qrTop - 4f, qrLeft + qrSize + 4f, qrTop + qrSize + 4f)
                        fillPaint.color = Color.WHITE
                        strokePaint.color = slate300
                        canvas.drawRoundRect(qrFrame, 4f, 4f, fillPaint)
                        canvas.drawRoundRect(qrFrame, 4f, 4f, strokePaint)
                        canvas.drawBitmap(qrBitmap, null, RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize), null)

                        val qrLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = slate600
                            textSize = 7.8f
                            isFakeBoldText = true
                            textAlign = Paint.Align.CENTER
                        }
                        val qrCaption = if (bd.balanceDue > 0.0) "Scan to Pay ${formatInr(bd.balanceDue)}" else "Scan to Pay via UPI"
                        canvas.drawText(qrCaption, qrLeft + qrSize / 2f, qrTop + qrSize + 15f, qrLabelPaint)
                    }

                    y += payBoxHeight + 12f
                }
            }

            drawFooter()
            pdfDocument.finishPage(currentPage)

            val safeInv = sanitizeFileToken(bd.invoiceNumber)
            val pdfFile = File(context.cacheDir, "Tax_Invoice_${safeInv}.pdf")
            FileOutputStream(pdfFile).use { outputStream ->
                pdfDocument.writeTo(outputStream)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            GeneratedPdf(
                uri = uri,
                pageCount = pageCount.coerceAtLeast(1),
                jobName = "StayDesk_Invoice_${safeInv}"
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    fun generateBookingPdfReceipt(
        context: Context,
        booking: Booking,
        businessDetails: BusinessDetails,
        roomType: String,
        financeSettings: FinanceSettingsData? = null
    ): Uri? {
        return generateA4TaxInvoicePdf(
            context = context,
            booking = booking,
            businessDetails = businessDetails,
            roomType = roomType,
            financeSettings = financeSettings
        )?.uri
    }

    fun generateGuestLedgerPdf(
        context: Context,
        booking: Booking,
        businessDetails: BusinessDetails,
        roomType: String,
        financeSettings: FinanceSettingsData? = null
    ): Uri? {
        return generateA4TaxInvoicePdf(
            context = context,
            booking = booking,
            businessDetails = businessDetails,
            roomType = roomType,
            financeSettings = financeSettings
        )?.uri
    }

    private fun Context.findActivity(): Activity? {
        var ctx: Context = this
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }

    fun printPdfDocument(
        context: Context,
        pdfUri: Uri,
        jobName: String = "StayDesk_Tax_Invoice",
        pageCount: Int = 1
    ) {
        try {
            val hostContext = context.findActivity() ?: context
            val printManager = hostContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            if (printManager == null) {
                Toast.makeText(context, "Print service unavailable. Opening PDF instead.", Toast.LENGTH_SHORT).show()
                openPdfReceipt(context, pdfUri)
                return
            }

            val printAdapter = object : PrintDocumentAdapter() {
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
                    val info = PrintDocumentInfo.Builder(jobName)
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(pageCount.coerceAtLeast(1))
                        .build()
                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onWriteCancelled()
                        return
                    }
                    val fd = destination?.fileDescriptor
                    if (fd == null) {
                        callback?.onWriteFailed("Invalid print destination")
                        return
                    }
                    try {
                        val input = context.contentResolver.openInputStream(pdfUri)
                        if (input == null) {
                            callback?.onWriteFailed("Unable to read generated bill PDF")
                            return
                        }
                        input.use { inStream ->
                            FileOutputStream(fd).use { outStream ->
                                inStream.copyTo(outStream)
                            }
                        }
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback?.onWriteFailed(e.localizedMessage ?: "Failed to write PDF to printer")
                    }
                }
            }

            val printAttributes = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()

            printManager.print(jobName, printAdapter, printAttributes)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Could not start printing. Opening PDF instead.", Toast.LENGTH_SHORT).show()
            openPdfReceipt(context, pdfUri)
        }
    }

    fun openPdfReceipt(context: Context, pdfUri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(pdfUri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Open / View PDF Receipt"))
        } catch (_: Exception) {
            Toast.makeText(context, "No PDF viewer app found", Toast.LENGTH_SHORT).show()
        }
    }

    fun sharePdfReceipt(context: Context, pdfUri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, pdfUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share PDF Receipt"))
        } catch (_: Exception) {
            Toast.makeText(context, "Share error", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Generates an A4 Tax Invoice PDF (with live Bank / UPI / QR from Firebase financeSettings)
     * and opens the Android system print dialog directly.
     */
    fun printBookingReceipt(
        context: Context,
        booking: Booking,
        businessDetails: BusinessDetails,
        roomType: String,
        financeSettings: FinanceSettingsData? = null
    ) {
        fun generateAndPrint(resolvedSettings: FinanceSettingsData) {
            val generated = generateA4TaxInvoicePdf(
                context = context,
                booking = booking,
                businessDetails = businessDetails,
                roomType = roomType,
                financeSettings = resolvedSettings
            )
            if (generated == null) {
                Toast.makeText(context, "Failed to generate bill PDF. Please try again.", Toast.LENGTH_SHORT).show()
                return
            }
            printPdfDocument(
                context = context,
                pdfUri = generated.uri,
                jobName = generated.jobName,
                pageCount = generated.pageCount
            )
        }

        if (financeSettings != null) {
            generateAndPrint(financeSettings)
        } else {
            val hotelId = booking.hotelId.ifBlank { HotelSession.hotelId.value.orEmpty() }
            FinanceCalculations.fetchFinanceSettingsOnce(hotelId) { fetched ->
                generateAndPrint(fetched)
            }
        }
    }

    fun shareReceiptOnWhatsApp(
        context: Context,
        booking: Booking,
        businessDetails: BusinessDetails,
        roomType: String
    ) {
        val receiptText = buildReceiptText(booking, businessDetails, roomType)
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://api.whatsapp.com/send?phone=${booking.guestPhone}&text=${Uri.encode(receiptText)}")
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "WhatsApp is not installed on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildReceiptText(
        booking: Booking,
        businessDetails: BusinessDetails,
        roomType: String
    ): String {
        val bd = calculateBillBreakdown(booking, businessDetails)
        val hotelName = businessDetails.hotelName.ifBlank { businessDetails.propertyName.ifEmpty { "StayDesk Property" } }
        val addressLine = listOf(businessDetails.address, businessDetails.city, businessDetails.state, businessDetails.pinCode)
            .filter { it.isNotBlank() }
            .joinToString(", ")
            .takeIf { it.isNotBlank() }?.let { "\nAddress: $it" } ?: ""
        val phoneLine = businessDetails.phone.takeIf { it.isNotBlank() }?.let { "\nPhone: $it" } ?: ""
        val emailLine = businessDetails.email.takeIf { it.isNotBlank() }?.let { "\nEmail: $it" } ?: ""
        val gstLine = businessDetails.gstNumber.takeIf { it.isNotBlank() }?.let { "\nGSTIN: $it" } ?: ""

        val dfDate = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val dfTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        val roomQtySuffix = if (bd.roomQuantity > 1) " (${bd.roomQuantity} Rooms)" else ""

        return """
            --- $hotelName ---$addressLine$phoneLine$emailLine$gstLine
            ----------------------------
            Invoice #: ${bd.invoiceNumber}
            Booking ID: BK#${bd.bookingNumber}
            Date: ${dfDate.format(Date(booking.timestamp))}
            Guest Name: ${booking.guestName}
            Phone: ${booking.guestPhone}
            Room No: ${booking.roomNumber}$roomQtySuffix ($roomType)
            Check-In: ${dfTime.format(Date(booking.checkInDate))}
            Check-Out: ${dfTime.format(Date(booking.checkOutDate))} (${bd.nights} Nights)
            Total Amount (Incl. ${formatRate(bd.gstRatePct)} GST): ${formatInr(bd.totalAmount)}
            Amount Paid: ${formatInr(bd.amountPaid)}
            Balance Due: ${formatInr(bd.balanceDue)}
            Status: ${booking.effectiveStatus}
            ----------------------------
            Thank you for choosing $hotelName!
        """.trimIndent()
    }
}
