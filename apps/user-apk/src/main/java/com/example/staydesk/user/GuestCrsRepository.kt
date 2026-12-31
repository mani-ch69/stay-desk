package com.example.staydesk.user

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GuestPlatformConfig(
    val maintenanceMode: Boolean = false,
    val marketplaceEnabled: Boolean = true,
    val bannerText: String = "",
    val minVersionCode: Int = 1,
    val forceUpdate: Boolean = false,
    val onlineRazorpayEnabled: Boolean = true,
    val payAtHotelEnabled: Boolean = true
)

data class GuestRoom(
    val hotelId: String,
    val roomCategoryId: String,
    val roomType: String,
    val basePrice: Double,
    val capacity: Int
)

data class GuestHotel(
    val hotelId: String,
    val hotelName: String,
    val city: String,
    val address: String,
    val photoUrl: String = "",
    val rooms: List<GuestRoom> = emptyList()
)

data class GuestCoupon(
    val code: String,
    val title: String,
    val discountPercent: Double
)

object GuestCrsRepository {
    private const val DB_URL = "https://stay-desk-pms-app-default-rtdb.asia-southeast1.firebasedatabase.app"
    private const val REGION = "asia-southeast1"

    private val db by lazy { FirebaseDatabase.getInstance(DB_URL) }
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val functions by lazy { FirebaseFunctions.getInstance(REGION) }

    private val _platformConfig = MutableStateFlow(GuestPlatformConfig())
    val platformConfig: StateFlow<GuestPlatformConfig> = _platformConfig

    private val _hotels = MutableStateFlow<List<GuestHotel>>(emptyList())
    val hotels: StateFlow<List<GuestHotel>> = _hotels

    private val _coupons = MutableStateFlow<List<GuestCoupon>>(emptyList())
    val coupons: StateFlow<List<GuestCoupon>> = _coupons

    private val _statusNote = MutableStateFlow("Connecting to StayDesk CRS...")
    val statusNote: StateFlow<String> = _statusNote

    private var started = false

    fun start() {
        if (started) return
        started = true
        ensureAnonymousAuth {
            listenPlatformConfig()
            listenCampaigns()
            loadMarketplace()
        }
    }

    private fun ensureAnonymousAuth(onReady: () -> Unit) {
        if (auth.currentUser != null) {
            onReady()
            return
        }
        auth.signInAnonymously()
            .addOnSuccessListener { onReady() }
            .addOnFailureListener {
                loadPreviewFallback()
            }
    }

    private fun listenPlatformConfig() {
        db.getReference("crs/platform_config/user_apk").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val pm = snapshot.child("paymentModes")
                _platformConfig.value = GuestPlatformConfig(
                    maintenanceMode = snapshot.child("maintenanceMode").getValue(Boolean::class.java) ?: false,
                    marketplaceEnabled = snapshot.child("marketplaceEnabled").getValue(Boolean::class.java) ?: true,
                    bannerText = snapshot.child("bannerText").getValue(String::class.java).orEmpty(),
                    minVersionCode = snapshot.child("minVersionCode").getValue(Long::class.java)?.toInt() ?: 1,
                    forceUpdate = snapshot.child("forceUpdate").getValue(Boolean::class.java) ?: false,
                    onlineRazorpayEnabled = pm.child("onlineRazorpay").getValue(Boolean::class.java) ?: true,
                    payAtHotelEnabled = pm.child("payAtHotel").getValue(Boolean::class.java) ?: true
                )
            }

            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun listenCampaigns() {
        db.getReference("crs/campaigns").orderByChild("active").equalTo(true)
            .addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    _coupons.value = snapshot.children.mapNotNull { c ->
                        val code = c.child("code").getValue(String::class.java) ?: return@mapNotNull null
                        val type = c.child("type").getValue(String::class.java) ?: "COUPON"
                        if (type != "COUPON") return@mapNotNull null
                        GuestCoupon(
                            code = code,
                            title = c.child("title").getValue(String::class.java).orEmpty().ifBlank { code },
                            discountPercent = c.child("discountPercent").getValue(Double::class.java)
                                ?: c.child("discountPercent").getValue(Long::class.java)?.toDouble() ?: 0.0
                        )
                    }
                }

