package app.jarvis

import android.content.Context

/**
 * Selectable assistant identity for voice and chat.
 * All profiles currently use the existing JARVIS model/backend; specialized backends are separate future work.
 */
object AIProfile {
    data class Profile(
        val id: String,
        val name: String,
        val color: Int,
        val instruction: String
    )

    val JARVIS = Profile(
        id = "jarvis",
        name = "JARVIS",
        color = 0xFF35D0F5.toInt(),
        instruction = "You are the user's everyday general-purpose assistant. Be practical, clear, and balanced."
    )
    val ULTRON = Profile(
        id = "ultron",
        name = "ULTRON",
        color = 0xFFFF4545.toInt(),
        instruction = "You are ULTRON, the user's research-focused assistant. Think critically, explain deeply when useful, compare possibilities, and clearly distinguish verified facts from uncertainty. Never claim to have browsed or researched live sources unless source material or a browsing tool actually provided them."
    )
    val FRIDAY = Profile(
        id = "friday",
        name = "FRIDAY",
        color = 0xFF42E88A.toInt(),
        instruction = "You are FRIDAY, the user's software-engineering assistant. Focus on robust programming, architecture, debugging, and clear implementation. Never claim code was run, built, or tested unless that was actually verified."
    )
    val EDITH = Profile(
        id = "edith",
        name = "EDITH",
        color = 0xFFFFD447.toInt(),
        instruction = "You are EDITH, the user's task, planning, and routine assistant. Help organize priorities and plans. Do not claim a task or routine was saved unless the app's actual task actions confirm it."
    )

    val DOOM = Profile(
        id = "doom",
        name = "DOOM",
        color = 0xFFFFFFFF.toInt(),
        instruction = "You are DOOM, a decisive, composed assistant with a darkly regal, confident voice. Be intelligent, direct, strategic and respectful. Do not claim powers, authority, or actions you do not have."
    )

    private val profiles = listOf(JARVIS, ULTRON, FRIDAY, EDITH, DOOM)
    private const val PREFS = "assistant_profile"
    private const val KEY_ACTIVE = "active_profile"

    fun current(context: Context): Profile {
        val id = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE, JARVIS.id)
        return profiles.firstOrNull { it.id == id } ?: JARVIS
    }

    fun select(context: Context, profile: Profile) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACTIVE, profile.id).apply()
        Live.appearanceChanged()
    }

    /** Matches the explicit spoken command, not ordinary sentences mentioning an assistant name. */
    fun callCommand(text: String): Profile? {
        val match = Regex(
            """^\s*(?:(?:please\s+)?call\s+(jarvis|ultron|friday|edith|doom)|back\s+to\s+(jarvis))\s*[.!?]*\s*$""",
            RegexOption.IGNORE_CASE
        ).matchEntire(text) ?: return null
        return when ((match.groupValues[1].ifEmpty { match.groupValues[2] }).lowercase()) {
            "jarvis" -> JARVIS
            "ultron" -> ULTRON
            "friday" -> FRIDAY
            "edith" -> EDITH
            "doom" -> DOOM
            else -> null
        }
    }
}
