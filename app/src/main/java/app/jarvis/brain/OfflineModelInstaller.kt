package app.jarvis.brain

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Explicit, single-file-at-a-time offline model installer.
 *
 * Downloads are resumable, written to a .part file, SHA-256 verified, and only
 * then atomically moved into LocalBrain's model directory. No model is fetched
 * automatically at app startup or when switching specialists.
 */
class OfflineModelInstaller(private val modelsDirectory: File) {
    enum class Component { MODEL, PROJECTOR }

    data class Progress(val downloadedBytes: Long, val totalBytes: Long?)

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val BUFFER_SIZE = 64 * 1024
        private const val DISK_SAFETY_MARGIN = 64L * 1024L * 1024L
        private val globalInstallLock = Any()
    }

    fun install(
        profileId: String,
        component: Component = Component.MODEL,
        onProgress: (Progress) -> Boolean = { true }
    ): File = synchronized(globalInstallLock) {
        val profile = profileId.trim().lowercase(java.util.Locale.ROOT)
        val registered = OfflineModelCatalog.forProfile(profile)
        val asset = when (component) {
            Component.MODEL -> registered.model
            Component.PROJECTOR -> registered.projector
                ?: throw IllegalArgumentException("$profile has no projector asset")
        }
        require(isSafeRelativePath(asset.relativePath)) { "Unsafe model path" }
        require(asset.downloadUrl.startsWith("https://huggingface.co/")) {
            "Only approved HTTPS model sources are allowed"
        }
        require(asset.sha256.matches(Regex("[a-fA-F0-9]{64}"))) { "Invalid SHA-256" }

        val target = File(modelsDirectory, asset.relativePath)
        val parent = target.parentFile ?: throw IllegalStateException("Model target has no parent")
        check(parent.mkdirs() || parent.isDirectory) { "Cannot create model directory" }

        if (target.isFile && target.length() > 0L &&
            sha256(target).equals(asset.sha256, ignoreCase = true)
        ) return target

        val partial = File(parent, target.name + ".part")
        var connection: HttpURLConnection? = null
        try {
            var existingBytes = partial.takeIf { it.isFile }?.length() ?: 0L
            connection = openConnection(asset.downloadUrl, existingBytes.takeIf { it > 0L })
            connection.connect()
            checkApprovedConnection(connection)

            var code = connection.responseCode
            // A stale or overlong partial can point beyond the server's current
            // object. Restart once without Range instead of leaving the install stuck at HTTP 416.
            if (code == 416 && existingBytes > 0L) {
                connection.disconnect()
                connection = null
                check(partial.delete()) { "Cannot reset an expired partial model download" }
                existingBytes = 0L
                connection = openConnection(asset.downloadUrl, null)
                connection.connect()
                checkApprovedConnection(connection)
                code = connection.responseCode
            }

            check(code == HttpURLConnection.HTTP_OK || code == HttpURLConnection.HTTP_PARTIAL) {
                "Model server returned HTTP $code"
            }
            val append = existingBytes > 0L && code == HttpURLConnection.HTTP_PARTIAL
            if (append) {
                val range = connection.getHeaderField("Content-Range").orEmpty()
                val rangeStart = Regex("^bytes (\\d+)-").find(range)?.groupValues?.getOrNull(1)?.toLongOrNull()
                check(rangeStart == existingBytes) { "Model server returned an unexpected resume offset" }
            }
            if (!append && partial.exists()) check(partial.delete()) { "Cannot restart partial model download" }

            val startingBytes = if (append) existingBytes else 0L
            val responseBytes = connection.contentLengthLong.takeIf { it >= 0L }
            val totalBytes = asset.expectedBytes ?: responseBytes?.let { it + if (append) existingBytes else 0L }
            val required = totalBytes ?: DISK_SAFETY_MARGIN
            check(parent.usableSpace >= (required - startingBytes).coerceAtLeast(0L) + DISK_SAFETY_MARGIN) {
                "Not enough free storage to install this model"
            }

            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var downloaded = startingBytes
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        if (!onProgress(Progress(downloaded, totalBytes))) {
                            throw InterruptedException("Model download cancelled")
                        }
                    }
                    output.fd.sync()
                }
            }

            if (asset.expectedBytes != null && partial.length() != asset.expectedBytes) {
                partial.delete()
                throw IllegalStateException("Downloaded model size does not match the verified manifest")
            }
            if (!sha256(partial).equals(asset.sha256, ignoreCase = true)) {
                partial.delete()
                throw IllegalStateException("Model SHA-256 verification failed; the partial file was rejected")
            }

            try {
                java.nio.file.Files.move(
                    partial.toPath(),
                    target.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: Exception) {
                check(partial.renameTo(target)) { "Could not move verified model into place" }
            }
            return target
        } finally {
            connection?.disconnect()
        }
    }

    private fun openConnection(url: String, rangeStart: Long?): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "VELOCITY-OfflineModelInstaller/1.0")
            rangeStart?.let { setRequestProperty("Range", "bytes=$it-") }
        }

    private fun checkApprovedConnection(connection: HttpURLConnection) {
        check(connection.url.protocol == "https" && isApprovedHost(connection.url.host)) {
            "Model download redirected to an unapproved host"
        }
    }

    /** Removes only the registered specialist files while serialised with installs and verification. */
    fun remove(profileId: String): List<File> = synchronized(globalInstallLock) {
        val assets = OfflineModelCatalog.forProfile(profileId)
        val registered = buildList {
            add(assets.model)
            assets.projector?.let { add(it) }
        }
        val files = registered.flatMap { asset ->
            require(isSafeRelativePath(asset.relativePath)) { "Unsafe model path" }
            val target = File(modelsDirectory, asset.relativePath)
            listOf(target, File(target.parentFile, target.name + ".part"))
        }
        val failures = files.filter { it.exists() && !it.delete() }
        check(failures.isEmpty()) {
            "Could not remove model files: ${failures.joinToString { it.name }}"
        }
        files.filterNot { it.exists() }
    }

    fun isInstalled(profileId: String, component: Component = Component.MODEL): Boolean =
        synchronized(globalInstallLock) {
            val assets = OfflineModelCatalog.forProfile(profileId)
            val asset = when (component) {
                Component.MODEL -> assets.model
                Component.PROJECTOR -> assets.projector ?: return@synchronized false
            }
            if (!isSafeRelativePath(asset.relativePath)) return@synchronized false
            val file = File(modelsDirectory, asset.relativePath)
            file.isFile && file.length() > 0L &&
                runCatching { sha256(file).equals(asset.sha256, ignoreCase = true) }.getOrDefault(false)
        }

    fun installedBytes(): Long =
        modelsDirectory.walkTopDown().filter { it.isFile && !it.name.endsWith(".part") }
            .sumOf { it.length() }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun isApprovedHost(host: String): Boolean {
        val normalized = host.lowercase(java.util.Locale.ROOT)
        return normalized == "huggingface.co" || normalized.endsWith(".huggingface.co") || normalized.endsWith(".hf.co")
    }

    private fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.startsWith("\\")) return false
        val parts = path.replace('\\', '/').split('/')
        return parts.all { it.isNotBlank() && it != "." && it != ".." } &&
            !path.contains(':')
    }
}
