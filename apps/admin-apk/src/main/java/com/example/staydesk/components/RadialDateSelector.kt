package com.example.staydesk.ui.waiter

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.staydesk.data.DateCalendarConfig
import com.example.staydesk.data.model.Booking
import com.example.staydesk.data.model.BookingStatus
import com.example.staydesk.data.model.Room
import com.example.staydesk.ui.theme.StayDeskGlass
import com.example.staydesk.ui.theme.StayDeskThemeController
import com.example.staydesk.utils.PmsDateUtils
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

enum class DayAvailabilityStatus {
    AVAILABLE,
    LIMITED,
    SOLD_OUT
}

data class RadialDayInfo(
    val dayOfMonth: Int,
    val dateKey: String,
    val totalRooms: Int,
    val bookedRooms: Int,
    val availableRooms: Int,
    val isClosed: Boolean,
    val status: DayAvailabilityStatus
)

data class RadialDateSelection(
    val startDateKey: String,
    val endDateKey: String // same as start for single date; check-out date for range (e.g. 26 Dec -> 28 Dec = 2 nights)
) {
    val isRange: Boolean get() = endDateKey > startDateKey

    /**
     * Nights count:
     * - Single date (26 Dec) = 1 Night (check-in 26 Dec, check-out 27 Dec)
     * - Range (26 Dec - 28 Dec) = 2 Nights (check-in 26 Dec, check-out 28 Dec)
     */
    val nightCount: Int
        get() = if (isRange) {
            PmsDateUtils.getNightCount(startDateKey, endDateKey).coerceAtLeast(1)
        } else {
            1
        }

    /** Checkout date key (exclusive upper bound for occupied-night overlap checks). */
    val checkOutExclusiveKey: String
        get() = if (isRange) endDateKey else PmsDateUtils.addDaysToDateKey(startDateKey, 1)

    /** Checkout key to pass to New Booking form (null when single date so form defaults to +1 night). */
    val checkOutFormKey: String?
        get() = if (isRange) endDateKey else null

    fun contains(dateKey: String): Boolean = dateKey >= startDateKey && dateKey <= endDateKey
}

data class AvailableRoomCategoryInfo(
    val roomCategoryId: String,
    val roomNumber: String,
    val roomType: String,
    val totalUnits: Int,
    val freeUnits: Int,
    val basePrice: Double
)

/**
 * Pure inventory & cache helper scoped strictly per active hotel session.
 * Cleared on logout or hotel switch via [clear].
 */
object RadialCalendarCache {
    private val IST = TimeZone.getTimeZone("Asia/Kolkata")
    private val MONTH_SHORT = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val MONTH_UPPER = arrayOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

    private data class CacheEntry(
        val signature: Int,
        val days: List<RadialDayInfo>
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    @Volatile
    private var cachedHotelId: String? = null

    fun clear() {
        cache.clear()
        cachedHotelId = null
    }

    fun formatMonthYear(year: Int, monthZeroBased: Int, upper: Boolean = false): String {
        val idx = monthZeroBased.coerceIn(0, 11)
        val label = if (upper) MONTH_UPPER[idx] else MONTH_SHORT[idx]
        return "$label $year"
    }

    fun formatDayMonth(dateKey: String): String {
        return try {
            val parts = dateKey.split("-")
            val m = parts[1].toInt() - 1
            val d = parts[2].toInt()
            "$d ${MONTH_SHORT[m.coerceIn(0, 11)]}"
        } catch (_: Exception) {
            dateKey
        }
    }

    fun makeDateKey(year: Int, monthZeroBased: Int, day: Int): String {
        return String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroBased + 1, day)
    }

