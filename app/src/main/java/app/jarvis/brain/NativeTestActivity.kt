package app.jarvis.brain

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.ScrollView
import android.widget.TextView

/**
 * Development-only on-device model benchmark screen.
 * Launched explicitly; it does not change the VELOCITY home or chat UI.
 */
class NativeTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val output = TextView(this).apply {
            textSize = 15f
            gravity = Gravity.START
            setPadding(28, 28, 28, 28)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(12, 16, 24))
            text = "VELOCITY SPECIALIST BRAIN BENCHMARK\n\nPreparing tests..."
        }

        setContentView(ScrollView(this).apply { addView(output) })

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
                        appendLine("\n----------------------------------------\n")
                    }

                    appendLine("Benchmark run finished.")
                    appendLine("PSS values are snapshots, not peak RAM.")
                    appendLine("A completed run does not prove answer quality; review each output.")
                }
            }

            runOnUiThread {
                output.text = result.getOrElse { error ->
                    "VELOCITY SPECIALIST BRAIN BENCHMARK\n\nFAILED\n\n" +
                        "${error.javaClass.simpleName}: ${error.message}"
                }
            }
        }.start()
    }
}
