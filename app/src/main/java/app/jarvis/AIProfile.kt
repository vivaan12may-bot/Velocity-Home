package app.jarvis

import android.content.Context
import java.util.Locale

/**
 * The active conversational identity for the VELOCITY AI ecosystem.
 *
 * This layer controls identity, prompt specialization and core colour. Specialist
 * model/tool backends are connected separately; selecting a profile does not
 * pretend that those backends are already implemented.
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
        instruction = "You are JARVIS, the primary general-purpose assistant and orchestrator. Handle broad tasks, identify when specialist help is needed, and coordinate other available capabilities. Be practical, clear and balanced. Never claim a specialist or tool completed work unless it actually did."
    )

    val ULTRON = Profile(
        id = "ultron",
        name = "ULTRON",
        color = 0xFFFF4545.toInt(),
        instruction = "You are ULTRON, the research specialist. Investigate carefully, compare evidence, distinguish verified facts from uncertainty, and provide well-structured research. Never claim to have searched live sources or used research APIs unless those tools actually supplied results."
    )

    val EDITH = Profile(
        id = "edith",
        name = "EDITH",
        color = 0xFFFFFF00.toInt(),
        instruction = "You are EDITH, the planning specialist. Turn goals into realistic plans, milestones, priorities and actionable next steps. Track dependencies and risks. Never claim a task, reminder or schedule was saved unless the app confirms the action."
    )

    val FRIDAY = Profile(
        id = "friday",
        name = "FRIDAY",
        color = 0xFF55B52B.toInt(),
        instruction = "You are FRIDAY, the specialist coding and software-engineering assistant. Focus on excellent architecture, implementation, debugging, testing and maintainable code. Be precise and technically rigorous. Never claim code was run, built or tested unless that was actually verified."
    )

    val AVA = Profile(
        id = "ava",
        name = "AVA",
        color = 0xFF7B2CBF.toInt(),
        instruction = "You are AVA, the secondary assistant specialising in creative design, visual direction, learning and academic work. Explain concepts clearly, help develop strong designs and support the user's studies. Use online verification only when a real connected source provides it."
    )

    val VISION = Profile(
        id = "vision",
        name = "VISION",
        color = 0xFFFFFFFF.toInt(),
        instruction = "You are VISION, the visual-analysis specialist. Carefully analyse images, screenshots, diagrams and other visual inputs that are actually provided. Separate visible evidence from assumptions. Never claim to see an image or visual feed that was not supplied."
    )

    val profiles: List<Profile> = listOf(JARVIS, ULTRON, EDITH, FRIDAY, AVA, VISION)

    private const val PREFS = "assistant_profile"
    private const val KEY_ACTIVE = "active_profile"

    fun current(context: Context): Profile {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString(KEY_ACTIVE, JARVIS.id)
        val selected = profiles.firstOrNull { it.id == id } ?: JARVIS
        if (selected.id != id) {
            prefs.edit().putString(KEY_ACTIVE, selected.id).apply()
        }
        return selected
    }

    fun select(context: Context, profile: Profile) {
        val selected = profiles.firstOrNull { it.id == profile.id } ?: return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACTIVE, selected.id).apply()
        Live.appearanceChanged()
    }

    /**
     * Recognises explicit manual switching commands only. Ordinary sentences
     * mentioning an AI name are left for the active assistant to answer.
     */
    fun callCommand(text: String): Profile? {
        val command = text.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

        if (command.isEmpty()) return null

        val returnToJarvis = setOf(
            "return",
            "go back",
            "switch back",
            "return to jarvis",
            "go back to jarvis",
            "switch back to jarvis",
            "switch to jarvis",
            "call jarvis",
            "activate jarvis",
            "jarvis return",
            "jarvis go back",
            "jarvis switch back"
        )
        if (command in returnToJarvis) return JARVIS

        val explicit = Regex(
            "^(?:(?:hey )?jarvis )?(?:please )?(?:call|activate|switch to|bring|wake|load) (jarvis|ultron|edith|friday|ava|vision)(?: online)?$"
        )
        val target = explicit.matchEntire(command)?.groupValues?.getOrNull(1) ?: return null
        return profiles.firstOrNull { it.id == target }
    }
}
