package app.jarvis.brain

import android.content.Context
import android.os.Debug
import android.os.SystemClock

/**
 * Lightweight on-device benchmark runner for development builds.
 *
 * Run this from a worker thread: model loading and generation are blocking.
 * PSS values are process snapshots, not peak-memory measurements.
 */
object BrainBenchmark {
    data class Case(
        val id: String,
        val profileId: String,
        val prompt: String,
        val maxTokens: Int = 128
    )

    data class Result(
        val caseId: String,
        val profileId: String,
        val modelStatus: String,
        val loadTimeMs: Long,
        val generationTimeMs: Long,
        val pssBeforeLoadKb: Long,
        val pssAfterLoadKb: Long,
        val pssAfterGenerationKb: Long,
        val outputLength: Int,
        val succeeded: Boolean,
        val outputPreview: String
    )

    private fun chatPrompt(system: String, user: String): String =
        "<|im_start|>system\n$system<|im_end|>\n" +
            "<|im_start|>user\n$user<|im_end|>\n" +
            "<|im_start|>assistant\n"

    /** A repeatable text-only suite; image-based VISION checks use the dedicated chat image path. */
    fun standardSuite(): List<Case> = listOf(
        Case(
            id = "jarvis-logic",
            profileId = "jarvis",
            prompt = chatPrompt(
                "You are a careful assistant. Show a concise check of your answer.",
                "A project has 3 stages. Stage B starts only after A finishes. Stage C starts only after B. A takes 2 days, B takes 5 days, and C takes 3 days. How many days total, and which stage finishes on day 7?"
            )
        ),
        Case(
            id = "ultron-evidence",
            profileId = "ultron",
            prompt = chatPrompt(
                "You are an evidence analyst. Use only the supplied passage and do not invent sources.",
                "Passage: The pilot included 40 participants. 28 completed the programme. The report says satisfaction was high but gives no percentage. Identify three facts supported by the passage and one claim that cannot be quantified."
            )
        ),
        Case(
            id = "edith-planning",
            profileId = "edith",
            prompt = chatPrompt(
                "You are a planning specialist. Respect every dependency and deadline.",
                "Plan tasks A, B and C across five days. A takes 1 day. B takes 2 days and depends on A. C takes 1 day and depends on B. Include the earliest finish day and explain the dependency chain."
            )
        ),
        Case(
            id = "friday-kotlin",
            profileId = "friday",
            prompt = chatPrompt(
                "You are FRIDAY, a Kotlin engineering specialist. Give compilable Kotlin and one unit test.",
                "Write a Kotlin function that returns the largest integer in a non-empty List<Int>. Explain how it handles negative numbers and provide one JUnit test."
            )
        ),
        Case(
            id = "ava-teaching",
            profileId = "ava",
            prompt = chatPrompt(
                "You are AVA, a patient learning specialist. Explain concepts before terminology.",
                "Teach a beginner the difference between a variable and a constant. Use one simple analogy and finish with one short practice question and its answer."
            )
        )
    )

    fun run(context: Context, cases: List<Case>): List<Result> {
        require(cases.isNotEmpty()) { "At least one benchmark case is required." }

        return cases.map { testCase ->
            val pssBefore = Debug.getPss()
            val loadStart = SystemClock.elapsedRealtime()
            val status = LocalBrain.initialize(context, testCase.profileId)
            val loadTime = SystemClock.elapsedRealtime() - loadStart
            val pssLoaded = Debug.getPss()

            if (status.startsWith("ERROR", ignoreCase = true)) {
                Result(
                    caseId = testCase.id,
                    profileId = testCase.profileId,
                    modelStatus = status,
                    loadTimeMs = loadTime,
                    generationTimeMs = 0L,
                    pssBeforeLoadKb = pssBefore,
                    pssAfterLoadKb = pssLoaded,
                    pssAfterGenerationKb = pssLoaded,
                    outputLength = 0,
                    succeeded = false,
                    outputPreview = ""
                )
            } else {
                val generationStart = SystemClock.elapsedRealtime()
                val output = LocalBrain.generate(
                    context = context,
                    prompt = testCase.prompt,
                    profileId = testCase.profileId,
                    maxTokens = testCase.maxTokens
                )
                val generationTime = SystemClock.elapsedRealtime() - generationStart
                val pssAfter = Debug.getPss()
                Result(
                    caseId = testCase.id,
                    profileId = testCase.profileId,
                    modelStatus = status,
                    loadTimeMs = loadTime,
                    generationTimeMs = generationTime,
                    pssBeforeLoadKb = pssBefore,
                    pssAfterLoadKb = pssLoaded,
                    pssAfterGenerationKb = pssAfter,
                    outputLength = output.length,
                    succeeded = !output.startsWith("ERROR", ignoreCase = true),
                    outputPreview = output.take(400)
                )
            }
        }
    }
}
