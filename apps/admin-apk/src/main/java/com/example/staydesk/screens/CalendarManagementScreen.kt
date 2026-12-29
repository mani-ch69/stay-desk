package com.example.staydesk.ui.waiter

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.staydesk.data.DateCalendarConfig
import com.example.staydesk.data.PropertyConfigRepository
import com.example.staydesk.data.model.Booking
import com.example.staydesk.data.model.BookingStatus
import com.example.staydesk.data.model.Room
import com.example.staydesk.ui.theme.StayDeskTheme
import com.example.staydesk.utils.PmsDateUtils
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarManagementScreen(
    rooms: List<Room>,
    bookings: List<Booking>,
    onNewBookingClick: () -> Unit = {}
) {
    val liveRooms by com.example.staydesk.data.RoomRepository.rooms.collectAsState()
    val effectiveRooms = remember(rooms, liveRooms) {
        if (liveRooms.isNotEmpty()) liveRooms else rooms
    }

    var calendarMonth by remember { mutableStateOf(Calendar.getInstance()) }
    val sdfMonth = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // MONTH NAVIGATOR TOOLBAR WITH COMPACT VIEW SWITCHER
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Previous Month Arrow
                IconButton(
                    onClick = {
                        calendarMonth = (calendarMonth.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .background(com.example.staydesk.ui.theme.StayDeskGlass.SurfaceColor, CircleShape)
                        .border(1.dp, com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor, CircleShape)
                ) {
                    Icon(Icons.Default.ChevronLeft, "Previous Month", tint = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                }

                // Centered Month Badge
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor),
                    color = com.example.staydesk.ui.theme.StayDeskGlass.SurfaceColor,
                    shadowElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CalendarToday,
                            null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = sdfMonth.format(calendarMonth.time),
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                        )
                    }
                }

                // Next Month Arrow
                IconButton(
                    onClick = {
                        calendarMonth = (calendarMonth.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .background(com.example.staydesk.ui.theme.StayDeskGlass.SurfaceColor, CircleShape)
                        .border(1.dp, com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor, CircleShape)
                ) {
                    Icon(Icons.Default.ChevronRight, "Next Month", tint = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            CalendarMonthView(
                    rooms = effectiveRooms,
                    bookings = bookings,
                    calendarMonth = calendarMonth
                )
        }
    }
}

// -----------------------------------------------------------------------------
// VIEW 1: MONTH CALENDAR VIEW (Original Calendar + Daily Booked Rooms Breakdown)
// -----------------------------------------------------------------------------
@Composable
fun CalendarMonthView(
    rooms: List<Room>,
    bookings: List<Booking>,
    calendarMonth: Calendar
) {
    var selectedDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedBookingForDetail by remember { mutableStateOf<Booking?>(null) }

    // Sync selectedDate with month navigation
    LaunchedEffect(calendarMonth) {
        val selCal = Calendar.getInstance().apply { timeInMillis = selectedDate }
        val isSameMonth = selCal.get(Calendar.YEAR) == calendarMonth.get(Calendar.YEAR) &&
                selCal.get(Calendar.MONTH) == calendarMonth.get(Calendar.MONTH)
        if (!isSameMonth) {
            val today = Calendar.getInstance()
            if (today.get(Calendar.YEAR) == calendarMonth.get(Calendar.YEAR) &&
                today.get(Calendar.MONTH) == calendarMonth.get(Calendar.MONTH)
            ) {
                selectedDate = today.timeInMillis
            } else {
                selectedDate = (calendarMonth.clone() as Calendar).apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                }.timeInMillis
            }
        }
    }

    val context = LocalContext.current
    val propertyConfig by PropertyConfigRepository.config.collectAsState()

    val sdfSelected = remember { SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()) }
    val sdfDateKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val sdfTime = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val sdfDateShort = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }

    val selectedDateKey = remember(selectedDate) { sdfDateKey.format(Date(selectedDate)) }
    val defaultBaseRate = remember(rooms) {
        rooms.firstOrNull { it.basePrice > 0.0 }?.basePrice ?: 1500.0
    }
    val savedDateConfig = remember(propertyConfig.calendarDates, selectedDateKey, defaultBaseRate) {
        propertyConfig.calendarDates[selectedDateKey] ?: DateCalendarConfig(
            isOpen = true,
            basePrice = defaultBaseRate,
            twoPeopleIncreasePct = 20.0,
            threePeopleIncreasePct = 15.0,
            fourPeopleIncreasePct = 10.0
        )
    }

    var isDateOpen by remember(selectedDateKey, savedDateConfig.isOpen) { mutableStateOf(savedDateConfig.isOpen) }
    var basePriceInput by remember(selectedDateKey, savedDateConfig.basePrice) {
        mutableStateOf(savedDateConfig.basePrice.toInt().toString())
    }
    var pct2Input by remember(selectedDateKey, savedDateConfig.twoPeopleIncreasePct) {
        mutableStateOf(savedDateConfig.twoPeopleIncreasePct.toInt().toString())
    }
    var pct3Input by remember(selectedDateKey, savedDateConfig.threePeopleIncreasePct) {
        mutableStateOf(savedDateConfig.threePeopleIncreasePct.toInt().toString())
    }
    var pct4Input by remember(selectedDateKey, savedDateConfig.fourPeopleIncreasePct) {
        mutableStateOf(savedDateConfig.fourPeopleIncreasePct.toInt().toString())
    }

    // All bookings active on the selected date (INCLUSIVE for display)
    val bookingsForSelectedDate by remember(bookings, selectedDateKey) {
        derivedStateOf {
            bookings.filter { b ->
                if (b.status == BookingStatus.CANCELLED) return@filter false
                val (ciKey, coKey) = PmsDateUtils.getBookingDateRange(b)
                (ciKey <= selectedDateKey) && (selectedDateKey <= coKey)
            }
        }
    }

    val occupiedNightBookingsCount = remember(bookings, selectedDateKey) {
        bookings.count { b -> PmsDateUtils.isNightOccupied(selectedDateKey, b) }
    }

    // Single unified scrollable view so all booked rooms can be viewed without getting cut off
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp)
    ) {
        // 1. Monthly Calendar Grid Card
        item {
            Surface(
                modifier = Modifier.padding(horizontal = 16.dp),
                shape = RoundedCornerShape(12.dp),
                color = com.example.staydesk.ui.theme.StayDeskGlass.CardColor,
                border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
                shadowElevation = 0.dp
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    // Week Days Headers
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach {
                            Text(
                                text = it,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    val dates = getDatesForMonth(calendarMonth)
                    dates.chunked(7).forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            week.forEach { date ->
                                if (date == null) {
                                    Spacer(Modifier.weight(1f))
                                } else {
                                    val cal = Calendar.getInstance().apply { time = date }
                                    val isSelected = isSameDay(cal, Calendar.getInstance().apply { timeInMillis = selectedDate })
                                    val isToday = isSameDay(cal, Calendar.getInstance())
                                    val isWeekend = cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY || cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY

                                    val calDayKey = PmsDateUtils.istDateKey(date.time)
                                    val calDayStart = PmsDateUtils.istStartOfDayMs(date.time)
                                    val startOfToday = PmsDateUtils.istStartOfDayMs(System.currentTimeMillis())
                                    val isPastDate = calDayStart < startOfToday

                                    val activeBookingsOnDate = bookings.filter { b ->
                                        if (b.status == BookingStatus.CANCELLED) return@filter false
                                        val (ciKey, coKey) = PmsDateUtils.getBookingDateRange(b)
                                        (ciKey <= calDayKey) && (calDayKey <= coKey)
                                    }

                                    val hasCheckIn = activeBookingsOnDate.any { b ->
                                        val (ciKey, _) = PmsDateUtils.getBookingDateRange(b)
                                        calDayKey == ciKey
                                    }
                                    val hasCheckOut = activeBookingsOnDate.any { b ->
                                        val (_, coKey) = PmsDateUtils.getBookingDateRange(b)
                                        calDayKey == coKey
                                    }
                                    val hasOccupied = activeBookingsOnDate.any { b ->
                                        val (ciKey, coKey) = PmsDateUtils.getBookingDateRange(b)
                                        calDayKey > ciKey && calDayKey < coKey
                                    }

                                    val statusDots = mutableListOf<Color>()
                                    if (hasCheckIn) statusDots.add(Color(0xFF4CAF50))
                                    if (hasOccupied) statusDots.add(Color(0xFF0052FF))
                                    if (hasCheckOut) statusDots.add(Color(0xFFF57C00))
                                    if (propertyConfig.calendarDates[calDayKey]?.isOpen == false) {
                                        statusDots.add(Color(0xFFDC2626))
                                    }

                                    CalendarDayCell(
                                        day = cal.get(Calendar.DAY_OF_MONTH),
                                        isToday = isToday,
                                        isSelected = isSelected,
                                        isWeekend = isWeekend,
                                        isPastDate = isPastDate,
                                        statusDots = statusDots,
                                        onClick = { selectedDate = cal.timeInMillis },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (week.size < 7) repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }

                    CalendarLegend()
                }
            }
        }

        // 2. Bookings on Selected Date (shown right below Calendar only when present)
        if (bookingsForSelectedDate.isNotEmpty()) {
            item {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Bookings on ${sdfSelected.format(Date(selectedDate))}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                        )
                        Text(
                            text = "${bookingsForSelectedDate.size} Booking(s) on this date",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "$occupiedNightBookingsCount / ${rooms.size} Booked",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            items(bookingsForSelectedDate, key = { it.id }) { booking ->
                val roomType = rooms.find { it.roomNumber == booking.roomNumber }?.roomType
                    ?: booking.roomType.ifBlank { "Room ${booking.roomNumber}".trim() }

                val (bCiKey, bCoKey) = PmsDateUtils.getBookingDateRange(booking)
                val isCheckIn = selectedDateKey == bCiKey
                val isCheckOut = selectedDateKey == bCoKey

                val label: String
                val color: Color
                val icon: androidx.compose.ui.graphics.vector.ImageVector

                if (isCheckIn) {
                    label = "Check-in Today"
                    color = Color(0xFF16A34A)
                    icon = Icons.AutoMirrored.Filled.Login
                } else if (isCheckOut) {
                    label = "Check-out Today"
                    color = Color(0xFFEA580C)
                    icon = Icons.AutoMirrored.Filled.Logout
                } else {
                    label = "Stay / Occupied"
                    color = Color(0xFF0052FF)
                    icon = Icons.Default.Bed
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .clickable { selectedBookingForDetail = booking },
                    shape = RoundedCornerShape(16.dp),
                    colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
                    elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation(),
                    border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder()
                ) {
                    Row(modifier = Modifier.height(IntrinsicSize.Min).fillMaxWidth()) {
                        // Left Accent Color Stripe
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .fillMaxHeight()
                                .background(color)
                        )

                        Column(modifier = Modifier.padding(12.dp).fillMaxWidth()) {
                            // Top Row: Room Number Badge + Status Pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFEFF6FF),
                                    border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.MeetingRoom, null, modifier = Modifier.size(14.dp), tint = Color(0xFF1D4ED8))
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = if (booking.roomNumber.isNotBlank()) {
                                                val prefix = if (booking.roomNumber.startsWith("Room", ignoreCase = true)) "" else "Room "
                                                val qtySuffix = if (booking.roomQuantity > 1) " (${booking.roomQuantity} Rooms)" else ""
                                                "$prefix${booking.roomNumber}$qtySuffix"
                                            } else {
                                                "Room (${booking.roomType.ifBlank { "Unassigned" }})"
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color(0xFF1D4ED8)
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = color.copy(alpha = 0.12f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(icon, null, modifier = Modifier.size(12.dp), tint = color)
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = color
                                        )
                                    }
                                }
                            }

                            // Channel / Source badge for Multi-Channel iCal Sync
                            val channelRaw = booking.externalChannel.ifBlank {
                                booking.source.ifBlank { booking.bookingSource }
                            }
                            val channelLabel = com.example.staydesk.data.RoomRepository.channelDisplayLabel(channelRaw)
                            val channelColor = Color(com.example.staydesk.data.RoomRepository.channelColorHex(channelRaw))
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = channelColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, channelColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = if (booking.isExternalSync) "$channelLabel · Synced" else channelLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = channelColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }

                            Spacer(Modifier.height(8.dp))

                            // Guest Info & Rent
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = booking.guestName.ifBlank { "Guest" },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "$roomType • ${booking.numberOfGuests} Guests",
                                            fontSize = 12.sp,
                                            color = Color(0xFF64748B)
                                        )
                                        if (booking.guestPhone.isNotBlank()) {
                                            Text(" • ", color = Color(0xFF94A3B8))
                                            Text(booking.guestPhone, fontSize = 12.sp, color = Color(0xFF64748B))
                                        }
                                    }
                                }

                                if (booking.totalAmount > 0.0) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "₹${booking.totalAmount.toInt()}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                                        )
                                        Text(
                                            text = if (booking.advancePaid > 0.0) "Paid ₹${booking.advancePaid.toInt()}" else "Unpaid",
                                            fontSize = 11.sp,
                                            color = if (booking.advancePaid > 0.0) Color(0xFF16A34A) else Color(0xFFDC2626)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            HorizontalDivider(color = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor)
                            Spacer(Modifier.height(6.dp))

                            // Stay Timing
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val inStr = if (booking.checkInDate > 0L) "${sdfDateShort.format(Date(booking.checkInDate))} (${sdfTime.format(Date(booking.checkInDate))})" else "N/A"
                                val outStr = if (booking.checkOutDate > 0L) "${sdfDateShort.format(Date(booking.checkOutDate))} (${sdfTime.format(Date(booking.checkOutDate))})" else "N/A"

                                Text(
                                    text = "Stay: $inStr → $outStr",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )

                                Text(
                                    text = "View Details ›",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Date Availability (Open / Close)
        item {
            Spacer(Modifier.height(12.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
                border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
                elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Availability (${sdfSelected.format(Date(selectedDate))})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                            )
                            Text(
                                text = if (isDateOpen) "Date is open for bookings" else "Date is closed for bookings",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isDateOpen) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                        ) {
                            Text(
                                text = if (isDateOpen) "OPEN" else "CLOSED",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isDateOpen) Color(0xFF16A34A) else Color(0xFFDC2626)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val saveOpenState: (Boolean) -> Unit = { open ->
                            isDateOpen = open
                            val updatedConfig = savedDateConfig.copy(
                                isOpen = open,
                                basePrice = basePriceInput.toDoubleOrNull() ?: defaultBaseRate,
                                twoPeopleIncreasePct = pct2Input.toDoubleOrNull() ?: 20.0,
                                threePeopleIncreasePct = pct3Input.toDoubleOrNull() ?: 15.0,
                                fourPeopleIncreasePct = pct4Input.toDoubleOrNull() ?: 10.0
                            )
                            PropertyConfigRepository.saveDateCalendarConfig(selectedDateKey, updatedConfig) {
                                Toast.makeText(
                                    context,
                                    "${sdfSelected.format(Date(selectedDate))} marked ${if (open) "OPEN" else "CLOSED"}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        Button(
                            onClick = { saveOpenState(true) },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDateOpen) Color(0xFF16A34A) else Color(0xFFE2E8F0),
                                contentColor = if (isDateOpen) Color.White else Color(0xFF475569)
                            )
                        ) {
                            Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Date", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        Button(
                            onClick = { saveOpenState(false) },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (!isDateOpen) Color(0xFFDC2626) else Color(0xFFE2E8F0),
                                contentColor = if (!isDateOpen) Color.White else Color(0xFF475569)
                            )
                        ) {
                            Icon(Icons.Default.Block, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Close Date", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // 4. Booked / Total
        item {
            Spacer(Modifier.height(12.dp))
            val defaultTotalRooms = remember(rooms) { rooms.sumOf { it.totalUnits.coerceAtLeast(1) } }
            val totalRooms = savedDateConfig.roomsToSell ?: defaultTotalRooms
            val bookedCount = remember(bookings, selectedDateKey) {
                bookings.filter { com.example.staydesk.utils.PmsDateUtils.isNightOccupied(selectedDateKey, it) }.sumOf { b ->
                    val roomUnits = b.roomNumber.split(",").count { it.trim().isNotBlank() }
                    maxOf(b.roomQuantity.coerceAtLeast(1), roomUnits)
                }
            }
            val remainingRooms = if (!isDateOpen) 0 else (totalRooms - bookedCount).coerceAtLeast(0)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
                border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
                elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Booked / Total",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                        )
                        Text(
                            text = if (isDateOpen) "$remainingRooms room(s) available" else "Closed for this date",
                            fontSize = 12.sp,
                            color = if (isDateOpen && remainingRooms > 0) Color(0xFF16A34A) else Color(0xFFDC2626),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                    ) {
                        Text(
                            text = "$bookedCount / $totalRooms",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            color = Color(0xFF1D4ED8)
                        )
                    }
                }
            }
        }
    }

    // Booking Details Dialog
    if (selectedBookingForDetail != null) {
        BookingDetailDialog(
            booking = selectedBookingForDetail!!,
            onDismiss = { selectedBookingForDetail = null }
        )
    }
}

// -----------------------------------------------------------------------------
// DIALOG: Booking Details
// -----------------------------------------------------------------------------
@Composable
fun BookingDetailDialog(
    booking: Booking,
    onDismiss: () -> Unit
) {
    val sdf = remember { SimpleDateFormat("EEE, dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = com.example.staydesk.ui.theme.StayDeskGlass.SurfaceColor,
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .padding(16.dp),
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(booking.guestName.ifBlank { "Guest" }, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                        Text("Booking #${booking.bookingNumber.ifBlank { booking.id.take(8) }}", fontSize = 12.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, null, tint = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor)
                Spacer(Modifier.height(14.dp))

                val roomQtySuffix = if (booking.roomQuantity > 1) " (${booking.roomQuantity} Rooms)" else ""
                BookingDetailRow("Room", "Room ${booking.roomNumber}$roomQtySuffix • ${booking.roomType.ifBlank { "Deluxe Room" }}")
                BookingDetailRow("Check-in", sdf.format(Date(booking.checkInDate)))
                BookingDetailRow("Check-out", sdf.format(Date(booking.checkOutDate)))
                BookingDetailRow("Phone", booking.guestPhone.ifBlank { "N/A" })
                BookingDetailRow("Guests", "${booking.numberOfGuests} Guests")
                BookingDetailRow("Total Amount", "₹${booking.totalAmount}")
                BookingDetailRow("Advance Paid", "₹${booking.advancePaid}")
                BookingDetailRow("Status", booking.status.name)

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun BookingDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = Color.Gray)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
    }
}

@Preview(showBackground = true)
@Composable
fun CalendarPreview() {
    StayDeskTheme {
        CalendarManagementScreen(
            rooms = emptyList(),
            bookings = listOf(
                Booking(guestName = "Rohit Sharma", roomNumber = "101", checkInDate = System.currentTimeMillis()),
                Booking(guestName = "Amit Verma", roomNumber = "202", checkInDate = System.currentTimeMillis() - 86400000, checkOutDate = System.currentTimeMillis() + 86400000)
            )
        )
    }
}

private fun getDatesForMonth(month: Calendar): List<Date?> {
    val dates = mutableListOf<Date?>()
    val cal = (month.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
        val firstDay = get(Calendar.DAY_OF_WEEK)
        val offset = if (firstDay == Calendar.SUNDAY) 6 else firstDay - 2
        repeat(offset) { dates.add(null) }
    }
    val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    repeat(maxDay) {
        dates.add(cal.time)
        cal.add(Calendar.DAY_OF_MONTH, 1)
    }
    return dates
}



private fun isSameDay(cal1: Calendar, cal2: Calendar): Boolean {
    return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
           cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
}
