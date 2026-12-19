package app.jarvis.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SpecialistModelRegistryTest {
    @Test
    fun registersEveryAiIdentity() {
        val ids = SpecialistModelRegistry.all().map { it.profileId }.toSet()
        assertEquals(setOf("jarvis", "ultron", "edith", "friday", "ava", "vision"), ids)
    }

    @Test
    fun generalSpecialistsShareOneModelFile() {
        val generalIds = listOf("jarvis", "ultron", "edith", "ava")
        val paths = generalIds.map { SpecialistModelRegistry.forProfile(it).relativePath }.toSet()
        assertEquals(setOf(SpecialistModelRegistry.GENERAL_CANDIDATE), paths)
    }

    @Test
    fun fridayUsesSeparateCodingCandidate() {
        val friday = SpecialistModelRegistry.forProfile("friday")
        assertEquals(SpecialistModelRegistry.CODING_CANDIDATE, friday.relativePath)
        assertNotEquals(SpecialistModelRegistry.GENERAL_CANDIDATE, friday.relativePath)
    }

    @Test
    fun visionRemainsMarkedAsMultimodal() {
        assertEquals(
            SpecialistModelRegistry.Modality.VISION,
            SpecialistModelRegistry.forProfile("vision").modality
        )
    }

    @Test
    fun unknownIdentityUsesJarvisConfiguration() {
        assertEquals(
            SpecialistModelRegistry.forProfile("jarvis").relativePath,
            SpecialistModelRegistry.forProfile("unknown").relativePath
        )
    }
}
