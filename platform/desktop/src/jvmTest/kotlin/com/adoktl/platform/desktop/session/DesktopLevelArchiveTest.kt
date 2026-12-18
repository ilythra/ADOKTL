package com.adoktl.platform.desktop.session

import com.adoktl.level.IlybinParser
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopLevelArchiveTest {

    @Test
    fun zipImporterInspectsMultipleChartsIgnoresMacMetadataAndExtractsSelectedAssets() {
        val tempRoot = Files.createTempDirectory("adoktl-zip-test-").toFile()
        try {
            val zipFile = File(tempRoot, "pack.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                fun put(name: String, data: ByteArray) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(data)
                    zos.closeEntry()
                }
                put("__MACOSX/._level.adofai", "garbage".toByteArray())
                put("main.adofai", """{"settings":{"bpm":120,"songFilename":"a.ogg"},"angleData":[0,0]}""".toByteArray())
                put("sub/alt.adofai", """{"settings":{"bpm":180,"songFilename":"music.ogg","bgImage":"sky.png"},"angleData":[0,90,0],"decorations":[{"floor":0,"eventType":"AddDecoration","decorationImage":"dec/star.png"}]}""".toByteArray())
                put("sub/music.ogg", byteArrayOf(0x4F, 0x67, 0x67, 0x53))
                put("sub/dec/star.png", byteArrayOf(1, 2, 3))
                put("sky.png", byteArrayOf(4, 5, 6))
            }

            val choices = DesktopLevelArchive.inspectZipLevels(zipFile)
            assertEquals(listOf("main.adofai", "sub/alt.adofai"), choices.map { it.entryPath })

            DesktopLevelArchive.openZipChart(zipFile, "sub/alt.adofai").use { ctx ->
                try {
                    assertEquals(180.0, ctx.levelData.settings.bpm, 1e-6)
                    val audio = DesktopLevelArchive.extractZipAudio(ctx, zipFile)
                    assertNotNull(audio)
                    assertTrue(audio.exists())
                    assertEquals("ogg", audio.extension)

                    DesktopLevelArchive.extractZipImages(ctx, zipFile, listOf("dec/star.png", "sky.png"))
                    assertTrue(File(ctx.tempDir, "dec/star.png").isFile)
                    assertTrue(File(ctx.tempDir, "sky.png").isFile)
                } finally {
                    ctx.tempDir.deleteRecursively()
                }
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun ilytxImporterExtractsConcatenatedXzTarAndDecodesLevelWithAssets() {
        val tempRoot = Files.createTempDirectory("adoktl-ilytx-test-").toFile()
        try {
            val ilybin = buildIlybin(
                tileMode = IlybinParser.TILE_MODE_COMPACT,
                directions = listOf(0.0, 90.0, 180.0),
                twirls = longArrayOf(0L, 1L, 1L),
                settingsJson = """{"bpm":150,"songFilename":"track.ogg","bgImage":"wall.png"}""",
                actionsJson = """[]""",
                decorationsJson = """[{"floor":0,"eventType":"AddDecoration","decorationImage":"folder/prop.png"}]"""
            )
            val manifest = """{"format":"ilytx","version":2,"generator":"adojas","created":1,"tileCount":3,"audio":"track.ogg","decor":["folder/prop.png"],"bg":["wall.png"]}""".encodeToByteArray()

            val tarBytes = buildTar(
                listOf(
                    "manifest.json" to manifest,
                    "audio/track.ogg" to byteArrayOf(0x4F, 0x67, 0x67, 0x53),
                    "decor/folder/prop.png" to byteArrayOf(10, 20, 30),
                    "bg/wall.png" to byteArrayOf(40, 50, 60),
                    "level.ilybin" to ilybin
                )
            )

            // Compress in 2 concatenated XZ streams to mirror adojas multi-chunk export.
            val mid = tarBytes.size / 2
            val xzStream = ByteArrayOutputStream()
            XZOutputStream(xzStream, LZMA2Options(1)).use { it.write(tarBytes, 0, mid) }
            XZOutputStream(xzStream, LZMA2Options(1)).use { it.write(tarBytes, mid, tarBytes.size - mid) }

            val ilytxFile = File(tempRoot, "chart.ilytx")
            ilytxFile.writeBytes(xzStream.toByteArray())

            val extracted = DesktopLevelArchive.extractIlytx(ilytxFile)
            try {
                assertEquals(150.0, extracted.levelData.settings.bpm, 1e-6)
                assertEquals(listOf(0.0, 90.0, 180.0), extracted.levelData.angleData)
                assertEquals(1, extracted.levelData.actions.count { it.eventType == "Twirl" })
                assertNotNull(extracted.explicitAudio)
                assertTrue(File(extracted.explicitAudio!!).isFile)
                assertTrue(File(extracted.tempDir, "folder/prop.png").isFile)
                assertTrue(File(extracted.tempDir, "wall.png").isFile)
            } finally {
                extracted.tempDir.deleteRecursively()
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    private fun buildTar(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        for ((name, data) in entries) {
            val hdr = ByteArray(512)
            name.encodeToByteArray().copyInto(hdr, 0)
            data.size.toString(8).padStart(11, '0').encodeToByteArray().copyInto(hdr, 124)
            "0000644".encodeToByteArray().copyInto(hdr, 100)
            "0000000".encodeToByteArray().copyInto(hdr, 108)
            "0000000".encodeToByteArray().copyInto(hdr, 116)
            "00000000000".encodeToByteArray().copyInto(hdr, 136)
            for (i in 148 until 156) hdr[i] = 0x20
            hdr[156] = '0'.code.toByte()
            "ustar\u000000".encodeToByteArray().copyInto(hdr, 257)
            var sum = 0
            for (b in hdr) sum += (b.toInt() and 0xFF)
            sum.toString(8).padStart(6, '0').encodeToByteArray().copyInto(hdr, 148)
            hdr[154] = 0
            hdr[155] = 0x20
            out.write(hdr)
            out.write(data)
            val rem = data.size % 512
            if (rem != 0) out.write(ByteArray(512 - rem))
        }
        out.write(ByteArray(1024))
        return out.toByteArray()
    }

    private fun buildIlybin(
        tileMode: Int,
        directions: List<Double>,
        twirls: LongArray,
        settingsJson: String,
        actionsJson: String,
        decorationsJson: String
    ): ByteArray {
        val dirBuf = ByteArrayOutputStream()
        dirBuf.write(0)
        dirBuf.write(10); dirBuf.write(0)
        var prevDir = 0L
        for (d in directions) {
            val cur = kotlin.math.round(d * 10.0).toLong()
            writeSVarint(dirBuf, cur - prevDir)
            prevDir = cur
        }
        val twirlBuf = ByteArrayOutputStream()
        var prevTwirl = 0L
        for (tw in twirls) {
            writeSVarint(twirlBuf, tw - prevTwirl)
            prevTwirl = tw
        }
        val sections = listOf(
            1 to settingsJson.encodeToByteArray(),
            2 to dirBuf.toByteArray(),
            5 to twirlBuf.toByteArray(),
            6 to actionsJson.encodeToByteArray(),
            7 to decorationsJson.encodeToByteArray()
        )
        val out = ByteArrayOutputStream()
        writeU32(out, 0x42594C49L)
        out.write(1)
        out.write(tileMode)
        out.write(sections.size and 0xFF); out.write((sections.size ushr 8) and 0xFF)
        writeU32(out, directions.size.toLong())
        for ((id, payload) in sections) {
            out.write(id)
            writeU32(out, payload.size.toLong())
            out.write(payload)
        }
        return out.toByteArray()
    }

    private fun writeU32(out: ByteArrayOutputStream, v: Long) {
        out.write((v and 0xFF).toInt())
        out.write(((v ushr 8) and 0xFF).toInt())
        out.write(((v ushr 16) and 0xFF).toInt())
        out.write(((v ushr 24) and 0xFF).toInt())
    }

    private fun writeSVarint(out: ByteArrayOutputStream, value: Long) {
        var v = if (value < 0L) (-2L * value - 1L) else (2L * value)
        while (v >= 128L) {
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        out.write((v and 0x7FL).toInt())
    }

    @Test
    fun zipImporterHandlesGbkAndStrictCenEntriesLikeDotSlashAndBackslash() {
        val tempRoot = Files.createTempDirectory("adoktl-zip-compat-test-").toFile()
        try {
            // 1. Non-UTF8 GBK ZIP (flags=0 without bit 11 UTF-8 flag)
            val gbkZip = File(tempRoot, "gbk_chart.zip")
            ZipOutputStream(FileOutputStream(gbkZip), Charset.forName("GBK")).use { zos ->
                fun put(name: String, data: ByteArray) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(data)
                    zos.closeEntry()
                }
                put("中文谱面/主关卡.adofai", """{"settings":{"bpm":145,"songFilename":"音乐.ogg"},"angleData":[0,0]}""".toByteArray())
                put("中文谱面/音乐.ogg", byteArrayOf(0x4F, 0x67, 0x67, 0x53))
            }

            val gbkChoices = DesktopLevelArchive.inspectZipLevels(gbkZip)
            assertEquals(listOf("中文谱面/主关卡.adofai"), gbkChoices.map { it.entryPath })
            DesktopLevelArchive.openZipChart(gbkZip, gbkChoices[0].entryPath).use { ctx ->
                try {
                    assertEquals(145.0, ctx.levelData.settings.bpm, 1e-6)
                    val audio = DesktopLevelArchive.extractZipAudio(ctx, gbkZip)
                    assertNotNull(audio)
                    assertTrue(audio.isFile)
                } finally {
                    ctx.tempDir.deleteRecursively()
                }
            }

            // 2. ZIP with `./` and `\` in CEN headers that JDK 17.0.8+ ZipFile rejects as `invalid CEN header (bad entry name)`
            val rawZip = File(tempRoot, "strict_cen.zip")
            writeRawDeflatedZip(
                rawZip,
                listOf(
                    "./sub\\chart.adofai" to """{"settings":{"bpm":210,"songFilename":"bgm.ogg"},"angleData":[0,90]}""".toByteArray(),
                    "./sub\\bgm.ogg" to byteArrayOf(0x4F, 0x67, 0x67, 0x53)
                )
            )
            val rawChoices = DesktopLevelArchive.inspectZipLevels(rawZip)
            assertEquals(1, rawChoices.size)
            DesktopLevelArchive.openZipChart(rawZip, rawChoices[0].entryPath).use { ctx ->
                try {
                    assertEquals(210.0, ctx.levelData.settings.bpm, 1e-6)
                    val audio = DesktopLevelArchive.extractZipAudio(ctx, rawZip)
                    assertNotNull(audio)
                    assertTrue(audio.isFile)
                } finally {
                    ctx.tempDir.deleteRecursively()
                }
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    private fun writeRawDeflatedZip(outFile: File, entries: List<Pair<String, ByteArray>>) {
        val localChunks = ByteArrayOutputStream()
        val cenChunks = ByteArrayOutputStream()
        var offset = 0
        for ((name, rawData) in entries) {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true).apply {
                setInput(rawData)
                finish()
            }
            val compOut = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                compOut.write(buf, 0, n)
            }
            deflater.end()
            val comp = compOut.toByteArray()

            val lfh = ByteBuffer.allocate(30 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
            lfh.putInt(0x04034B50)
            lfh.putShort(20)
            lfh.putShort(0x0800.toShort())
            lfh.putShort(8)
            lfh.putShort(0); lfh.putShort(0)
            lfh.putInt(0)
            lfh.putInt(comp.size)
            lfh.putInt(rawData.size)
            lfh.putShort(nameBytes.size.toShort())
            lfh.putShort(0)
            lfh.put(nameBytes)
            localChunks.write(lfh.array())
            localChunks.write(comp)

            val cen = ByteBuffer.allocate(46 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
            cen.putInt(0x02014B50)
            cen.putShort(20); cen.putShort(20)
            cen.putShort(0x0800.toShort())
            cen.putShort(8)
            cen.putShort(0); cen.putShort(0)
            cen.putInt(0)
            cen.putInt(comp.size)
            cen.putInt(rawData.size)
            cen.putShort(nameBytes.size.toShort())
            cen.putShort(0); cen.putShort(0); cen.putShort(0); cen.putShort(0)
            cen.putInt(0)
            cen.putInt(offset)
            cen.put(nameBytes)
            cenChunks.write(cen.array())

            offset += lfh.array().size + comp.size
        }

        val cenBytes = cenChunks.toByteArray()
        val eocd = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN)
        eocd.putInt(0x06054B50)
        eocd.putShort(0); eocd.putShort(0)
        eocd.putShort(entries.size.toShort())
        eocd.putShort(entries.size.toShort())
        eocd.putInt(cenBytes.size)
        eocd.putInt(offset)
        eocd.putShort(0)

        FileOutputStream(outFile).use { fos ->
            fos.write(localChunks.toByteArray())
            fos.write(cenBytes)
            fos.write(eocd.array())
        }
    }
}
