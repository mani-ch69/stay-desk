package com.example.staydesk

import com.example.staydesk.data.PropertyConfig
import com.example.staydesk.data.model.Booking
import com.example.staydesk.data.model.BookingStatus
import com.example.staydesk.data.model.BusinessDetails
import com.example.staydesk.utils.SecurityManager
import org.junit.Assert.*
import org.junit.Test

class StayDeskUnitTests {

    @Test
    fun securityManager_pinHashIsSaltedAndDeterministic() {
        val salt1 = SecurityManager.generateSalt()
        val salt2 = SecurityManager.generateSalt()
        assertNotEquals(salt1, salt2)

        val hash1a = SecurityManager.hashPin("482910", salt1)
        val hash1b = SecurityManager.hashPin("482910", salt1)
        val hashWrong = SecurityManager.hashPin("000000", salt1)
        val hashDifferentSalt = SecurityManager.hashPin("482910", salt2)

        assertEquals(hash1a, hash1b)
        assertNotEquals("482910", hash1a)
        assertNotEquals(hash1a, hashWrong)
        assertNotEquals(hash1a, hashDifferentSalt)
    }

    @Test
    fun businessDetails_defaultsAreValid() {
        val details = BusinessDetails()
        assertTrue(details.isPropertyOpen)
        assertEquals(5.0, details.gstSlabLowPercent, 0.001)
        assertEquals(18.0, details.gstSlabHighPercent, 0.001)
        assertEquals(7500.0, details.gstThresholdAmount, 0.001)
        assertEquals("12:00 PM", details.checkInTime)
        assertEquals("11:00 AM", details.checkOutTime)
    }

    @Test
    fun propertyConfig_defaultPoliciesExist() {
        val config = PropertyConfig()
        assertEquals(2, config.cancellationPolicies.size)
        assertTrue(config.cancellationPolicies.any { it.isNonRefundable })
        assertTrue(config.cancellationPolicies.any { !it.isNonRefundable && it.freeCancelDays == 7 })
        assertTrue(config.sustainabilityPractices.isNotEmpty())
    }

    @Test
    fun booking_defaultStatusIsBooked() {
        val booking = Booking(guestName = "Test Guest", totalAmount = 2500.0)
        assertEquals(BookingStatus.BOOKED, booking.status)
        assertEquals(2500.0, booking.totalAmount, 0.001)
    }

    @Test
    fun bookingSlipParser_extractsLabeledHandwrittenSlip() {
        val raw = """
            Name: Rajesh Verma
            Mobile: 9876543210
            Room: 102
            Check in: 18/12/2026
            Check out: 20/12/2026
            Guests: 3
            Rent: 1800
            Advance: 500 UPI
            Address: Varanasi UP
            Aadhaar: 1234 5678 9012
        """.trimIndent()

        val result = com.example.staydesk.utils.BookingSlipParser.parse(raw)
        val parsed = result.booking

        assertEquals("Rajesh Verma", parsed.guestName)
        assertEquals("+91 9876543210", parsed.guestPhone)
        assertEquals("102", parsed.roomNumber)
        assertEquals(3, parsed.numberOfGuests)
        assertEquals(1800.0, parsed.roomRent, 0.001)
        assertEquals(500.0, parsed.advancePaid, 0.001)
        assertEquals(3600.0, parsed.totalAmount, 0.001)
        assertEquals("UPI", parsed.paymentMode)
        assertEquals("Varanasi UP", parsed.guestAddress)
        assertEquals("123456789012", parsed.guestIdentities.firstOrNull()?.idNumber)
    }

    @Test
    fun bookingSlipParser_extractsCasualShorthandNote() {
        val raw = """
            Anjali Singh
            +91 91234 56789
            R.No 105 Deluxe
            15 Dec - 17 Dec
            2 pax
            2200/night
            adv 1000 cash
        """.trimIndent()

        val result = com.example.staydesk.utils.BookingSlipParser.parse(raw)
        val parsed = result.booking

        assertEquals("Anjali Singh", parsed.guestName)
        assertEquals("+91 9123456789", parsed.guestPhone)
        assertEquals("105", parsed.roomNumber)
        assertEquals("Deluxe", parsed.roomType)
        assertEquals(2, parsed.numberOfGuests)
        assertEquals(2200.0, parsed.roomRent, 0.001)
        assertEquals(1000.0, parsed.advancePaid, 0.001)
        assertEquals(4400.0, parsed.totalAmount, 0.001)
        assertEquals("Cash", parsed.paymentMode)
    }

