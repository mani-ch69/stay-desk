package com.example.staydesk.user

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Locale

private val StayDeskPrimary = Color(0xFF1E3A8A)
private val StayDeskSecondary = Color(0xFF3B82F6)
private val StayDeskTeal = Color(0xFF0D9488)
private val StayDeskBg = Color(0xFFF8FAFC)

private fun formatInr(amount: Double): String {
    val nf = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    nf.maximumFractionDigits = 0
    return nf.format(amount)
}

class GuestMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GuestCrsRepository.start()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = StayDeskPrimary,
                    secondary = StayDeskTeal,
                    background = StayDeskBg,
                    surface = Color.White
                )
            ) {
                GuestMarketplaceShell()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GuestMarketplaceShell() {
    val config by GuestCrsRepository.platformConfig.collectAsState()
    val hotels by GuestCrsRepository.hotels.collectAsState()
    val coupons by GuestCrsRepository.coupons.collectAsState()
    val statusNote by GuestCrsRepository.statusNote.collectAsState()

    var currentTab by remember { mutableStateOf("explore") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedHotel by remember { mutableStateOf<GuestHotel?>(null) }

    Scaffold(
        containerColor = StayDeskBg,
        topBar = {
            Column {
                if (config.bannerText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.horizontalGradient(listOf(StayDeskPrimary, StayDeskTeal)))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(config.bannerText, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                TopAppBar(
                    title = {
                        Column {
                            Text("StayDesk", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = StayDeskPrimary)
                            Text("Verified Stays Marketplace", fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = currentTab == "explore",
                    onClick = { currentTab = "explore" },
                    icon = { Icon(Icons.Default.Explore, contentDescription = null) },
                    label = { Text("Explore") }
                )
                NavigationBarItem(
                    selected = currentTab == "offers",
                    onClick = { currentTab = "offers" },
                    icon = { Icon(Icons.Default.LocalOffer, contentDescription = null) },
                    label = { Text("Offers") }
                )
                NavigationBarItem(
                    selected = currentTab == "support",
                    onClick = { currentTab = "support" },
                    icon = { Icon(Icons.Default.SupportAgent, contentDescription = null) },
                    label = { Text("Support") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (currentTab) {
                "explore" -> ExploreTab(
                    config = config,
                    hotels = hotels,
                    statusNote = statusNote,
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onSelectHotel = { selectedHotel = it }
                )
                "offers" -> OffersTab(coupons)
                else -> SupportTab()
            }
        }
    }

    selectedHotel?.let { hotel ->
        BookingDialog(
            hotel = hotel,
            config = config,
            onDismiss = { selectedHotel = null }
        )
    }

    if (config.maintenanceMode) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Scheduled Maintenance") },
            text = { Text(config.bannerText.ifBlank { "StayDesk Guest App is briefly offline for upgrades. Please check back shortly." }) },
            confirmButton = {}
        )
    } else if (config.forceUpdate && BuildConfig.VERSION_CODE < config.minVersionCode) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Update Required") },
            text = { Text("Please update StayDesk Stays to version code ${config.minVersionCode}+ to continue booking.") },
            confirmButton = {}
        )
    }
}

@Composable
private fun ExploreTab(
    config: GuestPlatformConfig,
    hotels: List<GuestHotel>,
    statusNote: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelectHotel: (GuestHotel) -> Unit
) {
    val filtered = remember(hotels, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) hotels
        else hotels.filter { "${it.hotelName} ${it.city} ${it.address}".lowercase().contains(q) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(StayDeskPrimary, StayDeskSecondary, StayDeskTeal)), RoundedCornerShape(20.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Find Your Perfect Stay", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Verified hotels, transparent pricing & 24×7 StayDesk CRS support.", color = Color.White.copy(alpha = 0.88f), fontSize = 12.5.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text("Search city or hotel...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Text(statusNote, fontSize = 11.5.sp, color = Color(0xFF64748B), modifier = Modifier.padding(horizontal = 4.dp))
        }

        if (!config.marketplaceEnabled) {
            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Text(
                        "Marketplace bookings are temporarily paused by StayDesk HQ.",
                        modifier = Modifier.padding(18.dp),
                        fontSize = 13.5.sp
                    )
                }
            }
        } else {
            items(filtered, key = { it.hotelId }) { hotel ->
                val minPrice = hotel.rooms.minOfOrNull { it.basePrice } ?: 0.0
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(hotel.hotelName, fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A))
                                Text(hotel.address.ifBlank { hotel.city }, fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                            Box(
                                modifier = Modifier
                                    .background(Color(0xFFEFF6FF), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(hotel.city, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StayDeskPrimary)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(if (minPrice > 0) formatInr(minPrice) else "View Rates", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = StayDeskPrimary)
                                Text("per night • ${hotel.rooms.size} room type(s)", fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                            Button(onClick = { onSelectHotel(hotel) }, shape = RoundedCornerShape(12.dp)) {
                                Text("Book Now")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OffersTab(coupons: List<GuestCoupon>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Live CRS Offers & Coupons", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A))
        }
        if (coupons.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Text("No active promo codes right now. Check back soon!", modifier = Modifier.padding(18.dp), color = Color(0xFF64748B))
                }
            }
        } else {
            items(coupons, key = { it.code }) { c ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(c.code, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = StayDeskPrimary)
                            Text(c.title, fontSize = 13.sp, color = Color(0xFF475569))
                        }
                        Text("${c.discountPercent.toInt()}% OFF", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = StayDeskTeal)
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportTab() {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("24×7 Call Center Callback", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A))
                Text("Our StayDesk CRS reservations desk will call you right back.", fontSize = 12.5.sp, color = Color(0xFF64748B))
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("How can we help?") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        sending = true
                        GuestCrsRepository.submitSupportCallback(name, phone, message) { ok, msg ->
                            sending = false
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            if (ok) { name = ""; phone = ""; message = "" }
                        }
                    },
                    enabled = !sending && name.isNotBlank() && phone.length >= 10,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (sending) "Submitting..." else "Request Callback")
                }
            }
        }
    }
}

@Composable
private fun BookingDialog(hotel: GuestHotel, config: GuestPlatformConfig, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var selectedRoom by remember { mutableStateOf(hotel.rooms.firstOrNull()) }
    var guestName by remember { mutableStateOf("") }
    var guestPhone by remember { mutableStateOf("") }
    var payMode by remember {
        mutableStateOf(if (config.payAtHotelEnabled) "Pay at Hotel" else "Online (CRS)")
    }
    var booking by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(hotel.hotelName, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                hotel.rooms.forEach { room ->
                    val chosen = selectedRoom?.roomCategoryId == room.roomCategoryId
                    FilterChip(
                        selected = chosen,
                        onClick = { selectedRoom = room },
                        label = { Text("${room.roomType} • ${formatInr(room.basePrice)}/nt", fontSize = 12.sp) }
                    )
                }
                OutlinedTextField(value = guestName, onValueChange = { guestName = it }, label = { Text("Guest Name") }, singleLine = true)
                OutlinedTextField(value = guestPhone, onValueChange = { guestPhone = it }, label = { Text("Mobile Number") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (config.payAtHotelEnabled) {
                        FilterChip(selected = payMode == "Pay at Hotel", onClick = { payMode = "Pay at Hotel" }, label = { Text("Pay at Hotel") })
                    }
                    if (config.onlineRazorpayEnabled) {
                        FilterChip(selected = payMode == "Online (CRS)", onClick = { payMode = "Online (CRS)" }, label = { Text("Pay Online") })
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                enabled = !booking && selectedRoom != null && guestName.isNotBlank() && guestPhone.length >= 10,
                onClick = {
                    val room = selectedRoom ?: return@Button
                    booking = true
                    GuestCrsRepository.submitBooking(hotel, room, guestName, guestPhone, payMode) { ok, msg ->
                        booking = false
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        if (ok) onDismiss()
                    }
                }
            ) {
                Text(if (booking) "Confirming..." else "Confirm")
            }
        }
    )
}
