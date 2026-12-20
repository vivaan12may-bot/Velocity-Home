package app.jarvis.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SpecialistModelRegistryTest {
    @Test
    fun registersEveryAiIdentity() {
        val ids = SpecialistModelRegistry.all().map { it.profileId }.toSet()
        assertEquals(setOf("jarvis", "ultron", "edith", "friday", "ava", "vision"), ids)
    }

    @Test
    fun everyIdentityHasDifferentOfflineModelWeights() {
        val paths = SpecialistModelRegistry.all().map { it.relativePath }
        assertEquals(6, paths.toSet().size)
    }

    @Test
    fun everyIdentityHasDifferentOnlineModelId() {
        val modelIds = SpecialistModelRegistry.all().map { it.onlineModelId }
        assertEquals(6, modelIds.toSet().size)
    }

    @Test
    fun jarvisKeepsTheExistingOfflineBaseline() {
        assertEquals(
            SpecialistModelRegistry.BASELINE_MODEL,
            SpecialistModelRegistry.forProfile("jarvis").relativePath
        )
    }

    @Test
    fun fridayUsesDedicatedCodingModel() {
        val friday = SpecialistModelRegistry.forProfile("friday")
        assertEquals(SpecialistModelRegistry.CODING_CANDIDATE, friday.relativePath)
        assertNotEquals(SpecialistModelRegistry.BASELINE_MODEL, friday.relativePath)
    }

    @Test
    fun visionHasItsOwnModelAndProjector() {
        val vision = SpecialistModelRegistry.forProfile("vision")
        assertEquals(SpecialistModelRegistry.Modality.VISION, vision.modality)
        assertEquals(SpecialistModelRegistry.VISION_MODEL, vision.relativePath)
        assertEquals(SpecialistModelRegistry.VISION_PROJECTOR, vision.projectorRelativePath)
        assertNotNull(vision.onlineModelId)
    }

    @Test
    fun unknownIdentityIsRejectedInsteadOfReceivingJarvisModel() {
        assertThrows(IllegalArgumentException::class.java) {
            SpecialistModelRegistry.forProfile("unknown")
        }
    }
    @Test
    fun everyProfileMapsToItsDedicatedOnlineGatewayModel() {
        val expected = mapOf(
            "jarvis" to "google/gemini-3.6-flash",
            "ultron" to "deepseek/deepseek-v4.1-flash-1214",
            "friday" to "anthropic/claude-sonnet-5.5",
            "ava" to "google/gemini-3.5-flash-lite",
            "edith" to "deepseek/deepseek-v4.1-flash-1017",
            "vision" to "qwen/qwen3.7-flash"
        )
        assertEquals(expected, SpecialistModelRegistry.all().associate { it.profileId to it.onlineModelId })
    }

}
