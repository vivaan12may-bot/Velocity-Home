package app.jarvis.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineModelInstallerTest {
    @Test
    fun catalogContainsAllSixSpecialistsAndVisionProjector() {
        val all = OfflineModelCatalog.all()
        assertEquals(setOf("jarvis", "ultron", "friday", "ava", "edith", "vision"), all.keys)
        assertTrue(all.getValue("vision").projector != null)
        assertTrue(all.filterKeys { it != "vision" }.values.all { it.projector == null })
    }

    @Test
    fun everyCatalogAssetHasHttpsSourceAndSha256() {
        OfflineModelCatalog.all().values.forEach { specialist ->
            (listOf(specialist.model) + listOfNotNull(specialist.projector)).forEach { asset ->
                assertTrue(asset.downloadUrl.startsWith("https://huggingface.co/"))
                assertTrue(asset.sha256.matches(Regex("[a-f0-9]{64}")))
                assertFalse(asset.relativePath.startsWith("/"))
                assertFalse(asset.relativePath.split('/').contains(".."))
            }
        }
    }

    @Test
    fun specialistModelPathsMatchLocalBrainRegistry() {
        OfflineModelCatalog.all().forEach { (profileId, assets) ->
            assertEquals(
                SpecialistModelRegistry.forProfile(profileId).relativePath,
                assets.model.relativePath
            )
            assertEquals(
                SpecialistModelRegistry.forProfile(profileId).projectorRelativePath,
                assets.projector?.relativePath
            )
        }
    }

    @Test
    fun installerRejectsUnknownProfilesAndMissingProjectors() {
        val installer = OfflineModelInstaller(java.io.File("build/test-models"))
        try {
            installer.install("unknown")
            throw AssertionError("Unknown profile should be rejected")
        } catch (_: IllegalArgumentException) {
        }
        try {
            installer.install("jarvis", OfflineModelInstaller.Component.PROJECTOR)
            throw AssertionError("Text-only profile should not have a projector")
        } catch (_: IllegalArgumentException) {
        }
    }
}
