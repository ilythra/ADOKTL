package com.adoktl.resources

import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ResourcePackManagerTest {

    @Test
    fun baseInstallOverrideAndClearWorkEndToEnd() {
        val prevTestAssets = System.getProperty("adoktl.testAssetsDir")
        val prevTestI18n = System.getProperty("adoktl.testI18nDir")
        System.clearProperty("adoktl.testAssetsDir")
        System.clearProperty("adoktl.testI18nDir")

        val tempRoot = File(System.getProperty("java.io.tmpdir"), "adoktl_res_test_${System.nanoTime()}")
        val archiveFile = File(tempRoot, "test_pack.adoktl.xz")
        val corruptFile = File(tempRoot, "bad.adoktl.xz")
        try {
            tempRoot.mkdirs()
            val redBytes = byteArrayOf(1, 2, 3, 4, 5)
            val blueBytes = byteArrayOf(9, 8, 7, 6)
            val zhXml = """<resources><string name="open_level">测试打开谱面</string></resources>""".toByteArray()
            val manifest = """{"format":"adoktl-resources","version":"2.6.5-beta2","fileCount":3}""".toByteArray()

            writeTarXz(
                archiveFile,
                listOf(
                    "manifest.json" to manifest,
                    "assets/planets/planet_red.png" to redBytes,
                    "assets/planets/planet_blue.png" to blueBytes,
                    "i18n/values-zh-rCN/strings.xml" to zhXml
                )
            )
            corruptFile.writeText("<html>not an xz archive</html>")

            ResourcePackManager.configureRootDir(File(tempRoot, "store"))
            val initial = ResourcePackManager.refreshState()
            assertFalse(initial.isReady)
            assertEquals(ResourceSource.NONE, initial.source)

            assertFailsWith<InvalidResourcePackException> {
                ResourcePackManager.installFromLocalPath(corruptFile.absolutePath)
            }

            val installed = ResourcePackManager.installFromLocalPath(archiveFile.absolutePath)
            assertTrue(installed.isReady)
            assertEquals(ResourceSource.EXTERNAL, installed.source)
            assertEquals("2.6.5-beta2", installed.versionTag)
            assertEquals(listOf("zh-CN"), installed.availableLanguages)
            assertContentEquals(redBytes, ResourcePackManager.openAssetBytes("assets/planets/planet_red.png"))
            assertEquals("测试打开谱面", ResourcePackManager.loadI18nStrings("values-zh-rCN")["open_level"])
            assertTrue(ResourcePackManager.loadI18nStrings("values").isEmpty())

            val multiLangArchive = File(tempRoot, "multi_lang_pack.adoktl.xz")
            writeTarXz(
                multiLangArchive,
                listOf(
                    "manifest.json" to manifest,
                    "assets/planets/planet_red.png" to redBytes,
                    "assets/planets/planet_blue.png" to blueBytes,
                    "i18n/values/strings.xml" to """<resources><string name="open_level">Open Level</string></resources>""".toByteArray(),
                    "i18n/values-zh-rCN/strings.xml" to zhXml,
                    "i18n/values-ja/strings.xml" to """<resources><string name="open_level">譜面を開く</string></resources>""".toByteArray()
                )
            )
            val multiInstalled = ResourcePackManager.installFromLocalPath(multiLangArchive.absolutePath)
            assertEquals(listOf("en", "zh-CN", "ja"), multiInstalled.availableLanguages)
            assertEquals("譜面を開く", ResourcePackManager.loadI18nStrings("values-ja")["open_level"])

            val cleared = ResourcePackManager.clearExternalOverride()
            assertFalse(cleared.hasExternalOverride)
            assertEquals(ResourceSource.NONE, cleared.source)
        } finally {
            if (prevTestAssets != null) System.setProperty("adoktl.testAssetsDir", prevTestAssets)
            if (prevTestI18n != null) System.setProperty("adoktl.testI18nDir", prevTestI18n)
            tempRoot.deleteRecursively()
        }
    }

    private fun writeTarXz(outFile: File, entries: List<Pair<String, ByteArray>>) {
        val tarOut = ByteArrayOutputStream()
        for ((name, data) in entries) {
            val header = ByteArray(512)
            val nb = name.toByteArray(Charsets.UTF_8)
            System.arraycopy(nb, 0, header, 0, nb.size)
            System.arraycopy("0000644\u0000".toByteArray(), 0, header, 100, 8)
            System.arraycopy("0000000\u0000".toByteArray(), 0, header, 108, 8)
            System.arraycopy("0000000\u0000".toByteArray(), 0, header, 116, 8)
            val sz = data.size.toLong().toString(8).padStart(11, '0') + "\u0000"
            System.arraycopy(sz.toByteArray(), 0, header, 124, 12)
            System.arraycopy("00000000000\u0000".toByteArray(), 0, header, 136, 12)
            for (i in 148 until 156) header[i] = ' '.code.toByte()
            header[156] = '0'.code.toByte()
            System.arraycopy("ustar\u000000".toByteArray(), 0, header, 257, 8)
            var sum = 0
            for (b in header) sum += (b.toInt() and 0xFF)
            val sumStr = sum.toString(8).padStart(6, '0') + "\u0000 "
            System.arraycopy(sumStr.toByteArray(), 0, header, 148, 8)
            tarOut.write(header)
            tarOut.write(data)
            val rem = data.size % 512
            if (rem != 0) tarOut.write(ByteArray(512 - rem))
        }
        tarOut.write(ByteArray(1024))
        FileOutputStream(outFile).use { fos ->
            XZOutputStream(fos, LZMA2Options(1)).use { xzs ->
                xzs.write(tarOut.toByteArray())
            }
        }
    }
}
