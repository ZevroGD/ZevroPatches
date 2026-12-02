package app.template.patches.duolingo

import app.morphe.patcher.patch.loadPatchesFromJar
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MppBundleLoaderTest {
    @Test
    fun `built bundles are discovered and contain valid unique patches`() {
        val bundleDirectory = File(
            requireNotNull(System.getProperty("mpp.bundle.dir")) {
                "Gradle must provide the absolute .mpp output directory"
            },
        )
        val bundleFiles = bundleDirectory
            .listFiles { file -> file.isFile && file.extension == "mpp" }
            .orEmpty()

        assertTrue(
            bundleFiles.isNotEmpty(),
            "Expected at least one built .mpp bundle in ${bundleDirectory.absolutePath}",
        )

        // Discover patches from every generated bundle. The test deliberately
        // does not maintain a hardcoded patch count or list of patch names.
        val loadedPatches = loadPatchesFromJar(bundleFiles.toSet())

        assertTrue(
            loadedPatches.isNotEmpty(),
            "Morphe did not discover any patches from the generated bundle(s)",
        )

        val patchNames = loadedPatches.map { it.name }
        assertTrue(
            patchNames.all { it.isNotBlank() },
            "Every discovered patch must have a non-blank name",
        )
        assertEquals(
            patchNames.size,
            patchNames.toSet().size,
            "Patch names must be unique across the generated bundle(s)",
        )

        loadedPatches.forEach { patch ->
            assertNotNull(patch.description, "Patch '${patch.name}' must have a description")
            assertTrue(
                patch.description.isNotBlank(),
                "Patch '${patch.name}' must have a non-blank description",
            )
        }
    }
}
