package app.jarvis

import java.util.Locale

data class SpecialistDelegation(
    val profileId: String,
    val reason: String
)

/**
 * Conservative, deterministic JARVIS hand-off policy.
 *
 * Only clear specialist-task signals trigger delegation. Overlapping phrases
 * must not inflate a category's score, and ties remain with JARVIS.
 */
object SpecialistDelegationRouter {
    private val signals = linkedMapOf(
        "friday" to listOf(
            "write code", "write a program", "write a function", "implement",
            "debug", "debugging", "fix this code", "code review", "refactor",
            "kotlin", "java code", "python code", "python program", "javascript",
            "typescript", "compile error", "stack trace", "gradle", "android code",
            "api endpoint", "unit test", "software architecture"
        ),
        "ultron" to listOf(
            "research", "find sources", "verify this claim", "fact check",
            "compare the evidence", "latest news", "current events",
            "scientific evidence", "market analysis", "competitor analysis",
            "investigate", "source analysis", "deep dive"
        ),
        "edith" to listOf(
            "make a plan", "plan my", "create a roadmap", "prioritise",
            "prioritize", "schedule my", "organise my", "organize my",
            "break this into steps", "milestones", "project timeline",
            "weekly schedule", "daily schedule", "help me plan", "execution plan"
        ),
        "ava" to listOf(
            "teach me", "explain this concept", "help me learn", "learning plan",
            "brainstorm", "creative ideas", "design this", "design a",
            "visual design", "story idea", "write a story", "creative direction",
            "study guide", "give me examples", "explain step by step"
        )
    )

    fun routeForActiveProfile(activeProfileId: String, message: String, hasImage: Boolean = false): SpecialistDelegation? {
        // Explicitly selected specialist identities always take priority over automatic JARVIS routing.
        if (!activeProfileId.equals("jarvis", ignoreCase = true)) return null
        return route(message, hasImage)
    }

    fun route(message: String, hasImage: Boolean = false): SpecialistDelegation? {
        if (hasImage) return SpecialistDelegation("vision", "image analysis")

        val text = message.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.isBlank()) return null

        val ranked = signals.map { (profile, phrases) ->
            profile to phrases.count { phrase ->
                text.contains(phrase.lowercase(Locale.ROOT))
            }
        }.sortedByDescending { it.second }

        val best = ranked.firstOrNull() ?: return null
        val runnerUp = ranked.getOrNull(1)?.second ?: 0
        if (best.second == 0 || best.second == runnerUp) return null

        val reason = when (best.first) {
            "friday" -> "software engineering"
            "ultron" -> "research and evidence"
            "edith" -> "planning and organisation"
            "ava" -> "learning and creative work"
            else -> return null
        }
        return SpecialistDelegation(best.first, reason)
    }
}
