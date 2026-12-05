package app.jarvis.brain

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.TextView
import java.io.File

class NativeTestActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val output = TextView(this).apply {
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(12, 16, 24))
            text = "JARVIS\n\nPreparing offline AI test..."
        }

        setContentView(output)

        Thread {
            val result = runCatching {
                val brain = NativeBrain()

                val modelFile = File(
                    getExternalFilesDir("models"),
                    "qwen2.5-1.5b-instruct-q4_k_m.gguf"
                )

                if (!modelFile.exists() || modelFile.length() == 0L) {
                    error("Model file missing:\n${modelFile.absolutePath}")
                }

                val startLoad = System.currentTimeMillis()

                val loadResult = brain.loadModel(
                    modelPath = modelFile.absolutePath,
                    contextSize = 1024,
                    threads = 2
                )

                val loadTime = System.currentTimeMillis() - startLoad

                if (loadResult.startsWith("ERROR")) {
                    error(loadResult)
                }

                val prompt = """
                    <|im_start|>system
                    You are JARVIS, a helpful offline AI assistant.
                    Answer briefly and clearly.
                    <|im_end|>
                    <|im_start|>user
                    Say hello and confirm that you are running locally without internet.
                    <|im_end|>
                    <|im_start|>assistant
                """.trimIndent()

                val startGenerate = System.currentTimeMillis()

                val response = brain.generate(
                    prompt = prompt,
                    maxTokens = 64,
                    temperature = 0.7f,
                    topP = 0.9f
                )

                val generateTime = System.currentTimeMillis() - startGenerate

                if (response.startsWith("ERROR")) {
                    error(response)
                }

                """
                    JARVIS OFFLINE AI TEST

                    MODEL LOAD: SUCCESS

                    Model:
                    ${modelFile.name}

                    Load time:
                    ${loadTime / 1000.0}s

                    GENERATION: SUCCESS

                    Response:
                    $response

                    Generation time:
                    ${generateTime / 1000.0}s

                    LOCAL INFERENCE TEST PASSED
                """.trimIndent()
            }

            runOnUiThread {
                if (result.isSuccess) {
                    output.text = result.getOrThrow()
                } else {
                    output.text = """
                        JARVIS OFFLINE AI TEST

                        FAILED

                        ${result.exceptionOrNull()?.javaClass?.simpleName}

                        ${result.exceptionOrNull()?.message}
                    """.trimIndent()
                }
            }
        }.start()
    }
}
