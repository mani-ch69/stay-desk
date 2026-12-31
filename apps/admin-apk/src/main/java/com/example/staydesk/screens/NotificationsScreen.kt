package com.example.staydesk.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.example.staydesk.data.RestoreRequestRepository
import com.example.staydesk.data.model.Notification
import com.example.staydesk.data.model.NotificationType
import com.example.staydesk.data.model.RestoreRequest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notifications: List<Notification>,
    unreadCount: Int,
    onMarkAsRead: (String) -> Unit,
    onMarkAllAsRead: () -> Unit,
    showHeaderTitle: Boolean = true,
    isInboxMode: Boolean = false
) {
    val context = LocalContext.current
    val restoreRequests by RestoreRequestRepository.requests.collectAsState()
    val pendingRestoreCount = remember(restoreRequests) { restoreRequests.count { it.isPending } }
    var processingRequestId by remember { mutableStateOf<String?>(null) }
    val sdf = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    Scaffold(
        containerColor = Color.Transparent
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
        ) {
            // HEADER BAR (hide duplicate title when hosted inside AdminMenuScreen TopAppBar)
            if (showHeaderTitle || unreadCount > 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(com.example.staydesk.ui.theme.StayDeskGlass.HeaderColor)
                        .padding(horizontal = 16.dp, vertical = if (showHeaderTitle) 16.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (showHeaderTitle) 12.dp else 6.dp)
                ) {
                    if (showHeaderTitle) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Notifications,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                Column {
                                    Text(
                                        text = "Notifications",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Black,
                                        color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                                    )
                                    Text(
                                        text = "Realtime alerts for bookings, orders & calls",
                                        fontSize = 11.sp,
                                        color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted
                                    )
                                }
                            }

                            if (unreadCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color(0xFFFFEBEE),
                                    border = BorderStroke(1.dp, Color(0xFFFFCDD2))
                                ) {
                                    Text(
                                        text = "$unreadCount Unread",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD32F2F),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (unreadCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = onMarkAllAsRead) {
                                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark all as read", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color(0xFFFFEBEE),
                                border = BorderStroke(1.dp, Color(0xFFFFCDD2))
                            ) {
                                Text(
                                    text = "$unreadCount Unread",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFD32F2F),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            TextButton(onClick = onMarkAllAsRead) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mark all as read", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                HorizontalDivider(color = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor, thickness = 1.dp)
            }

            // NOTIFICATIONS & RESTORE REQUESTS LIST
            if (notifications.isEmpty() && restoreRequests.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (isInboxMode) Icons.Default.MailOutline else Icons.Default.NotificationsNone,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = Color.LightGray
                        )
                        Text(
                            text = if (isInboxMode) "No messages yet" else "No notifications yet",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary
                        )
                        Text(
                            text = if (isInboxMode) {
                                "Guest messages, restore requests, calls, food orders, and booking alerts will appear here."
                            } else {
                                "Realtime notifications for restore requests, guest calls, food orders, and reservations will appear here."
                            },
                            fontSize = 12.sp,
                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (restoreRequests.isNotEmpty()) {
                        item(key = "restore_requests_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Booking Restore Requests",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                                )
                                if (pendingRestoreCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFFFFBEB),
                                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                                    ) {
                                        Text(
                                            text = "$pendingRestoreCount Pending",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFB45309),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        items(restoreRequests, key = { "rr_${it.id}" }) { req ->
                            RestoreRequestCard(
                                request = req,
                                isProcessing = processingRequestId == req.id,
                                sdf = sdf,
                                dateFmt = dateFmt,
                                onApprove = {
                                    processingRequestId = req.id
                                    RestoreRequestRepository.approveRequest(req) { ok, err ->
                                        processingRequestId = null
                                        val msg = if (ok) {
                                            "Booking #${req.bookingNumber.ifBlank { req.bookingId }} restored!"
                                        } else {
                                            err ?: "Could not approve restore request"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onReject = {
                                    processingRequestId = req.id
                                    RestoreRequestRepository.rejectRequest(req) { ok, err ->
                                        processingRequestId = null
                                        val msg = if (ok) {
                                            "Restore request rejected."
                                        } else {
                                            err ?: "Could not reject restore request"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }

                        if (notifications.isNotEmpty()) {
                            item(key = "alerts_divider_header") {
                                Text(
                                    text = "Notifications",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }

                    items(notifications, key = { it.id }) { notif ->
                        val icon = when (notif.type) {
                            NotificationType.CALL_STAFF -> Icons.Default.CleaningServices
                            NotificationType.NEW_ORDER -> Icons.Default.RestaurantMenu
                            else -> Icons.Default.Notifications
                        }

                        val cardBg = if (notif.isRead) com.example.staydesk.ui.theme.StayDeskGlass.CardColor else Color(0xFFEFF6FF).copy(alpha = 0.78f)
                        val borderColor = if (notif.isRead) com.example.staydesk.ui.theme.StayDeskGlass.BorderColor else Color(0xFFBFDBFE)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (!notif.isRead) onMarkAsRead(notif.id) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = cardBg),
                            elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation(),
                            border = BorderStroke(1.dp, borderColor)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (notif.isRead) Color(0xFFF1F5F9) else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (notif.isRead) Color.Gray else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = notif.title.ifBlank { "Alert" },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                                        )
                                        Text(
                                            text = sdf.format(Date(notif.timestamp)),
                                            fontSize = 10.sp,
                                            color = Color.Gray
                                        )
                                    }

                                    if (notif.message.isNotBlank()) {
                                        Text(
                                            text = notif.message,
                                            fontSize = 12.sp,
                                            color = Color(0xFF475569),
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }

                                if (!notif.isRead) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(Color.Red, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
}

@Composable
private fun RestoreRequestCard(
    request: RestoreRequest,
    isProcessing: Boolean,
    sdf: SimpleDateFormat,
    dateFmt: SimpleDateFormat,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val badgeBg = when {
        request.isApproved -> Color(0xFFECFDF5)
        request.isRejected -> Color(0xFFFEF2F2)
        else -> Color(0xFFFFFBEB)
    }
    val badgeBorder = when {
        request.isApproved -> Color(0xFFA7F3D0)
        request.isRejected -> Color(0xFFFECACA)
        else -> Color(0xFFFDE68A)
    }
    val badgeTextColor = when {
        request.isApproved -> Color(0xFF047857)
        request.isRejected -> Color(0xFFB91C1C)
        else -> Color(0xFFB45309)
    }
    val badgeLabel = when {
        request.isApproved -> "Approved"
        request.isRejected -> "Rejected"
        else -> "Pending"
    }
    val cardBorder = if (request.isPending) Color(0xFFFCD34D) else com.example.staydesk.ui.theme.StayDeskGlass.BorderColor
    val cardBg = if (request.isPending) Color(0xFFFFFBEB).copy(alpha = 0.65f) else com.example.staydesk.ui.theme.StayDeskGlass.CardColor
    val dateRange = if (request.checkInDate > 0L && request.checkOutDate > 0L) {
        "${dateFmt.format(Date(request.checkInDate))} – ${dateFmt.format(Date(request.checkOutDate))}"
    } else ""

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        elevation = com.example.staydesk.ui.theme.StayDeskGlass.cardElevation(),
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = badgeBg,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Restore,
                                contentDescription = null,
                                tint = badgeTextColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = request.guestName.ifBlank { "Guest" },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                        )
                        Text(
                            text = "BK# ${request.bookingNumber.ifBlank { request.bookingId }}" +
                                (if (request.roomType.isNotBlank()) " · ${request.roomType}" else ""),
                            fontSize = 11.sp,
                            color = Color(0xFF475569)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeBg,
                    border = BorderStroke(1.dp, badgeBorder)
                ) {
                    Text(
                        text = badgeLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (dateRange.isNotBlank() || request.guestPhone.isNotBlank()) {
                val meta = listOfNotNull(
                    dateRange.takeIf { it.isNotBlank() },
                    request.guestPhone.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                Text(
                    text = meta,
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )
            }

            if (request.reason.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Reason",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF64748B)
                        )
                        Text(
                            text = request.reason,
                            fontSize = 12.sp,
                            color = Color(0xFF1E293B),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            val footerMeta = buildString {
                if (request.requestedBy.isNotBlank()) append("By ${request.requestedBy}")
                if (request.requestedAt > 0L) {
                    if (isNotEmpty()) append(" · ")
                    append(sdf.format(Date(request.requestedAt)))
                }
            }
            if (footerMeta.isNotBlank()) {
                Text(
                    text = footerMeta,
                    fontSize = 10.sp,
                    color = Color.Gray
                )
            }

            if (request.isPending) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        enabled = !isProcessing,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFEF4444)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                    ) {
                        Text("Reject", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onApprove,
                        enabled = !isProcessing,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D))
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Text("Approve & Restore", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (request.resolvedBy.isNotBlank() || request.resolvedAt > 0L) {
                val resolvedText = buildString {
                    append(if (request.isApproved) "Restored" else "Rejected")
                    if (request.resolvedBy.isNotBlank()) append(" by ${request.resolvedBy}")
                    if (request.resolvedAt > 0L) append(" · ${sdf.format(Date(request.resolvedAt))}")
                }
                Text(
                    text = resolvedText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeTextColor
                )
            }
        }
    }
}
