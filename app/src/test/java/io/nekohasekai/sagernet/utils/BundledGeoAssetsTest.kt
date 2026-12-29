package io.nekohasekai.sagernet.utils

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPInputStream

class BundledGeoAssetsTest {
    @Test fun installsRealBundledAssetsAndPreservesCustomFiles() {
        val directory = Files.createTempDirectory("geo-assets-test").toFile()
        val assets = File("src/main/assets")
        fun assertInstalled(name: String) {
            val bundle = File(assets, "sing-box/$name.db.bundle")
            val expected = GZIPInputStream(bundle.inputStream()).use { it.readBytes() }
            assertTrue(expected.isNotEmpty())
            assertArrayEquals(expected, File(directory, "$name.db").readBytes())
            assertEquals(File(assets, "sing-box/$name.version.txt").readText(),
                File(directory, "$name.version.txt").readText())
        }
        try {
            BundledGeoAssets.ensure(directory) { File(assets, it).inputStream() }
            assertInstalled("geoip")
            assertInstalled("geosite")
            File(directory, "geoip.db").writeText("custom")
            File(directory, "geosite.db").writeBytes(byteArrayOf())
            BundledGeoAssets.ensure(directory) { File(assets, it).inputStream() }
            assertEquals("custom", File(directory, "geoip.db").readText())
            assertInstalled("geosite")
            assertFalse(File(directory, "geosite.db.installing").exists())
        } finally { directory.deleteRecursively() }
    }
}
