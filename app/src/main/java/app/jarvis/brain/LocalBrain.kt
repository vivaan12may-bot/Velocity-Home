package app.jarvis.brain

import android.content.Context
import java.io.File

/**
 * Central manager for JARVIS's offline LLM.
 *
 * Responsibilities:
 * - Load the model only once.
 * - Prevent duplicate model initialization.
 * - Serialize inference requests.
 * - Remove Qwen3 thinking sections from model output.
 * - Provide clean final answers to chat and voice.
 */
object LocalBrain {

    private const val MODEL_NAME = "Qwen3-0.6B-Q4_K_M.gguf"
    private const val CONTEXT_SIZE = 1024
    private const val THREADS = 2

    private val lock = Any()

    @Volatile
    private var brain: NativeBrain? = null

    @Volatile
    private var loadedModelPath: String? = null

    @Volatile
    private var loading = false

    @Volatile
    private var lastStatus = "NOT_INITIALIZED"

    fun status(): String = synchronized(lock) {
        when {
            loading -> "LOADING"
            brain != null -> "READY"
            else -> lastStatus
        }
    }

    /**
     * Removes Qwen3 thinking content and chat control tokens.
     */
    private fun cleanResponse(raw: String): String {
        var text = raw.trim()

        while (true) {
            val thinkStart = text.indexOf("<think>", ignoreCase = true)

            if (thinkStart < 0) {
                break
            }

            val thinkEnd = text.indexOf(
                "</think>",
                startIndex = thinkStart + "<think>".length,
                ignoreCase = true
            )

            if (thinkEnd < 0) {
                // Never display or speak an unfinished thinking section.
                text = text.substring(0, thinkStart)
                break
            }

            text = text.removeRange(
                thinkStart,
                thinkEnd + "</think>".length
            )
        }

        text = text
            .replace(
                Regex("<\\|im_start\\|>\\s*assistant\\s*", RegexOption.IGNORE_CASE),
                ""
            )
            .replace(
                Regex("<\\|im_end\\|>|<\\|endoftext\\|>", RegexOption.IGNORE_CASE),
                ""
            )
            .replace(
                Regex("</?think>", RegexOption.IGNORE_CASE),
                ""
            )
            .trim()

        return text
    }

    /**
     * Loads the offline model if it isn't already loaded.
     */
    fun initialize(context: Context): String = synchronized(lock) {
        val appContext = context.applicationContext

        val modelFile = File(
            appContext.getExternalFilesDir("models"),
            MODEL_NAME
        )

        if (!modelFile.exists() || modelFile.length() == 0L) {
            lastStatus = "ERROR: Model file missing: ${modelFile.absolutePath}"
            return@synchronized lastStatus
        }

        if (brain != null && loadedModelPath == modelFile.absolutePath) {
            lastStatus = "READY"
            return@synchronized "READY: Model already loaded"
        }

        loading = true

        try {
            brain?.unload()
            brain = null
            loadedModelPath = null

            val nativeBrain = NativeBrain()

            val result = nativeBrain.loadModel(
                modelPath = modelFile.absolutePath,
                contextSize = CONTEXT_SIZE,
                threads = THREADS
            )

            if (result.startsWith("ERROR", ignoreCase = true)) {
                lastStatus = result
                return@synchronized result
            }

            brain = nativeBrain
            loadedModelPath = modelFile.absolutePath
            lastStatus = "READY"

            "READY: $MODEL_NAME loaded successfully"
        } catch (e: Exception) {
            brain = null
            loadedModelPath = null
            lastStatus = "ERROR: ${e.javaClass.simpleName}: ${e.message}"
            lastStatus
        } finally {
            loading = false
        }
    }

    /**
     * Generates a response entirely using local inference.
     * Returns only cleaned final-answer text.
     */
    fun generate(
        context: Context,
        prompt: String,
        maxTokens: Int = 128,
        temperature: Float = 0.7f,
        topP: Float = 0.9f
    ): String = synchronized(lock) {

        if (brain == null) {
            val initialization = initialize(context)

            if (!initialization.startsWith("READY")) {
                return@synchronized initialization
            }
        }

        try {
            val response = brain?.generate(
                prompt = prompt,
                maxTokens = maxTokens,
                temperature = temperature,
                topP = topP
            )

            if (response.isNullOrBlank()) {
                "ERROR: Model returned an empty response"
            } else {
                val cleaned = cleanResponse(response)

                if (cleaned.isBlank()) {
                    "I couldn't generate a final answer. Please try again."
                } else {
                    cleaned
                }
            }
        } catch (e: Exception) {
            "ERROR: ${e.javaClass.simpleName}: ${e.message}"
        }
    }

    /**
     * Explicitly releases model resources when requested.
     */
    fun unload(): String = synchronized(lock) {
        try {
            brain?.unload()
            brain = null
            loadedModelPath = null
            lastStatus = "UNLOADED"
            "UNLOADED: Model resources released"
        } catch (e: Exception) {
            lastStatus = "ERROR: ${e.javaClass.simpleName}: ${e.message}"
            lastStatus
        }
    }
}
