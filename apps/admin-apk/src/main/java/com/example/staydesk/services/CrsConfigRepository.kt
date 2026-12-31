package com.example.staydesk.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class CrsPlatformConfig(
    val maintenanceMode: Boolean = false,
    val bannerText: String = "",
    val minVersionCode: Int = 1,
    val latestVersionCode: Int = 1,
    val forceUpdate: Boolean = false,
    val featureFlags: Map<String, Boolean> = emptyMap()
)

data class CrsHotelControl(
    val approvalStatus: String = "LIVE",
    val billingModel: String = "BOTH",
    val commissionPercent: Double = 15.0,
    val monthlySubscriptionInr: Double = 0.0,
    val bankVerified: Boolean = false,
    val payoutHold: Boolean = false,
    val payoutHoldReason: String = "",
    val featured: Boolean = false,
    val featureFlags: Map<String, Boolean> = emptyMap()
)

data class CrsSettlementSummary(
    val id: String = "",
    val hotelId: String = "",
    val period: String = "",
    val onlineGross: Double = 0.0,
    val commissionDeducted: Double = 0.0,
    val taxDeducted: Double = 0.0,
    val subscriptionAdjusted: Double = 0.0,
    val payAtHotelCommissionDue: Double = 0.0,
    val netPayoutAmount: Double = 0.0,
    val utrReference: String = "",
    val status: String = "PENDING_APPROVAL",
    val statusReason: String = "",
    val createdAt: Long = 0L
)

data class CrsSupportTicket(
    val id: String = "",
    val hotelId: String = "",
    val department: String = "CALL_CENTER",
    val priority: String = "MEDIUM",
    val title: String = "",
    val description: String = "",
    val status: String = "OPEN",
    val source: String = "ADMIN_APK",
    val createdAt: Long = 0L
)

/**
 * Connects StayDesk Admin APK (:admin_app) to the central CRS Control Plane (/crs/...).
 * Controls remote maintenance mode, force update prompts, announcement banners,
 * per-hotel approval/billing/payout-hold status, settlement statements, and HQ support tickets.
 */
object CrsConfigRepository {
    private const val DB_URL = "https://stay-desk-pms-app-default-rtdb.asia-southeast1.firebasedatabase.app"
    private val db by lazy { FirebaseDatabase.getInstance(DB_URL) }

    private val _platformConfig = MutableStateFlow(CrsPlatformConfig())
    val platformConfig: StateFlow<CrsPlatformConfig> = _platformConfig

    private val _hotelControl = MutableStateFlow(CrsHotelControl())
    val hotelControl: StateFlow<CrsHotelControl> = _hotelControl

    private val _settlements = MutableStateFlow<List<CrsSettlementSummary>>(emptyList())
    val settlements: StateFlow<List<CrsSettlementSummary>> = _settlements

    private val _tickets = MutableStateFlow<List<CrsSupportTicket>>(emptyList())
    val tickets: StateFlow<List<CrsSupportTicket>> = _tickets

    private var platformRef: DatabaseReference? = null
    private var platformListener: ValueEventListener? = null
    private var hotelCtrlRef: DatabaseReference? = null
    private var hotelCtrlListener: ValueEventListener? = null
    private var settlementsQuery: Query? = null
    private var settlementsListener: ValueEventListener? = null
    private var ticketsQuery: Query? = null
    private var ticketsListener: ValueEventListener? = null
    private var currentHotelId: String? = null

    fun startPlatformListener() {
        if (platformListener != null) return
        val ref = db.getReference("crs/platform_config/admin_apk")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val flags = mutableMapOf<String, Boolean>()
                snapshot.child("featureFlags").children.forEach { child ->
                    val k = child.key ?: return@forEach
                    flags[k] = child.getValue(Boolean::class.java) ?: false
                }
                _platformConfig.value = CrsPlatformConfig(
                    maintenanceMode = snapshot.child("maintenanceMode").getValue(Boolean::class.java) ?: false,
                    bannerText = snapshot.child("bannerText").getValue(String::class.java).orEmpty(),
                    minVersionCode = snapshot.child("minVersionCode").getValue(Long::class.java)?.toInt() ?: 1,
                    latestVersionCode = snapshot.child("latestVersionCode").getValue(Long::class.java)?.toInt() ?: 1,
                    forceUpdate = snapshot.child("forceUpdate").getValue(Boolean::class.java) ?: false,
                    featureFlags = flags
                )
            }

