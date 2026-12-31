package com.example.staydesk.ui.waiter

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.staydesk.data.model.Booking
import com.example.staydesk.data.model.BookingStatus
import com.example.staydesk.ui.settings.SettingsScreen
import com.example.staydesk.ui.settings.GeneralSettingsScreen
import com.example.staydesk.ui.settings.BusinessDetailsScreen
import com.example.staydesk.ui.settings.SecuritySettingsScreen
import com.example.staydesk.ui.settings.AppLockSettingsScreen
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import android.widget.Toast

@OptIn(androidx.camera.core.ExperimentalGetImage::class, ExperimentalMaterial3Api::class)
@Composable
fun AdminMenuScreen(
    adminName: String = "Admin Profile",
    adminIdLabel: String = "Admin ID",
    adminPhoto: String? = null,
    requestedTab: String? = null,
    onRequestedTabConsumed: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    viewModel: AdminMenuViewModel = viewModel()
) {
    val roomStatuses by viewModel.roomLiveStatuses.collectAsState(initial = emptyList())
    val bookings by viewModel.bookings.collectAsState()
    val liveRooms by com.example.staydesk.data.RoomRepository.rooms.collectAsState()
    val rooms = remember(roomStatuses, liveRooms) {
        if (liveRooms.isNotEmpty()) liveRooms else roomStatuses.map { it.room }
    }
    
    var selectedBottomTab by remember { mutableStateOf("home") }
    var moreTabSubScreen by remember { mutableStateOf("main") }
    var backPressedTime by remember { mutableLongStateOf(0L) }

    LaunchedEffect(requestedTab) {
        if (!requestedTab.isNullOrBlank()) {
            selectedBottomTab = requestedTab
            onRequestedTabConsumed()
        }
    }
    val context = LocalContext.current
    val activity = context as? android.app.Activity

    BackHandler {
        if (selectedBottomTab == "settings" && moreTabSubScreen != "main") {
            moreTabSubScreen = when(moreTabSubScreen) {
                "inbox", "general_settings", "security_settings", "backup_reset" -> "main"
                "business_details" -> "hotel_prop_general_info"
                "app_lock" -> "security_settings"
                "pricing_guest", "open_close_rooms", "rate_plans", "dynamic_restrictions", "value_adds" -> "hotel_rates_menu"
                "finance", "booking_channels", "hotel_rates_menu", "promotions", "agents", "hotel_prop_messaging", "policies", "hotel_rooms_list", "hotel_property_detail", "crs_settlements", "crs_support" -> "main"
                else -> "main"
            }
        } else if (selectedBottomTab == "calendar") {
            selectedBottomTab = "reservations"
        } else if (selectedBottomTab != "home") {
            selectedBottomTab = "home"
        } else {
            val currentTime = System.currentTimeMillis()
            if (currentTime - backPressedTime < 2000L) {
                activity?.finish()
            } else {
                backPressedTime = currentTime
                android.widget.Toast.makeText(context, "Press back again to exit", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    var showAddBookingDialog by remember { mutableStateOf(false) }
    var homeDialSelection by remember { mutableStateOf<RadialDateSelection?>(null) }
    var newBookingPrefillCheckIn by remember { mutableStateOf<String?>(null) }
    var newBookingPrefillCheckOut by remember { mutableStateOf<String?>(null) }
    var newBookingPrefillRoomId by remember { mutableStateOf<String?>(null) }
    var selectedBookingForEdit by remember { mutableStateOf<Booking?>(null) }
    var showAddRoomDialog by remember { mutableStateOf(false) }

    val notifications by viewModel.notifications.collectAsState()
    val unreadCount by viewModel.unreadNotificationsCount.collectAsState()
    val businessDetails by com.example.staydesk.data.BusinessDetailsRepository.details.collectAsState()
    val bookingsLoading by com.example.staydesk.data.BookingRepository.isLoading.collectAsState()
    val roomsLoading by com.example.staydesk.data.RoomRepository.isLoading.collectAsState()
    val configLoading by com.example.staydesk.data.PropertyConfigRepository.isLoading.collectAsState()

    com.example.staydesk.screens.GoogleCalendarAutoSyncEffect(
        bookings = bookings,
        bookingsLoading = bookingsLoading,
        configLoading = configLoading
    )
    val globalLoaderMsg by com.example.staydesk.ui.common.StayDeskGlobalLoader.message.collectAsState()
    val isAnyDataLoading = bookingsLoading || roomsLoading || configLoading
    val isPropertyOpen = businessDetails.isPropertyOpen

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { 
                    if (selectedBottomTab == "home") {
                        val headerHotelName = businessDetails.hotelName.trim().ifBlank { "My Hotel" }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFE8EDF5),
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = headerHotelName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1E3A8A),
                                        maxLines = 1
                                    )
                                    IconButton(
                                        onClick = {
                                            selectedBottomTab = "settings"
                                            moreTabSubScreen = "guest_web_preview"
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Visibility,
                                            contentDescription = "Preview Property",
                                            tint = Color(0xFF1E3A8A),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = {
                                    selectedBottomTab = "settings"
                                    moreTabSubScreen = "hotel_prop_general_info"
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (isPropertyOpen) Color(0xFFDCFCE7) else Color(0xFFFEE2E2),
                                border = BorderStroke(
                                    1.dp,
                                    if (isPropertyOpen) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (isPropertyOpen) Color(0xFF16A34A) else Color(0xFFDC2626))
                                    )
                                    Text(
                                        text = if (isPropertyOpen) "LIVE" else "CLOSED",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isPropertyOpen) Color(0xFF166534) else Color(0xFF991B1B)
                                    )
                                }
                            }
                        }
                    } else {
                        val title = when (selectedBottomTab) {
                            "calendar" -> "Calendar"
                            "guest_ledger" -> "Guest Ledger"
                            "reservations" -> "Bookings"
                            else -> when (moreTabSubScreen) {
                                "main" -> "More"
                                "notifications" -> "Notifications"
                                "finance", "finance_reports", "payments_screen" -> "Finance"
                                "booking_channels" -> "Booking Channels"
                                "staff_section" -> "Staff Management"
                                "food_services" -> "Restaurant Menu"
                                "hotel_bookings" -> "Bookings"
                                "hotel_rates_menu" -> "Rates & Availability"
                                "pricing_guest" -> "Pricing per guest"
                                "open_close_rooms" -> "Open / Close Rooms"
                                "rate_plans" -> "Rate Plans"
                                "dynamic_restrictions" -> "Dynamic Restrictions"
                                "value_adds" -> "Value Adds"
                                "promotions" -> "Promotion"
                                "agents" -> "Agents & Sources"
                                "hotel_property_detail" -> "Property Detail"
                                "hotel_prop_general_info" -> "General info & property status"
                                "hotel_prop_vat_tax" -> "VAT/Tax/Charges"
                                "hotel_prop_photos" -> "Photos"
                                "hotel_prop_policies" -> "Property policies"
                                "hotel_prop_res_policies" -> "Reservation policies"
                                "hotel_prop_facilities" -> "Facilities & services"
                                "hotel_prop_amenities" -> "Room Amenities"
                                "hotel_prop_profile" -> "Your Profile"
                                "hotel_prop_descriptions" -> "View Your Descriptions"
                                "hotel_prop_messaging" -> "Messaging Preferences"
                                "hotel_prop_sustainability" -> "Sustainability"
                                "settings_details" -> "Settings"
                                "general_settings" -> "General Settings"
                                "business_details" -> "Business Details"
                                "security_settings" -> "Security"
                                "backup_reset" -> "Backup & Reset Data"
                                "app_lock" -> "App Lock"
                                "policies" -> "Policies"
                                "inbox" -> "Inbox"
                                "login_pc" -> "PC & Web Login"
                                "crs_settlements" -> "CRS Settlements"
                                "crs_support" -> "StayDesk HQ Support"
                                "hotel_rooms_list", "hotel_prop_room_details" -> "Room Details"
                                else -> "More"
                            }
                        }
                        Text(
                            text = title, 
                            fontWeight = FontWeight.Bold, 
                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
                            fontSize = 20.sp
                        )
                    }
                },
                navigationIcon = {
                    if (selectedBottomTab == "settings" && moreTabSubScreen != "main") {
                        IconButton(onClick = {
                            moreTabSubScreen = when(moreTabSubScreen) {
                                "inbox", "general_settings", "security_settings", "backup_reset" -> "main"
                                "business_details" -> "hotel_prop_general_info"
                                "app_lock" -> "security_settings"
                                "pricing_guest", "open_close_rooms", "rate_plans", "dynamic_restrictions", "value_adds" -> "hotel_rates_menu"
                                "finance", "booking_channels", "hotel_rates_menu", "promotions", "agents", "hotel_prop_messaging", "policies", "hotel_rooms_list", "hotel_property_detail", "crs_settlements", "crs_support" -> "main"
                                else -> "main"
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                        }
                    } else if (selectedBottomTab == "calendar" || selectedBottomTab == "reservations") {
                        IconButton(onClick = { selectedBottomTab = "home" }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                        }
                    } else if (selectedBottomTab == "orders" || selectedBottomTab == "calls") {
                        IconButton(onClick = { selectedBottomTab = "home" }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                        }
                    }
                },
                actions = {
                    if (isAnyDataLoading) {
                        Box(
                            modifier = Modifier.padding(end = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            com.example.staydesk.ui.common.StayDeskInlineThrobber(
                                size = 18.dp,
                                strokeWidth = 2.2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (selectedBottomTab == "reservations" ||
                        (selectedBottomTab == "settings" && moreTabSubScreen == "hotel_bookings")
                    ) {
                        IconButton(onClick = {
                            if (selectedBottomTab == "settings") {
                                moreTabSubScreen = "hotel_availability"
                            } else {
                                selectedBottomTab = "calendar"
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = "Calendar",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    IconButton(onClick = { selectedBottomTab = "settings"; moreTabSubScreen = "notifications" }) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge(
                                        containerColor = Color.Red,
                                        contentColor = Color.White
                                    ) {
                                        Text(if (unreadCount > 99) "99+" else unreadCount.toString())
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Notifications",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (selectedBottomTab == "settings" && moreTabSubScreen == "hotel_rooms_list") {
                        IconButton(onClick = { showAddRoomDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Add Room", tint = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = com.example.staydesk.ui.theme.StayDeskGlass.BarColor)
            )
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = com.example.staydesk.ui.theme.StayDeskGlass.BarColor,
                shadowElevation = 0.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = com.example.staydesk.ui.theme.StayDeskGlass.BorderColor
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomBarNavItem(
                            label = "Home",
                            icon = Icons.Default.Home,
                            selected = selectedBottomTab == "home",
                            modifier = Modifier.weight(1f),
                            onClick = { selectedBottomTab = "home" }
                        )
                        BottomBarNavItem(
                            label = "Bookings",
                            icon = Icons.Default.BookOnline,
                            selected = selectedBottomTab == "reservations",
                            modifier = Modifier.weight(1f),
                            onClick = { selectedBottomTab = "reservations" }
                        )
                        BottomBarNavItem(
                            label = "Calendar",
                            icon = Icons.Default.CalendarMonth,
                            selected = selectedBottomTab == "calendar",
                            modifier = Modifier.weight(1f),
                            onClick = { selectedBottomTab = "calendar" }
                        )
                        BottomBarNavItem(
                            label = "Guest Ledger",
                            icon = Icons.Default.MenuBook,
                            selected = selectedBottomTab == "guest_ledger",
                            modifier = Modifier.weight(1.15f),
                            onClick = { selectedBottomTab = "guest_ledger" }
                        )
                        BottomBarNavItem(
                            label = "More",
                            icon = Icons.Default.MoreHoriz,
                            selected = selectedBottomTab == "settings",
                            modifier = Modifier.weight(0.9f),
                            onClick = { selectedBottomTab = "settings"; moreTabSubScreen = "main" }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(com.example.staydesk.ui.theme.StayDeskGlass.BackdropOverlay)
        ) {
            when (selectedBottomTab) {
                "home" -> AdminDashboardContent(
                    roomStatuses = roomStatuses,
                    bookings = bookings,
                    onDeleteBooking = { viewModel.deleteBooking(it) },
                    onViewAllBookings = { selectedBottomTab = "reservations" },
                    onBookingClick = {},
                    onNewBookingClick = {
                        newBookingPrefillCheckIn = null
                        newBookingPrefillCheckOut = null
                        newBookingPrefillRoomId = null
                        showAddBookingDialog = true
                    },
                    onNewBookingWithPrefill = { ci, co, rid ->
                        newBookingPrefillCheckIn = ci
                        newBookingPrefillCheckOut = co
                        newBookingPrefillRoomId = rid
                        showAddBookingDialog = true
                    },
                    onDialSelectionStateChanged = { homeDialSelection = it },
                    onOrdersClick = { selectedBottomTab = "orders" },
                    onCallsClick = { selectedBottomTab = "calls" }
                )
                "reservations" -> BookingManagementScreen(bookings, rooms) { viewModel.deleteBooking(it) }
                "guest_ledger" -> com.example.staydesk.screens.GuestLedgerScreen(bookings = bookings, rooms = rooms)
                "calendar" -> CalendarManagementScreen(
                    rooms = rooms,
                    bookings = bookings,
                    onNewBookingClick = { showAddBookingDialog = true }
                )
                "rooms" -> RoomManagementScreen { selectedBottomTab = "home" }
                "settings" -> {
                    when (moreTabSubScreen) {
                        "main" -> AdminMoreContent(
                            adminName = adminName, adminIdLabel = adminIdLabel, adminPhoto = adminPhoto,
                            onRatesAvailabilityClick = { moreTabSubScreen = "hotel_rates_menu" },
                            onBookingsClick = { moreTabSubScreen = "hotel_bookings" },
                            onPropertyClick = { moreTabSubScreen = "hotel_property_detail" },
                            onInboxClick = { moreTabSubScreen = "inbox" },
                            onPaymentsClick = { moreTabSubScreen = "finance" },
                            onFinanceClick = { moreTabSubScreen = "finance" },
                            onBookingChannelsClick = { moreTabSubScreen = "booking_channels" },
                            onGeneralSettingsClick = { moreTabSubScreen = "general_settings" },
                            onSecuritySettingsClick = { moreTabSubScreen = "security_settings" },
                            onBackupResetClick = { moreTabSubScreen = "backup_reset" },
                            onDeviceLinkClick = { moreTabSubScreen = "login_pc" },
                            onGuestQrPortalClick = { moreTabSubScreen = "guest_web_preview" },
                            onCrsSettlementsClick = { moreTabSubScreen = "crs_settlements" },
                            onCrsSupportClick = { moreTabSubScreen = "crs_support" },
                            onLogoutClick = onLogoutClick
                        )
                        "login_pc" -> com.example.staydesk.screens.LoginPcScreen(onBack = { moreTabSubScreen = "main" })
                        "crs_settlements" -> com.example.staydesk.screens.CrsSettlementsScreen()
                        "crs_support" -> com.example.staydesk.screens.CrsSupportTicketScreen()
                        "notifications", "inbox" -> com.example.staydesk.screens.NotificationsScreen(
                            notifications = notifications,
                            unreadCount = unreadCount,
                            onMarkAsRead = { viewModel.markNotificationAsRead(it) },
                            onMarkAllAsRead = { viewModel.markAllNotificationsAsRead() },
                            showHeaderTitle = false,
                            isInboxMode = moreTabSubScreen == "inbox"
                        )
                        "guest_web_preview" -> com.example.staydesk.ui.guest.GuestWebAppPreviewScreen()
                        "finance", "payments_screen", "finance_reports" -> com.example.staydesk.screens.FinanceScreen(
                            bookings = bookings,
                            rooms = rooms
                        )
                        "booking_channels" -> com.example.staydesk.screens.BookingChannelsScreen(
                            rooms = rooms,
                            bookings = bookings
                        )
                        "hotel_stays" -> HotelStaysMenu(
                            onBookingsClick = { moreTabSubScreen = "hotel_bookings" },
                            onRatesClick = { moreTabSubScreen = "pricing_guest" },
                            onPropertyClick = { moreTabSubScreen = "hotel_property_detail" }
                        )
                        "hotel_bookings" -> {
                            BookingManagementScreen(bookings, rooms) { viewModel.deleteBooking(it) }
                        }
                        "hotel_rates_menu" -> RatesAvailabilityMenu(
                            onItemClick = { moreTabSubScreen = it }
                        )
                        "pricing_guest" -> PricingPerGuestScreen(rooms) { moreTabSubScreen = "hotel_rates_menu" }
                        "open_close_rooms" -> OpenCloseRoomsScreen(
                            rooms = rooms,
                            onBack = { moreTabSubScreen = "hotel_rates_menu" },
                            onSave = { fromDate, toDate, daysOfWeek, selectedRoomTypes, isOpenStatus ->
                                val dayMap = mapOf(
                                    "Sun" to java.util.Calendar.SUNDAY,
                                    "Mon" to java.util.Calendar.MONDAY,
                                    "Tue" to java.util.Calendar.TUESDAY,
                                    "Wed" to java.util.Calendar.WEDNESDAY,
                                    "Thu" to java.util.Calendar.THURSDAY,
                                    "Fri" to java.util.Calendar.FRIDAY,
                                    "Sat" to java.util.Calendar.SATURDAY
                                )
                                val enabledDays = daysOfWeek.mapNotNull { dayMap[it] }.toSet()
                                val dateKeys = com.example.staydesk.data.PropertyConfigRepository.generateMatchingDateKeys(
                                    fromMillis = fromDate,
                                    toMillis = toDate,
                                    enabledDaysOfWeek = enabledDays
                                )
                                if (dateKeys.isEmpty()) {
                                    Toast.makeText(context, "Select at least one day of the week", Toast.LENGTH_SHORT).show()
                                } else {
                                    com.example.staydesk.data.PropertyConfigRepository.applyBulkDateUpdate(
                                        dateKeys = dateKeys,
                                        transform = { current ->
                                            current.copy(
                                                isOpen = isOpenStatus,
                                                selectedRoomNumbers = if (selectedRoomTypes.isNotEmpty()) selectedRoomTypes.toList() else current.selectedRoomNumbers
                                            )
                                        },
                                        onComplete = { ok ->
                                            val label = if (isOpenStatus) "Opened" else "Closed"
                                            val msg = if (ok) "$label ${dateKeys.size} date(s)" else "Failed to update dates"
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            if (ok) moreTabSubScreen = "hotel_rates_menu"
                                        }
                                    )
                                }
                            }
                        )
                        "rate_plans" -> RatePlansScreen(onBack = { moreTabSubScreen = "hotel_rates_menu" })
                        "dynamic_restrictions" -> DynamicRestrictionsScreen()
                        "value_adds" -> ValueAddsScreen()
                        "promotions" -> com.example.staydesk.screens.PromotionScreen()
                        "agents" -> com.example.staydesk.screens.AgentsScreen(bookings = bookings)
                        "hotel_availability" -> CalendarManagementScreen(
                            rooms = rooms,
                            bookings = bookings
                        )
                        "hotel_property_detail" -> PropertyDetailMenu(onItemClick = { moreTabSubScreen = it })
                        "hotel_prop_general_info" -> GeneralInfoStatusScreen(
                            onBusinessDetailsClick = { moreTabSubScreen = "business_details" }
                        )
                        "hotel_prop_vat_tax" -> VatTaxChargesScreen()
                        "hotel_prop_photos" -> PropertyPhotosScreen()
                        "hotel_prop_policies" -> PropertyPoliciesScreen()
                        "hotel_prop_res_policies" -> ReservationPoliciesScreen()
                        "hotel_prop_facilities" -> ValueAddsScreen()
                        "hotel_prop_amenities" -> RoomAmenitiesScreen()
                        "hotel_prop_profile" -> YourProfileScreen()
                        "hotel_prop_descriptions" -> BusinessDetailsScreen(onBackClick = { moreTabSubScreen = "hotel_property_detail" }, showTopBar = false)
                        "hotel_prop_messaging" -> MessagingPreferencesScreen(onBackClick = { moreTabSubScreen = "hotel_property_detail" })
                        "hotel_prop_sustainability" -> SustainabilityScreen()
                        "policies" -> PoliciesScreen()
                        "hotel_rooms_list" -> {
                            RoomManagementScreen { moreTabSubScreen = "main" }
                            if (showAddRoomDialog) {
                                AddEditRoomDialog(
                                    rooms = rooms,
                                    initialRoom = null,
                                    onDismiss = { showAddRoomDialog = false },
                                    onConfirm = { newRoom ->
                                        com.example.staydesk.data.RoomRepository.addRoom(newRoom)
                                        android.widget.Toast.makeText(
                                            context,
                                            "Room ${newRoom.roomNumber} added!",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                        showAddRoomDialog = false
                                    }
                                )
                            }
                        }
                        "settings_details" -> SettingsScreen({ moreTabSubScreen = "main" }, { moreTabSubScreen = "general_settings" }, { moreTabSubScreen = "security_settings" }, onInboxClick = { moreTabSubScreen = "inbox" })
                        "general_settings" -> GeneralSettingsScreen(
                            onBackClick = { moreTabSubScreen = "main" },
                            onEditProfileClick = onProfileClick,
                            onBusinessDetailsClick = { moreTabSubScreen = "business_details" }
                        )
                        "business_details" -> BusinessDetailsScreen(onBackClick = { moreTabSubScreen = "hotel_prop_general_info" }, showTopBar = false)
                        "security_settings" -> SecuritySettingsScreen({ moreTabSubScreen = "main" }, { moreTabSubScreen = "app_lock" }, showBackupReset = false)
                        "backup_reset" -> SecuritySettingsScreen({ moreTabSubScreen = "main" }, onAppLockClick = null, showBackupReset = true)
                        "app_lock" -> AppLockSettingsScreen { moreTabSubScreen = "security_settings" }
                        else -> AdminDashboardContent(
                            roomStatuses = roomStatuses,
                            bookings = bookings,
                            onDeleteBooking = { viewModel.deleteBooking(it) },
                            onViewAllBookings = { selectedBottomTab = "reservations" },
                            onBookingClick = { selectedBookingForEdit = it },
                            onNewBookingClick = {
                                newBookingPrefillCheckIn = null
                                newBookingPrefillCheckOut = null
                                newBookingPrefillRoomId = null
                                showAddBookingDialog = true
                            },
                            onNewBookingWithPrefill = { ci, co, rid ->
                                newBookingPrefillCheckIn = ci
                                newBookingPrefillCheckOut = co
                                newBookingPrefillRoomId = rid
                                showAddBookingDialog = true
                            },
                            onDialSelectionStateChanged = { homeDialSelection = it },
                            onOrdersClick = { selectedBottomTab = "orders" },
                            onCallsClick = { selectedBottomTab = "calls" }
                        )
                    }
                }
            }

            if (showAddBookingDialog) {
                AddBookingDialog(
                    rooms = rooms,
                    initialCheckIn = newBookingPrefillCheckIn,
                    initialCheckOut = newBookingPrefillCheckOut,
                    initialRoomId = newBookingPrefillRoomId,
                    onDismiss = {
                        showAddBookingDialog = false
                        newBookingPrefillCheckIn = null
                        newBookingPrefillCheckOut = null
                        newBookingPrefillRoomId = null
                    },
                    onConfirm = { 
                        viewModel.addBooking(it)
                    }
                )
            }

            if (selectedBookingForEdit != null) {
                AddBookingDialog(
                    rooms = rooms,
                    initialBooking = selectedBookingForEdit,
                    onDismiss = { selectedBookingForEdit = null },
                    onConfirm = { updated ->
                        viewModel.addBooking(updated)
                        selectedBookingForEdit = null
                    },
                    onCancelBooking = {
                        viewModel.updateBookingStatus(selectedBookingForEdit!!.id, BookingStatus.CANCELLED)
                        selectedBookingForEdit = null
                    }
                )
            }

            com.example.staydesk.ui.common.StayDeskLoadingOverlay(
                visible = !globalLoaderMsg.isNullOrBlank(),
                message = globalLoaderMsg.orEmpty()
            )
        }
    }
}

@Composable
fun AdminMoreContent(
    adminName: String, 
    adminIdLabel: String, 
    adminPhoto: String?, 
    onRatesAvailabilityClick: () -> Unit = {},
    onBookingsClick: () -> Unit = {},
    onPropertyClick: () -> Unit = {},
    onInboxClick: () -> Unit = {},
    onPaymentsClick: () -> Unit = {},
    onFinanceClick: () -> Unit = {},
    onBookingChannelsClick: () -> Unit = {},
    onGeneralSettingsClick: () -> Unit = {},
    onSecuritySettingsClick: () -> Unit = {},
    onBackupResetClick: () -> Unit = {},
    onDeviceLinkClick: () -> Unit = {},
    onGuestQrPortalClick: () -> Unit = {},
    onCrsSettlementsClick: () -> Unit = {},
    onCrsSupportClick: () -> Unit = {},
    onLogoutClick: () -> Unit
) {

    val context = LocalContext.current
    val currentUser = remember { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser }
    val effectivePhoto = adminPhoto?.ifBlank { null } ?: currentUser?.photoUrl?.toString()
    val effectiveName = adminName.ifBlank { currentUser?.displayName ?: "Admin Profile" }
    val effectiveId = adminIdLabel.ifBlank { currentUser?.email ?: currentUser?.phoneNumber ?: "" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // PROFILE CARD
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
            border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
            elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
        ) {
            Row(
                modifier = Modifier.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                ) {
                    if (!effectivePhoto.isNullOrBlank()) {
                        coil.compose.AsyncImage(
                            model = effectivePhoto,
                            contentDescription = "Google Profile Picture",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    } else {
                        Icon(
                            Icons.Default.Person, 
                            null, 
                            modifier = Modifier.padding(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        effectiveName, 
                        fontWeight = FontWeight.Black, 
                        fontSize = 18.sp,
                        color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                    )
                    if (effectiveId.isNotBlank()) {
                        Text(
                            effectiveId, 
                            fontSize = 12.sp, 
                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                IconButton(
                    onClick = onLogoutClick,
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xFFFFEBEE), CircleShape)
                ) {
                    Icon(
                        Icons.Default.Logout, 
                        contentDescription = "Logout",
                        tint = Color(0xFFD32F2F),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 1. MANAGEMENT & SERVICES SECTION
        Text(
            text = "Management & Services",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
            border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
            elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
        ) {
            Column {
                MoreMenuItem("Rates & Availability", Icons.Default.EventAvailable, onRatesAvailabilityClick, subtitle = "Pricing per guest, open/close rooms & rate plans")
                MoreMenuItem("Property Detail", Icons.Default.Business, onPropertyClick, subtitle = "Property profile, rules & room setup")
                MoreMenuItem("Inbox / Messages", Icons.Default.Mail, onInboxClick, subtitle = "Guest messages, notifications & alerts")
                MoreMenuItem("Finance", Icons.Default.AccountBalance, onFinanceClick, subtitle = "Overview & transactions & finance settings")
                MoreMenuItem("Booking Channels", Icons.Default.Sync, onBookingChannelsClick, subtitle = "Connect OTAs, iCal sync & channel links")
            }
        }

        // 2. SETTINGS
        Text(
            text = "Settings",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
            border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
            elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
        ) {
            Column {
                MoreMenuItem("General Settings", Icons.Default.Settings, onGeneralSettingsClick, subtitle = "Dark theme & app appearance")
            }
        }

        // 3. APP
        Text(
            text = "App",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
            border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
            elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
        ) {
            Column {
                MoreMenuItem("Security", Icons.Default.Security, onSecuritySettingsClick, subtitle = "App lock, PIN & biometric")
                MoreMenuItem("Backup & Reset Data", Icons.Default.Backup, onBackupResetClick, subtitle = "Export backup & reset app records")
            }
        }

        // 3. PC / WEB LOGIN
        Text(
            text = "PC & Web Login",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
            border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
            elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
        ) {
            Column {
                MoreMenuItem(
                    "Login PC", 
                    Icons.Default.Computer, 
                    onDeviceLinkClick, 
                    subtitle = "Scan Web QR code to log in on PC / Laptop browser"
                )
            }
        }

        // 4. STAYDESK CRS & HQ
        Text(
            text = "StayDesk CRS & HQ",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
            border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
            elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
        ) {
            Column {
                MoreMenuItem(
                    "CRS Settlements & Payouts",
                    Icons.Default.AccountBalanceWallet,
                    onCrsSettlementsClick,
                    subtitle = "Commission, subscription & UTR payout statements"
                )
                MoreMenuItem(
                    "HQ Support Tickets",
                    Icons.Default.SupportAgent,
                    onCrsSupportClick,
                    subtitle = "Raise ticket to Call Center, Finance, IT or Onboarding"
                )
            }
        }

        // STAYDESK BRANDING FOOTER
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(id = com.example.staydesk.R.drawable.ic_launcher_foreground),
                    contentDescription = "StayDesk Logo",
                    modifier = Modifier.size(34.dp)
                )
                Text(
                    text = "StayDesk",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.4.sp,
                    color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                )
            }
            Text(
                text = "Smart Property Management System",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary
            )
            HorizontalDivider(
                modifier = Modifier
                    .width(96.dp)
                    .padding(vertical = 4.dp),
                thickness = 0.8.dp,
                color = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor
            )
            Text(
                text = "Admin v${com.example.staydesk.BuildConfig.VERSION_NAME} (Build ${com.example.staydesk.BuildConfig.VERSION_CODE})",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted
            )
            Text(
                text = "Powered by StayDesk",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted
            )
        }

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
fun MoreMenuItem(
    label: String, 
    icon: androidx.compose.ui.graphics.vector.ImageVector, 
    onClick: () -> Unit, 
    tint: Color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
    subtitle: String? = null
) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), color = Color.Transparent) {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = tint, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted, fontSize = 11.sp)
                }
            }
            Icon(Icons.Default.ChevronRight, null, tint = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted)
        }
    }
    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor)
}

@Composable
fun MoreSwitchMenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = Color.Gray, fontSize = 11.sp)
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }
    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.3f))
}

@Composable
fun HotelStaysMenu(onBookingsClick: () -> Unit, onRatesClick: () -> Unit, onPropertyClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        MoreMenuItem("Reservations", Icons.Default.BookOnline, onBookingsClick)
        MoreMenuItem("Rates & Availability", Icons.Default.EventAvailable, onRatesClick)
        MoreMenuItem("Property Detail", Icons.Default.Business, onPropertyClick)
    }
}

@Composable
fun RatesAvailabilityMenu(onItemClick: (String) -> Unit = {}) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
            border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
            elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
        ) {
            Column {
                MoreMenuItem("Pricing per guest", Icons.Default.Groups, { onItemClick("pricing_guest") }, subtitle = "Per-guest occupancy pricing tiers")
                MoreMenuItem("Open / Close rooms", Icons.Default.ToggleOn, { onItemClick("open_close_rooms") }, subtitle = "Date range & weekday availability control")
                MoreMenuItem("Rate Plans", Icons.Default.PriceChange, { onItemClick("rate_plans") }, subtitle = "Manage standard and custom rate plans")
            }
        }
    }
}

