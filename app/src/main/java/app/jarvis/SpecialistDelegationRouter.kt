package app.jarvis

import java.util.Locale

data class SpecialistDelegation(
    val profileId: String,
    val reason: String
)

/**
 * Conservative, deterministic JARVIS hand-off policy.
 *
 * It only delegates when a request contains clear specialist-task signals.
 * Ambiguous everyday conversation remains with JARVIS. Manual profile
 * selection always takes precedence and is handled before this policy.
 */
object SpecialistDelegationRouter {
    private val signals = linkedMapOf(
        "friday" to listOf(
            "write code", "write a program", "write a function", "implement",
            "debug", "debugging", "fix this code", "code review", "refactor",
            "kotlin", "java code", "python code", "javascript", "typescript",
            "compile error", "stack trace", "gradle", "android code", "api endpoint",
            "unit test", "software architecture", "programming"
        ),
        "ultron" to listOf(
            "research", "research this", "find sources", "verify this claim",
            "fact check", "fact-check", "compare the evidence", "latest news",
            "current events", "scientific evidence", "market analysis",
            "competitor analysis", "investigate", "source analysis", "deep dive"
        ),
        "edith" to listOf(
            "make a plan", "plan my", "create a roadmap", "roadmap",
            "prioritise", "prioritize", "schedule my", "organise my",
            "organize my", "break this into steps", "milestones",
            "project timeline", "weekly schedule", "daily schedule",
            "help me plan", "execution plan"
        ),
        "ava" to listOf(
            "teach me", "explain this concept", "help me learn", "learning plan",
            "brainstorm", "creative ideas", "design this", "design a",
            "visual design", "story idea", "write a story", "creative direction",
            "study guide", "give me examples", "explain step by step"
        )
    )

    fun route(message: String, hasImage: Boolean = false): SpecialistDelegation? {
        if (hasImage) return SpecialistDelegation("vision", "image analysis")
        val text = message.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.isBlank()) return null

        val ranked = signals.map { (profile, phrases) ->
            profile to phrases.count { phrase ->
                val normalized = phrase.lowercase(Locale.ROOT)
                text.contains(normalized)
            }
        }.sortedByDescending { it.second }

        val best = ranked.firstOrNull() ?: return null
        val runnerUp = ranked.getOrNull(1)?.second ?: 0
        if (best.second == 0 || best.second < 1 || best.second == runnerUp) return null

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
