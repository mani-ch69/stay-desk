package com.example.staydesk.utils

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.example.staydesk.data.DateCalendarConfig
import com.example.staydesk.data.model.Booking
import com.example.staydesk.data.model.BookingStatus
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object GoogleCalendarSyncHelper {

    const val TITLE_BOOKED = "StayDesk Booked"
    const val TITLE_NOT_AVAILABLE = "StayDesk Not Available"
    private const val PREFS_NAME = "StayDeskCalendarSync"
    private const val DAY_MS = 86_400_000L
    private val syncLock = Any()

    internal fun computeDesiredSignature(desired: List<DesiredEvent>): String {
        return desired
            .sortedBy { it.syncKey }
            .joinToString(separator = ";") { "${it.syncKey}|${it.title}|${it.startUtcMs}|${it.endUtcMs}" }
    }

    data class TargetCalendar(
        val id: Long,
        val accountName: String,
        val displayName: String
    )

    data class DesiredEvent(
        val syncKey: String,
        val title: String,
        val startUtcMs: Long,
        val endUtcMs: Long
    )

    data class SyncResult(
        val success: Boolean,
        val message: String,
        val added: Int = 0,
        val updated: Int = 0,
        val deleted: Int = 0,
        val bookedCount: Int = 0,
        val closedCount: Int = 0,
        val calendarName: String = ""
    )

    fun hasCalendarPermissions(context: Context): Boolean {
        val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        val write = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
        return read && write
    }

    internal fun dateKeyToUtcMidnightMs(dateKey: String): Long? {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            sdf.parse(dateKey.trim())?.time
        } catch (_: Exception) {
            null
        }
    }

    internal fun formatBookedTitle(booking: Booking): String {
        val adults = booking.numberOfAdults.coerceAtLeast(0)
        val children = booking.numberOfChildren.coerceAtLeast(0)
        val totalPeople = if (adults + children > 0) {
            adults + children
        } else {
            booking.numberOfGuests.coerceAtLeast(1)
        }
        val label = if (totalPeople == 1) "Guest" else "Guests"
        val cleanName = booking.guestName.trim()
        val cleanAgent = booking.bookingAgent.trim().ifBlank { booking.bookingSource.trim() }
        val base = if (cleanName.isNotEmpty()) {
            "$TITLE_BOOKED - $cleanName ($totalPeople $label)"
        } else {
            "$TITLE_BOOKED - $totalPeople $label"
        }
        return if (cleanAgent.isNotEmpty()) "$base • $cleanAgent" else base
    }

    /**
     * Builds the exact desired Google Calendar event list:
     * - Active bookings (BOOKED / CHECKED_IN / COMPLETED) -> "StayDesk Booked - <Guest Name> (<total> Guests) • <Agent>"
     * - Blocked bookings & closed calendarDates (isOpen == false or roomsToSell <= 0) -> "StayDesk Not Available"
     * - Cancelled bookings & reopened dates are intentionally excluded so sync deletes their stale events.
     */
    fun buildDesiredEvents(
        bookings: List<Booking>,
        calendarDates: Map<String, DateCalendarConfig>
    ): List<DesiredEvent> {
        val desired = mutableListOf<DesiredEvent>()

        for (b in bookings) {
            when (b.status) {
                BookingStatus.CANCELLED -> continue
                BookingStatus.BLOCKED -> {
                    val (ciKey, coKey) = PmsDateUtils.getBookingDateRange(b)
                    val startMs = dateKeyToUtcMidnightMs(ciKey) ?: continue
                    val rawEndMs = dateKeyToUtcMidnightMs(coKey) ?: (startMs + DAY_MS)
                    val endMs = if (rawEndMs > startMs) rawEndMs else startMs + DAY_MS
                    desired.add(
                        DesiredEvent(
                            syncKey = "blocked:${b.id}",
                            title = TITLE_NOT_AVAILABLE,
                            startUtcMs = startMs,
                            endUtcMs = endMs
                        )
                    )
                }
                BookingStatus.BOOKED, BookingStatus.CHECKED_IN, BookingStatus.COMPLETED -> {
                    val (ciKey, coKey) = PmsDateUtils.getBookingDateRange(b)
                    val startMs = dateKeyToUtcMidnightMs(ciKey) ?: continue
                    val rawEndMs = dateKeyToUtcMidnightMs(coKey) ?: (startMs + DAY_MS)
                    val endMs = if (rawEndMs > startMs) rawEndMs else startMs + DAY_MS
                    desired.add(
                        DesiredEvent(
                            syncKey = "booking:${b.id}",
                            title = formatBookedTitle(b),
                            startUtcMs = startMs,
                            endUtcMs = endMs
                        )
                    )
                }
            }
        }

        for ((dateKey, cfg) in calendarDates) {
            val isClosed = !cfg.isOpen || (cfg.roomsToSell != null && cfg.roomsToSell!! <= 0)
            if (!isClosed) continue
            val startMs = dateKeyToUtcMidnightMs(dateKey) ?: continue
            desired.add(
                DesiredEvent(
                    syncKey = "closed:$dateKey",
                    title = TITLE_NOT_AVAILABLE,
                    startUtcMs = startMs,
                    endUtcMs = startMs + DAY_MS
                )
            )
        }

        return desired
    }

    fun findTargetGoogleCalendar(context: Context, preferredEmail: String): TargetCalendar? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.OWNER_ACCOUNT,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
        )

        val candidates = mutableListOf<Quad>()
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val accNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
            val accTypeIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
            val dispIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val primIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
            val ownerIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.OWNER_ACCOUNT)
            val accessIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)

            while (cursor.moveToNext()) {
                val access = cursor.getInt(accessIdx)
                if (access < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) continue
                candidates.add(
                    Quad(
                        id = cursor.getLong(idIdx),
                        accountName = cursor.getString(accNameIdx).orEmpty(),
                        accountType = cursor.getString(accTypeIdx).orEmpty(),
                        displayName = cursor.getString(dispIdx).orEmpty(),
                        ownerAccount = cursor.getString(ownerIdx).orEmpty(),
                        isPrimary = cursor.getInt(primIdx) == 1
                    )
                )
            }
        }

        val cleanEmail = preferredEmail.trim()
        val chosen = candidates.firstOrNull {
            it.accountType == "com.google" && cleanEmail.isNotEmpty() &&
                (it.accountName.equals(cleanEmail, true) || it.ownerAccount.equals(cleanEmail, true)) &&
                it.isPrimary
        } ?: candidates.firstOrNull {
            it.accountType == "com.google" && cleanEmail.isNotEmpty() &&
                (it.accountName.equals(cleanEmail, true) || it.ownerAccount.equals(cleanEmail, true))
        } ?: candidates.firstOrNull {
            it.accountType == "com.google" && it.isPrimary
        } ?: candidates.firstOrNull {
            it.accountType == "com.google"
        }

        return chosen?.let {
            TargetCalendar(
                id = it.id,
                accountName = it.accountName,
                displayName = it.displayName.ifBlank { it.accountName }
            )
        }
    }

    private data class Quad(
        val id: Long,
        val accountName: String,
        val accountType: String,
        val displayName: String,
        val ownerAccount: String,
        val isPrimary: Boolean
    )

    private fun prefsKey(hotelId: String, calendarId: Long) = "map_${hotelId}_${calendarId}"

    private fun loadSavedMap(context: Context, hotelId: String, calendarId: Long): MutableMap<String, Long> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(prefsKey(hotelId, calendarId), null) ?: return mutableMapOf()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.getLong(k)
            }
            map
        }.getOrDefault(mutableMapOf())
    }

    private fun saveMap(context: Context, hotelId: String, calendarId: Long, map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(prefsKey(hotelId, calendarId), obj.toString())
            .apply()
    }

    private fun loadExistingAppEventIds(context: Context, calendarId: Long): Set<Long> {
        val ids = mutableSetOf<Long>()
        val projection = arrayOf(CalendarContract.Events._ID)
        val selection = "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.CUSTOM_APP_PACKAGE} = ? AND ${CalendarContract.Events.DELETED} = 0"
        val args = arrayOf(calendarId.toString(), context.packageName)
        context.contentResolver.query(
            CalendarContract.Events.CONTENT_URI,
            projection,
            selection,
            args,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events._ID)
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(idIdx))
            }
        }
        return ids
    }

    fun syncToGoogleCalendar(
        context: Context,
        hotelId: String,
        preferredEmail: String,
        bookings: List<Booking>,
        calendarDates: Map<String, DateCalendarConfig>
    ): SyncResult = synchronized(syncLock) {
        if (!hasCalendarPermissions(context)) {
            return@synchronized SyncResult(success = false, message = "Calendar permission required")
        }
        val target = findTargetGoogleCalendar(context, preferredEmail)
            ?: return@synchronized SyncResult(
                success = false,
                message = "No Google Calendar found on this device. Open Google Calendar app and sign in first."
            )

        return@synchronized try {
            val cr = context.contentResolver
            val existingAppIds = loadExistingAppEventIds(context, target.id)
            val savedMap = loadSavedMap(context, hotelId, target.id)
            val desired = buildDesiredEvents(bookings, calendarDates)

            val newMap = mutableMapOf<String, Long>()
            val keptIds = mutableSetOf<Long>()
            var added = 0
            var updated = 0
            var deleted = 0

            for (ev in desired) {
                val values = ContentValues().apply {
                    put(CalendarContract.Events.CALENDAR_ID, target.id)
                    put(CalendarContract.Events.TITLE, ev.title)
                    put(CalendarContract.Events.DESCRIPTION, "")
                    put(CalendarContract.Events.DTSTART, ev.startUtcMs)
                    put(CalendarContract.Events.DTEND, ev.endUtcMs)
                    put(CalendarContract.Events.ALL_DAY, 1)
                    put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
                    put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
                    put(CalendarContract.Events.CUSTOM_APP_PACKAGE, context.packageName)
                }

                val prevId = savedMap[ev.syncKey]
                if (prevId != null && prevId in existingAppIds) {
                    val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, prevId)
                    cr.update(uri, values, null, null)
                    newMap[ev.syncKey] = prevId
                    keptIds.add(prevId)
                    updated++
                } else {
                    val insertedUri = cr.insert(CalendarContract.Events.CONTENT_URI, values)
                    val newId = insertedUri?.let { ContentUris.parseId(it) }
                    if (newId != null && newId > 0L) {
                        newMap[ev.syncKey] = newId
                        keptIds.add(newId)
                        added++
                    }
                }
            }

            // Delete stale events (cancelled bookings, reopened dates, removed entries)
            val staleIds = (existingAppIds + savedMap.values).toSet() - keptIds
            for (staleId in staleIds) {
                val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, staleId)
                val rows = cr.delete(uri, null, null)
                if (rows > 0) deleted++
            }

            saveMap(context, hotelId, target.id, newMap)

            val bookedCount = desired.count { it.syncKey.startsWith("booking:") }
            val closedCount = desired.count { it.title == TITLE_NOT_AVAILABLE }
            val summaryMsg = "Synced: $bookedCount booked, $closedCount closed" +
                if (deleted > 0) ", $deleted removed" else ""

            SyncResult(
                success = true,
                message = summaryMsg,
                added = added,
                updated = updated,
                deleted = deleted,
                bookedCount = bookedCount,
                closedCount = closedCount,
                calendarName = target.accountName
            )
        } catch (e: Exception) {
            e.printStackTrace()
            SyncResult(success = false, message = "Calendar sync failed: ${e.localizedMessage ?: "Error"}")
        }
    }
}