@Composable
fun WebPortalMenuItem(
    label: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    url: String
) {
    val context = LocalContext.current

    Surface(
        onClick = {
            try {
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                context.startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
            }
        },
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(subtitle, color = Color.Gray, fontSize = 11.sp)
            }
            // Share Button
            IconButton(
                onClick = {
                    try {
                        val sendIntent = android.content.Intent().apply {
                            action = android.content.Intent.ACTION_SEND
                            putExtra(android.content.Intent.EXTRA_TEXT, "$label: $url")
                            type = "text/plain"
                        }
                        val shareIntent = android.content.Intent.createChooser(sendIntent, "Share $label")
                        context.startActivity(shareIntent)
                    } catch (e: Exception) {
                        Toast.makeText(context, "Could not share link", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = "Share $label",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Default.OpenInNew, null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
        }
    }
    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.3f))
}


@Composable
fun PropertyDetailMenu(onItemClick: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ALL 13 ITEMS LIST CARD
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
                border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
                elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
            ) {
                Column {
                    MoreMenuItem("General info & property status", Icons.Default.Info, { onItemClick("hotel_prop_general_info") }, subtitle = "Property name, address & status")
                    MoreMenuItem("VAT/Tax/Charges", Icons.Default.Receipt, { onItemClick("hotel_prop_vat_tax") }, subtitle = "GST slabs & service charges")
                    MoreMenuItem("Photos", Icons.Default.PhotoLibrary, { onItemClick("hotel_prop_photos") }, subtitle = "Property gallery & room images")
                    MoreMenuItem("Property policies", Icons.Default.Policy, { onItemClick("hotel_prop_policies") }, subtitle = "Check-in/out, pets & smoking rules")
                    MoreMenuItem("Reservation policies", Icons.Default.AssignmentReturn, { onItemClick("hotel_prop_res_policies") }, subtitle = "Cancellation & refund policies")
                    MoreMenuItem("Facilities & services", Icons.Default.RoomService, { onItemClick("hotel_prop_facilities") }, subtitle = "Wi-Fi, parking, pool & amenities")
                    MoreMenuItem("Room details", Icons.Default.Bed, { onItemClick("hotel_rooms_list") }, subtitle = "Manage room numbers, capacity & beds")
                    MoreMenuItem("Room Amenities", Icons.Default.Checklist, { onItemClick("hotel_prop_amenities") }, subtitle = "In-room amenities, AC, TV & bath")
                }
            }
        }

        item { Spacer(Modifier.height(40.dp)) }
    }
}

