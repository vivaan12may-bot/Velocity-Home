package app.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractionIntelligenceTest {

    @Test
    fun detectsFrustrationAndRecommendsCalmTroubleshooting() {
        val result = InteractionIntelligence.understand("BROOO it is not working again!!")
        assertEquals(InteractionIntelligence.MoodCue.FRUSTRATED, result.mood)
        assertTrue(result.likelyNeeds.contains("one practical next step"))
    }

    @Test
    fun detectsConfusionAndCuriosity() {
        assertEquals(
            InteractionIntelligence.MoodCue.CONFUSED,
            InteractionIntelligence.understand("I don't understand how this works?").mood
        )
        assertEquals(
            InteractionIntelligence.MoodCue.CURIOUS,
            InteractionIntelligence.understand("Teach me how databases work").mood
        )
    }

    @Test
    fun detectsUrgencyAndExcitement() {
        assertEquals(
            InteractionIntelligence.MoodCue.URGENT,
            InteractionIntelligence.understand("I need this right now").mood
        )
        assertEquals(
            InteractionIntelligence.MoodCue.EXCITED,
            InteractionIntelligence.understand("YESSS LETS GOOOO!!!").mood
        )
    }

    @Test
    fun assignsDistinctPersonalities() {
        val expectedPhrases = mapOf(
            "jarvis" to "measured, polished",
            "ultron" to "crisp, incisive",
            "edith" to "structured, composed",
            "friday" to "technically fluent",
            "ava" to "warm, lively",
            "vision" to "observant, exact"
        )
        val personalities = expectedPhrases.map { (profile, phrase) ->
            InteractionIntelligence.personalityFor(profile).also {
                assertTrue("$profile personality should contain '$phrase'", it.contains(phrase))
            }
        }
        assertEquals(expectedPhrases.size, personalities.toSet().size)
    }

    @Test
    fun normalizesSpeechWhitespaceWithoutChangingWords() {
        assertEquals(
            "Call Friday and open the project",
            SpeechUnderstanding.normalize("  Call   Friday\n and open the project  ")
        )
    }
}