    @Test
    fun roomRepository_validatesRoomNumbersNotNames() {
        assertTrue(com.example.staydesk.data.RoomRepository.isValidRoomNumber("101"))
        assertTrue(com.example.staydesk.data.RoomRepository.isValidRoomNumber("Room 102"))
        assertTrue(com.example.staydesk.data.RoomRepository.isValidRoomNumber("101A"))
        assertFalse(com.example.staydesk.data.RoomRepository.isValidRoomNumber("Deluxe Room"))
        assertFalse(com.example.staydesk.data.RoomRepository.isValidRoomNumber("Standard"))
        assertFalse(com.example.staydesk.data.RoomRepository.isValidRoomNumber(""))
    }

    @Test
    fun roomRepository_extractRoomNumberLabels_prefersRoomNumbersAndFiltersNames() {
        val rooms = listOf(
            com.example.staydesk.data.model.Room(roomNumber = "105", roomType = "Deluxe Room"),
            com.example.staydesk.data.model.Room(roomNumber = "Deluxe Room", roomType = "Deluxe Room"),
            com.example.staydesk.data.model.Room(roomNumber = "101", roomType = "Room 101"),
            com.example.staydesk.data.model.Room(roomNumber = "Room 102", roomType = "Standard Room")
        )
        val labels = com.example.staydesk.data.RoomRepository.extractRoomNumberLabels(rooms)
        assertEquals(listOf("Room 101", "Room 102", "Room 105"), labels)
    }

    @Test
    fun propertyConfigRepository_calculatesStandardPersonRatesWithStepIncreases() {
        val rates = com.example.staydesk.data.PropertyConfigRepository.calculateStandardPersonRates(
            basePrice = 1000.0,
            twoPeopleIncreasePct = 20.0,
            threePeopleIncreasePct = 15.0,
            fourPeopleIncreasePct = 10.0
        )
        assertEquals(1000, rates.onePersonPrice)
        assertEquals(1200, rates.twoPeoplePrice)
        assertEquals(1380, rates.threePeoplePrice)
        assertEquals(1518, rates.fourPeoplePrice)
    }

    @Test
    fun propertyConfigRepository_generateMatchingDateKeysFiltersByWeekdays() {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 14, 10, 0, 0) // Monday 14 Dec 2026
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val from = cal.timeInMillis
        val to = (cal.clone() as java.util.Calendar).apply {
            set(2026, java.util.Calendar.DECEMBER, 20, 10, 0, 0) // Sunday 20 Dec 2026
        }.timeInMillis

