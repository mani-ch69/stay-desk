package com.example.staydesk.screens

import android.Manifest
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.staydesk.data.AgentPartner
import com.example.staydesk.data.HotelSession
import com.example.staydesk.data.PropertyConfig
import com.example.staydesk.data.PropertyConfigRepository
import com.example.staydesk.data.model.Booking
import com.example.staydesk.data.model.Room
import com.example.staydesk.ui.theme.StayDeskGlass
import com.example.staydesk.utils.GoogleCalendarSyncHelper
import com.example.staydesk.utils.SecurityManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OtaChannelMeta(
    val key: String,
    val name: String,
    val badge: String,
    val colorHex: Long,
    val description: String
)

data class GoogleCalendarConnectionConfig(
    val connected: Boolean = false,
    val accountEmail: String = "",
    val accountUid: String = "",
    val calendarId: String = "primary",
    val updatedAt: Long = 0L,
    val lastSyncedAt: Long = 0L
)

object ChannelManagerDefaults {
    private const val DB_URL = "https://stay-desk-pms-app-default-rtdb.asia-southeast1.firebasedatabase.app"
    const val ICAL_EXPORT_ENDPOINT = "https://asia-southeast1-stay-desk-pms-app.cloudfunctions.net/exportIcal"

    val OTA_CHANNELS = listOf(
        OtaChannelMeta("booking_com", "Booking.com", "B.", 0xFF003580, "Sync rates, availability & reservations"),
        OtaChannelMeta("makemytrip", "MakeMyTrip", "MMT", 0xFFE11D48, "Indian domestic OTA distribution"),
        OtaChannelMeta("goibibo", "Goibibo", "go", 0xFFEA580C, "Instant inventory & booking sync"),
        OtaChannelMeta("agoda", "Agoda", "ag", 0xFF0F766E, "International & Asia travel channel"),
        OtaChannelMeta("airbnb", "Airbnb", "Ab", 0xFFFF385C, "iCal calendar & homestay listing sync"),
        OtaChannelMeta("expedia", "Expedia", "Ex", 0xFF1E3A8A, "Global hotel distribution network")
    )

    fun firebaseRef(hotelId: String) = FirebaseDatabase.getInstance(DB_URL)
        .getReference("hotels")
        .child(hotelId)
        .child("channel_manager")

    fun buildExportUrl(hotelId: String, token: String, roomCategoryId: String? = null): String {
        val cleanHotel = hotelId.trim()
        val cleanToken = token.trim()
        if (cleanHotel.isEmpty() || cleanToken.isEmpty()) return ""
        val base = "$ICAL_EXPORT_ENDPOINT?hotel=${URLEncoder.encode(cleanHotel, "UTF-8")}&token=${URLEncoder.encode(cleanToken, "UTF-8")}"
        val cleanRoom = roomCategoryId?.trim().orEmpty()
        return if (cleanRoom.isNotEmpty()) "$base&room=${URLEncoder.encode(cleanRoom, "UTF-8")}" else base
    }
}

/**
 * Automatically syncs bookings and closed dates to the device's Google Calendar
 * whenever the app is open, Google Calendar is connected, Calendar permission is granted,
 * and bookings or calendarDates finish loading or change.
 */
