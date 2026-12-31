package com.example.staydesk.data

import com.example.staydesk.data.model.BookingStatus
import com.example.staydesk.data.model.RestoreRequest
import com.example.staydesk.utils.NotificationHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

object RestoreRequestRepository {
    private const val DB_URL = "https://stay-desk-pms-app-default-rtdb.asia-southeast1.firebasedatabase.app"
    private var dbRef: DatabaseReference? = null
    private var listener: ValueEventListener? = null
    private var activeHotelId: String? = null
    private val seenRequestIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var hasLoadedInitialSnapshot = false

    private val _requests = MutableStateFlow<List<RestoreRequest>>(emptyList())
    val requests: StateFlow<List<RestoreRequest>> = _requests.asStateFlow()

    fun startListening(hotelId: String) {
        val uid = hotelId.ifBlank { HotelSession.hotelId.value ?: "Ganga_Homes_001" }
        if (activeHotelId == uid && listener != null) return

        stopListening()
        activeHotelId = uid
        val ref = FirebaseDatabase.getInstance(DB_URL)
            .getReference("hotels")
            .child(uid)
            .child("restore_requests")
        dbRef = ref

        listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<RestoreRequest>()
                for (child in snapshot.children) {
                    val item = parseSafely(child, uid)
                    if (item != null) list.add(item)
                }

                // Pending requests first (newest on top), then resolved (newest on top)
                val sorted = list.sortedWith(
                    compareByDescending<RestoreRequest> { it.isPending }
                        .thenByDescending { if (it.isPending) it.requestedAt else maxOf(it.resolvedAt, it.requestedAt) }
                )

                if (!hasLoadedInitialSnapshot) {
                    seenRequestIds.clear()
                    sorted.forEach { seenRequestIds.add(it.id) }
                    hasLoadedInitialSnapshot = true
                } else {
                    sorted.forEach { req ->
                        if (seenRequestIds.add(req.id) && req.isPending) {
                            val bkLabel = req.bookingNumber.ifBlank { req.bookingId }
                            val guest = req.guestName.ifBlank { "Guest" }
                            val reasonPreview = req.reason.ifBlank { "No reason provided" }
                            NotificationHelper.showSystemNotification(
                                title = "Restore Request • $guest",
                                message = "BK# $bkLabel — $reasonPreview",
                                notificationKey = req.id
                            )
                        }
                    }
                }

                _requests.value = sorted
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener!!)
    }

    private fun readLongFlexible(snap: DataSnapshot): Long {
        val raw = snap.value ?: return 0L
        return when (raw) {
            is Number -> raw.toLong()
            is String -> raw.trim().toLongOrNull() ?: raw.trim().toDoubleOrNull()?.toLong() ?: 0L
            else -> 0L
        }
    }

    private fun parseSafely(child: DataSnapshot, hotelId: String): RestoreRequest? {
        return try {
            val id = child.child("id").getValue(String::class.java)?.ifBlank { child.key ?: "" } ?: (child.key ?: "")
            if (id.isBlank()) return null
            RestoreRequest(
                id = id,
                hotelId = child.child("hotelId").getValue(String::class.java)?.ifBlank { hotelId } ?: hotelId,
                bookingId = child.child("bookingId").getValue(String::class.java) ?: "",
                bookingNumber = child.child("bookingNumber").getValue(String::class.java) ?: "",
                guestName = child.child("guestName").getValue(String::class.java) ?: "Guest",
                guestPhone = child.child("guestPhone").getValue(String::class.java) ?: "",
                roomType = child.child("roomType").getValue(String::class.java) ?: "",
                checkInDate = readLongFlexible(child.child("checkInDate")),
                checkOutDate = readLongFlexible(child.child("checkOutDate")),
                reason = child.child("reason").getValue(String::class.java) ?: "",
                status = (child.child("status").getValue(String::class.java) ?: "PENDING").uppercase(),
                requestedBy = child.child("requestedBy").getValue(String::class.java) ?: "",
                requestedByUid = child.child("requestedByUid").getValue(String::class.java) ?: "",
                requestedAt = readLongFlexible(child.child("requestedAt")),
                resolvedBy = child.child("resolvedBy").getValue(String::class.java) ?: "",
                resolvedAt = readLongFlexible(child.child("resolvedAt"))
            )
        } catch (e: Exception) {
            android.util.Log.e("RestoreReqRepo", "Failed to parse restore request ${child.key}", e)
            null
        }
    }

    private fun currentResolverLabel(): String {
        val user = FirebaseAuth.getInstance().currentUser
        return user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.takeIf { it.isNotBlank() }
            ?: "Admin"
    }

    fun approveRequest(request: RestoreRequest, onResult: (Boolean, String?) -> Unit) {
        val hId = request.hotelId.ifBlank { activeHotelId ?: HotelSession.hotelId.value.orEmpty() }
        if (hId.isBlank() || request.id.isBlank() || request.bookingId.isBlank()) {
            onResult(false, "Invalid restore request data.")
            return
        }
        val now = System.currentTimeMillis()
        val resolvedBy = currentResolverLabel()
        val updates = hashMapOf<String, Any?>(
            "restore_requests/${request.id}/status" to "APPROVED",
            "restore_requests/${request.id}/resolvedAt" to now,
            "restore_requests/${request.id}/resolvedBy" to resolvedBy,
            "bookings/${request.bookingId}/status" to BookingStatus.BOOKED.name,
            "bookings/${request.bookingId}/cancelledAt" to null,
            "bookings/${request.bookingId}/canceledAt" to null,
            "bookings/${request.bookingId}/cancellationReason" to null,
            "bookings/${request.bookingId}/isCancelled" to false,
            "bookings/${request.bookingId}/isCanceled" to false,
            "bookings/${request.bookingId}/restoredAt" to now,
            "bookings/${request.bookingId}/restoreRequest/status" to "APPROVED",
            "bookings/${request.bookingId}/restoreRequest/resolvedAt" to now,
            "bookings/${request.bookingId}/restoreRequest/resolvedBy" to resolvedBy
        )
        FirebaseDatabase.getInstance(DB_URL)
            .getReference("hotels")
            .child(hId)
            .updateChildren(updates)
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message ?: "Failed to approve request") }
    }

    fun rejectRequest(request: RestoreRequest, onResult: (Boolean, String?) -> Unit) {
        val hId = request.hotelId.ifBlank { activeHotelId ?: HotelSession.hotelId.value.orEmpty() }
        if (hId.isBlank() || request.id.isBlank() || request.bookingId.isBlank()) {
            onResult(false, "Invalid restore request data.")
            return
        }
        val now = System.currentTimeMillis()
        val resolvedBy = currentResolverLabel()
        val updates = hashMapOf<String, Any?>(
            "restore_requests/${request.id}/status" to "REJECTED",
            "restore_requests/${request.id}/resolvedAt" to now,
            "restore_requests/${request.id}/resolvedBy" to resolvedBy,
            "bookings/${request.bookingId}/restoreRequest/status" to "REJECTED",
            "bookings/${request.bookingId}/restoreRequest/resolvedAt" to now,
            "bookings/${request.bookingId}/restoreRequest/resolvedBy" to resolvedBy
        )
        FirebaseDatabase.getInstance(DB_URL)
            .getReference("hotels")
            .child(hId)
            .updateChildren(updates)
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { e -> onResult(false, e.message ?: "Failed to reject request") }
    }

    private fun stopListening() {
        listener?.let { dbRef?.removeEventListener(it) }
        listener = null
        dbRef = null
        activeHotelId = null
        seenRequestIds.clear()
        hasLoadedInitialSnapshot = false
    }

    fun clearData() {
        stopListening()
        _requests.value = emptyList()
    }
}