        val keys = com.example.staydesk.data.PropertyConfigRepository.generateMatchingDateKeys(
            fromMillis = from,
            toMillis = to,
            enabledDaysOfWeek = setOf(java.util.Calendar.MONDAY, java.util.Calendar.FRIDAY)
        )
        assertEquals(listOf("2026-12-14", "2026-12-18"), keys)
    }

    @Test
    fun propertyConfigRepository_resolves12PmToNextDay12PmCycleRates() {
        val dec14BeforeNoon = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 15, 11, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dec15AtNoon = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 15, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals("2026-12-14", com.example.staydesk.data.PropertyConfigRepository.resolveActiveRateCycleDateKey(dec14BeforeNoon))
        assertEquals("2026-12-15", com.example.staydesk.data.PropertyConfigRepository.resolveActiveRateCycleDateKey(dec15AtNoon))

        val checkIn = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 14, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val checkOut = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 15, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val calendarDates = mapOf(
            "2026-12-14" to com.example.staydesk.data.DateCalendarConfig(isOpen = true, basePrice = 2000.0)
        )
        val rate = com.example.staydesk.data.PropertyConfigRepository.calculateStayNightlyRate(
            checkInMillis = checkIn,
            checkOutMillis = checkOut,
            guestsCount = 2,
            defaultBasePrice = 1500.0,
            calendarDates = calendarDates
        )
        assertEquals(2400.0, rate, 0.01)
    }

    @Test
    fun authRepository_normalizesAttachedPhoneTo10Digits() {
        assertEquals("9876543210", com.example.staydesk.data.AuthRepository.normalizePhone10("+91 9876543210"))
        assertEquals("9876543210", com.example.staydesk.data.AuthRepository.normalizePhone10("919876543210"))
        assertEquals("9876543210", com.example.staydesk.data.AuthRepository.normalizePhone10("9876543210"))
        assertEquals("", com.example.staydesk.data.AuthRepository.normalizePhone10("12345"))
        assertEquals("", com.example.staydesk.data.AuthRepository.normalizePhone10(null))
    }

    @Test
    fun authRepository_detectsPhoneConflictAcrossDifferentGoogleAccounts() {
        val records = listOf(
            mapOf("id" to "uid1", "email" to "owner1@gmail.com", "phone" to "+91 9876543210"),
            mapOf("id" to "uid2", "email" to "owner2@gmail.com", "phone" to "")
        )
        // Same Google user is allowed
        assertNull(
            com.example.staydesk.data.AuthRepository.findPhoneOwnerConflict(
                records = records,
                phone = "9876543210",
                currentUid = "uid1",
                currentEmail = "owner1@gmail.com"
            )
        )
        // Different Google user trying to attach same number is rejected
        assertEquals(
            "owner1@gmail.com",
            com.example.staydesk.data.AuthRepository.findPhoneOwnerConflict(
                records = records,
                phone = "9876543210",
                currentUid = "uid2",
                currentEmail = "owner2@gmail.com"
            )
        )
        // Fresh unique number for second Google user is allowed
        assertNull(
            com.example.staydesk.data.AuthRepository.findPhoneOwnerConflict(
                records = records,
                phone = "9123456789",
                currentUid = "uid2",
                currentEmail = "owner2@gmail.com"
            )
        )
    }

    @Test
    fun authRepository_assignsUniqueHotelIdPerAdminAndPreservesExisting() {
        assertEquals(
            "Ganga_Homes_001",
            com.example.staydesk.data.AuthRepository.resolveOrGenerateHotelId(
                existingHotelId = "Ganga_Homes_001",
                uid = "uid_admin_1",
                email = "admin1@gmail.com"
            )
        )
        val hotelA = com.example.staydesk.data.AuthRepository.resolveOrGenerateHotelId(
            existingHotelId = null,
            uid = "adminUidAlpha1234",
            email = "a@gmail.com"
        )
        val hotelB = com.example.staydesk.data.AuthRepository.resolveOrGenerateHotelId(
            existingHotelId = "",
            uid = "adminUidBeta5678",
            email = "b@gmail.com"
        )
        assertTrue(hotelA.startsWith("hotel_"))
        assertTrue(hotelB.startsWith("hotel_"))
        assertNotEquals(hotelA, hotelB)
    }

    @Test
    fun icalChannelMappingAndModelDefaults() {
        assertEquals("Airbnb", com.example.staydesk.data.RoomRepository.channelDisplayLabel("airbnb"))
        assertEquals("Booking.com", com.example.staydesk.data.RoomRepository.channelDisplayLabel("bookingCom"))
        assertEquals("Agoda", com.example.staydesk.data.RoomRepository.channelDisplayLabel("Agoda"))
        assertEquals("Google Calendar", com.example.staydesk.data.RoomRepository.channelDisplayLabel("googleCalendar"))
        assertEquals("MakeMyTrip", com.example.staydesk.data.RoomRepository.channelDisplayLabel("mmt"))
        assertEquals("Direct", com.example.staydesk.data.RoomRepository.channelDisplayLabel("Direct / Walk-in"))
        assertEquals(0xFFFF5A5FL, com.example.staydesk.data.RoomRepository.channelColorHex("airbnb"))
        assertEquals(0xFF003580L, com.example.staydesk.data.RoomRepository.channelColorHex("booking.com"))
        assertEquals(0xFF1976D2L, com.example.staydesk.data.RoomRepository.channelColorHex(""))

        val room = com.example.staydesk.data.model.Room(
            roomNumber = "101",
            externalIcalUrls = mapOf("airbnb" to "https://www.airbnb.com/calendar/ical/123.ics")
        )
        assertEquals("https://www.airbnb.com/calendar/ical/123.ics", room.externalIcalUrls["airbnb"])

        val directBooking = Booking(guestName = "A")
        assertFalse(directBooking.isExternalSync)
        assertEquals("Direct", directBooking.source)
        assertEquals("", directBooking.externalUid)
    }

    @Test
    fun propertyConfig_defaultAgentsIncludesDirectAndBookingCom() {
        val agents = PropertyConfig.defaultAgents()
        assertTrue(agents.isNotEmpty())
        assertTrue(agents.any { it.name == "Direct / Walk-in" && it.isDefault })
        assertTrue(agents.any { it.name == "Booking.com" && it.category == "OTA" })
        assertTrue(agents.all { it.id.isNotBlank() && it.name.isNotBlank() })
    }

    @Test
    fun channelManagerDefaults_matchesWebChannelsAndBuildsExportUrl() {
        val channels = com.example.staydesk.screens.ChannelManagerDefaults.OTA_CHANNELS
        assertEquals(6, channels.size)
        assertEquals(
            listOf("booking_com", "makemytrip", "goibibo", "agoda", "airbnb", "expedia"),
            channels.map { it.key }
        )
        val allUrl = com.example.staydesk.screens.ChannelManagerDefaults.buildExportUrl("hotel_1", "tok123")
        assertTrue(allUrl.contains("hotel=hotel_1"))
        assertTrue(allUrl.contains("token=tok123"))
        assertFalse(allUrl.contains("room="))

        val roomUrl = com.example.staydesk.screens.ChannelManagerDefaults.buildExportUrl("hotel_1", "tok123", "cat_101")
        assertTrue(roomUrl.contains("room=cat_101"))
    }

    @Test
    fun financeCalculations_matchesWebInclusiveGstAndSummary() {
        val booking5 = Booking(
            id = "b1",
            roomRent = 2000.0,
            roomQuantity = 1,
            checkInDate = 1000L,
            checkOutDate = 1000L + 2 * 86400000L,
            totalAmount = 4200.0,
            advancePaid = 1200.0,
            gstAmount = 0.0,
            status = BookingStatus.BOOKED
        )
        val bd5 = com.example.staydesk.screens.FinanceCalculations.calculateBookingBreakdown(booking5)
        assertEquals(5.0, bd5.gstRatePct, 0.01)
        assertEquals(200.0, bd5.gstAmount, 0.01) // 4200 * 5 / 105 = 200 (strictly included)
        assertEquals(3000.0, bd5.due, 0.01)

        val booking18 = Booking(
            id = "b2",
            roomRent = 10000.0,
            roomQuantity = 1,
            checkInDate = 1000L,
            checkOutDate = 1000L + 86400000L,
            totalAmount = 11800.0,
            advancePaid = 11800.0,
            gstAmount = 0.0,
            status = BookingStatus.COMPLETED
        )
        val cancelled = Booking(id = "b3", totalAmount = 9999.0, status = BookingStatus.CANCELLED)

        val filtered = com.example.staydesk.screens.FinanceCalculations.filterBookingsByRange(
            listOf(booking5, booking18, cancelled),
            range = "All Time"
        )
        val summary = com.example.staydesk.screens.FinanceCalculations.calculateSummary(filtered)
        assertEquals(2, summary.count)
        assertEquals(16000.0, summary.totalRevenue, 0.01)
        assertEquals(13000.0, summary.totalCollected, 0.01)
        assertEquals(3000.0, summary.totalPending, 0.01)
        assertEquals(2000.0, summary.totalGst, 0.01) // 200 + 1800

        val upi = com.example.staydesk.screens.FinanceCalculations.buildUpiPayUri("hotel@okaxis", "Ganga Homes", 500.0)
        assertTrue(upi.startsWith("upi://pay?pa=hotel%40okaxis"))
        assertTrue(upi.contains("am=500.00"))
    }

    @Test
    fun receiptHelper_calculateBillBreakdown_matchesWebInclusiveGst() {
        val details = com.example.staydesk.data.model.BusinessDetails(
            hotelName = "Test Stay",
            gstSlabLowPercent = 5.0,
            gstSlabHighPercent = 18.0,
            gstThresholdAmount = 7500.0
        )

        // Low slab (<= 7500 -> 5% strictly included)
        val booking5 = Booking(
            id = "bk-low-1",
            bookingNumber = "SD 2026/001",
            roomRent = 2000.0,
            roomQuantity = 1,
            checkInDate = 1700000000000L,
            checkOutDate = 1700000000000L + 2 * 86400000L,
            totalAmount = 4200.0,
            advancePaid = 1200.0
        )
        val bd5 = com.example.staydesk.utils.ReceiptHelper.calculateBillBreakdown(booking5, details)
        assertEquals(2, bd5.nights)
        assertEquals(5.0, bd5.gstRatePct, 0.01)
        assertEquals(2.5, bd5.halfGstRatePct, 0.01)
        assertEquals(200.0, bd5.gstAmount, 0.01)
        assertEquals(100.0, bd5.cgstAmount, 0.01)
        assertEquals(100.0, bd5.sgstAmount, 0.01)
        assertEquals(4000.0, bd5.taxableValue, 0.01)
        assertEquals(4200.0, bd5.taxableValue + bd5.cgstAmount + bd5.sgstAmount, 0.01)
        assertEquals(3000.0, bd5.balanceDue, 0.01)
        assertTrue(bd5.invoiceNumber.startsWith("INV-"))

        // High slab (> 7500 -> 18% strictly included)
        val booking18 = Booking(
            id = "bk-high-1",
            roomRent = 10000.0,
            roomQuantity = 1,
            checkInDate = 1700000000000L,
            checkOutDate = 1700000000000L + 86400000L,
            totalAmount = 11800.0,
            advancePaid = 15000.0 // overpaid clamps balance to 0
        )
        val bd18 = com.example.staydesk.utils.ReceiptHelper.calculateBillBreakdown(booking18, details)
        assertEquals(18.0, bd18.gstRatePct, 0.01)
        assertEquals(1800.0, bd18.gstAmount, 0.01)
        assertEquals(900.0, bd18.cgstAmount, 0.01)
        assertEquals(900.0, bd18.sgstAmount, 0.01)
        assertEquals(10000.0, bd18.taxableValue, 0.01)
        assertEquals(0.0, bd18.balanceDue, 0.01)

        // Extra services & discount used when totalAmount is unset
        val bookingExtras = Booking(
            id = "bk-extra-1",
            roomRent = 3000.0,
            roomQuantity = 1,
            checkInDate = 1700000000000L,
            checkOutDate = 1700000000000L + 86400000L,
            totalAmount = 0.0,
            discount = 200.0,
            advancePaid = 500.0,
            extraServices = listOf(
                com.example.staydesk.data.model.FolioServiceCharge(category = "Food", title = "Dinner", amount = 700.0)
            )
        )
        val bdExt = com.example.staydesk.utils.ReceiptHelper.calculateBillBreakdown(bookingExtras, details)
        assertEquals(3000.0, bdExt.baseRoomTotal, 0.01)
        assertEquals(700.0, bdExt.extraServicesTotal, 0.01)
        assertEquals(3500.0, bdExt.totalAmount, 0.01)
        assertEquals(3000.0, bdExt.balanceDue, 0.01)
    }

    @Test
    fun receiptHelper_sanitizeFileToken_removesUnsafeCharacters() {
        assertEquals("INV_2026_001", com.example.staydesk.utils.ReceiptHelper.sanitizeFileToken("INV/2026 001"))
        assertEquals("BILL", com.example.staydesk.utils.ReceiptHelper.sanitizeFileToken("   ///   "))
    }

    @Test
    fun googleCalendarSyncHelper_buildsOnlyActiveAndClosedEvents() {
        val activeBooking = Booking(
            id = "b_active",
            guestName = " Rahul Sharma ",
            checkInDate = 1700000000000L,
            checkOutDate = 1700000000000L + 2 * 86400000L,
            status = BookingStatus.BOOKED,
            numberOfAdults = 2,
            numberOfChildren = 1,
            bookingAgent = " Amit Travels "
        )
        val soloBooking = Booking(
            id = "b_solo",
            guestName = "",
            checkInDate = 1700000000000L,
            checkOutDate = 1700000000000L + 86400000L,
            status = BookingStatus.CHECKED_IN,
            numberOfAdults = 1,
            numberOfChildren = 0,
            bookingAgent = "",
            bookingSource = ""
        )
        val cancelledBooking = Booking(
            id = "b_cancel",
            checkInDate = 1700000000000L,
            checkOutDate = 1700000000000L + 86400000L,
            status = BookingStatus.CANCELLED
        )
        val blockedBooking = Booking(
            id = "b_block",
            checkInDate = 1700000000000L,
            checkOutDate = 1700000000000L + 86400000L,
            status = BookingStatus.BLOCKED
        )
        val calendarDates = mapOf(
            "2026-12-28" to com.example.staydesk.data.DateCalendarConfig(isOpen = false),
            "2026-12-29" to com.example.staydesk.data.DateCalendarConfig(isOpen = true, roomsToSell = 0),
            "2026-12-30" to com.example.staydesk.data.DateCalendarConfig(isOpen = true, roomsToSell = 2)
        )

        val events = com.example.staydesk.utils.GoogleCalendarSyncHelper.buildDesiredEvents(
            bookings = listOf(activeBooking, soloBooking, cancelledBooking, blockedBooking),
            calendarDates = calendarDates
        )

        assertEquals(5, events.size)
        val byKey = events.associateBy { it.syncKey }
        assertEquals("StayDesk Booked - Rahul Sharma (3 Guests) • Amit Travels", byKey["booking:b_active"]?.title)
        assertEquals("StayDesk Booked - 1 Guest", byKey["booking:b_solo"]?.title)
        assertEquals("StayDesk Not Available", byKey["blocked:b_block"]?.title)
        assertEquals("StayDesk Not Available", byKey["closed:2026-12-28"]?.title)
        assertEquals("StayDesk Not Available", byKey["closed:2026-12-29"]?.title)
        assertNull(byKey["booking:b_cancel"])
        assertNull(byKey["closed:2026-12-30"])
        assertTrue(events.all { it.endUtcMs > it.startUtcMs })

        val sigA = com.example.staydesk.utils.GoogleCalendarSyncHelper.computeDesiredSignature(events)
        val sigB = com.example.staydesk.utils.GoogleCalendarSyncHelper.computeDesiredSignature(events.reversed())
        assertEquals(sigA, sigB)
        val sigChanged = com.example.staydesk.utils.GoogleCalendarSyncHelper.computeDesiredSignature(
            events.map {
                if (it.syncKey == "booking:b_active") it.copy(title = "StayDesk Booked - Rahul Sharma (4 Guests)") else it
            }
        )
        assertNotEquals(sigA, sigChanged)
    }

    @Test
    fun radialCalendarCache_computesDynamicAvailabilityAndMath() {
        com.example.staydesk.ui.waiter.RadialCalendarCache.clear()
        assertEquals(29, com.example.staydesk.ui.waiter.RadialCalendarCache.daysInMonth(2024, 1))
        assertEquals(28, com.example.staydesk.ui.waiter.RadialCalendarCache.daysInMonth(2026, 1))
        assertEquals(31, com.example.staydesk.ui.waiter.RadialCalendarCache.daysInMonth(2026, 11))

        // Angle math: 12 o'clock hits day 1; center hub returns null
        assertEquals(
            1,
            com.example.staydesk.ui.waiter.RadialCalendarCache.pointToDay(
                touchX = 100f, touchY = 10f, centerX = 100f, centerY = 100f,
                daysInMonth = 31, minRadiusPx = 60f, maxRadiusPx = 120f
            )
        )
        assertNull(
            com.example.staydesk.ui.waiter.RadialCalendarCache.pointToDay(
                touchX = 100f, touchY = 100f, centerX = 100f, centerY = 100f,
                daysInMonth = 31, minRadiusPx = 60f, maxRadiusPx = 120f
            )
        )

        val rooms = listOf(
            com.example.staydesk.data.model.Room(roomNumber = "101", roomType = "Deluxe", totalUnits = 3),
            com.example.staydesk.data.model.Room(roomNumber = "201", roomType = "Suite", totalUnits = 1)
        ) // total = 4 rooms
        val dec10Ms = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply {
            set(2026, 11, 10, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val bookings = listOf(
            Booking(id = "b1", roomNumber = "101", roomQuantity = 2, checkInDate = dec10Ms, checkOutDate = dec10Ms + 86400000L, status = BookingStatus.BOOKED),
            Booking(id = "b2", roomNumber = "201", roomQuantity = 1, checkInDate = dec10Ms, checkOutDate = dec10Ms + 86400000L, status = BookingStatus.CANCELLED)
        )
        val calDates = mapOf(
            "2026-12-15" to com.example.staydesk.data.DateCalendarConfig(isOpen = false)
        )

        val days = com.example.staydesk.ui.waiter.RadialCalendarCache.getOrComputeMonth(
            hotelId = "hotel_test_1",
            year = 2026,
            monthZeroBased = 11,
            rooms = rooms,
            bookings = bookings,
            calendarDates = calDates
        )
        assertEquals(31, days.size)
        // Dec 10: 4 total - 2 active (cancelled ignored) = 2 free -> LIMITED
        val dec10 = days.first { it.dayOfMonth == 10 }
        assertEquals(2, dec10.bookedRooms)
        assertEquals(2, dec10.availableRooms)
        assertEquals(com.example.staydesk.ui.waiter.DayAvailabilityStatus.LIMITED, dec10.status)
        // Dec 15: Closed -> SOLD_OUT
        val dec15 = days.first { it.dayOfMonth == 15 }
        assertEquals(0, dec15.availableRooms)
        assertEquals(com.example.staydesk.ui.waiter.DayAvailabilityStatus.SOLD_OUT, dec15.status)
        // Dec 20: 4 free -> AVAILABLE
        val dec20 = days.first { it.dayOfMonth == 20 }
        assertEquals(4, dec20.availableRooms)
        assertEquals(com.example.staydesk.ui.waiter.DayAvailabilityStatus.AVAILABLE, dec20.status)

        // Range selection nights & New Booking prefill keys
        val singleSel = com.example.staydesk.ui.waiter.RadialDateSelection("2026-12-26", "2026-12-26")
        assertFalse(singleSel.isRange)
        assertEquals(1, singleSel.nightCount)
        assertEquals("2026-12-27", singleSel.checkOutExclusiveKey)
        assertNull(singleSel.checkOutFormKey)

        val rangeSel = com.example.staydesk.ui.waiter.RadialDateSelection("2026-12-26", "2026-12-28")
        assertTrue(rangeSel.isRange)
        assertEquals(2, rangeSel.nightCount)
        assertEquals("2026-12-28", rangeSel.checkOutExclusiveKey)
        assertEquals("2026-12-28", rangeSel.checkOutFormKey)

        // Per-category available rooms for Dec 10 (Deluxe: 3 - 2 = 1 free; Suite: 1 - 0 cancelled = 1 free)
        val dec10Sel = com.example.staydesk.ui.waiter.RadialDateSelection("2026-12-10", "2026-12-10")
        val freeCats = com.example.staydesk.ui.waiter.RadialCalendarCache.availableRoomsForSelection(
            rooms = rooms,
            bookings = bookings,
            selection = dec10Sel,
            calendarDates = calDates
        )
        assertEquals(2, freeCats.size)
        assertEquals(1, freeCats.first { it.roomType == "Deluxe" }.freeUnits)
        assertEquals(1, freeCats.first { it.roomType == "Suite" }.freeUnits)

        // Closed date returns no available room categories
        val dec15Sel = com.example.staydesk.ui.waiter.RadialDateSelection("2026-12-15", "2026-12-15")
        assertTrue(
            com.example.staydesk.ui.waiter.RadialCalendarCache.availableRoomsForSelection(
                rooms = rooms,
                bookings = bookings,
                selection = dec15Sel,
                calendarDates = calDates
            ).isEmpty()
        )

        assertNotNull(com.example.staydesk.ui.waiter.RadialCalendarCache.dateKeyToNoonMs("2026-12-26"))
        com.example.staydesk.ui.waiter.RadialCalendarCache.clear()
    }
}
