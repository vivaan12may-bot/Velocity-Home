package app.jarvis.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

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
                assertTrue(asset.expectedBytes == null || asset.expectedBytes > 0L)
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
        val root = Files.createTempDirectory("velocity-models-test").toFile()
        val installer = OfflineModelInstaller(root)
        try {
            installer.install("unknown")
            throw AssertionError("Unknown profile should be rejected")
        } catch (_: IllegalArgumentException) {
        }
        try {
            installer.install("jarvis", OfflineModelInstaller.Component.PROJECTOR)
            throw AssertionError("Text-only profile should not have a projector")
        } catch (_: IllegalArgumentException) {
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun installerReportsMissingModelsAsNotInstalled() {
        val root = Files.createTempDirectory("velocity-models-missing").toFile()
        try {
            val installer = OfflineModelInstaller(root)
            assertFalse(installer.isInstalled("jarvis"))
            assertFalse(installer.isInstalled("vision", OfflineModelInstaller.Component.PROJECTOR))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun installerRejectsPresentButCorruptedModelFiles() {
        val root = Files.createTempDirectory("velocity-models-corrupt").toFile()
        try {
            val target = root.resolve(OfflineModelCatalog.forProfile("jarvis").model.relativePath)
            target.parentFile.mkdirs()
            target.writeText("not a real GGUF model")
            assertFalse(OfflineModelInstaller(root).isInstalled("jarvis"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun removeDeletesOnlyTheSelectedSpecialistsModelAndPartialFiles() {
        val root = Files.createTempDirectory("velocity-models-remove").toFile()
        try {
            val jarvis = OfflineModelCatalog.forProfile("jarvis").model.relativePath
            val vision = OfflineModelCatalog.forProfile("vision").model.relativePath
            root.resolve(jarvis).apply { parentFile.mkdirs(); writeText("jarvis model") }
            root.resolve(jarvis + ".part").writeText("partial")
            root.resolve(vision).apply { parentFile.mkdirs(); writeText("vision model") }

            OfflineModelInstaller(root).remove("jarvis")

            assertFalse(root.resolve(jarvis).exists())
            assertFalse(root.resolve(jarvis + ".part").exists())
            assertTrue(root.resolve(vision).isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun installedBytesExcludesResumablePartialDownloads() {
        val root = Files.createTempDirectory("velocity-models-size").toFile()
        try {
            root.resolve("installed.gguf").writeBytes(ByteArray(123))
            root.resolve("pending.gguf.part").writeBytes(ByteArray(456))
            root.resolve("vision").mkdirs()
            root.resolve("vision/projector.gguf").writeBytes(ByteArray(77))
            assertEquals(200L, OfflineModelInstaller(root).installedBytes())
        } finally {
            root.deleteRecursively()
        }
    }
}
