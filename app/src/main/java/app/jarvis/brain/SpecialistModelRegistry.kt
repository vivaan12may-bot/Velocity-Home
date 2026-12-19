package app.jarvis.brain

import java.util.Locale

/**
 * Model catalogue for VELOCITY specialist identities.
 *
 * General-purpose specialists share one GGUF file to avoid storing identical
 * weights multiple times. FRIDAY has a separate coding-model candidate.
 * All weights are installed separately under Context.getExternalFilesDir("models").
 */
object SpecialistModelRegistry {
    const val BASELINE_MODEL = "Qwen3-0.6B-Q4_K_M.gguf"
    const val GENERAL_CANDIDATE = "Qwen3-1.7B-Q4_K_M.gguf"
    const val CODING_CANDIDATE = "friday/Qwen2.5-Coder-1.5B-Instruct-Q4_K_M.gguf"

    enum class Modality { TEXT, VISION }

    data class ModelSpec(
        val profileId: String,
        val displayName: String,
        val relativePath: String,
        val modality: Modality,
        val contextSize: Int = 1024,
        val threads: Int = 2
    )

    private val specs = listOf(
        ModelSpec("jarvis", "JARVIS", GENERAL_CANDIDATE, Modality.TEXT),
        ModelSpec("ultron", "ULTRON", GENERAL_CANDIDATE, Modality.TEXT),
        ModelSpec("edith", "EDITH", GENERAL_CANDIDATE, Modality.TEXT),
        ModelSpec("friday", "FRIDAY", CODING_CANDIDATE, Modality.TEXT),
        ModelSpec("ava", "AVA", GENERAL_CANDIDATE, Modality.TEXT),
        ModelSpec("vision", "VISION", BASELINE_MODEL, Modality.VISION)
    ).associateBy { it.profileId }

    fun forProfile(profileId: String): ModelSpec =
        specs[profileId.trim().lowercase(Locale.ROOT)] ?: specs.getValue("jarvis")

    fun all(): List<ModelSpec> = specs.values.toList()
}