                override fun onCancelled(error: DatabaseError) {}
            })
    }

    @Suppress("UNCHECKED_CAST")
    fun loadMarketplace() {
        functions.getHttpsCallable("getGuestSiteData")
            .call(mapOf("hotelId" to "ALL"))
            .addOnSuccessListener { result ->
                val data = result.data as? Map<String, Any?> ?: emptyMap()
                val rawHotels = data["hotels"] as? List<Map<String, Any?>> ?: emptyList()
                val rawRooms = data["rooms"] as? List<Map<String, Any?>> ?: emptyList()

                val roomsByHotel = rawRooms.mapNotNull { r ->
                    val hId = r["hotelId"]?.toString().orEmpty()
                    if (hId.isEmpty()) return@mapNotNull null
                    GuestRoom(
                        hotelId = hId,
                        roomCategoryId = r["roomCategoryId"]?.toString().orEmpty(),
                        roomType = r["roomType"]?.toString().orEmpty().ifBlank { "Standard Room" },
                        basePrice = (r["basePrice"] as? Number)?.toDouble()
                            ?: (r["price"] as? Number)?.toDouble() ?: 0.0,
                        capacity = (r["capacity"] as? Number)?.toInt() ?: 2
                    )
                }.groupBy { it.hotelId }

                val list = rawHotels.mapNotNull { h ->
                    val hId = h["hotelId"]?.toString().orEmpty()
                    if (hId.isEmpty()) return@mapNotNull null
                    val photos = h["propertyPhotos"] as? List<Map<String, Any?>>
                    GuestHotel(
                        hotelId = hId,
                        hotelName = h["hotelName"]?.toString().orEmpty().ifBlank { hId },
                        city = h["hotelCity"]?.toString().orEmpty().ifBlank { "Verified Stay" },
                        address = h["hotelAddress"]?.toString().orEmpty(),
                        photoUrl = photos?.firstOrNull()?.get("url")?.toString().orEmpty(),
                        rooms = roomsByHotel[hId].orEmpty()
                    )
                }

                if (list.isNotEmpty()) {
                    _hotels.value = list
                    _statusNote.value = "Live stays synced from StayDesk CRS"
                } else {
                    loadPreviewFallback()
                }
            }
            .addOnFailureListener {
                loadPreviewFallback()
            }
    }

    private fun loadPreviewFallback() {
        _hotels.value = listOf(
            GuestHotel(
                hotelId = "gh_69587157",
                hotelName = "Ganga Homes Heritage",
                city = "Varanasi",
                address = "Dashashwamedh Ghat Road, Varanasi",
                rooms = listOf(
                    GuestRoom("gh_69587157", "deluxe", "Deluxe AC Room", 2800.0, 2),
                    GuestRoom("gh_69587157", "family", "Family Suite", 4500.0, 4)
                )
            ),
            GuestHotel(
                hotelId = "kashi_river_view",
                hotelName = "Kashi River View Inn",
                city = "Varanasi",
                address = "Assi Ghat Lane, Varanasi",
                rooms = listOf(
                    GuestRoom("kashi_river_view", "river_std", "River Facing Standard", 2400.0, 2)
                )
            )
        )
        _statusNote.value = "Preview catalogue shown (deploy Cloud Functions for live inventory)"
    }

    fun submitBooking(
        hotel: GuestHotel,
        room: GuestRoom,
        guestName: String,
        guestPhone: String,
        paymentMode: String,
        onDone: (Boolean, String) -> Unit
    ) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = Date()
        val tomorrow = Date(today.time + 86_400_000L)
        val payload = mapOf(
            "hotelId" to hotel.hotelId,
            "roomCategoryId" to room.roomCategoryId,
            "checkIn" to fmt.format(today),
            "checkOut" to fmt.format(tomorrow),
            "adults" to 2,
            "children" to 0,
            "roomQuantity" to 1,
            "guestName" to guestName.trim(),
            "guestPhone" to guestPhone.trim(),
            "expectedPrice" to room.basePrice,
            "paymentMode" to paymentMode,
            "advancePaid" to 0
        )
        functions.getHttpsCallable("createGuestBooking")
            .call(payload)
            .addOnSuccessListener { res ->
                @Suppress("UNCHECKED_CAST")
                val map = res.data as? Map<String, Any?> ?: emptyMap()
                val bn = map["bookingNumber"]?.toString().orEmpty()
                onDone(true, "Booking Confirmed! ID: #$bn")
            }
            .addOnFailureListener { e ->
                onDone(false, e.message ?: "Unable to confirm booking right now.")
            }
    }

    fun submitSupportCallback(name: String, phone: String, message: String, onDone: (Boolean, String) -> Unit) {
        val ref = db.getReference("crs/tickets").push()
        val now = System.currentTimeMillis()
        ref.setValue(
            mapOf(
                "id" to (ref.key ?: ""),
                "source" to "USER_APK",
                "department" to "CALL_CENTER",
                "priority" to "HIGH",
                "title" to "Guest callback: $name ($phone)",
                "description" to message.ifBlank { "Callback requested from StayDesk Guest App" },
                "guestName" to name,
                "guestPhone" to phone,
                "status" to "OPEN",
                "createdByUid" to (auth.currentUser?.uid ?: ""),
                "createdAt" to now,
                "updatedAt" to now
            )
        )
            .addOnSuccessListener { onDone(true, "Request sent to StayDesk Call Center!") }
            .addOnFailureListener { e -> onDone(false, e.message ?: "Failed to send request.") }
    }
}