    /** Converts an IST "yyyy-MM-dd" date key into a 12:00 PM noon epoch timestamp (no timezone shift). */
    fun dateKeyToNoonMs(dateKey: String): Long? {
        return try {
            val parts = dateKey.trim().split("-")
            if (parts.size != 3) return null
            Calendar.getInstance(IST, Locale.US).apply {
                set(Calendar.YEAR, parts[0].toInt())
                set(Calendar.MONTH, parts[1].toInt() - 1)
                set(Calendar.DAY_OF_MONTH, parts[2].toInt())
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Computes per-category room availability across all nights of [selection].
     * Uses the active hotel's rooms, bookings, and calendarDates only.
     */
    fun availableRoomsForSelection(
        rooms: List<Room>,
        bookings: List<Booking>,
        selection: RadialDateSelection,
        calendarDates: Map<String, DateCalendarConfig>
    ): List<AvailableRoomCategoryInfo> {
        if (rooms.isEmpty()) return emptyList()
        val nights = selection.nightCount.coerceAtLeast(1)
        val totalInventory = totalRoomInventory(rooms)

        // If any night is closed globally or capped at 0, nothing is available.
        for (i in 0 until nights) {
            val dayKey = PmsDateUtils.addDaysToDateKey(selection.startDateKey, i)
            val cfg = calendarDates[dayKey]
            val closed = cfg != null && (!cfg.isOpen || (cfg.roomsToSell != null && cfg.roomsToSell!! <= 0))
            if (closed) return emptyList()
        }

        // Check global daily cap across property nights
        val globalMinFree = (0 until nights).minOf { i ->
            val dayKey = PmsDateUtils.addDaysToDateKey(selection.startDateKey, i)
            val cfg = calendarDates[dayKey]
            val cap = cfg?.roomsToSell ?: totalInventory
            val bookedTotal = bookedUnitsForDate(dayKey, bookings)
            (cap - bookedTotal).coerceAtLeast(0)
        }
        if (globalMinFree <= 0) return emptyList()

        val grouped = rooms.groupBy { it.roomType.trim().ifBlank { "Room ${it.roomNumber}" } }
        return grouped.mapNotNull { (typeName, group) ->
            val sample = group.first()
            val catUnits = group.sumOf { it.totalUnits.coerceAtLeast(1) }
            val catRoomNumbers = group.map { it.roomNumber.trim() }.filter { it.isNotEmpty() }.toSet()

            val minFreeForCat = (0 until nights).minOf { i ->
                val dayKey = PmsDateUtils.addDaysToDateKey(selection.startDateKey, i)
                val bookedInCat = bookings
                    .filter { b ->
                        if (b.status == BookingStatus.CANCELLED || !PmsDateUtils.isNightOccupied(dayKey, b)) return@filter false
                        val matchesType = b.roomType.trim().equals(typeName, ignoreCase = true)
                        val matchesRoomNo = b.roomNumber.split(",").any { it.trim() in catRoomNumbers }
                        matchesType || matchesRoomNo
                    }
                    .sumOf { b ->
                        val roomUnits = b.roomNumber.split(",").count { it.trim().isNotBlank() }
                        maxOf(b.roomQuantity.coerceAtLeast(1), roomUnits)
                    }
                (catUnits - bookedInCat).coerceAtLeast(0)
            }.coerceAtMost(globalMinFree)

            if (minFreeForCat <= 0) {
                null
            } else {
                AvailableRoomCategoryInfo(
                    roomCategoryId = sample.roomCategoryId.ifBlank { sample.roomNumber },
                    roomNumber = sample.roomNumber,
                    roomType = typeName,
                    totalUnits = catUnits,
                    freeUnits = minFreeForCat,
                    basePrice = sample.basePrice
                )
            }
        }
    }

    fun daysInMonth(year: Int, monthZeroBased: Int): Int {
        val cal = Calendar.getInstance(IST, Locale.US).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun totalRoomInventory(rooms: List<Room>): Int {
        return rooms.sumOf { it.totalUnits.coerceAtLeast(1) }
    }

    fun bookedUnitsForDate(dateKey: String, bookings: List<Booking>): Int {
        return bookings
            .filter { b -> b.status != BookingStatus.CANCELLED && PmsDateUtils.isNightOccupied(dateKey, b) }
            .sumOf { b ->
                val roomUnits = b.roomNumber.split(",").count { it.trim().isNotBlank() }
                maxOf(b.roomQuantity.coerceAtLeast(1), roomUnits)
            }
    }

    fun computeDayStatus(totalRooms: Int, availableRooms: Int, isClosed: Boolean): DayAvailabilityStatus {
        return when {
            isClosed || (totalRooms > 0 && availableRooms <= 0) -> DayAvailabilityStatus.SOLD_OUT
            totalRooms == 0 -> DayAvailabilityStatus.AVAILABLE
            availableRooms in 1..2 && availableRooms < totalRooms -> DayAvailabilityStatus.LIMITED
            else -> DayAvailabilityStatus.AVAILABLE
        }
    }

    /**
     * Converts a touch point relative to the dial center into a 1-based day index.
     * Day 1 starts at 12 o'clock (-90 deg) and sweeps clockwise.
     */
    fun pointToDay(
        touchX: Float,
        touchY: Float,
        centerX: Float,
        centerY: Float,
        daysInMonth: Int,
        minRadiusPx: Float,
        maxRadiusPx: Float
    ): Int? {
        if (daysInMonth <= 0) return null
        val dx = touchX - centerX
        val dy = touchY - centerY
        val dist = hypot(dx, dy)
        if (dist < minRadiusPx || dist > maxRadiusPx) return null

        // Shift atan2 so 12 o'clock is 0 degrees and increases clockwise.
        var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0
        if (angleDeg < 0.0) angleDeg += 360.0
        val sweepPerDay = 360.0 / daysInMonth.toDouble()
        val idx = floor(angleDeg / sweepPerDay).toInt().coerceIn(0, daysInMonth - 1)
        return idx + 1
    }

    fun getOrComputeMonth(
        hotelId: String,
        year: Int,
        monthZeroBased: Int,
        rooms: List<Room>,
        bookings: List<Booking>,
        calendarDates: Map<String, DateCalendarConfig>
    ): List<RadialDayInfo> {
        val cleanHotel = hotelId.ifBlank { "default" }
        if (cachedHotelId != null && cachedHotelId != cleanHotel) {
            cache.clear()
        }
        cachedHotelId = cleanHotel

        val monthPrefix = String.format(Locale.US, "%04d-%02d-", year, monthZeroBased + 1)
        val relevantBookings = bookings.filter { b ->
            b.status != BookingStatus.CANCELLED &&
                b.let {
                    val (ci, co) = PmsDateUtils.getBookingDateRange(it)
                    val mStart = "${monthPrefix}01"
                    val mEndExcl = PmsDateUtils.addDaysToDateKey("${monthPrefix}01", daysInMonth(year, monthZeroBased))
                    PmsDateUtils.isOverlap(mStart, mEndExcl, ci, co)
                }
        }
        val relevantDates = calendarDates.filterKeys { it.startsWith(monthPrefix) }
        val defaultTotalRooms = totalRoomInventory(rooms)

        var sig = defaultTotalRooms
        sig = 31 * sig + relevantBookings.size
        relevantBookings.forEach { b ->
            val (ci, co) = PmsDateUtils.getBookingDateRange(b)
            sig = 31 * sig + b.id.hashCode()
            sig = 31 * sig + ci.hashCode()
            sig = 31 * sig + co.hashCode()
            sig = 31 * sig + b.roomQuantity
            sig = 31 * sig + b.roomNumber.hashCode()
            sig = 31 * sig + b.status.ordinal
        }
        relevantDates.entries.sortedBy { it.key }.forEach { (k, v) ->
            sig = 31 * sig + k.hashCode()
            sig = 31 * sig + (if (v.isOpen) 1 else 0)
            sig = 31 * sig + (v.roomsToSell ?: -1)
        }

        val cacheKey = "$cleanHotel|${monthPrefix.removeSuffix("-")}"
        cache[cacheKey]?.let { existing ->
            if (existing.signature == sig) return existing.days
        }

        val totalDays = daysInMonth(year, monthZeroBased)
        val days = (1..totalDays).map { day ->
            val key = makeDateKey(year, monthZeroBased, day)
            val cfg = relevantDates[key]
            val isClosed = cfg != null && (!cfg.isOpen || (cfg.roomsToSell != null && cfg.roomsToSell!! <= 0))
            val cap = cfg?.roomsToSell ?: defaultTotalRooms
            val booked = bookedUnitsForDate(key, relevantBookings)
            val available = if (isClosed) 0 else (cap - booked).coerceAtLeast(0)
            val status = computeDayStatus(cap, available, isClosed)
            RadialDayInfo(
                dayOfMonth = day,
                dateKey = key,
                totalRooms = cap,
                bookedRooms = booked,
                availableRooms = available,
                isClosed = isClosed,
                status = status
            )
        }
        cache[cacheKey] = CacheEntry(signature = sig, days = days)
        return days
    }
}

private val ColorAmberLimited = Color(0xFFF59E0B)
private val ColorCoralSoldOut = Color(0xFFEF4444)
private val ColorNavySelected = Color(0xFF1E3A8A)
private val ColorEmeraldFree = Color(0xFF10B981)

@Composable
fun RadialDateSelector(
    hotelId: String,
    year: Int,
    monthZeroBased: Int,
    rooms: List<Room>,
    bookings: List<Booking>,
    calendarDates: Map<String, DateCalendarConfig>,
    selection: RadialDateSelection,
    isFilterActive: Boolean,
    todayDateKey: String = remember { PmsDateUtils.istDateKey(System.currentTimeMillis()) },
    onMonthChange: (newYear: Int, newMonthZeroBased: Int) -> Unit,
    onSelectionChange: (RadialDateSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isDark = StayDeskThemeController.isDarkTheme

    val monthDays = remember(hotelId, year, monthZeroBased, rooms, bookings, calendarDates) {
        RadialCalendarCache.getOrComputeMonth(
            hotelId = hotelId,
            year = year,
            monthZeroBased = monthZeroBased,
            rooms = rooms,
            bookings = bookings,
            calendarDates = calendarDates
        )
    }

    val daysInMonth = monthDays.size.coerceAtLeast(1)

    // Summary availability for the currently displayed selection (minimum free across selected nights)
    val selectedSummary = remember(selection, hotelId, rooms, bookings, calendarDates) {
        val nights = selection.nightCount.coerceAtLeast(1)
        val defaultTotal = RadialCalendarCache.totalRoomInventory(rooms)
        var minAvail = Int.MAX_VALUE
        var anyClosed = false
        var anyZeroRooms = defaultTotal <= 0

        for (i in 0 until nights) {
            val k = PmsDateUtils.addDaysToDateKey(selection.startDateKey, i)
            val cfg = calendarDates[k]
            val closed = cfg != null && (!cfg.isOpen || (cfg.roomsToSell != null && cfg.roomsToSell!! <= 0))
            val cap = cfg?.roomsToSell ?: defaultTotal
            if (cap > 0) anyZeroRooms = false
            val booked = RadialCalendarCache.bookedUnitsForDate(k, bookings)
            val avail = if (closed) 0 else (cap - booked).coerceAtLeast(0)
            if (closed) anyClosed = true
            if (avail < minAvail) minAvail = avail
        }
        if (minAvail == Int.MAX_VALUE) minAvail = 0
        Triple(minAvail, anyClosed, anyZeroRooms)
    }

    val (minAvailable, anyClosed, noRoomsConfigured) = selectedSummary

    val availableWedgeColor = if (isDark) Color(0xFF1E293B).copy(alpha = 0.92f) else Color(0xFFE2E8F0).copy(alpha = 0.78f)
    val selectedStrokeColor = if (isDark) Color(0xFF60A5FA) else Color.White
    val dayTextColor = StayDeskGlass.TextSecondary
    val selectedDayTextColor = if (isDark) Color(0xFFF8FAFC) else ColorNavySelected
    val hubColor = if (isDark) Color(0xFF0F172A).copy(alpha = 0.95f) else Color.White.copy(alpha = 0.94f)
    val hubBorderColor = if (isDark) Color(0xFF334155) else Color.White

    // Live drag tracking refs
    val latestMonthDays by rememberUpdatedState(monthDays)
    val latestYear by rememberUpdatedState(year)
    val latestMonth by rememberUpdatedState(monthZeroBased)
    val latestOnChange by rememberUpdatedState(onSelectionChange)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = StayDeskGlass.CardColor,
        border = StayDeskGlass.cardBorder(),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Radial Dial Area (sized larger so the center hub & < > month buttons are easy to tap)
            Box(
                modifier = Modifier
                    .size(320.dp)
                    .align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center
            ) {
                val labelRadiusPx = with(density) { 148.dp.toPx() }
                val ringOuterPx = with(density) { 132.dp.toPx() }
                val ringInnerPx = with(density) { 94.dp.toPx() }
                val minTouchPx = with(density) { 90.dp.toPx() }
                val maxTouchPx = with(density) { 160.dp.toPx() }
                val labelTextSizePx = with(density) { 10.5.sp.toPx() }
                val selectedTextSizePx = with(density) { 12.sp.toPx() }

                val labelPaint = remember(dayTextColor, labelTextSizePx) {
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textAlign = Paint.Align.CENTER
                        textSize = labelTextSizePx
                        color = dayTextColor.toArgb()
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    }
                }
                val selectedLabelPaint = remember(selectedDayTextColor, selectedTextSizePx) {
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textAlign = Paint.Align.CENTER
                        textSize = selectedTextSizePx
                        color = selectedDayTextColor.toArgb()
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                }

                var dragAnchorDay by remember { mutableStateOf<Int?>(null) }
                var lastHapticDay by remember { mutableStateOf<Int?>(null) }
                var tapAnchorDateKey by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(isFilterActive) {
                    if (!isFilterActive) tapAnchorDateKey = null
                }

                val latestIsFilterActive by rememberUpdatedState(isFilterActive)
                val latestTapAnchor by rememberUpdatedState(tapAnchorDateKey)

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(daysInMonth, year, monthZeroBased) {
                            detectTapGestures { offset ->
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val tappedDay = RadialCalendarCache.pointToDay(
                                    touchX = offset.x,
                                    touchY = offset.y,
                                    centerX = cx,
                                    centerY = cy,
                                    daysInMonth = latestMonthDays.size,
                                    minRadiusPx = minTouchPx,
                                    maxRadiusPx = maxTouchPx
                                ) ?: return@detectTapGestures
                                val tappedKey = RadialCalendarCache.makeDateKey(latestYear, latestMonth, tappedDay)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                                val anchor = if (latestIsFilterActive) latestTapAnchor else null
                                if (anchor == null) {
                                    // 1st tap (or 3rd tap after completing a range): start new Check-in
                                    tapAnchorDateKey = tappedKey
                                    latestOnChange(RadialDateSelection(startDateKey = tappedKey, endDateKey = tappedKey))
                                } else if (tappedKey == anchor) {
                                    // Tapped same day again: keep single date and reset anchor
                                    tapAnchorDateKey = null
                                    latestOnChange(RadialDateSelection(startDateKey = tappedKey, endDateKey = tappedKey))
                                } else {
                                    // 2nd tap: complete Check-in -> Check-out range
                                    val minKey = minOf(anchor, tappedKey)
                                    val maxKey = maxOf(anchor, tappedKey)
                                    tapAnchorDateKey = null
                                    latestOnChange(RadialDateSelection(startDateKey = minKey, endDateKey = maxKey))
                                }
                            }
                        }
                        .pointerInput(daysInMonth, year, monthZeroBased) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val startDay = RadialCalendarCache.pointToDay(
                                        touchX = offset.x,
                                        touchY = offset.y,
                                        centerX = cx,
                                        centerY = cy,
                                        daysInMonth = latestMonthDays.size,
                                        minRadiusPx = minTouchPx,
                                        maxRadiusPx = maxTouchPx
                                    )
                                    tapAnchorDateKey = null
                                    dragAnchorDay = startDay
                                    lastHapticDay = startDay
                                    if (startDay != null) {
                                        val key = RadialCalendarCache.makeDateKey(latestYear, latestMonth, startDay)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnChange(RadialDateSelection(startDateKey = key, endDateKey = key))
                                    }
                                },
                                onDragEnd = {
                                    dragAnchorDay = null
                                    lastHapticDay = null
                                },
                                onDragCancel = {
                                    dragAnchorDay = null
                                    lastHapticDay = null
                                },
                                onDrag = { change, _ ->
                                    val anchor = dragAnchorDay ?: return@detectDragGestures
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val currentDay = RadialCalendarCache.pointToDay(
                                        touchX = change.position.x,
                                        touchY = change.position.y,
                                        centerX = cx,
                                        centerY = cy,
                                        daysInMonth = latestMonthDays.size,
                                        minRadiusPx = minTouchPx * 0.65f,
                                        maxRadiusPx = maxTouchPx * 1.15f
                                    ) ?: return@detectDragGestures
                                    change.consume()
                                    if (currentDay != lastHapticDay) {
                                        lastHapticDay = currentDay
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val minD = minOf(anchor, currentDay)
                                        val maxD = maxOf(anchor, currentDay)
                                        latestOnChange(
                                            RadialDateSelection(
                                                startDateKey = RadialCalendarCache.makeDateKey(latestYear, latestMonth, minD),
                                                endDateKey = RadialCalendarCache.makeDateKey(latestYear, latestMonth, maxD)
                                            )
                                        )
                                    }
                                }
                            )
                        }
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val strokeWidth = ringOuterPx - ringInnerPx
                    val arcRadius = (ringOuterPx + ringInnerPx) / 2f
                    val arcTopLeft = Offset(cx - arcRadius, cy - arcRadius)
                    val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

                    val sweepPerDay = 360f / monthDays.size.coerceAtLeast(1)
                    val gapDeg = 1.6f
                    val drawSweep = (sweepPerDay - gapDeg).coerceAtLeast(1f)

                    // Draw each day segment
                    monthDays.forEachIndexed { idx, info ->
                        val startAngle = -90f + idx * sweepPerDay + gapDeg / 2f
                        val isSelected = selection.contains(info.dateKey)
                        val isToday = info.dateKey == todayDateKey

                        val fillColor = when {
                            isSelected -> ColorNavySelected
                            info.status == DayAvailabilityStatus.SOLD_OUT -> ColorCoralSoldOut
                            info.status == DayAvailabilityStatus.LIMITED -> ColorAmberLimited
                            else -> availableWedgeColor
                        }

                        drawArc(
                            color = fillColor,
                            startAngle = startAngle,
                            sweepAngle = drawSweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )

                        // Subtle accent inner/outer highlight for selected dates or today
                        if (isSelected) {
                            val outerHighlightRadius = ringOuterPx + 2.dp.toPx()
                            drawArc(
                                color = selectedStrokeColor,
                                startAngle = startAngle,
                                sweepAngle = drawSweep,
                                useCenter = false,
                                topLeft = Offset(cx - outerHighlightRadius, cy - outerHighlightRadius),
                                size = Size(outerHighlightRadius * 2f, outerHighlightRadius * 2f),
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Butt)
                            )
                        } else if (isToday && !isFilterActive) {
                            val todayRadius = ringOuterPx + 2.dp.toPx()
                            drawArc(
                                color = ColorNavySelected,
                                startAngle = startAngle,
                                sweepAngle = drawSweep,
                                useCenter = false,
                                topLeft = Offset(cx - todayRadius, cy - todayRadius),
                                size = Size(todayRadius * 2f, todayRadius * 2f),
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Butt)
                            )
                        }

                        // Day number positioned just outside the ring segment
                        val midAngleRad = ((startAngle + drawSweep / 2f) * PI / 180.0)
                        val tx = cx + (labelRadiusPx * cos(midAngleRad)).toFloat()
                        val ty = cy + (labelRadiusPx * sin(midAngleRad)).toFloat() +
                            (if (isSelected || isToday) selectedTextSizePx else labelTextSizePx) * 0.35f
                        val paint = if (isSelected || isToday) selectedLabelPaint else labelPaint
                        drawContext.canvas.nativeCanvas.drawText(
                            info.dayOfMonth.toString(),
                            tx,
                            ty,
                            paint
                        )
                    }
                }

                // Center Hub (Crisp frosted circle inside the dial)
                Box(
                    modifier = Modifier
                        .size(174.dp)
                        .clip(CircleShape)
                        .background(hubColor)
                        .border(1.5.dp, hubBorderColor, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Top: Month switcher (< Dec 2026 >) with generous touch targets
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(StayDeskGlass.PillSurfaceColor.copy(alpha = 0.7f))
                                    .clickable {
                                        val prevMonth = if (monthZeroBased == 0) 11 else monthZeroBased - 1
                                        val prevYear = if (monthZeroBased == 0) year - 1 else year
                                        onMonthChange(prevYear, prevMonth)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronLeft,
                                    contentDescription = "Previous month",
                                    tint = StayDeskGlass.TextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Text(
                                text = RadialCalendarCache.formatMonthYear(year, monthZeroBased, upper = true),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.4.sp,
                                color = StayDeskGlass.TextPrimary,
                                maxLines = 1
                            )

                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(StayDeskGlass.PillSurfaceColor.copy(alpha = 0.7f))
                                    .clickable {
                                        val nextMonth = if (monthZeroBased == 11) 0 else monthZeroBased + 1
                                        val nextYear = if (monthZeroBased == 11) year + 1 else year
                                        onMonthChange(nextYear, nextMonth)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Next month",
                                    tint = StayDeskGlass.TextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Middle: Selected date or range & nights
                        val rangeLabel = if (selection.isRange) {
                            "${RadialCalendarCache.formatDayMonth(selection.startDateKey)} – ${RadialCalendarCache.formatDayMonth(selection.endDateKey)}"
                        } else {
                            RadialCalendarCache.formatDayMonth(selection.startDateKey)
                        }
                        val nightsCount = selection.nightCount
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = rangeLabel,
                                fontSize = if (selection.isRange) 13.sp else 18.sp,
                                fontWeight = FontWeight.Black,
                                color = StayDeskGlass.TextPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$nightsCount Night${if (nightsCount == 1) "" else "s"}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StayDeskGlass.TextMuted
                            )
                        }

                        // Bottom: Live availability status pill
                        val isPastSelection = selection.startDateKey < todayDateKey
                        val (pillBg, pillBorder, pillTextColor, pillLabel) = when {
                            isPastSelection -> QuadStyle(
                                bg = Color(0xFF64748B).copy(alpha = 0.14f),
                                border = Color(0xFF64748B).copy(alpha = 0.4f),
                                fg = StayDeskGlass.TextSecondary,
                                label = "Past Date"
                            )
                            noRoomsConfigured -> QuadStyle(
                                bg = Color(0xFF64748B).copy(alpha = 0.14f),
                                border = Color(0xFF64748B).copy(alpha = 0.4f),
                                fg = StayDeskGlass.TextSecondary,
                                label = "No Rooms"
                            )
                            anyClosed -> QuadStyle(
                                bg = ColorCoralSoldOut.copy(alpha = 0.14f),
                                border = ColorCoralSoldOut.copy(alpha = 0.5f),
                                fg = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                                label = "Closed"
                            )
                            minAvailable <= 0 -> QuadStyle(
                                bg = ColorCoralSoldOut.copy(alpha = 0.14f),
                                border = ColorCoralSoldOut.copy(alpha = 0.5f),
                                fg = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                                label = "Sold Out"
                            )
                            minAvailable in 1..2 && minAvailable < RadialCalendarCache.totalRoomInventory(rooms) -> QuadStyle(
                                bg = ColorAmberLimited.copy(alpha = 0.16f),
                                border = ColorAmberLimited.copy(alpha = 0.55f),
                                fg = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309),
                                label = "$minAvailable Room${if (minAvailable == 1) "" else "s"} Free"
                            )
                            else -> QuadStyle(
                                bg = ColorEmeraldFree.copy(alpha = 0.14f),
                                border = ColorEmeraldFree.copy(alpha = 0.5f),
                                fg = if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857),
                                label = "$minAvailable Room${if (minAvailable == 1) "" else "s"} Free"
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(pillBg)
                                .border(1.dp, pillBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = pillLabel,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = pillTextColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Legend Row (Available • Limited • Sold Out • Selected)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadialLegendDot(color = availableWedgeColor, borderColor = StayDeskGlass.SubtleBorderColor, label = "Available")
                RadialLegendDot(color = ColorAmberLimited, borderColor = Color.Transparent, label = "Limited")
                RadialLegendDot(color = ColorCoralSoldOut, borderColor = Color.Transparent, label = "Sold Out")
                RadialLegendDot(color = ColorNavySelected, borderColor = if (isDark) Color(0xFF60A5FA) else Color.Transparent, label = "Selected")
            }

            // Subtle usage hint
            Text(
                text = when {
                    isFilterActive && !selection.isRange -> "Tap a 2nd date for check-out, or drag around the ring"
                    isFilterActive -> "Tap any date to start a new check-in range"
                    else -> "Tap check-in & check-out, or drag around the ring"
                },
                fontSize = 10.5.sp,
                color = StayDeskGlass.TextMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

private data class QuadStyle(
    val bg: Color,
    val border: Color,
    val fg: Color,
    val label: String
)

@Composable
private fun RadialLegendDot(
    color: Color,
    borderColor: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (borderColor != Color.Transparent) {
                        Modifier.border(0.8.dp, borderColor, CircleShape)
                    } else Modifier
                )
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = StayDeskGlass.TextSecondary
        )
    }
}
