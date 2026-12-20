package app.jarvis.brain

import android.content.Context
import java.io.File

/**
 * Serialised lazy model manager. JNI currently owns one global model/context.
 * Each specialist must load its own configured weights; there is no cross-AI
 * model fallback. VISION requires its own GGUF and matching projector; image
 * inference is delegated to the pinned llama.cpp libmtmd JNI path.
 */
object LocalBrain {
    private val lock = Any()
    @Volatile private var brain: NativeBrain? = null
    @Volatile private var loadedModelPath: String? = null
    @Volatile private var loadedProjectorPath: String? = null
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
        val file: File?,
        val profileId: String,
        val projectorFile: File? = null,
        val modelRoot: File,
        val unavailableReason: String? = null
    )

    private fun resolve(context: Context, profileId: String): ResolvedModel {
        val app = context.applicationContext
        val root = app.getExternalFilesDir("models") ?: File(app.filesDir, "models")
        val spec = SpecialistModelRegistry.forProfile(profileId)

        val specialist = File(root, spec.relativePath)
        if (!specialist.isFile || specialist.length() <= 0L) {
            return ResolvedModel(
                file = null,
                profileId = spec.profileId,
                modelRoot = root,
                unavailableReason = "The dedicated offline model for ${spec.displayName} is not installed: ${specialist.absolutePath}"
            )
        }

        val projector = spec.projectorRelativePath?.let { File(root, it) }
        if (spec.modality == SpecialistModelRegistry.Modality.VISION &&
            (projector == null || !projector.isFile || projector.length() <= 0L)
        ) {
            return ResolvedModel(
                file = null,
                profileId = spec.profileId,
                modelRoot = root,
                unavailableReason = "VISION matching multimodal projector is not installed."
            )
        }

        return ResolvedModel(specialist, spec.profileId, projectorFile = projector, modelRoot = root)
    }

    private fun releaseLoadedModel() {
        runCatching { brain?.unload() }
        brain = null
        loadedModelPath = null
        loadedProjectorPath = null
        loadedProfileId = null
    }

    private fun ensureLoaded(context: Context, profileId: String): String? {
        val resolved = resolve(context, profileId)
        if (resolved.unavailableReason != null) {
            releaseLoadedModel()
            lastStatus = "UNAVAILABLE: ${resolved.unavailableReason}"
            return "ERROR: ${resolved.unavailableReason}"
        }
        val modelFile = resolved.file ?: run {
            releaseLoadedModel()
            lastStatus = "UNAVAILABLE: No offline model is configured for ${resolved.profileId}."
            return "ERROR: No offline model is configured for ${resolved.profileId}."
        }

        val projectorPath = resolved.projectorFile?.absolutePath
        if (brain != null && loadedModelPath == modelFile.absolutePath && loadedProjectorPath == projectorPath) {
            loadedProfileId = resolved.profileId
            lastStatus = "READY"
            return null
        }

        // Verify exact registered bytes once whenever a new file is loaded.
        // Avoid hashing multi-gigabyte model files on every generation request.
        val installer = OfflineModelInstaller(resolved.modelRoot)
        if (!installer.isInstalled(profileId, OfflineModelInstaller.Component.MODEL)) {
            releaseLoadedModel()
            lastStatus = "UNAVAILABLE: ${resolved.profileId} model failed SHA-256 verification."
            return "ERROR: ${resolved.profileId} offline model failed SHA-256 verification. Reinstall it from Settings → Offline model library."
        }
        if (resolved.projectorFile != null &&
            !installer.isInstalled(profileId, OfflineModelInstaller.Component.PROJECTOR)
        ) {
            releaseLoadedModel()
            lastStatus = "UNAVAILABLE: VISION projector failed SHA-256 verification."
            return "ERROR: VISION projector failed SHA-256 verification. Reinstall VISION from Settings → Offline model library."
        }

        loading = true
        var candidate: NativeBrain? = null
        try {
            brain?.unload()
            brain = null
            loadedModelPath = null
            loadedProjectorPath = null
            loadedProfileId = null

            val next = NativeBrain()
            candidate = next
            val spec = SpecialistModelRegistry.forProfile(profileId)
            val result = next.loadModel(
                modelPath = modelFile.absolutePath,
                contextSize = spec.contextSize,
                threads = spec.threads,
                projectorPath = projectorPath
            )

            if (result.startsWith("ERROR", ignoreCase = true)) {
                lastStatus = result
                runCatching { candidate?.unload() }
                candidate = null
                return result
            }

            brain = next
            candidate = null
            loadedModelPath = modelFile.absolutePath
            loadedProjectorPath = projectorPath
            loadedProfileId = resolved.profileId
            lastStatus = "READY"
            return null
        } catch (e: Exception) {
            runCatching { candidate?.unload() }
            candidate = null
            val error = "ERROR: ${e.javaClass.simpleName}: ${e.message}"
            lastStatus = error
            return error
        } finally {
            loading = false
        }
    }

    fun initialize(context: Context, profileId: String = "jarvis"): String = synchronized(lock) {
        val error = ensureLoaded(context, profileId)
        error ?: "READY: $loadedProfileId using $loadedModelPath"
    }

    fun generate(
        context: Context,
        prompt: String,
        profileId: String = "jarvis",
        maxTokens: Int = 128,
        temperature: Float = 0.7f,
        topP: Float = 0.9f
    ): String = synchronized(lock) {
        val error = ensureLoaded(context, profileId)
        if (error != null) return@synchronized error
        try {
            val response = brain?.generate(prompt, maxTokens, temperature, topP)
            if (response.isNullOrBlank()) "ERROR: Model returned an empty response"
            else {
                val cleaned = cleanResponse(response)
                if (cleaned.isBlank()) "I couldn't generate a final answer. Please try again."
                else cleaned
            }
        } catch (e: Exception) {
            "ERROR: ${e.javaClass.simpleName}: ${e.message}"
        }
    }

    fun generateImage(
        context: Context,
        prompt: String,
        profileId: String,
        imageData: ByteArray,
        maxTokens: Int = 128,
        temperature: Float = 0.7f,
        topP: Float = 0.9f
    ): String = synchronized(lock) {
        val spec = SpecialistModelRegistry.forProfile(profileId)
        if (spec.modality != SpecialistModelRegistry.Modality.VISION) {
            return@synchronized "ERROR: Image input is only supported by VISION."
        }
        if (imageData.isEmpty() || imageData.size > 5 * 1024 * 1024) {
            return@synchronized "ERROR: Image data is empty or exceeds the 5 MB limit."
        }
        val error = ensureLoaded(context, profileId)
        if (error != null) return@synchronized error
        try {
            val response = brain?.generateImage(prompt, imageData, maxTokens, temperature, topP)
            if (response.isNullOrBlank()) "ERROR: VISION returned an empty response"
            else {
                val cleaned = cleanResponse(response)
                if (cleaned.isBlank()) "I couldn't generate a visual answer. Please try again."
                else cleaned
            }
        } catch (e: Exception) {
            "ERROR: ${e.javaClass.simpleName}: ${e.message}"
        }
    }

    /**
     * Keeps model installation inside the same lock as inference/model switching.
     * This prevents a concurrent request from mapping a GGUF while it is replaced.
     */
    fun installOfflineModel(
        context: Context,
        profileId: String,
        onProgress: (OfflineModelInstaller.Component, OfflineModelInstaller.Progress) -> Boolean = { _, _ -> true }
    ): List<File> = synchronized(lock) {
        releaseLoadedModel()
        val normalized = profileId.trim().lowercase(java.util.Locale.ROOT)
        val root = context.applicationContext.getExternalFilesDir("models")
            ?: File(context.applicationContext.filesDir, "models")
        val installer = OfflineModelInstaller(root)
        lastStatus = "INSTALLING: $normalized"
        try {
            val installed = mutableListOf(
                installer.install(normalized, OfflineModelInstaller.Component.MODEL) {
                    onProgress(OfflineModelInstaller.Component.MODEL, it)
                }
            )
            if (normalized == "vision") {
                installed += installer.install(normalized, OfflineModelInstaller.Component.PROJECTOR) {
                    onProgress(OfflineModelInstaller.Component.PROJECTOR, it)
                }
            }
            lastStatus = "INSTALLED: $normalized"
            installed
        } catch (error: Exception) {
            lastStatus = "INSTALL ERROR: ${error.message ?: error.javaClass.simpleName}"
            throw error
        }
    }

    /** Prevents inference from racing with removal of the currently mapped model. */
    fun removeOfflineModel(context: Context, profileId: String): List<File> = synchronized(lock) {
        val normalized = profileId.trim().lowercase(java.util.Locale.ROOT)
        if (loadedProfileId == normalized) releaseLoadedModel()
        val root = context.applicationContext.getExternalFilesDir("models")
            ?: File(context.applicationContext.filesDir, "models")
        val removed = OfflineModelInstaller(root).remove(normalized)
        if (loadedProfileId == null) lastStatus = "MODEL FILES UPDATED: $normalized"
        removed
    }

    fun unload(): String = synchronized(lock) {
        try {
            brain?.unload()
            brain = null
            loadedModelPath = null
            loadedProjectorPath = null
            loadedProfileId = null
            lastStatus = "UNLOADED"
            "UNLOADED: Model resources released"
        } catch (e: Exception) {
            lastStatus = "ERROR: ${e.javaClass.simpleName}: ${e.message}"
            lastStatus
        }
    }
}
