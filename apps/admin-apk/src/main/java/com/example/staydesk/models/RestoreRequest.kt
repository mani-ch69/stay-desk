package com.example.staydesk.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class RestoreRequest(
    val id: String = "",
    val hotelId: String = "",
    val bookingId: String = "",
    val bookingNumber: String = "",
    val guestName: String = "",
    val guestPhone: String = "",
    val roomType: String = "",
    val checkInDate: Long = 0L,
    val checkOutDate: Long = 0L,
    val reason: String = "",
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val requestedBy: String = "",
    val requestedByUid: String = "",
    val requestedAt: Long = 0L,
    val resolvedBy: String = "",
    val resolvedAt: Long = 0L
) {
    val isPending: Boolean
        get() = status.equals("PENDING", ignoreCase = true)

    val isApproved: Boolean
        get() = status.equals("APPROVED", ignoreCase = true)

    val isRejected: Boolean
        get() = status.equals("REJECTED", ignoreCase = true)
}