@Composable
fun GoogleCalendarAutoSyncEffect(
    bookings: List<Booking>,
    bookingsLoading: Boolean,
    configLoading: Boolean
) {
    val context = LocalContext.current
    val hotelId by HotelSession.hotelId.collectAsState()
    val effectiveHotelId = hotelId?.takeIf { it.isNotBlank() }.orEmpty()
    val propertyConfig by PropertyConfigRepository.config.collectAsState()
    val securityManager = remember { SecurityManager(context) }

    var isConnected by remember(effectiveHotelId) { mutableStateOf(false) }
    var connectedEmail by remember(effectiveHotelId) { mutableStateOf("") }
    var lastSyncedSignature by remember(effectiveHotelId) { mutableStateOf<String?>(null) }

    DisposableEffect(effectiveHotelId) {
        if (effectiveHotelId.isBlank()) return@DisposableEffect onDispose {}
        val ref = ChannelManagerDefaults.firebaseRef(effectiveHotelId).child("googleCalendar")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val nowConnected = snapshot.child("connected").getValue(Boolean::class.java) == true
                if (!nowConnected) {
                    lastSyncedSignature = null
                }
                isConnected = nowConnected
                connectedEmail = snapshot.child("accountEmail").getValue(String::class.java).orEmpty()
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        onDispose { ref.removeEventListener(listener) }
    }

    val fallbackEmail = remember {
        FirebaseAuth.getInstance().currentUser?.email?.takeIf { it.isNotBlank() }
            ?: securityManager.getUserData()["email"]?.takeIf { it.isNotBlank() }
            ?: ""
    }

    val calendarDates = propertyConfig.calendarDates
    val desiredSignature = remember(bookings, calendarDates) {
        GoogleCalendarSyncHelper.computeDesiredSignature(
            GoogleCalendarSyncHelper.buildDesiredEvents(bookings, calendarDates)
        )
    }

    LaunchedEffect(effectiveHotelId, isConnected, connectedEmail, bookingsLoading, configLoading, desiredSignature) {
        if (effectiveHotelId.isBlank() || !isConnected) return@LaunchedEffect
        if (bookingsLoading || configLoading) return@LaunchedEffect
        if (!GoogleCalendarSyncHelper.hasCalendarPermissions(context)) return@LaunchedEffect
        if (desiredSignature == lastSyncedSignature) return@LaunchedEffect

        // Debounce rapid updates (e.g. bulk date edits or initial multi-node load)
        delay(2_000L)

        val targetEmail = connectedEmail.ifBlank { fallbackEmail }
        val result = withContext(Dispatchers.IO) {
            GoogleCalendarSyncHelper.syncToGoogleCalendar(
                context = context,
                hotelId = effectiveHotelId,
                preferredEmail = targetEmail,
                bookings = bookings,
                calendarDates = calendarDates
            )
        }
        if (result.success) {
            lastSyncedSignature = desiredSignature
            ChannelManagerDefaults.firebaseRef(effectiveHotelId)
                .child("googleCalendar")
                .child("lastSyncedAt")
                .setValue(System.currentTimeMillis())
        }
    }
}

@Composable
fun BookingChannelsScreen(
    rooms: List<Room>,
    bookings: List<Booking> = emptyList()
) {
    val context = LocalContext.current
    val hotelId by HotelSession.hotelId.collectAsState()
    val effectiveHotelId = hotelId?.takeIf { it.isNotBlank() }.orEmpty()

    var activeSubTab by remember { mutableStateOf("export") } // "export" | "agents"

    Column(modifier = Modifier.fillMaxSize()) {
        // Side-by-side Sub-tabs: Calendar Export | Agents
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            shape = RoundedCornerShape(16.dp),
            colors = StayDeskGlass.cardColors(),
            border = StayDeskGlass.cardBorder(),
            elevation = StayDeskGlass.cardElevation()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "export" to "Calendar Export",
                    "agents" to "Agents"
                ).forEach { (id, label) ->
                    val selected = activeSubTab == id
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { activeSubTab = id },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else Color(0xFF334155)
                            )
                        }
                    }
                }
            }
        }

        if (activeSubTab == "agents") {
            BookingChannelAgentsTab(bookings = bookings)
        } else {
            CalendarExportTab(
                context = context,
                effectiveHotelId = effectiveHotelId,
                bookings = bookings
            )
        }
    }
}