@Composable
fun PoliciesScreen() {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Property Policies", "Reservation Policies")

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        TabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = com.example.staydesk.ui.theme.StayDeskGlass.BarColor,
            contentColor = MaterialTheme.colorScheme.primary,
            divider = { HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFE2E8F0)) }
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = {
                        Text(
                            text = title,
                            fontSize = 14.sp,
                            fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            when (selectedTabIndex) {
                0 -> PropertyPoliciesScreen()
                1 -> ReservationPoliciesScreen()
            }
        }
    }
}

@Composable
fun SustainabilityScreen() {
    val context = LocalContext.current
    val config by com.example.staydesk.data.PropertyConfigRepository.config.collectAsState()
    val practices = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(config.sustainabilityPractices) {
        practices.clear()
        practices.putAll(config.sustainabilityPractices)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Sustainability & Eco Practices", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
            Text("Highlight eco-friendly practices at your property.", fontSize = 13.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary)
        }
        items(practices.keys.toList()) { key ->
            val enabled = practices[key] ?: false
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = com.example.staydesk.ui.theme.StayDeskGlass.cardColors(),
                border = com.example.staydesk.ui.theme.StayDeskGlass.cardBorder(),
                elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Eco, null, tint = Color(0xFF16A34A))
                    Spacer(Modifier.width(12.dp))
                    Text(key, modifier = Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = enabled,
                        onCheckedChange = { practices[key] = it }
                    )
                }
            }
        }
        item {
            Button(
                onClick = {
                    com.example.staydesk.data.PropertyConfigRepository.saveSustainability(practices.toMap()) { ok ->
                        Toast.makeText(context, if (ok) "Sustainability practices saved" else "Save failed", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text("Save Eco Practices", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BottomBarNavItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = Color(0xFF475569)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(if (selected) activeColor.copy(alpha = 0.14f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) activeColor else inactiveColor,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) activeColor else inactiveColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

