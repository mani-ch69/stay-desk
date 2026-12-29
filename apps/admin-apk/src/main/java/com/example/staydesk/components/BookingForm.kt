package com.example.staydesk.ui.waiter

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.staydesk.data.model.*
import com.example.staydesk.ui.common.ReservationFormContent
import com.example.staydesk.ui.theme.StayDeskGlass
import com.example.staydesk.utils.BookingSlipParser
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBookingDialog(
    rooms: List<Room>,
    initialBooking: Booking? = null,
    initialCheckIn: String? = null,
    initialCheckOut: String? = null,
    initialRoomId: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (Booking) -> Unit,
    onDeleteClick: (() -> Unit)? = null,
    onCancelBooking: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val liveRooms by com.example.staydesk.data.RoomRepository.rooms.collectAsState()
    val effectiveRooms = remember(rooms, liveRooms) {
        if (liveRooms.isNotEmpty()) liveRooms else rooms
    }
    val viewModel: AdminMenuViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val allBookings by viewModel.bookings.collectAsState()

    var currentBookingData by remember(initialBooking) { mutableStateOf(initialBooking ?: Booking()) }
    var scannedSeedBooking by remember(initialBooking) { mutableStateOf<Booking?>(null) }
    var ocrRevisionKey by remember(initialBooking) { mutableIntStateOf(0) }
    var isScanningSlip by remember { mutableStateOf(false) }
    var scannedFieldsSummary by remember { mutableStateOf<List<String>>(emptyList()) }
    var isSaving by remember { mutableStateOf(false) }
    var showCancelConfirmDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val takeSlipPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            isScanningSlip = true
            try {
                val inputImage = InputImage.fromFilePath(context, uri)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        val parsed = BookingSlipParser.parse(
                            rawText = visionText.text,
                            availableRooms = effectiveRooms,
                            baseBooking = currentBookingData
                        )
                        isScanningSlip = false
                        if (parsed.filledFields.isNotEmpty()) {
                            scannedSeedBooking = parsed.booking
                            currentBookingData = parsed.booking
                            scannedFieldsSummary = parsed.filledFields
                            ocrRevisionKey++
                            Toast.makeText(
                                context,
                                "Auto-filled: ${parsed.filledFields.joinToString(", ")}",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                "Booking details not clear. Try brighter light & closer photo.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    .addOnFailureListener { err ->
                        isScanningSlip = false
                        Toast.makeText(
                            context,
                            "Scan failed: ${err.localizedMessage ?: "Unable to read text"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            } catch (e: Exception) {
                isScanningSlip = false
                Toast.makeText(context, "Camera scan error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openHandwrittenSlipCamera() {
        try {
            val file = File(context.cacheDir, "booking_slip_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            takeSlipPhotoLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open camera: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            openHandwrittenSlipCamera()
        } else {
            Toast.makeText(context, "Camera permission needed to scan handwritten booking", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (initialBooking == null) "New Booking" else "Edit Booking", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(
                            onClick = {
                                val camGranted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (camGranted) {
                                    openHandwrittenSlipCamera()
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = "Scan Handwritten Booking",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (initialBooking != null) {
                            val businessDetails by com.example.staydesk.data.BusinessDetailsRepository.details.collectAsState()
                            val activeHotelId by com.example.staydesk.data.HotelSession.hotelId.collectAsState()
                            val financeSettings = com.example.staydesk.screens.FinanceCalculations.rememberFinanceSettings(
                                currentBookingData.hotelId.ifBlank { activeHotelId.orEmpty() }
                            )
                            val roomType = effectiveRooms.find { it.roomNumber == currentBookingData.roomNumber }?.roomType ?: currentBookingData.roomType

                            IconButton(
                                onClick = {
                                    val pdfUri = com.example.staydesk.utils.ReceiptHelper.generateBookingPdfReceipt(
                                        context, currentBookingData, businessDetails, roomType, financeSettings
                                    )
                                    if (pdfUri != null) {
                                        com.example.staydesk.utils.ReceiptHelper.sharePdfReceipt(context, pdfUri)
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share Receipt", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = StayDeskGlass.TextPrimary)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = StayDeskGlass.BarColor)
                )
            },
            bottomBar = {
                val rawPhoneDigits = currentBookingData.guestPhone.filter { it.isDigit() }
                val isPhoneValid = when {
                    currentBookingData.guestPhone.isBlank() || rawPhoneDigits.isBlank() -> true
                    currentBookingData.guestPhone.contains(" ") -> {
                        val parts = currentBookingData.guestPhone.split(" ", limit = 2)
                        val digits = parts.getOrNull(1)?.filter { it.isDigit() } ?: ""
                        digits.isBlank() || digits.length == 10
                    }
                    rawPhoneDigits.length == 10 -> true
                    rawPhoneDigits.length >= 11 && rawPhoneDigits.takeLast(10).length == 10 -> true
                    else -> false
                }

                val isStayValid = currentBookingData.roomQuantity > 0 &&
                        currentBookingData.checkInDate > 0L &&
                        currentBookingData.checkOutDate > currentBookingData.checkInDate

                val isGuestValid = currentBookingData.guestName.trim().isNotBlank() && isPhoneValid
                val isPaymentValid = currentBookingData.roomRent > 0.0

                // Mandatory fields only: Stay Details, Guest Name, Room Rent.
                // Mobile Number (Optional), ID Proof and Special Requests are NOT mandatory.
                val isFormValid = isStayValid && isGuestValid && isPaymentValid

                val saveAction: () -> Unit = {
                    scope.launch {
                        isSaving = true
                        val bId = if (initialBooking == null || initialBooking.id.isBlank()) UUID.randomUUID().toString() else initialBooking.id
                        val bNum = if (initialBooking == null || initialBooking.bookingNumber.isBlank()) (1000000000L..9999999999L).random().toString() else initialBooking.bookingNumber
                        val activeHotelId = com.example.staydesk.data.HotelSession.hotelId.value ?: "Ganga_Homes_001"

                        val rawRoom = currentBookingData.roomNumber.trim()
                        val rNum = when {
                            rawRoom.isNotBlank() && !rawRoom.equals(currentBookingData.roomType, ignoreCase = true) -> rawRoom
                            else -> {
                                effectiveRooms.find { it.roomType.equals(currentBookingData.roomType, ignoreCase = true) }?.roomNumber?.ifBlank { "101" } ?: "101"
                            }
                        }

                        val finalBooking = currentBookingData.copy(
                            id = bId,
                            bookingNumber = bNum,
                            invoiceNumber = if (currentBookingData.invoiceNumber.isNotBlank()) currentBookingData.invoiceNumber else "INV-${bNum.takeLast(6)}",
                            hotelId = if (currentBookingData.hotelId.isNotBlank()) currentBookingData.hotelId else activeHotelId,
                            roomNumber = rNum
                        )
                        currentBookingData = finalBooking
                        onConfirm(finalBooking)
                        isSaving = false
                        Toast.makeText(context, "Booking BK#$bNum saved successfully", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }

                Column(
                    modifier = Modifier
                        .background(StayDeskGlass.BarColor)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .fillMaxWidth()
                ) {
                    if (initialBooking != null) {
                        val isAlreadyCancelled = initialBooking.status == BookingStatus.CANCELLED
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showCancelConfirmDialog = true },
                                enabled = !isSaving && !isAlreadyCancelled,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFDC2626),
                                    contentColor = Color.White,
                                    disabledContainerColor = Color(0xFFFEE2E2),
                                    disabledContentColor = Color(0xFF991B1B)
                                )
                            ) {
                                Text(
                                    text = if (isAlreadyCancelled) "Cancelled" else "Booking Cancelled",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }

                            Button(
                                onClick = saveAction,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF1976D2),
                                    contentColor = Color.White,
                                    disabledContainerColor = Color(0xFFE2E8F0),
                                    disabledContentColor = Color(0xFF94A3B8)
                                ),
                                elevation = if (isFormValid) ButtonDefaults.buttonElevation(defaultElevation = 4.dp) else ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                enabled = !isSaving && isFormValid
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(
                                        text = "Save Booking",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = saveAction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1976D2),
                                contentColor = Color.White,
                                disabledContainerColor = StayDeskGlass.PillSurfaceColor,
                                disabledContentColor = StayDeskGlass.TextMuted
                            ),
                            elevation = if (isFormValid) ButtonDefaults.buttonElevation(defaultElevation = 4.dp) else ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            enabled = !isSaving && isFormValid
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isFormValid) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = Color.White
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(
                                        text = if (isFormValid) "Save Booking" else "Save Booking (Fill Mandatory Details)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }

                    if (!isFormValid) {
                        val missingFields = mutableListOf<String>()
                        if (currentBookingData.guestName.trim().isBlank()) missingFields.add("Guest Name")
                        if (!isPhoneValid) missingFields.add("10-Digit Mobile")
                        if (!isPaymentValid) missingFields.add("Room Rent")
                        if (!isStayValid) missingFields.add("Stay Dates/Room")

                        Text(
                            text = "Mandatory: ${missingFields.joinToString(" • ")}",
                            fontSize = 11.sp,
                            color = StayDeskGlass.TextMuted,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        )
                    }
                }
            }
        ) { padding ->
            val formBgColor = if (com.example.staydesk.ui.theme.StayDeskThemeController.isDarkTheme) {
                Color(0xFF020617)
            } else {
                Color(0xFFE2ECF5)
            }
            Column(modifier = Modifier.padding(padding).fillMaxSize().background(formBgColor)) {
                if (isScanningSlip) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (scannedFieldsSummary.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, Color(0xFF6EE7B7))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Auto-filled: ${scannedFieldsSummary.joinToString(", ")}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF065F46)
                                )
                            }
                            IconButton(
                                onClick = { scannedFieldsSummary = emptyList() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color(0xFF065F46), modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                    item {
                        key(ocrRevisionKey) {
                            ReservationFormContent(
                                rooms = effectiveRooms,
                                allBookings = allBookings,
                                initialBooking = scannedSeedBooking ?: initialBooking,
                                initialCheckIn = if (scannedSeedBooking == null && initialBooking == null) initialCheckIn else null,
                                initialCheckOut = if (scannedSeedBooking == null && initialBooking == null) initialCheckOut else null,
                                initialRoomId = if (scannedSeedBooking == null && initialBooking == null) initialRoomId else null,
                                onDataChanged = { updatedData ->
                                    currentBookingData = updatedData
                                }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(40.dp)) }
                }
            }
        }

        if (showCancelConfirmDialog && initialBooking != null) {
            AlertDialog(
                onDismissRequest = { showCancelConfirmDialog = false },
                title = { Text("Cancel Booking?", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Are you sure you want to mark ${initialBooking.guestName.ifBlank { "this guest" }}'s booking (BK#${initialBooking.bookingNumber}) as Cancelled?"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showCancelConfirmDialog = false
                            if (onCancelBooking != null) {
                                onCancelBooking()
                            } else if (initialBooking.id.isNotBlank()) {
                                viewModel.updateBookingStatus(initialBooking.id, BookingStatus.CANCELLED)
                            }
                            Toast.makeText(
                                context,
                                "Booking BK#${initialBooking.bookingNumber} cancelled",
                                Toast.LENGTH_SHORT
                            ).show()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                    ) {
                        Text("Booking Cancelled", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCancelConfirmDialog = false }) {
                        Text("Keep Booking")
                    }
                }
            )
        }
    }
}

@Composable
fun BookingAccordionSection(title: String, icon: ImageVector, isExpanded: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = StayDeskGlass.cardColors(),
        elevation = StayDeskGlass.cardElevation(),
        border = StayDeskGlass.cardBorder(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth().clickable { onToggle() }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = if(isExpanded) Color(0xFF1976D2) else Color.Gray, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp)); Text(text = title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = if(isExpanded) Color(0xFF1976D2) else Color.Black)
                }
                Icon(if(isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = Color.Gray)
            }
            AnimatedVisibility(visible = isExpanded) { Column(modifier = Modifier.padding(top = 16.dp)) { content() } }
        }
    }
}

@Composable
fun SimpleCounter(value: Int, maxValue: Int = Int.MAX_VALUE, onValueChange: (Int) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().height(48.dp).background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp)), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { if(value > 0) onValueChange(value - 1) }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Remove, null) }
        Text(text = "$value", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
        IconButton(onClick = { if(value < maxValue) onValueChange(value + 1) }, modifier = Modifier.weight(1f), enabled = value < maxValue) { Icon(Icons.Default.Add, null) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleDropdown(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(value = selected, onValueChange = {}, readOnly = true, label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(8.dp))
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { options.forEach { opt -> DropdownMenuItem(text = { Text(opt) }, onClick = { onSelect(opt); expanded = false }) } }
    }
}
