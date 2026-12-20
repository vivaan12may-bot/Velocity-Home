package app.jarvis.brain

import java.util.Locale

/**
 * Distinct model assignments for every VELOCITY AI identity.
 *
 * Online model IDs are called directly from the phone through OpenRouter; credentials
 * are supplied by the account owner and protected with Android Keystore.
 *
 * Offline GGUF files are installed separately under Context.getExternalFilesDir("models").
 * A missing specialist model is an explicit unavailable state, never a silent
 * fallback to another specialist's weights.
 */
object SpecialistModelRegistry {
    const val BASELINE_MODEL = "Qwen3-0.6B-Q4_K_M.gguf"
    const val ULTRON_MODEL = "ultron/Qwen3-1.7B-Q4_K_M.gguf"
    const val CODING_CANDIDATE = "friday/Qwen2.5-Coder-1.5B-Instruct-Q4_K_M.gguf"
    const val AVA_MODEL = "ava/SmolLM2-1.7B-Instruct-Q4_K_M.gguf"
    const val EDITH_MODEL = "edith/gemma-3-1b-it-Q4_K_M.gguf"
    const val VISION_MODEL = "vision/SmolVLM-500M-Instruct-Q8_0.gguf"
    const val VISION_PROJECTOR = "vision/mmproj-SmolVLM-500M-Instruct-Q8_0.gguf"

    const val JARVIS_ONLINE = "google/gemini-3.6-flash"
    const val ULTRON_ONLINE = "deepseek/deepseek-v4.1-flash-1214"
    const val FRIDAY_ONLINE = "anthropic/claude-sonnet-5.5"
    const val AVA_ONLINE = "google/gemini-3.5-flash-lite"
    const val EDITH_ONLINE = "deepseek/deepseek-v4.1-flash-1017"
    const val VISION_ONLINE = "qwen/qwen3.7-flash"

    enum class Modality { TEXT, VISION }

    data class ModelSpec(
        val profileId: String,
        val displayName: String,
        val relativePath: String,
        val onlineModelId: String,
        val modality: Modality,
        val projectorRelativePath: String? = null,
        val contextSize: Int = 1024,
        val threads: Int = 2
    )

    private val specs = listOf(
        ModelSpec("jarvis", "JARVIS", BASELINE_MODEL, JARVIS_ONLINE, Modality.TEXT),
        ModelSpec("ultron", "ULTRON", ULTRON_MODEL, ULTRON_ONLINE, Modality.TEXT),
        ModelSpec("edith", "EDITH", EDITH_MODEL, EDITH_ONLINE, Modality.TEXT),
        ModelSpec("friday", "FRIDAY", CODING_CANDIDATE, FRIDAY_ONLINE, Modality.TEXT),
        ModelSpec("ava", "AVA", AVA_MODEL, AVA_ONLINE, Modality.TEXT),
        ModelSpec(
            "vision",
            "VISION",
            VISION_MODEL,
            VISION_ONLINE,
            Modality.VISION,
            projectorRelativePath = VISION_PROJECTOR
        )
    ).associateBy { it.profileId }

    /**
     * Resolves only registered identities. Unknown IDs are programmer/configuration
     * errors and must never silently receive JARVIS's model assignment.
     */
    fun forProfile(profileId: String): ModelSpec {
        val id = profileId.trim().lowercase(Locale.ROOT)
        return specs[id] ?: throw IllegalArgumentException("Unknown VELOCITY AI profile: $profileId")
    }

    fun all(): List<ModelSpec> = specs.values.toList()
}
