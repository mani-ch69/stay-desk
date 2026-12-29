package com.example.staydesk.ui.waiter

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.staydesk.data.BookingRepository
import com.example.staydesk.data.HotelSession
import com.example.staydesk.data.PropertyConfigRepository
import com.example.staydesk.data.RoomRepository
import com.example.staydesk.data.model.Booking
import com.example.staydesk.data.model.BookingStatus
import com.example.staydesk.ui.theme.StayDeskGlass
import com.example.staydesk.ui.theme.StayDeskTheme
import com.example.staydesk.utils.PmsDateUtils
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

private val StayDeskNavy = Color(0xFF1E3A8A)

@Composable
fun AdminDashboardContent(
    roomStatuses: List<RoomLiveStatus>,
    bookings: List<Booking> = emptyList(),
    onDeleteBooking: (String) -> Unit = {},
    onViewAllBookings: () -> Unit = {},
    onBookingClick: (Booking) -> Unit = {},
    onNewBookingClick: () -> Unit = {},
    onNewBookingWithPrefill: (checkInKey: String?, checkOutKey: String?, roomId: String?) -> Unit = { _, _, _ -> onNewBookingClick() },
    onDialSelectionStateChanged: (RadialDateSelection?) -> Unit = {},
    onOrdersClick: () -> Unit = {},
    onCallsClick: () -> Unit = {},
    viewModel: AdminMenuViewModel? = null // Made optional for preview
) {
    val liveRooms by RoomRepository.rooms.collectAsState()
    val rooms = remember(roomStatuses, liveRooms) {
        if (liveRooms.isNotEmpty()) liveRooms else roomStatuses.map { it.room }
    }
    val hotelId by HotelSession.hotelId.collectAsState()
    val activeHotelId = hotelId.orEmpty()
    val propertyConfig by PropertyConfigRepository.config.collectAsState()
    val bookingsLoading by BookingRepository.isLoading.collectAsState()

    val todayCal = remember { PmsDateUtils.getIstCalendar(System.currentTimeMillis()) }
    val todayDateKey = remember { PmsDateUtils.istDateKey(System.currentTimeMillis()) }

    var dialYear by remember(activeHotelId) { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var dialMonth by remember(activeHotelId) { mutableIntStateOf(todayCal.get(Calendar.MONTH)) }
    var dialSelection by remember(activeHotelId) {
        mutableStateOf(RadialDateSelection(startDateKey = todayDateKey, endDateKey = todayDateKey))
    }
    var isDateFilterActive by remember(activeHotelId) { mutableStateOf(false) }

    val isPastDateSelected = remember(dialSelection, todayDateKey) {
        dialSelection.startDateKey < todayDateKey
    }

    // Keep parent synced with the currently selected non-past dial date(s)
    LaunchedEffect(isDateFilterActive, dialSelection, isPastDateSelected) {
        onDialSelectionStateChanged(if (isDateFilterActive && !isPastDateSelected) dialSelection else null)
    }

    val nowMs = System.currentTimeMillis()
    val bookingComparator = remember {
        compareBy<Booking> { if (it.checkInDate > 0L) it.checkInDate else it.timestamp }
            .thenBy { it.bookingNumber }
    }

    val defaultUpcomingBookings = remember(bookings) {
        bookings.filter { b ->
            val coTime = if (b.checkOutDate > 0L) b.checkOutDate else b.timestamp
            (nowMs - coTime) <= 24 * 60 * 60 * 1000L
        }.sortedWith(bookingComparator)
    }

    val dateFilteredBookings = remember(bookings, dialSelection, bookingComparator) {
        bookings.filter { b ->
            if (b.status == BookingStatus.CANCELLED) return@filter false
            val (bCi, bCo) = PmsDateUtils.getBookingDateRange(b)
            PmsDateUtils.isOverlap(
                nCiKey = dialSelection.startDateKey,
                nCoKey = dialSelection.checkOutExclusiveKey,
                bCiKey = bCi,
                bCoKey = bCo
            )
        }.sortedWith(bookingComparator)
    }

    val filteredBookings = if (isDateFilterActive) dateFilteredBookings else defaultUpcomingBookings

    val availableRoomCategories = remember(rooms, bookings, dialSelection, propertyConfig.calendarDates) {
        RadialCalendarCache.availableRoomsForSelection(
            rooms = rooms,
            bookings = bookings,
            selection = dialSelection,
            calendarDates = propertyConfig.calendarDates
        )
    }

    // Check whether the selected date or range has any sold-out / closed night
    val isSelectionSoldOut = remember(dialSelection, rooms, bookings, propertyConfig.calendarDates) {
        val totalInventory = RadialCalendarCache.totalRoomInventory(rooms)
        if (totalInventory <= 0) return@remember false
        val nights = dialSelection.nightCount.coerceAtLeast(1)
        var soldOut = false
        for (i in 0 until nights) {
            val k = PmsDateUtils.addDaysToDateKey(dialSelection.startDateKey, i)
            val cfg = propertyConfig.calendarDates[k]
            val closed = cfg != null && (!cfg.isOpen || (cfg.roomsToSell != null && cfg.roomsToSell!! <= 0))
            val cap = cfg?.roomsToSell ?: totalInventory
            val booked = RadialCalendarCache.bookedUnitsForDate(k, bookings)
            if (closed || cap - booked <= 0) {
                soldOut = true
                break
            }
        }
        soldOut
    }

    val inrFormatter = remember {
        NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
            maximumFractionDigits = 0
        }
    }

    val selectedDateLabel = remember(dialSelection) {
        if (dialSelection.isRange) {
            "${RadialCalendarCache.formatDayMonth(dialSelection.startDateKey)} – ${RadialCalendarCache.formatDayMonth(dialSelection.endDateKey)}"
        } else {
            RadialCalendarCache.formatDayMonth(dialSelection.startDateKey)
        }
    }

    val headerTitle = remember(isDateFilterActive, isSelectionSoldOut, selectedDateLabel, filteredBookings.size) {
        if (!isDateFilterActive) {
            "Upcoming Bookings"
        } else {
            val count = filteredBookings.size
            val countSuffix = if (count > 0) " ($count Booking${if (count == 1) "" else "s"})" else ""
            if (isSelectionSoldOut) {
                "Sold Out • $selectedDateLabel$countSuffix"
            } else {
                "Bookings • $selectedDateLabel$countSuffix"
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Radial / Circular Date Selector (replaces Today's Stays card)
            item {
                RadialDateSelector(
                    hotelId = activeHotelId,
                    year = dialYear,
                    monthZeroBased = dialMonth,
                    rooms = rooms,
                    bookings = bookings,
                    calendarDates = propertyConfig.calendarDates,
                    selection = dialSelection,
                    isFilterActive = isDateFilterActive,
                    todayDateKey = todayDateKey,
                    onMonthChange = { newYear, newMonth ->
                        dialYear = newYear
                        dialMonth = newMonth
                    },
                    onSelectionChange = { newSelection ->
                        dialSelection = newSelection
                        isDateFilterActive = true
                    }
                )
            }

            // Available Rooms & Quick "New Booking" button (only for today/future dates with available rooms)
            if (!isPastDateSelected && !isSelectionSoldOut && availableRoomCategories.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = StayDeskGlass.CardColor,
                        border = StayDeskGlass.cardBorder(),
                        shadowElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Available Rooms",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StayDeskGlass.TextPrimary
                                    )
                                    val nights = dialSelection.nightCount
                                    Text(
                                        text = "$selectedDateLabel • $nights Night${if (nights == 1) "" else "s"}",
                                        fontSize = 11.sp,
                                        color = StayDeskGlass.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = {
                                        onNewBookingWithPrefill(
                                            dialSelection.startDateKey,
                                            dialSelection.checkOutFormKey,
                                            null
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StayDeskNavy,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "New Booking",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            availableRoomCategories.forEach { cat ->
                                Surface(
                                    onClick = {
                                        onNewBookingWithPrefill(
                                            dialSelection.startDateKey,
                                            dialSelection.checkOutFormKey,
                                            cat.roomType
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = StayDeskGlass.InnerCardColor,
                                    border = BorderStroke(1.dp, StayDeskGlass.SubtleBorderColor),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(StayDeskNavy.copy(alpha = 0.12f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Bed,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = cat.roomType,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = StayDeskGlass.TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (cat.basePrice > 0.0) {
                                                    Text(
                                                        text = "₹${inrFormatter.format(cat.basePrice)} / night",
                                                        fontSize = 11.sp,
                                                        color = StayDeskGlass.TextMuted
                                                    )
                                                }
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color(0xFF10B981).copy(alpha = 0.14f))
                                                .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "${cat.freeUnits} Free",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF059669)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Date-Filtered / Upcoming Bookings Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = StayDeskGlass.HeaderColor,
                        border = StayDeskGlass.cardBorder()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = headerTitle,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDateFilterActive && isSelectionSoldOut) Color(0xFFEF4444) else StayDeskGlass.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isDateFilterActive) {
                                    Surface(
                                        onClick = {
                                            isDateFilterActive = false
                                            dialYear = todayCal.get(Calendar.YEAR)
                                            dialMonth = todayCal.get(Calendar.MONTH)
                                            dialSelection = RadialDateSelection(
                                                startDateKey = todayDateKey,
                                                endDateKey = todayDateKey
                                            )
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                    ) {
                                        Text(
                                            text = "Reset / All",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "View All",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { onViewAllBookings() }
                                )
                            }
                        }
                    }

                    if (filteredBookings.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = StayDeskGlass.CardColor,
                            border = StayDeskGlass.cardBorder()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bookingsLoading) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        com.example.staydesk.ui.common.StayDeskThrobber(size = 30.dp, strokeWidth = 3.dp)
                                        Text(
                                            text = "Loading bookings...",
                                            color = StayDeskGlass.TextSecondary,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp
                                        )
                                    }
                                } else {
                                    Text(
                                        text = if (isDateFilterActive) {
                                            "No bookings on $selectedDateLabel"
                                        } else {
                                            "No bookings yet"
                                        },
                                        color = StayDeskGlass.TextSecondary,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    } else {
                        filteredBookings.forEach { booking ->
                            val roomType = rooms.find { it.roomNumber == booking.roomNumber }?.roomType
                                ?: booking.roomType.ifBlank { "Room" }
                            RecentBookingItem(
                                booking = booking,
                                roomType = roomType,
                                onClick = { onBookingClick(booking) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun DashboardPreview() {
    StayDeskTheme {
        AdminDashboardContent(
            roomStatuses = emptyList(),
            bookings = listOf(
                Booking(id = "1", bookingNumber = "BK250520001", guestName = "Rohit Sharma", guestPhone = "98765 43210", roomNumber = "101", checkInDate = System.currentTimeMillis()),
                Booking(id = "2", bookingNumber = "BK250520002", guestName = "Amit Verma", guestPhone = "91234 56789", roomNumber = "202", checkInDate = System.currentTimeMillis())
            )
        )
    }
}
