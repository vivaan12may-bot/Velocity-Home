package app.jarvis

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import java.time.ZoneId

data class DeviceCalendarEvent(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String,
    val description: String
)

sealed class CalendarActionResult {
    data class Success(val eventId: Long) : CalendarActionResult()
    data object PermissionRequired : CalendarActionResult()
    data object ConfirmationRequired : CalendarActionResult()
    data object InvalidEvent : CalendarActionResult()
    data class Failed(val reason: String) : CalendarActionResult()
}

/** Android Calendar provider adapter shared by all VELOCITY profiles. */
class DeviceCalendar(private val context: Context) {
    fun upcomingEvents(
        fromMillis: Long = System.currentTimeMillis(),
        untilMillis: Long? = null,
        limit: Int = 50
    ): List<DeviceCalendarEvent>? {
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return null
        }

        val projection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DESCRIPTION
        )
        // Include events already in progress and, for bounded ranges, only events
        // that overlap the requested interval.
        val selection = if (untilMillis == null) {
            "${CalendarContract.Events.DTEND} >= ? AND ${CalendarContract.Events.DELETED} = 0"
        } else {
            "${CalendarContract.Events.DTEND} >= ? AND ${CalendarContract.Events.DTSTART} < ? AND ${CalendarContract.Events.DELETED} = 0"
        }
        val selectionArgs = if (untilMillis == null) {
            arrayOf(fromMillis.toString())
        } else {
            arrayOf(fromMillis.toString(), untilMillis.toString())
        }

        val cursor = try {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${CalendarContract.Events.DTSTART} ASC"
            )
        } catch (_: Exception) {
            return null
        } ?: return null

        return try {
            cursor.use { rows ->
                val idCol = rows.getColumnIndexOrThrow(CalendarContract.Events._ID)
                val titleCol = rows.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
                val startCol = rows.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
                val endCol = rows.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
                val locationCol = rows.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)
                val descriptionCol = rows.getColumnIndexOrThrow(CalendarContract.Events.DESCRIPTION)
                val safeLimit = limit.coerceIn(1, 100)
                val events = ArrayList<DeviceCalendarEvent>(safeLimit)
                while (events.size < safeLimit && rows.moveToNext()) {
                    events += DeviceCalendarEvent(
                        id = rows.getLong(idCol),
                        title = rows.getString(titleCol).orEmpty(),
                        startMillis = rows.getLong(startCol),
                        endMillis = rows.getLong(endCol),
                        location = rows.getString(locationCol).orEmpty(),
                        description = rows.getString(descriptionCol).orEmpty()
                    )
                }
                events
            }
        } catch (_: Exception) {
            null
        }
    }

    fun createEvent(
        title: String,
        startMillis: Long,
        endMillis: Long,
        timeZone: ZoneId = ZoneId.systemDefault(),
        location: String = "",
        description: String = "",
        userConfirmed: Boolean = false
    ): CalendarActionResult {
        if (!userConfirmed) return CalendarActionResult.ConfirmationRequired
        if (title.isBlank() || title.length > 200 || startMillis <= 0L || endMillis <= startMillis) {
            return CalendarActionResult.InvalidEvent
        }
        if (context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return CalendarActionResult.PermissionRequired
        }

        return runCatching {
            val values = ContentValues().apply {
                put(CalendarContract.Events.TITLE, title.trim())
                put(CalendarContract.Events.DTSTART, startMillis)
                put(CalendarContract.Events.DTEND, endMillis)
                put(CalendarContract.Events.EVENT_TIMEZONE, timeZone.id)
                put(CalendarContract.Events.EVENT_LOCATION, location.take(300))
                put(CalendarContract.Events.DESCRIPTION, description.take(2000))
                put(CalendarContract.Events.CALENDAR_ID, primaryWritableCalendarId())
                put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
            }
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                ?: return@runCatching CalendarActionResult.Failed(
                    "Android did not create the calendar event."
                )
            CalendarActionResult.Success(uri.lastPathSegment?.toLongOrNull() ?: -1L)
        }.getOrElse { error ->
            CalendarActionResult.Failed(error.message ?: "Calendar provider operation failed.")
        }
    }

    private fun primaryWritableCalendarId(): Long {
        val projection = arrayOf(CalendarContract.Calendars._ID)
        val selection =
            "${CalendarContract.Calendars.VISIBLE} = 1 AND ${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"

        return context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars._ID} ASC"
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        } ?: throw IllegalStateException("No writable calendar is available.")
    }
}
