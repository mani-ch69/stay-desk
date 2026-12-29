package com.example.staydesk.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.staydesk.data.BusinessDetailsRepository
import com.example.staydesk.data.HotelSession
import com.example.staydesk.data.PropertyConfig
import com.example.staydesk.data.PropertyConfigRepository
import com.example.staydesk.data.model.Booking
import com.example.staydesk.data.model.BookingStatus
import com.example.staydesk.data.model.FolioServiceCharge
import com.example.staydesk.data.model.PaymentTransaction
import com.example.staydesk.data.model.Room
import com.example.staydesk.utils.ReceiptHelper
import com.google.firebase.database.FirebaseDatabase
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.round

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuestLedgerScreen(
    bookings: List<Booking>,
    rooms: List<Room>
) {
    val context = LocalContext.current
    val businessDetails by BusinessDetailsRepository.details.collectAsState()
    val propertyConfig by PropertyConfigRepository.config.collectAsState()
    val configuredAgents = remember(propertyConfig.agents) {
        propertyConfig.agents.ifEmpty { PropertyConfig.defaultAgents() }
    }
    val hotelId by HotelSession.hotelId.collectAsState()
    val financeSettings = FinanceCalculations.rememberFinanceSettings(hotelId.orEmpty())
    val sdfDate = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val sdfDateTime12 = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf("ALL") }

    // Dialog States
    var selectedBookingForFolio by remember { mutableStateOf<Booking?>(null) }
    var selectedBookingForService by remember { mutableStateOf<Booking?>(null) }
    var selectedBookingForPayment by remember { mutableStateOf<Booking?>(null) }
    var selectedBookingForEdit by remember { mutableStateOf<Booking?>(null) }


    // Web-parity KPI calculations
    val activeCount = remember(bookings) {
        bookings.count { b -> 
            val eff = b.effectiveStatus
            eff == "Confirmed" || eff == "Check-In" || eff == "Stayover" || eff == "Check-Out" 
        }
    }
    val checkedInCount = remember(bookings) {
        bookings.count { b -> 
            val eff = b.effectiveStatus
            eff == "Check-In" || eff == "Stayover" || eff == "Check-Out" 
        }
    }
    val outstandingBalance = remember(bookings) {
        bookings.filter { b -> b.effectiveStatus != "Cancelled" && b.effectiveStatus != "No-Show" }.sumOf { b ->
            val (ciKey, coKey) = com.example.staydesk.utils.PmsDateUtils.getBookingDateRange(b)
            val nights = com.example.staydesk.utils.PmsDateUtils.getNightCount(ciKey, coKey)
            val baseTotal = b.roomRent * nights * b.roomQuantity
            val extraServicesTotal = b.extraServices.sumOf { it.amount }
            val total = if (b.totalAmount > 0.0 && b.totalAmount >= baseTotal) b.totalAmount else (baseTotal + extraServicesTotal)
            (total - b.advancePaid).coerceAtLeast(0.0)
        }
    }

    val filteredBookings = remember(bookings, searchQuery) {
        bookings.filter { b ->
            val query = searchQuery.trim()
            val matchesSearch = query.isBlank() ||
                b.guestName.contains(query, ignoreCase = true) ||
                b.guestPhone.contains(query, ignoreCase = true) ||
                b.guestEmail.contains(query, ignoreCase = true) ||
                b.bookingNumber.contains(query, ignoreCase = true) ||
                b.roomType.contains(query, ignoreCase = true) ||
                b.roomNumber.contains(query, ignoreCase = true)
                
            val nowMs = System.currentTimeMillis()
            val coTime = if (b.checkOutDate > 0L) b.checkOutDate else b.timestamp
            val hideTimeMatches = (nowMs - coTime) <= 24 * 60 * 60 * 1000L

            matchesSearch && hideTimeMatches
        }.sortedBy { if (it.checkInDate > 0L) it.checkInDate else it.timestamp }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // WEB-PARITY SUMMARY GRID (Active, Checked In, Outstanding Balance)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LedgerSummaryCard(
                    badgeText = "G",
                    badgeBg = Color(0xFFDBEAFE),
                    badgeFg = Color(0xFF1D4ED8),
                    label = "Active",
                    value = activeCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                LedgerSummaryCard(
                    badgeText = "I",
                    badgeBg = Color(0xFFD1FAE5),
                    badgeFg = Color(0xFF059669),
                    label = "Checked in",
                    value = checkedInCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                LedgerSummaryCard(
                    badgeText = "₹",
                    badgeBg = Color(0xFFFEF3C7),
                    badgeFg = Color(0xFFD97706),
                    label = "Balance due",
                    value = "₹${outstandingBalance.toInt()}",
                    modifier = Modifier.weight(1.25f)
                )
            }
        }

        // SEARCH BAR
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search guest, room or booking", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Color.Gray) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = com.example.staydesk.ui.theme.StayDeskGlass.CardColor,
                    focusedContainerColor = com.example.staydesk.ui.theme.StayDeskGlass.HeaderColor
                )
            )
        }



        // GUEST RECORDS LIST
        if (filteredBookings.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
                    border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
                    elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Box(modifier = Modifier.padding(32.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val bookingsLoading by com.example.staydesk.data.BookingRepository.isLoading.collectAsState()
                        if (bookingsLoading) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                com.example.staydesk.ui.common.StayDeskThrobber(size = 32.dp, strokeWidth = 3.dp)
                                Text("Loading guest records...", color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        } else {
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "No guest records match your search."
                                } else {
                                    "No guest records yet."
                                },
                                color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        } else {
            items(filteredBookings, key = { it.id }) { booking ->
                val roomType = rooms.find { it.roomNumber == booking.roomNumber }?.roomType
                    ?: booking.roomType.ifBlank { "Room ${booking.roomNumber}" }
                val breakdown = remember(booking, businessDetails) {
                    ReceiptHelper.calculateBillBreakdown(booking, businessDetails)
                }
                val nights = breakdown.nights
                val remBalance = breakdown.balanceDue
                val (commLabel, commAmount) = remember(booking, breakdown.taxableValue, configuredAgents) {
                    resolveLedgerAgentCommission(booking, breakdown.taxableValue, configuredAgents)
                }
                val paymentEntries = remember(booking) { resolveLedgerPaymentEntries(booking) }
                val gstRateLabel = formatLedgerRate(breakdown.gstRatePct)
                val halfRateLabel = formatLedgerRate(breakdown.halfGstRatePct)

                val (statusLabel, statusBg, statusFg) = when (booking.effectiveStatus) {
                    "Confirmed" -> Triple("OK", Color(0xFFE8F5E9), Color(0xFF2E7D32)) // Greenish for OK
                    "Check-In" -> Triple("Check In", Color(0xFFD1FAE5), Color(0xFF047857)) // Emerald
                    "Stayover" -> Triple("Stayover", Color(0xFFE0E7FF), Color(0xFF4338CA)) // Indigo
                    "Check-Out", "Completed" -> Triple("Check Out", Color(0xFFFEF3C7), Color(0xFFB45309)) // Amber
                    "Cancelled", "No-Show" -> Triple("Cancel", Color(0xFFFEE2E2), Color(0xFFDC2626)) // Red
                    else -> Triple("OK", Color(0xFFE8F5E9), Color(0xFF2E7D32))
                }
                val bkRef = booking.bookingNumber.ifBlank { booking.id.take(8) }
                val invRef = booking.invoiceNumber.ifBlank { "INV-${bkRef.takeLast(6).uppercase(Locale.ROOT)}" }

                Card(
                    modifier = Modifier
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
                    border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
                    elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Row 1: Guest + Contact + BK#/INV# | Status badge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(booking.guestName.ifBlank { "Guest" }, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                                Text(
                                    text = booking.guestPhone.ifBlank { booking.guestEmail.ifBlank { "No contact added" } },
                                    fontSize = 12.sp,
                                    color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary
                                )
                                Text(
                                    text = "BK# $bkRef · INV# $invRef",
                                    fontSize = 11.sp,
                                    color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted
                                )
                            }
                            Surface(color = statusBg, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    text = statusLabel,
                                    color = statusFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Row 2: Room pill + Stay dates
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = com.example.staydesk.ui.theme.StayDeskGlass.PillSurfaceColor, shape = RoundedCornerShape(6.dp)) {
                                val qtySuffix = if (booking.roomQuantity > 1) " × ${booking.roomQuantity}" else ""
                                Text(
                                    text = "$roomType$qtySuffix",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${sdfDate.format(Date(booking.checkInDate))} – ${sdfDate.format(Date(booking.checkOutDate))}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                                )
                                Text(
                                    text = "$nights night${if (nights == 1) "" else "s"} · ${booking.checkInTimeLabel} → ${booking.checkOutTimeLabel}",
                                    fontSize = 10.5.sp,
                                    color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted
                                )
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.5f))

                        // Folio Breakdown: Total Amount, GST (Included), Agent Commission (Excl. GST), Payment Transactions w/ Date & Time
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(com.example.staydesk.ui.theme.StayDeskGlass.InnerCardColor, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Folio Transactions", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary)

                            // 1. Total Amount (GST Included)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("• Total Amount (Incl. GST)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                                Text(formatLedgerInr(breakdown.totalAmount), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                            }

                            // 2. GST (Included in Total)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("• GST ($gstRateLabel Included)", fontSize = 11.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary)
                                    Text(
                                        text = "CGST $halfRateLabel%: ${formatLedgerInr(breakdown.cgstAmount)} + SGST $halfRateLabel%: ${formatLedgerInr(breakdown.sgstAmount)}",
                                        fontSize = 9.5.sp,
                                        color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted
                                    )
                                }
                                Text(
                                    formatLedgerInr(breakdown.gstAmount),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (com.example.staydesk.ui.theme.StayDeskThemeController.isDarkTheme) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
                                )
                            }

                            // 3. Agent Commission (strictly on amount after removing GST)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "• $commLabel",
                                        fontSize = 11.sp,
                                        color = if (com.example.staydesk.ui.theme.StayDeskThemeController.isDarkTheme) Color(0xFFFBBF24) else Color(0xFF92400E)
                                    )
                                    Text(
                                        text = "On ${formatLedgerInr(breakdown.taxableValue)} (excl. GST)",
                                        fontSize = 9.5.sp,
                                        color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted
                                    )
                                }
                                Text(
                                    formatLedgerInr(commAmount),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (com.example.staydesk.ui.theme.StayDeskThemeController.isDarkTheme) Color(0xFFF59E0B) else Color(0xFFB45309)
                                )
                            }

                            // 4. Extra Services & Food Charges (if any)
                            booking.extraServices.forEach { svc ->
                                val dispTitle = if (svc.title.isNotBlank()) svc.title else svc.category
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("• $dispTitle", fontSize = 11.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary)
                                    Text("+${formatLedgerInr(svc.amount)}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (com.example.staydesk.ui.theme.StayDeskThemeController.isDarkTheme) Color(0xFFF87171) else Color(0xFFDC2626))
                                }
                            }

                            // 5. Payment Transactions (with Date & Time)
                            if (paymentEntries.isNotEmpty()) {
                                HorizontalDivider(thickness = 0.5.dp, color = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor, modifier = Modifier.padding(vertical = 2.dp))
                                Text(
                                    "Payment Transactions",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (com.example.staydesk.ui.theme.StayDeskThemeController.isDarkTheme) Color(0xFF34D399) else Color(0xFF047857)
                                )
                                paymentEntries.forEach { tx ->
                                    val txDateStr = if (tx.timestamp > 0L) sdfDateTime12.format(Date(tx.timestamp)) else "—"
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("• Paid (${tx.mode.ifBlank { "Cash" }})", fontSize = 11.sp, color = if (com.example.staydesk.ui.theme.StayDeskThemeController.isDarkTheme) Color(0xFF34D399) else Color(0xFF059669), fontWeight = FontWeight.Medium)
                                            Text(txDateStr, fontSize = 9.5.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted)
                                        }
                                        Text("-${formatLedgerInr(tx.amount)}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (com.example.staydesk.ui.theme.StayDeskThemeController.isDarkTheme) Color(0xFF34D399) else Color(0xFF059669))
                                    }
                                }
                            }

                            HorizontalDivider(thickness = 0.5.dp, color = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor, modifier = Modifier.padding(vertical = 4.dp))

                            // 6. Final Balance Due
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Balance due", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                                Text(
                                    text = formatLedgerInr(remBalance),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (remBalance > 0) Color(0xFFDC2626) else Color(0xFF059669)
                                )
                            }
                        }

                        // Row 3: Deleted (Moved to Folio summary)

                        // Row 4: Web-parity Action Buttons (Edit, Check in / Check out, Print Bill, + Service / Pay)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedIconButton(
                                onClick = { selectedBookingForEdit = booking },
                                modifier = Modifier.size(36.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit booking", modifier = Modifier.size(16.dp))
                            }

                            val eff = booking.effectiveStatus
                            if (eff == "CONFIRMED" || eff == "CHECK_IN_DUE") {
                                Button(
                                    onClick = {
                                        com.example.staydesk.data.BookingRepository.updateBookingStatus(booking.id, BookingStatus.CHECKED_IN)
                                        Toast.makeText(context, "${booking.guestName} checked in", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text("Check in", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            } else if (eff == "CHECKED_IN" || eff == "STAYOVER" || eff == "CHECK_OUT_DUE") {
                                Button(
                                    onClick = {
                                        com.example.staydesk.data.BookingRepository.updateBookingStatus(booking.id, BookingStatus.COMPLETED)
                                        Toast.makeText(context, "${booking.guestName} checked out", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text("Check out", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Button(
                                onClick = { selectedBookingForPayment = booking },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A), contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(36.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("Add Payment", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            }

                            Button(
                                onClick = {
                                    ReceiptHelper.printBookingReceipt(
                                        context = context,
                                        booking = booking,
                                        businessDetails = businessDetails,
                                        roomType = roomType,
                                        financeSettings = financeSettings
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A), contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(36.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("Print Bill", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedBookingForEdit != null) {
        val editBooking = selectedBookingForEdit!!
        com.example.staydesk.ui.waiter.AddBookingDialog(
            rooms = rooms,
            initialBooking = editBooking,
            onDismiss = { selectedBookingForEdit = null },
            onConfirm = { updated ->
                val targetHotelId = updated.hotelId.ifBlank { editBooking.hotelId.ifBlank { HotelSession.hotelId.value ?: "Ganga_Homes_001" } }
                com.example.staydesk.data.BookingRepository.addBooking(updated.copy(id = editBooking.id, hotelId = targetHotelId))
                selectedBookingForEdit = null
            },
            onCancelBooking = {
                com.example.staydesk.data.BookingRepository.updateBookingStatus(editBooking.id, BookingStatus.CANCELLED)
                selectedBookingForEdit = null
            }
        )
    }

    // 1. ADD FOOD / SERVICE CHARGE DIALOG (+)
    if (selectedBookingForService != null) {
        selectedBookingForService = null
    }

    // 1. DETAILED GUEST LEDGER FOLIO STATEMENT DIALOG
    if (selectedBookingForFolio != null) {
        val b = selectedBookingForFolio!!
        val roomType = rooms.find { it.roomNumber == b.roomNumber }?.roomType ?: b.roomType
        val bd = remember(b, businessDetails) { ReceiptHelper.calculateBillBreakdown(b, businessDetails) }
        val (commLabel, commAmount) = remember(b, bd.taxableValue, configuredAgents) {
            resolveLedgerAgentCommission(b, bd.taxableValue, configuredAgents)
        }
        val paymentEntries = remember(b) { resolveLedgerPaymentEntries(b) }
        val gstRateLabel = formatLedgerRate(bd.gstRatePct)
        val halfRateLabel = formatLedgerRate(bd.halfGstRatePct)

        AlertDialog(
            onDismissRequest = { selectedBookingForFolio = null },
            title = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Booking Bill / Invoice", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    IconButton(onClick = { selectedBookingForFolio = null }) { Icon(Icons.Default.Close, null) }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("BK# ${bd.bookingNumber} • ${b.guestName}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                    Text("Phone: ${b.guestPhone} | Room: ${b.roomNumber} ($roomType)", fontSize = 12.sp, color = Color.DarkGray)
                    Text("Stay: ${sdfDate.format(Date(b.checkInDate))} to ${sdfDate.format(Date(b.checkOutDate))} (${bd.nights} Nights)", fontSize = 11.sp, color = Color.Gray)

                    HorizontalDivider(thickness = 1.dp, color = Color.LightGray)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Amount (Incl. GST)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(formatLedgerInr(bd.totalAmount), fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("GST ($gstRateLabel Included)", fontSize = 12.sp)
                            Text("CGST $halfRateLabel%: ${formatLedgerInr(bd.cgstAmount)} + SGST $halfRateLabel%: ${formatLedgerInr(bd.sgstAmount)}", fontSize = 10.sp, color = Color(0xFF64748B))
                        }
                        Text(formatLedgerInr(bd.gstAmount), fontSize = 12.sp, color = Color(0xFF1976D2), fontWeight = FontWeight.SemiBold)
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(commLabel, fontSize = 12.sp, color = Color(0xFF92400E))
                            Text("On ${formatLedgerInr(bd.taxableValue)} (excl. GST)", fontSize = 10.sp, color = Color(0xFF64748B))
                        }
                        Text(formatLedgerInr(commAmount), fontSize = 12.sp, color = Color(0xFFB45309), fontWeight = FontWeight.SemiBold)
                    }

                    b.extraServices.forEach { service ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("[+] ${service.category}: ${service.title}", fontSize = 11.5.sp, color = Color(0xFFF57F17))
                            Text("+${formatLedgerInr(service.amount)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF57F17))
                        }
                    }

                    if (paymentEntries.isNotEmpty()) {
                        HorizontalDivider(thickness = 0.5.dp, color = Color.Gray.copy(alpha = 0.3f))
                        Text("Payment Transactions", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                        paymentEntries.forEach { tx ->
                            val txDateStr = if (tx.timestamp > 0L) sdfDateTime12.format(Date(tx.timestamp)) else "—"
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("[-] Paid (${tx.mode.ifBlank { "Cash" }})", fontSize = 11.5.sp, color = Color(0xFF2E7D32))
                                    Text(txDateStr, fontSize = 9.5.sp, color = Color(0xFF64748B))
                                }
                                Text("-${formatLedgerInr(tx.amount)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = Color.Gray.copy(alpha = 0.3f))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Payments (Credits)", fontSize = 12.sp, color = Color(0xFF2E7D32))
                        Text(formatLedgerInr(bd.amountPaid), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Ledger Balance Due", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFD32F2F))
                        Text(formatLedgerInr(bd.balanceDue), fontWeight = FontWeight.Black, fontSize = 16.sp, color = if (bd.balanceDue > 0) Color(0xFFD32F2F) else Color(0xFF2E7D32))
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val pdfUri = ReceiptHelper.generateGuestLedgerPdf(context, b, businessDetails, roomType, financeSettings)
                            if (pdfUri != null) {
                                ReceiptHelper.sharePdfReceipt(context, pdfUri)
                            }
                        }
                    ) {
                        Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                    Button(
                        onClick = {
                            ReceiptHelper.printBookingReceipt(context, b, businessDetails, roomType, financeSettings)
                        }
                    ) {
                        Icon(Icons.Default.Print, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Print Bill")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedBookingForFolio = null }) { Text("Close") }
            }
        )
    }

    // 3. RECORD PAYMENT DIALOG
    if (selectedBookingForPayment != null) {
        val b = selectedBookingForPayment!!
        val roomType = rooms.find { it.roomNumber == b.roomNumber }?.roomType ?: b.roomType
        val (ciKey, coKey) = com.example.staydesk.utils.PmsDateUtils.getBookingDateRange(b)
        val nights = com.example.staydesk.utils.PmsDateUtils.getNightCount(ciKey, coKey)
        val perNight = b.roomRent
        val baseTotal = perNight * nights * b.roomQuantity
        val extraServicesTotal = b.extraServices.sumOf { it.amount }
        val tot = if (b.totalAmount > 0.0 && b.totalAmount >= baseTotal) b.totalAmount else (baseTotal + extraServicesTotal)
        val remainingDue = (tot - b.advancePaid).coerceAtLeast(0.0)

        var paymentAmountStr by remember { mutableStateOf(remainingDue.toInt().toString()) }
        var paymentModeStr by remember { mutableStateOf("UPI") }

        AlertDialog(
            onDismissRequest = { selectedBookingForPayment = null },
            title = { Text("Collect Folio Payment", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Guest: ${b.guestName} (${b.guestPhone})", fontSize = 13.sp)
                    Text("Current Outstanding Due: ₹ ${remainingDue.toInt()}", fontWeight = FontWeight.Bold, color = Color(0xFFD32F2F))

                    OutlinedTextField(
                        value = paymentAmountStr,
                        onValueChange = { paymentAmountStr = it.filter { c -> c.isDigit() } },
                        label = { Text("Payment Amount Received *") },
                        prefix = { Text("₹ ") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )

                    Text("Payment Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("UPI", "Cash", "Card").forEach { mode ->
                            FilterChip(
                                selected = paymentModeStr == mode,
                                onClick = { paymentModeStr = mode },
                                label = { Text(mode) },
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = paymentAmountStr.toDoubleOrNull() ?: 0.0
                        if (amt > 0) {
                            val now = System.currentTimeMillis()
                            val existingTx = resolveLedgerPaymentEntries(b)
                            val updatedTx = existingTx + PaymentTransaction(
                                amount = amt,
                                mode = paymentModeStr,
                                timestamp = now
                            )
                            val updatedAdvance = b.advancePaid + amt
                            val updatedBooking = b.copy(
                                advancePaid = updatedAdvance,
                                paymentMode = paymentModeStr,
                                paymentDate = now,
                                paymentTransactions = updatedTx
                            )
                            val hId = HotelSession.hotelId.value?.takeIf { it.isNotBlank() } ?: b.hotelId.ifBlank { "Ganga_Homes_001" }
                            com.example.staydesk.data.BookingRepository.addBooking(updatedBooking.copy(hotelId = hId))

                            Toast.makeText(context, "Payment of ₹${amt.toInt()} recorded successfully!", Toast.LENGTH_SHORT).show()
                            selectedBookingForPayment = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text("Record Payment")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedBookingForPayment = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LedgerSummaryCard(
    badgeText: String,
    badgeBg: Color,
    badgeFg: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = com.example.staydesk.ui.theme.StayDeskGlass.CardColor,
        border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(badgeBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    color = badgeFg
                )
            }
            Column {
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = Color(0xFF475569),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = value,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

private fun formatLedgerInr(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 2
    }
    return "₹${nf.format(round(amount * 100.0) / 100.0)}"
}

private fun formatLedgerRate(rate: Double): String {
    return if (rate % 1.0 == 0.0) "${rate.toInt()}%" else String.format(Locale.US, "%.1f%%", rate)
}

private fun resolveLedgerAgentCommission(
    booking: Booking,
    taxableValue: Double,
    configuredAgents: List<com.example.staydesk.data.AgentPartner>
): Pair<String, Double> {
    val sourceName = booking.bookingSource.ifBlank { booking.bookingAgent }.trim()
    val savedComm = booking.commission.trim()
    val matchedAgent = configuredAgents.find { it.name.equals(sourceName, ignoreCase = true) }
    val rawComm = when {
        savedComm.isNotBlank() && savedComm != "0%" && savedComm != "0" -> savedComm
        matchedAgent != null && matchedAgent.commission.isNotBlank() -> matchedAgent.commission.trim()
        else -> "0%"
    }
    val isPct = rawComm.contains("%")
    return if (isPct) {
        val pct = rawComm.replace("%", "").trim().toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
        val amt = round(taxableValue * pct / 100.0 * 100.0) / 100.0
        val pctStr = formatLedgerRate(pct)
        val label = if (pct > 0.0 && sourceName.isNotBlank()) {
            "Agent Commission ($pctStr · $sourceName)"
        } else if (pct > 0.0) {
            "Agent Commission ($pctStr)"
        } else {
            "Agent Commission"
        }
        label to amt
    } else {
        val fixed = (rawComm.replace("₹", "").replace(",", "").trim().toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
        val label = if (fixed > 0.0 && sourceName.isNotBlank()) {
            "Agent Commission ($sourceName)"
        } else {
            "Agent Commission"
        }
        label to (round(fixed * 100.0) / 100.0)
    }
}

private fun resolveLedgerPaymentEntries(booking: Booking): List<PaymentTransaction> {
    return if (booking.paymentTransactions.isNotEmpty()) {
        booking.paymentTransactions.filter { it.amount > 0.0 }.sortedBy { it.timestamp }
    } else if (booking.advancePaid > 0.0) {
        listOf(
            PaymentTransaction(
                amount = booking.advancePaid,
                mode = booking.paymentMode.ifBlank { "Cash" },
                timestamp = booking.paymentDate.takeIf { it > 0L } ?: booking.timestamp
            )
        )
    } else {
        emptyList()
    }
}
