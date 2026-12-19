package app.jarvis.brain

import android.content.Context
import java.io.File

/** Serialised lazy model manager. JNI currently owns one global model/context. */
object LocalBrain {
    private val lock = Any()
    @Volatile private var brain: NativeBrain? = null
    @Volatile private var loadedModelPath: String? = null
    @Volatile private var loadedProfileId: String? = null
    @Volatile private var loading = false
    @Volatile private var lastStatus = "NOT_INITIALIZED"

    fun status(): String = synchronized(lock) {
        when {
            loading -> "LOADING"
            brain != null -> "READY: $loadedProfileId using $loadedModelPath"
            else -> lastStatus
        }
    }

    private fun cleanResponse(raw: String): String {
        var text = raw.trim()
        while (true) {
            val start = text.indexOf("<think>", ignoreCase = true)
            if (start < 0) break
            val end = text.indexOf("</think>", start + 7, ignoreCase = true)
            text = if (end < 0) text.substring(0, start)
            else text.removeRange(start, end + "</think>".length)
        }
        return text
            .replace(Regex("<\\|im_start\\|>\\s*assistant\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<\\|im_end\\|>|<\\|endoftext\\|>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("</?think>", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private data class ResolvedModel(
        val file: File,
        val profileId: String,
        val fallback: String?,
        val fallbackFile: File? = null
    )

    private fun resolve(context: Context, profileId: String): ResolvedModel {
        val app = context.applicationContext
        val root = app.getExternalFilesDir("models") ?: File(app.filesDir, "models")
        val spec = SpecialistModelRegistry.forProfile(profileId)
        val baseline = File(root, SpecialistModelRegistry.BASELINE_MODEL)

        if (spec.modality == SpecialistModelRegistry.Modality.VISION) {
            return ResolvedModel(
                baseline,
                spec.profileId,
                "VISION requires a multimodal runtime; the current JNI backend is text-only."
            )
        }

        val specialist = File(root, spec.relativePath)
        if (specialist.isFile && specialist.length() > 0L) {
            val fallbackFile = if (specialist.absolutePath == baseline.absolutePath) null else baseline
            return ResolvedModel(specialist, spec.profileId, null, fallbackFile)
        }

        val fallback = if (spec.relativePath == SpecialistModelRegistry.BASELINE_MODEL) null
        else "The ${spec.displayName} model is not installed; using the Qwen baseline with its specialist instructions."
        return ResolvedModel(baseline, spec.profileId, fallback)
    }

    private fun ensureLoaded(context: Context, profileId: String): Pair<String?, String?> {
        val resolved = resolve(context, profileId)
        if (!resolved.file.isFile || resolved.file.length() <= 0L) {
            val error = "ERROR: Model file missing: ${resolved.file.absolutePath}"
            lastStatus = error
            return error to resolved.fallback
        }
        if (brain != null && loadedModelPath == resolved.file.absolutePath) {
            loadedProfileId = resolved.profileId
            lastStatus = "READY"
            return null to resolved.fallback
        }

        loading = true
        try {
            brain?.unload()
            brain = null
            loadedModelPath = null
            loadedProfileId = null
            val next = NativeBrain()
            val spec = SpecialistModelRegistry.forProfile(profileId)
            var selectedFile = resolved.file
            var fallbackNotice = resolved.fallback
            var result = next.loadModel(
                modelPath = selectedFile.absolutePath,
                contextSize = spec.contextSize,
                threads = spec.threads
            )

            if (result.startsWith("ERROR", ignoreCase = true) &&
                resolved.fallbackFile?.isFile == true &&
                resolved.fallbackFile.length() > 0L
            ) {
                val failedCandidate = selectedFile.name
                selectedFile = resolved.fallbackFile
                result = next.loadModel(
                    modelPath = selectedFile.absolutePath,
                    contextSize = spec.contextSize,
                    threads = spec.threads
                )
                if (!result.startsWith("ERROR", ignoreCase = true)) {
                    fallbackNotice = "$failedCandidate failed to load; using the Qwen baseline with specialist instructions."
                }
            }

            if (result.startsWith("ERROR", ignoreCase = true)) {
                lastStatus = result
                return result to fallbackNotice
            }
            brain = next
            loadedModelPath = selectedFile.absolutePath
            loadedProfileId = resolved.profileId
            lastStatus = "READY"
            return null to fallbackNotice
        } catch (e: Exception) {
            val error = "ERROR: ${e.javaClass.simpleName}: ${e.message}"
            lastStatus = error
            return error to resolved.fallback
        } finally {
            loading = false
        }
    }

    fun initialize(context: Context, profileId: String = "jarvis"): String = synchronized(lock) {
        val (error, fallback) = ensureLoaded(context, profileId)
        error ?: ("READY: $loadedProfileId using $loadedModelPath" +
            if (fallback == null) "" else ". FALLBACK: $fallback")
    }

    fun generate(
        context: Context,
        prompt: String,
        profileId: String = "jarvis",
        maxTokens: Int = 128,
        temperature: Float = 0.7f,
        topP: Float = 0.9f
    ): String = synchronized(lock) {
        val (error, fallback) = ensureLoaded(context, profileId)
        if (error != null) return@synchronized error
        try {
            val response = brain?.generate(prompt, maxTokens, temperature, topP)
            if (response.isNullOrBlank()) "ERROR: Model returned an empty response"
            else {
                val cleaned = cleanResponse(response)
                if (cleaned.isBlank()) "I couldn't generate a final answer. Please try again."
                else if (fallback != null) "$cleaned\n\n[Specialist fallback: $fallback]"
                else cleaned
            }
        } catch (e: Exception) {
            "ERROR: ${e.javaClass.simpleName}: ${e.message}"
        }
    }

    fun unload(): String = synchronized(lock) {
        try {
            brain?.unload()
            brain = null
            loadedModelPath = null
            loadedProfileId = null
            lastStatus = "UNLOADED"
            "UNLOADED: Model resources released"
        } catch (e: Exception) {
            lastStatus = "ERROR: ${e.javaClass.simpleName}: ${e.message}"
            lastStatus
        }
    }
}
