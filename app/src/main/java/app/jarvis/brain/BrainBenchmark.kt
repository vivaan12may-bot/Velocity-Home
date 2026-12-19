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
        val pssBeforeLoadKb: Int,
        val pssAfterLoadKb: Int,
        val pssAfterGenerationKb: Int,
        val outputLength: Int,
        val succeeded: Boolean,
        val outputPreview: String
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
