package app.jarvis

import android.content.Context

/**
 * The app now stays in its normal JARVIS identity.
 * The other identity definitions remain available for source compatibility, but are not selectable.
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

    private val profiles = listOf(JARVIS)
    private const val PREFS = "assistant_profile"
    private const val KEY_ACTIVE = "active_profile"

    fun current(context: Context): Profile {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString(KEY_ACTIVE, JARVIS.id)
        if (id != JARVIS.id) {
            prefs.edit().putString(KEY_ACTIVE, JARVIS.id).apply()
        }
        return profiles.first()
    }

    fun select(context: Context, profile: Profile) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACTIVE, JARVIS.id).apply()
        Live.appearanceChanged()
    }

    /** Spoken profile-switching commands are intentionally disabled; JARVIS stays in normal mode. */
    fun callCommand(text: String): Profile? = null
}
