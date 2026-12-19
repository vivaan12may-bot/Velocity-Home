package app.jarvis.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SpecialistModelRegistryTest {
    @Test
    fun registersEveryAiIdentity() {
        val ids = SpecialistModelRegistry.all().map { it.profileId }.toSet()
        assertEquals(setOf("jarvis", "ultron", "edith", "friday", "ava", "vision"), ids)
    }

    @Test
    fun mapsTextSpecialistsToSeparateModelLocations() {
        val ids = listOf("ultron", "edith", "friday", "ava")
        val paths = ids.map { SpecialistModelRegistry.forProfile(it).relativePath }
        assertEquals(4, paths.distinct().size)
        paths.forEach { assertNotNull(it) }
    }

    @Test
    fun keepsVisionMarkedAsMultimodal() {
        assertEquals(
            SpecialistModelRegistry.Modality.VISION,
            SpecialistModelRegistry.forProfile("vision").modality
        )
    }

    @Test
    fun unknownIdentityUsesJarvisBaselineConfiguration() {
        assertEquals(
            SpecialistModelRegistry.BASELINE_MODEL,
            SpecialistModelRegistry.forProfile("unknown").relativePath
        )
    }
}
