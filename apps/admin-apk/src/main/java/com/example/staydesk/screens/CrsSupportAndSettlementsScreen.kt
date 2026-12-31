package com.example.staydesk.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.staydesk.data.CrsConfigRepository
import com.example.staydesk.data.HotelSession
import com.example.staydesk.ui.theme.PrimaryBlue
import com.example.staydesk.ui.theme.StayDeskGlass
import java.text.NumberFormat
import java.util.Locale

private fun formatInr(amount: Double): String {
    val nf = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    nf.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
    return nf.format(amount)
}

@Composable
fun CrsSettlementsScreen() {
    val control by CrsConfigRepository.hotelControl.collectAsState()
    val settlements by CrsConfigRepository.settlements.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = StayDeskGlass.cardColors(),
                border = StayDeskGlass.cardBorder()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = PrimaryBlue)
                        Text("StayDesk CRS Settlement Summary", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = StayDeskGlass.TextPrimary)
                    }
                    Text(
                        "Billing: ${control.billingModel} • Commission: ${control.commissionPercent}% • Sub: ${formatInr(control.monthlySubscriptionInr)}/mo",
                        fontSize = 12.5.sp,
                        color = StayDeskGlass.TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusChip(
                            label = if (control.bankVerified) "Bank Verified" else "Bank KYC Pending",
                            bg = if (control.bankVerified) Color(0xFFF0FDF4) else Color(0xFFFFFBEB),
                            fg = if (control.bankVerified) Color(0xFF16A34A) else Color(0xFFD97706)
                        )
                        StatusChip(
                            label = "Hotel: ${control.approvalStatus}",
                            bg = if (control.approvalStatus == "LIVE") Color(0xFFEFF6FF) else Color(0xFFFEF2F2),
                            fg = if (control.approvalStatus == "LIVE") PrimaryBlue else Color(0xFFDC2626)
                        )
                    }
                    if (control.payoutHold) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFFEF2F2), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                "Payout Hold Active: ${control.payoutHoldReason.ifBlank { "Please contact StayDesk HQ Finance." }}",
                                color = Color(0xFFB91C1C),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        if (settlements.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = StayDeskGlass.cardColors(),
                    border = StayDeskGlass.cardBorder()
                ) {
                    Text(
                        "No CRS settlement statements yet. Online guest bookings collected by StayDesk CRS will appear here after payout generation.",
                        modifier = Modifier.padding(18.dp),
                        fontSize = 13.sp,
                        color = StayDeskGlass.TextSecondary
                    )
                }
            }
        } else {
            items(settlements, key = { it.id }) { s ->
                val isPaid = s.status == "PAID"
                val isHold = s.status == "ON_HOLD"
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = StayDeskGlass.cardColors(),
                    border = StayDeskGlass.cardBorder()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Period: ${s.period}", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = StayDeskGlass.TextPrimary)
                            StatusChip(
                                label = s.status,
                                bg = when {
                                    isPaid -> Color(0xFFF0FDF4)
                                    isHold -> Color(0xFFFEF2F2)
                                    else -> Color(0xFFFFFBEB)
                                },
                                fg = when {
                                    isPaid -> Color(0xFF16A34A)
                                    isHold -> Color(0xFFDC2626)
                                    else -> Color(0xFFD97706)
                                }
                            )
                        }
                        Text("Online Gross: ${formatInr(s.onlineGross)} • Comm + Tax: -${formatInr(s.commissionDeducted + s.taxDeducted)}", fontSize = 12.sp, color = StayDeskGlass.TextSecondary)
                        Text("Sub / PAH Offset: -${formatInr(s.subscriptionAdjusted + s.payAtHotelCommissionDue)}", fontSize = 12.sp, color = StayDeskGlass.TextSecondary)
                        Text("Net Payout: ${formatInr(s.netPayoutAmount)}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = PrimaryBlue)
                        if (s.utrReference.isNotBlank()) {
                            Text("UTR: ${s.utrReference}", fontSize = 12.sp, color = Color(0xFF166534), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CrsSupportTicketScreen() {
    val context = LocalContext.current
    val hotelId by HotelSession.hotelId.collectAsState()
    val tickets by CrsConfigRepository.tickets.collectAsState()

    val departments = listOf(
        "CALL_CENTER" to "Call Center / Bookings",
        "FINANCE" to "Finance / Payouts",
        "IT_TECH" to "IT / Technical Bug",
        "PROJECT" to "Project / Onboarding",
        "MARKETING" to "Marketing / Coupons",
        "SECURITY" to "Security / Bank KYC"
    )
    var selectedDept by remember { mutableStateOf("CALL_CENTER") }
    var selectedPriority by remember { mutableStateOf("MEDIUM") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = StayDeskGlass.cardColors(),
                border = StayDeskGlass.cardBorder()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.SupportAgent, contentDescription = null, tint = PrimaryBlue)
                        Text("Raise Ticket to StayDesk CRS HQ", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = StayDeskGlass.TextPrimary)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        departments.take(3).forEach { (id, label) ->
                            FilterChip(
                                selected = selectedDept == id,
                                onClick = { selectedDept = id },
                                label = { Text(label.substringBefore(" /"), fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        departments.drop(3).forEach { (id, label) ->
                            FilterChip(
                                selected = selectedDept == id,
                                onClick = { selectedDept = id },
                                label = { Text(label.substringBefore(" /"), fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("MEDIUM", "HIGH", "URGENT").forEach { prio ->
                            FilterChip(
                                selected = selectedPriority == prio,
                                onClick = { selectedPriority = prio },
                                label = { Text(prio, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Details / Booking #") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            submitting = true
                            CrsConfigRepository.submitSupportTicket(
                                hotelId = hotelId.orEmpty().ifBlank { "unknown_hotel" },
                                department = selectedDept,
                                priority = selectedPriority,
                                title = title,
                                description = description
                            ) { ok, msg ->
                                submitting = false
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                if (ok) {
                                    title = ""
                                    description = ""
                                }
                            }
                        },
                        enabled = !submitting && title.isNotBlank() && description.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (submitting) "Sending..." else "Submit Ticket to CRS HQ")
                    }
                }
            }
        }

        item {
            Text("Recent Tickets (${tickets.size})", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = StayDeskGlass.TextPrimary, modifier = Modifier.padding(start = 4.dp))
        }

        items(tickets, key = { it.id }) { t ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = StayDeskGlass.cardColors(),
                border = StayDeskGlass.cardBorder()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(t.title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = StayDeskGlass.TextPrimary)
                        Text("${t.department} • ${t.priority}", fontSize = 11.5.sp, color = StayDeskGlass.TextSecondary)
                    }
                    StatusChip(
                        label = t.status,
                        bg = if (t.status == "DONE") Color(0xFFF0FDF4) else Color(0xFFFFFBEB),
                        fg = if (t.status == "DONE") Color(0xFF16A34A) else Color(0xFFD97706)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = fg)
    }
}
