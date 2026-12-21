package app.jarvis

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract

data class DeviceCalendarEvent(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String,
    val description: String
)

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

}
