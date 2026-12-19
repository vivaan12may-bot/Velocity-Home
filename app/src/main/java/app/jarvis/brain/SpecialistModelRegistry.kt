package app.jarvis.brain

import java.util.Locale

/**
 * On-device model catalogue for VELOCITY specialist identities.
 * Model weights are installed separately under Context.getExternalFilesDir("models").
 */
object SpecialistModelRegistry {
    const val BASELINE_MODEL = "Qwen3-0.6B-Q4_K_M.gguf"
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
        ModelSpec("jarvis", "JARVIS", BASELINE_MODEL, Modality.TEXT),
        ModelSpec("ultron", "ULTRON", "ultron/ultron.gguf", Modality.TEXT),
        ModelSpec("edith", "EDITH", "edith/edith.gguf", Modality.TEXT),
        ModelSpec("friday", "FRIDAY", "friday/friday.gguf", Modality.TEXT),
        ModelSpec("ava", "AVA", "ava/ava.gguf", Modality.TEXT),
        ModelSpec("vision", "VISION", "vision/vision.gguf", Modality.VISION)
    ).associateBy { it.profileId }

    fun forProfile(profileId: String): ModelSpec =
        specs[profileId.trim().lowercase(Locale.ROOT)] ?: specs.getValue("jarvis")

    fun all(): List<ModelSpec> = specs.values.toList()
}