@Composable
private fun CalendarExportTab(
    context: Context,
    effectiveHotelId: String,
    bookings: List<Booking>
) {
    val scope = rememberCoroutineScope()
    val propertyConfig by PropertyConfigRepository.config.collectAsState()
    val securityManager = remember { SecurityManager(context) }
    val firebaseUser = remember { FirebaseAuth.getInstance().currentUser }
    val loggedInEmail = remember(firebaseUser) {
        firebaseUser?.email?.takeIf { it.isNotBlank() }
            ?: securityManager.getUserData()["email"]?.takeIf { it.isNotBlank() }
            ?: ""
    }
    val loggedInUid = remember(firebaseUser) {
        firebaseUser?.uid?.takeIf { it.isNotBlank() }
            ?: securityManager.getUserData()["uid"]?.takeIf { it.isNotBlank() }
            ?: ""
    }

    var googleCalConfig by remember(effectiveHotelId) { mutableStateOf(GoogleCalendarConnectionConfig()) }
    var isLoading by remember(effectiveHotelId) { mutableStateOf(effectiveHotelId.isNotBlank()) }
    var isSyncing by remember { mutableStateOf(false) }
    val sdfSync = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    fun runDirectCalendarSync(targetEmail: String) {
        if (isSyncing) return
        if (effectiveHotelId.isBlank()) {
            Toast.makeText(context, "Hotel session missing", Toast.LENGTH_SHORT).show()
            return
        }
        isSyncing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                GoogleCalendarSyncHelper.syncToGoogleCalendar(
                    context = context,
                    hotelId = effectiveHotelId,
                    preferredEmail = targetEmail,
                    bookings = bookings,
                    calendarDates = propertyConfig.calendarDates
                )
            }
            isSyncing = false
            if (result.success) {
                val now = System.currentTimeMillis()
                ChannelManagerDefaults.firebaseRef(effectiveHotelId)
                    .child("googleCalendar")
                    .child("lastSyncedAt")
                    .setValue(now)
            }
            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.READ_CALENDAR] == true &&
            perms[Manifest.permission.WRITE_CALENDAR] == true
        if (granted) {
            val targetEmail = googleCalConfig.accountEmail.ifBlank { loggedInEmail }
            runDirectCalendarSync(targetEmail)
        } else {
            Toast.makeText(context, "Calendar permission is required to sync", Toast.LENGTH_LONG).show()
        }
    }

    DisposableEffect(effectiveHotelId) {
        if (effectiveHotelId.isBlank()) return@DisposableEffect onDispose {}
        val ref = ChannelManagerDefaults.firebaseRef(effectiveHotelId).child("googleCalendar")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                googleCalConfig = GoogleCalendarConnectionConfig(
                    connected = snapshot.child("connected").getValue(Boolean::class.java) == true,
                    accountEmail = snapshot.child("accountEmail").getValue(String::class.java).orEmpty(),
                    accountUid = snapshot.child("accountUid").getValue(String::class.java).orEmpty(),
                    calendarId = snapshot.child("calendarId").getValue(String::class.java)?.ifBlank { "primary" } ?: "primary",
                    updatedAt = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L,
                    lastSyncedAt = snapshot.child("lastSyncedAt").getValue(Long::class.java) ?: 0L
                )
                isLoading = false
            }

            override fun onCancelled(error: DatabaseError) {
                isLoading = false
            }
        }
        ref.addValueEventListener(listener)
        onDispose { ref.removeEventListener(listener) }
    }

    if (isLoading) {
        com.example.staydesk.ui.common.StayDeskLoadingView(message = "Loading Google Calendar...")
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // GOOGLE CALENDAR ONLY (NO MANUAL LINK / NO OTA EXPORT LINKS)
        item {
            val isGoogleConnected = googleCalConfig.connected
            val displayEmail = if (isGoogleConnected && googleCalConfig.accountEmail.isNotBlank()) {
                googleCalConfig.accountEmail
            } else {
                loggedInEmail.ifBlank { "No Google account detected" }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = StayDeskGlass.cardColors(),
                border = StayDeskGlass.cardBorder(),
                elevation = StayDeskGlass.cardElevation()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0F9D58)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Google Calendar", fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isGoogleConnected) Color(0xFFDCFCE7) else Color(0xFFF1F5F9)
                                ) {
                                    Text(
                                        text = if (isGoogleConnected) "Connected" else "Disconnected",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isGoogleConnected) Color(0xFF15803D) else Color(0xFF64748B),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = displayEmail,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = if (isGoogleConnected) {
                            "Auto-syncs while the app is open (bookings, cancellations & closed/reopened dates).\n• Room closed → StayDesk Not Available\n• Room booked → StayDesk Booked - Guest Name (Adults + Children)"
                        } else {
                            "Connect directly with your signed-in Google account to auto-sync while the app is open.\n• Room closed → StayDesk Not Available\n• Room booked → StayDesk Booked - Guest Name (Adults + Children)"
                        },
                        fontSize = 12.sp,
                        color = Color(0xFF475569),
                        lineHeight = 18.sp
                    )

                    if (googleCalConfig.lastSyncedAt > 0L) {
                        Text(
                            text = "Last synced: ${sdfSync.format(Date(googleCalConfig.lastSyncedAt))}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF0F766E)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (effectiveHotelId.isBlank()) {
                                    Toast.makeText(context, "Hotel session missing", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val gRef = ChannelManagerDefaults.firebaseRef(effectiveHotelId).child("googleCalendar")
                                if (isGoogleConnected) {
                                    val payload = mapOf<String, Any>(
                                        "connected" to false,
                                        "accountEmail" to googleCalConfig.accountEmail,
                                        "accountUid" to googleCalConfig.accountUid,
                                        "calendarId" to "primary",
                                        "updatedAt" to System.currentTimeMillis(),
                                        "lastSyncedAt" to googleCalConfig.lastSyncedAt
                                    )
                                    gRef.setValue(payload)
                                        .addOnSuccessListener {
                                            Toast.makeText(context, "Google Calendar disconnected", Toast.LENGTH_SHORT).show()
                                        }
                                        .addOnFailureListener {
                                            Toast.makeText(context, "Failed to disconnect", Toast.LENGTH_SHORT).show()
                                        }
                                } else {
                                    if (loggedInEmail.isBlank()) {
                                        Toast.makeText(context, "Please sign in with a Google account first", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val payload = mapOf<String, Any>(
                                        "connected" to true,
                                        "accountEmail" to loggedInEmail,
                                        "accountUid" to loggedInUid,
                                        "calendarId" to "primary",
                                        "updatedAt" to System.currentTimeMillis(),
                                        "lastSyncedAt" to googleCalConfig.lastSyncedAt
                                    )
                                    gRef.setValue(payload)
                                        .addOnSuccessListener {
                                            Toast.makeText(context, "Google Calendar connected ($loggedInEmail)", Toast.LENGTH_SHORT).show()
                                        }
                                        .addOnFailureListener {
                                            Toast.makeText(context, "Failed to connect", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            },
                            modifier = Modifier.weight(1.25f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isGoogleConnected) Color(0xFFDC2626) else Color(0xFF0F9D58)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                if (isGoogleConnected) Icons.Default.LinkOff else Icons.Default.Link,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isGoogleConnected) "Disconnect" else "Connect",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (isSyncing) return@OutlinedButton
                                val targetEmail = googleCalConfig.accountEmail.ifBlank { loggedInEmail }
                                if (GoogleCalendarSyncHelper.hasCalendarPermissions(context)) {
                                    runDirectCalendarSync(targetEmail)
                                } else {
                                    calendarPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_CALENDAR,
                                            Manifest.permission.WRITE_CALENDAR
                                        )
                                    )
                                }
                            },
                            enabled = !isSyncing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isSyncing) "Syncing..." else "Sync Now",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookingChannelAgentsTab(bookings: List<Booking>) {
    val context = LocalContext.current
    val config by PropertyConfigRepository.config.collectAsState()
    val allAgents = remember(config.agents) {
        config.agents.ifEmpty { PropertyConfig.defaultAgents() }
    }
    // Show only Direct / Walk-in and Travel Agents (exclude OTAs)
    val visibleAgents = remember(allAgents) {
        allAgents.filter { agent ->
            !agent.category.equals("OTA", ignoreCase = true) &&
                !agent.name.equals("Website", ignoreCase = true)
        }.ifEmpty {
            listOf(AgentPartner("ag_direct", "Direct / Walk-in", "Direct / Walk-in", "—", "—", "0%", true, true))
        }
    }

    var agentName by remember { mutableStateOf("") }
    var agentMobile by remember { mutableStateOf("") }
    var agentCommissionPct by remember { mutableStateOf("") }

    val statsByAgentId = remember(visibleAgents, bookings) {
        visibleAgents.associate { agent ->
            val target = agent.name.lowercase()
            val matched = bookings.filter { b ->
                val src = (b.bookingSource.ifBlank { b.bookingAgent }).lowercase()
                src.isNotBlank() && (src.contains(target) || target.contains(src))
            }
            val rev = matched.sumOf { it.totalAmount }
            val commStr = agent.commission.trim()
            val commAmt = if (commStr.contains("%")) {
                val pct = commStr.replace("%", "").trim().toDoubleOrNull() ?: 0.0
                (rev * pct) / 100.0
            } else {
                val fixed = commStr.replace("₹", "").replace(",", "").trim().toDoubleOrNull() ?: 0.0
                fixed * matched.size
            }
            agent.id to Triple(matched.size, rev, commAmt)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Inline Manual Add Agent Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = StayDeskGlass.cardColors(),
                border = StayDeskGlass.cardBorder(),
                elevation = StayDeskGlass.cardElevation()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Add Travel Agent", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                            Text("Name, mobile number & commission percentage", fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                    }

                    OutlinedTextField(
                        value = agentName,
                        onValueChange = { agentName = it },
                        label = { Text("Agent Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = StayDeskGlass.CardColor,
                            focusedContainerColor = StayDeskGlass.HeaderColor
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = agentMobile,
                            onValueChange = { agentMobile = it.filter { ch -> ch.isDigit() || ch == '+' } },
                            label = { Text("Mobile Number") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = StayDeskGlass.CardColor,
                                focusedContainerColor = StayDeskGlass.HeaderColor
                            )
                        )
                        OutlinedTextField(
                            value = agentCommissionPct,
                            onValueChange = { agentCommissionPct = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Commission (%)") },
                            suffix = { Text("%") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.9f),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = StayDeskGlass.CardColor,
                                focusedContainerColor = StayDeskGlass.HeaderColor
                            )
                        )
                    }

                    Button(
                        onClick = {
                            val cleanName = agentName.trim()
                            if (cleanName.isEmpty()) {
                                Toast.makeText(context, "Please enter agent name", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val pctVal = (agentCommissionPct.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)
                            val pctLabel = if (pctVal % 1.0 == 0.0) "${pctVal.toInt()}%" else "$pctVal%"
                            val newAgent = AgentPartner(
                                id = "ag_${System.currentTimeMillis()}",
                                name = cleanName,
                                category = "Travel Agent",
                                phone = agentMobile.trim().ifBlank { "—" },
                                email = "—",
                                commission = pctLabel,
                                isActive = true,
                                isDefault = false
                            )
                            PropertyConfigRepository.saveAgents(allAgents + newAgent)
                            Toast.makeText(context, "$cleanName added!", Toast.LENGTH_SHORT).show()
                            agentName = ""
                            agentMobile = ""
                            agentCommissionPct = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Agent", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Direct / Walk-in & Travel Agents List
        item {
            Text(
                text = "Direct & Travel Agents (${visibleAgents.size})",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }

        items(visibleAgents, key = { it.id }) { agent ->
            val (bkCount, revenue, _) = statsByAgentId[agent.id] ?: Triple(0, 0.0, 0.0)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = StayDeskGlass.cardColors(),
                border = StayDeskGlass.cardBorder(),
                elevation = StayDeskGlass.cardElevation()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(agent.name, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFEFF6FF)
                            ) {
                                Text(
                                    text = agent.commission.ifBlank { "0%" },
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1D4ED8),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        val metaParts = buildList {
                            if (agent.phone.isNotBlank() && agent.phone != "—") add(agent.phone)
                            add(agent.category)
                            if (bkCount > 0) add("$bkCount bk · ₹${revenue.toInt()}")
                        }
                        Text(
                            text = metaParts.joinToString(" • "),
                            fontSize = 11.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }

                    if (!agent.isDefault) {
                        IconButton(
                            onClick = {
                                val updated = allAgents.filterNot { it.id == agent.id }
                                PropertyConfigRepository.saveAgents(updated)
                                Toast.makeText(context, "${agent.name} removed", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove agent", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