            override fun onCancelled(error: DatabaseError) {
                // Keep safe defaults if rules deny read before auth
            }
        }
        platformRef = ref
        platformListener = listener
        ref.addValueEventListener(listener)
    }

    fun startListening(hotelId: String) {
        startPlatformListener()
        if (currentHotelId == hotelId && hotelCtrlListener != null) return
        detachHotelListeners()
        currentHotelId = hotelId

        val ctrlRef = db.getReference("crs/properties/$hotelId")
        val ctrlListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    _hotelControl.value = CrsHotelControl()
                    return
                }
                val flags = mutableMapOf<String, Boolean>()
                snapshot.child("featureFlags").children.forEach { child ->
                    val k = child.key ?: return@forEach
                    flags[k] = child.getValue(Boolean::class.java) ?: false
                }
                _hotelControl.value = CrsHotelControl(
                    approvalStatus = snapshot.child("approvalStatus").getValue(String::class.java) ?: "LIVE",
                    billingModel = snapshot.child("billingModel").getValue(String::class.java) ?: "BOTH",
                    commissionPercent = snapshot.child("commissionPercent").getValue(Double::class.java)
                        ?: snapshot.child("commissionPercent").getValue(Long::class.java)?.toDouble() ?: 15.0,
                    monthlySubscriptionInr = snapshot.child("monthlySubscriptionInr").getValue(Double::class.java)
                        ?: snapshot.child("monthlySubscriptionInr").getValue(Long::class.java)?.toDouble() ?: 0.0,
                    bankVerified = snapshot.child("bankVerified").getValue(Boolean::class.java) ?: false,
                    payoutHold = snapshot.child("payoutHold").getValue(Boolean::class.java) ?: false,
                    payoutHoldReason = snapshot.child("payoutHoldReason").getValue(String::class.java).orEmpty(),
                    featured = snapshot.child("featured").getValue(Boolean::class.java) ?: false,
                    featureFlags = flags
                )
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        hotelCtrlRef = ctrlRef
        hotelCtrlListener = ctrlListener
        ctrlRef.addValueEventListener(ctrlListener)

        val stlQuery = db.getReference("crs/settlements").orderByChild("hotelId").equalTo(hotelId)
        val stlListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val items = snapshot.children.mapNotNull { c ->
                    val id = c.key ?: return@mapNotNull null
                    CrsSettlementSummary(
                        id = id,
                        hotelId = c.child("hotelId").getValue(String::class.java).orEmpty(),
                        period = c.child("period").getValue(String::class.java).orEmpty(),
                        onlineGross = readDouble(c, "onlineGross"),
                        commissionDeducted = readDouble(c, "commissionDeducted"),
                        taxDeducted = readDouble(c, "taxDeducted"),
                        subscriptionAdjusted = readDouble(c, "subscriptionAdjusted"),
                        payAtHotelCommissionDue = readDouble(c, "payAtHotelCommissionDue"),
                        netPayoutAmount = readDouble(c, "netPayoutAmount"),
                        utrReference = c.child("utrReference").getValue(String::class.java).orEmpty(),
                        status = c.child("status").getValue(String::class.java) ?: "PENDING_APPROVAL",
                        statusReason = c.child("statusReason").getValue(String::class.java).orEmpty(),
                        createdAt = c.child("createdAt").getValue(Long::class.java) ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
                _settlements.value = items
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        settlementsQuery = stlQuery
        settlementsListener = stlListener
        stlQuery.addValueEventListener(stlListener)

        val tkQuery = db.getReference("crs/tickets").orderByChild("hotelId").equalTo(hotelId)
        val tkListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val items = snapshot.children.mapNotNull { c ->
                    val id = c.key ?: return@mapNotNull null
                    CrsSupportTicket(
                        id = id,
                        hotelId = c.child("hotelId").getValue(String::class.java).orEmpty(),
                        department = c.child("department").getValue(String::class.java) ?: "CALL_CENTER",
                        priority = c.child("priority").getValue(String::class.java) ?: "MEDIUM",
                        title = c.child("title").getValue(String::class.java).orEmpty(),
                        description = c.child("description").getValue(String::class.java).orEmpty(),
                        status = c.child("status").getValue(String::class.java) ?: "OPEN",
                        source = c.child("source").getValue(String::class.java) ?: "ADMIN_APK",
                        createdAt = c.child("createdAt").getValue(Long::class.java) ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
                _tickets.value = items
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ticketsQuery = tkQuery
        ticketsListener = tkListener
        tkQuery.addValueEventListener(tkListener)
    }

    fun submitSupportTicket(
        hotelId: String,
        department: String,
        priority: String,
        title: String,
        description: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val cleanTitle = title.trim().take(160)
        val cleanDesc = description.trim().take(2000)
        if (cleanTitle.isEmpty() || cleanDesc.isEmpty()) {
            onResult(false, "Subject and description are required.")
            return
        }
        val ref = db.getReference("crs/tickets").push()
        val now = System.currentTimeMillis()
        val payload = mapOf(
            "id" to (ref.key ?: ""),
            "hotelId" to hotelId,
            "source" to "ADMIN_APK",
            "department" to department,
            "priority" to priority,
            "title" to cleanTitle,
            "description" to cleanDesc,
            "status" to "OPEN",
            "createdByUid" to (FirebaseAuth.getInstance().currentUser?.uid ?: ""),
            "createdAt" to now,
            "updatedAt" to now
        )
        ref.setValue(payload)
            .addOnSuccessListener { onResult(true, "Ticket sent to StayDesk CRS HQ!") }
            .addOnFailureListener { e -> onResult(false, e.message ?: "Failed to submit ticket.") }
    }

    private fun readDouble(snap: DataSnapshot, key: String): Double {
        return snap.child(key).getValue(Double::class.java)
            ?: snap.child(key).getValue(Long::class.java)?.toDouble()
            ?: 0.0
    }

    private fun detachHotelListeners() {
        hotelCtrlListener?.let { hotelCtrlRef?.removeEventListener(it) }
        settlementsListener?.let { settlementsQuery?.removeEventListener(it) }
        ticketsListener?.let { ticketsQuery?.removeEventListener(it) }
        hotelCtrlRef = null
        hotelCtrlListener = null
        settlementsQuery = null
        settlementsListener = null
        ticketsQuery = null
        ticketsListener = null
        currentHotelId = null
    }

    fun clearData() {
        detachHotelListeners()
        _hotelControl.value = CrsHotelControl()
        _settlements.value = emptyList()
        _tickets.value = emptyList()
    }
}
