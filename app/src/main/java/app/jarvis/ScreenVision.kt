package app.jarvis

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Display
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.android.gms.tasks.Tasks
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/** On-device screenshot processing. Screen pixels and recognised text are never uploaded. */
internal object ScreenVision {
    data class TextTarget(
        val text: String,
        val bounds: Rect,
        /** Full OCR context is retained so a harmless-looking button on a sensitive screen is refused. */
        val screenText: String,
    )

    fun captureText(service: AccessibilityService, timeoutMs: Long = 1_800): String? =
        recognise(service, timeoutMs)?.joinToString("\n") { it.text }?.take(2_500)

    /**
     * Captures a bounded JPEG for the locally installed VISION model.
     * The caller must keep inference on-device; this method never performs network I/O.
     */
    fun captureImageBytes(service: AccessibilityService, timeoutMs: Long = 2_200): ByteArray? {
        val finished = CountDownLatch(1)
        var encoded: ByteArray? = null
        val callbackExecutor = Executor { command -> Thread(command, "velocity-screen-image").start() }
        Handler(Looper.getMainLooper()).post {
            try {
                service.takeScreenshot(Display.DEFAULT_DISPLAY, callbackExecutor,
                    object : AccessibilityService.TakeScreenshotCallback {
                        override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                            val bitmap = try {
                                val hardwareBitmap = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                                val softwareBitmap = hardwareBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                                hardwareBitmap?.recycle()
                                softwareBitmap
                            } catch (_: Exception) {
                                null
                            } finally {
                                result.hardwareBuffer.close()
                            }
                            if (bitmap == null) {
                                finished.countDown()
                                return
                            }
                            try {
                                ByteArrayOutputStream().use { output ->
                                    if (bitmap.compress(Bitmap.CompressFormat.JPEG, 72, output)) {
                                        val bytes = output.toByteArray()
                                        if (bytes.isNotEmpty() && bytes.size <= 5 * 1024 * 1024) encoded = bytes
                                    }
                                }
                            } catch (_: Exception) {
                                encoded = null
                            } finally {
                                bitmap.recycle()
                                finished.countDown()
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            finished.countDown()
                        }
                    })
            } catch (_: Exception) {
                finished.countDown()
            }
        }
        return if (finished.await(timeoutMs, TimeUnit.MILLISECONDS)) encoded else null
    }

    /** Returns a target only when exactly one current-screen text line matches the requested label. */
    fun findUniqueText(service: AccessibilityService, label: String, timeoutMs: Long = 1_800): TextTarget? {
        val wanted = normalise(label)
        if (wanted.isBlank()) return null
        val lines = recognise(service, timeoutMs).orEmpty()
        val screenText = lines.joinToString("\n") { it.text }.take(2_500)
        val matches = lines.filter { normalise(it.text) == wanted }
        return matches.singleOrNull()?.let { TextTarget(it.text, Rect(it.bounds), screenText) }
    }

    private fun normalise(value: String) = value.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun recognise(service: AccessibilityService, timeoutMs: Long): List<RawLine>? {
        val finished = CountDownLatch(1)
        var recognised: List<RawLine>? = null
        val callbackExecutor = Executor { command -> Thread(command, "velocity-screen-ocr").start() }
        Handler(Looper.getMainLooper()).post {
            try {
                service.takeScreenshot(Display.DEFAULT_DISPLAY, callbackExecutor,
                    object : AccessibilityService.TakeScreenshotCallback {
                        override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                            // Copy while the screenshot HardwareBuffer is still open; ML Kit uses
                            // the independent software bitmap after the buffer is closed.
                            val bitmap = try {
                                val hardwareBitmap = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                                val softwareBitmap = hardwareBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                                hardwareBitmap?.recycle()
                                softwareBitmap
                            } catch (_: Exception) {
                                null
                            } finally {
                                result.hardwareBuffer.close()
                            }
                            if (bitmap == null) {
                                finished.countDown()
                                return
                            }
                            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                            try {
                                val vision = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)), timeoutMs, TimeUnit.MILLISECONDS)
                                recognised = vision.textBlocks.flatMap { block ->
                                    block.lines.mapNotNull { line ->
                                        val text = line.text.trim()
                                        val bounds = line.boundingBox
                                        if (text.isNotBlank() && bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                                            RawLine(text, Rect(bounds))
                                        } else null
                                    }
                                }
                            } catch (_: Exception) {
                                recognised = null
                            } finally {
                                recognizer.close()
                                bitmap.recycle()
                                finished.countDown()
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            finished.countDown()
                        }
                    })
            } catch (_: Exception) {
                finished.countDown()
            }
        }
        return if (finished.await(timeoutMs, TimeUnit.MILLISECONDS)) recognised else null
    }

    private data class RawLine(val text: String, val bounds: Rect)
}
