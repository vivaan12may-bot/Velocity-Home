package app.jarvis

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class EdithPlannerTest {
    @Test
    fun plansTomorrowIntoTimedBlocks() {
        val today = LocalDate.of(2026, 12, 19)
        val draft = EdithPlanner.parse(
            "Plan tomorrow: gym at 9, class from 10:30 to 12",
            today,
            today.atTime(18, 0),
            5
        )
        assertNotNull(draft)
        assertEquals(today.plusDays(1), draft?.day)
        assertEquals(
            "09:00-10:30 Gym, 10:30-12:00 Class",
            scheduleText(draft!!.blocks)
        )
    }

    @Test
    fun plansTodayRelativeToCurrentTime() {
        val today = LocalDate.of(2026, 12, 19)
        val draft = EdithPlanner.parse(
            "Schedule my day: meeting at 3, reading at 4",
            today,
            today.atTime(14, 0),
            5
        )
        assertNotNull(draft)
        assertEquals(today, draft?.day)
        assertEquals(
            "15:00-16:00 Meeting, 16:00-17:00 Reading",
            scheduleText(draft!!.blocks)
        )
    }

    @Test
    fun un-timedTodayPlanStartsNowInOrder() {
        val today = LocalDate.of(2026, 12, 19)
        val draft = EdithPlanner.parse(
            "Plan my day with gym then study",
            today,
            today.atTime(8, 0),
            5
        )
        assertNotNull(draft)
        assertEquals(
            "08:00-09:00 Gym, 09:00-10:00 Study",
            scheduleText(draft!!.blocks)
        )
    }

    @Test
    fun ignoresRequestsWithoutPlanningIntent() {
        val today = LocalDate.of(2026, 12, 19)
        assertNull(
            EdithPlanner.parse(
                "Gym at 9, class at 10",
                today,
                today.atTime(8, 0),
                5
            )
        )
    }
}
