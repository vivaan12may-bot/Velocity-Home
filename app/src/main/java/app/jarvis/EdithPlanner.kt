package app.jarvis

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * EDITH's deterministic schedule planner.
 *
 * It only writes to the schedule when the user explicitly asks to plan/schedule
 * and the existing offline parser can identify timed blocks. Ambiguous requests
 * remain with EDITH's language model instead of being guessed into calendar data.
 */
object EdithPlanner {
    data class Draft(
        val day: LocalDate,
        val blocks: List<Block>
    )

    private val planningIntent = Regex(
        """\b(?:plan|schedule|timetable|organize|organise)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(
        text: String,
        today: LocalDate,
        now: LocalDateTime,
        wakeFrom: Int
    ): Draft? {
        if (!planningIntent.containsMatchIn(text)) return null

        val day = if (Regex("""\btomorrow\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            today.plusDays(1)
        } else {
            today
        }
        val nowMinute = if (day == today) now.hour * 60 + now.minute else null
        val blocks = parseSpokenSchedule(text, nowMinute, wakeFrom) ?: return null
        if (blocks.isEmpty()) return null
        return Draft(day, blocks)
    }

    fun apply(store: Store, draft: Draft): String {
        draft.blocks.forEach { store.placeOnSchedule(draft.day, it) }
        Live.tasksChanged()
        return "EDITH has placed this schedule for " + draft.day + ": " + scheduleText(draft.blocks)
    }
}
