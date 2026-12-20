package app.jarvis.brain

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.ByteArrayOutputStream

/**
 * Development-only on-device model benchmark screen.
 * It does not change the VELOCITY home or chat UI.
 */
class NativeTestActivity : Activity() {
    private lateinit var output: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        output = TextView(this).apply {
            textSize = 15f
            gravity = Gravity.START
            setPadding(28, 28, 28, 28)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(12, 16, 24))
            text = "VELOCITY SPECIALIST BRAIN BENCHMARK\\n\\nPreparing tests..."
        }

        val chooseVisionImage = Button(this).apply {
            text = "TEST OFFLINE VISION WITH IMAGE"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                startActivityForResult(intent, REQUEST_VISION_IMAGE)
            }
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(12, 16, 24))
            addView(chooseVisionImage, LinearLayout.LayoutParams(-1, -2))
            addView(ScrollView(this@NativeTestActivity).apply {
                addView(output)
            }, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        setContentView(content)

        Thread {
            val result = runCatching {
                val results = BrainBenchmark.run(
                    context = applicationContext,
                    cases = BrainBenchmark.standardSuite()
                )
                buildString {
                    appendLine("VELOCITY SPECIALIST BRAIN BENCHMARK")
                    appendLine("Text-only suite · one model loaded at a time")
                    appendLine("")

                    results.forEach { item ->
                        appendLine("CASE: ${item.caseId}")
                        appendLine("PROFILE: ${item.profileId}")
                        appendLine("STATUS: ${item.modelStatus}")
                        appendLine("LOAD: ${item.loadTimeMs} ms")
                        appendLine("GENERATION: ${item.generationTimeMs} ms")
                        appendLine("PSS before load: ${item.pssBeforeLoadKb} KB")
                        appendLine("PSS after load: ${item.pssAfterLoadKb} KB")
                        appendLine("PSS after generation: ${item.pssAfterGenerationKb} KB")
                        appendLine("OUTPUT CHARS: ${item.outputLength}")
                        appendLine("RESULT: ${if (item.succeeded) "COMPLETED" else "FAILED"}")
                        appendLine("OUTPUT PREVIEW:")
                        appendLine(item.outputPreview.ifBlank { "(no output)" })
                        appendLine("\\n----------------------------------------\\n")
                    }

                    appendLine("Benchmark run finished.")
                    appendLine("PSS values are snapshots, not peak RAM.")
                    appendLine("A completed run does not prove answer quality; review each output.")
                    appendLine("")
                    appendLine("VISION IMAGE TEST: choose an image above to test the installed local VISION GGUF + projector.")
                }
            }

            runOnUiThread {
                output.text = result.getOrElse { error ->
                    "VELOCITY SPECIALIST BRAIN BENCHMARK\\n\\nFAILED\\n\\n" +
                        "${error.javaClass.simpleName}: ${error.message}"
                }
            }
        }.start()
    }

    @Deprecated("Development test screen uses the legacy activity result contract.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_VISION_IMAGE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return

        output.text = "OFFLINE VISION IMAGE TEST\\n\\nPreparing image..."
        Thread {
            val result = runCatching {
                val imageBytes = encodeVisionImage(uri)
                val prompt = "<|im_start|>system\\nYou are VISION, a visual understanding assistant. Describe only what is visibly supported by the image.\\n<|im_end|>\\n" +
                    "<|im_start|>user\\nDescribe the main objects, scene and any clearly readable text in this image.\\n<|im_end|>\\n" +
                    "<|im_start|>assistant\\n"

                val response = LocalBrain.generateImage(
                    context = applicationContext,
                    prompt = prompt,
                    profileId = "vision",
                    imageData = imageBytes,
                    maxTokens = 160,
                    temperature = 0.4f,
                    topP = 0.9f
                )
                buildString {
                    appendLine("OFFLINE VISION IMAGE TEST")
                    appendLine("IMAGE BYTES: ${imageBytes.size}")
                    appendLine("MODEL STATUS: ${LocalBrain.status()}")
                    appendLine("RESULT: ${if (response.startsWith("ERROR:", ignoreCase = true)) "FAILED" else "RESPONSE RECEIVED"}")
                    appendLine("")
                    appendLine(response)
                }
            }.getOrElse { error ->
                "OFFLINE VISION IMAGE TEST\\n\\nFAILED\\n\\n${error.javaClass.simpleName}: ${error.message}"
            }

            runOnUiThread { output.text = result }
        }.start()
    }

    private fun encodeVisionImage(uri: Uri): ByteArray {
        val source = ImageDecoder.createSource(contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height).coerceAtLeast(1)
            val scale = minOf(1f, 1280f / longest)
            decoder.setTargetSize(
                (info.size.width * scale).coerceAtLeast(1f).toInt(),
                (info.size.height * scale).coerceAtLeast(1f).toInt()
            )
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
            decoder.isMutableRequired = false
        }

        try {
            for (quality in listOf(82, 72, 62, 52)) {
                val bytes = ByteArrayOutputStream().use { stream ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)) {
                        "VISION image compression failed"
                    }
                    stream.toByteArray()
                }
                if (bytes.size <= MAX_IMAGE_BYTES) return bytes
            }
            error("VISION image remains larger than the 5 MB native input limit")
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        private const val REQUEST_VISION_IMAGE = 7104
        private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    }
}
