package com.adoktl.level

import com.adoktl.play.FloorIconResolver
import com.adoktl.play.LevelPlayer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IlytxArchiveTest {

    @Test
    fun tarParserExtractsShortAndPrefixedUstarEntries() {
        val longName = "decor/" + "sub_folder/".repeat(10) + "sprite.png"
        val entries = listOf(
            "manifest.json" to "{\"format\":\"ilytx\",\"version\":2}".encodeToByteArray(),
            longName to byteArrayOf(1, 2, 3, 4, 5)
        )
        val tarBytes = buildTestTar(entries)
        val parsed = TarParser.parse(tarBytes)

        assertEquals(2, parsed.size)
        assertEquals("manifest.json", parsed[0].name)
        assertEquals("{\"format\":\"ilytx\",\"version\":2}", parsed[0].data.decodeToString())
        assertEquals(longName, parsed[1].name)
        assertTrue(parsed[1].data.contentEquals(byteArrayOf(1, 2, 3, 4, 5)))
    }

    @Test
    fun ilybinParserDecodesCompactModeWithReconstructedTwirlsAndScaledFloats() {
        val directions = listOf(0.0, 90.0, 999.0, 180.0, 270.5)
        val twirls = longArrayOf(0L, 1L, 1L, 1L, 2L) // Twirl at floor 1 and floor 4
        val ilybin = buildTestIlybin(
            tileMode = IlybinParser.TILE_MODE_COMPACT,
            directions = directions,
            twirls = twirls,
            settingsJson = """{"bpm":140,"songFilename":"song.ogg","bgImage":"sky.png"}""",
            actionsJson = """[{"floor":2,"eventType":"SetSpeed","beatsPerMinute":200}]""",
            decorationsJson = """[{"floor":0,"eventType":"AddDecoration","decorationImage":"deco.png"}]"""
        )

        val levelData = IlybinParser.toLevelData(ilybin)
        assertEquals(directions, levelData.angleData)
        assertEquals(140.0, levelData.settings.bpm, 1e-6)
        assertEquals("song.ogg", levelData.settings.songFilename)
        assertEquals("sky.png", levelData.settings.bgImage)
        assertEquals(1, levelData.decorations.size)
        assertEquals(2, levelData.actions.count { it.eventType == "Twirl" })
        assertEquals(listOf(1, 4), levelData.actions.filter { it.eventType == "Twirl" }.map { it.floor })

        // Verify Chart and FloorIconResolver consume the reconstructed LevelData seamlessly.
        val player = LevelPlayer(levelData)
        assertEquals(6, player.chart.count) // 5 angleData + trailing tile
        val icons = FloorIconResolver.resolve(levelData, player.chart)
        assertTrue(icons[1].type in 5..8, "Reconstructed Twirl at floor 1 must yield a swirl icon")
        assertTrue(icons[4].type in 5..8, "Reconstructed Twirl at floor 4 must yield a swirl icon")
    }

    companion object {
        private class ByteSink {
            private var buf = ByteArray(1024)
            private var len = 0

            private fun ensure(n: Int) {
                if (len + n <= buf.size) return
                var cap = buf.size * 2
                while (cap < len + n) cap *= 2
                buf = buf.copyOf(cap)
            }

            fun write(b: Int) {
                ensure(1)
                buf[len++] = b.toByte()
            }

            fun write(src: ByteArray) {
                ensure(src.size)
                src.copyInto(buf, len)
                len += src.size
            }

            fun toByteArray(): ByteArray = buf.copyOf(len)
        }

        fun buildTestTar(entries: List<Pair<String, ByteArray>>): ByteArray {
            val out = ByteSink()
            for ((name, data) in entries) {
                val hdr = ByteArray(512)
                val nameBytes = name.encodeToByteArray()
                val fileNamePart: ByteArray
                val prefixPart: ByteArray
                if (nameBytes.size <= 100) {
                    fileNamePart = nameBytes
                    prefixPart = ByteArray(0)
                } else {
                    val split = name.lastIndexOf('/', name.length - 1)
                    prefixPart = name.substring(0, split).encodeToByteArray()
                    fileNamePart = name.substring(split + 1).encodeToByteArray()
                }
                fileNamePart.copyInto(hdr, 0)
                writeOctal(hdr, 100, 8, 420)
                writeOctal(hdr, 108, 8, 0)
                writeOctal(hdr, 116, 8, 0)
                writeOctal(hdr, 124, 12, data.size.toLong())
                writeOctal(hdr, 136, 12, 0)
                for (i in 148 until 156) hdr[i] = 0x20
                hdr[156] = '0'.code.toByte()
                "ustar\u0000".encodeToByteArray().copyInto(hdr, 257)
                "00".encodeToByteArray().copyInto(hdr, 263)
                prefixPart.copyInto(hdr, 345)

                var sum = 0
                for (b in hdr) sum += (b.toInt() and 0xFF)
                val chk = sum.toString(8).padStart(6, '0').encodeToByteArray()
                chk.copyInto(hdr, 148)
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

        fun buildTestIlybin(
            tileMode: Int,
            directions: List<Double>,
            twirls: LongArray,
            settingsJson: String,
            actionsJson: String,
            decorationsJson: String
        ): ByteArray {
            val dirBuf = ByteSink()
            dirBuf.write(0) // scaled delta
            writeU16(dirBuf, 10)
            var prevDir = 0L
            for (d in directions) {
                val cur = kotlin.math.round(d * 10.0).toLong()
                writeSVarint(dirBuf, cur - prevDir)
                prevDir = cur
            }

            val twirlBuf = ByteSink()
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

            val out = ByteSink()
            // Magic "ILYB" LE = 0x42594C49
            writeU32(out, 0x42594C49L)
            out.write(1) // version
            out.write(tileMode)
            writeU16(out, sections.size)
            writeU32(out, directions.size.toLong())
            for ((id, payload) in sections) {
                out.write(id)
                writeU32(out, payload.size.toLong())
                out.write(payload)
            }
            return out.toByteArray()
        }

        private fun writeOctal(buf: ByteArray, off: Int, len: Int, value: Long) {
            val s = value.toString(8).padStart(len - 1, '0')
            s.encodeToByteArray().copyInto(buf, off)
            buf[off + len - 1] = 0
        }

        private fun writeU16(out: ByteSink, v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }

        private fun writeU32(out: ByteSink, v: Long) {
            out.write((v and 0xFF).toInt())
            out.write(((v ushr 8) and 0xFF).toInt())
            out.write(((v ushr 16) and 0xFF).toInt())
            out.write(((v ushr 24) and 0xFF).toInt())
        }

        private fun writeVarint(out: ByteSink, value: Long) {
            var v = value
            while (v >= 128L) {
                out.write(((v and 0x7FL) or 0x80L).toInt())
                v = v ushr 7
            }
            out.write((v and 0x7FL).toInt())
        }

        private fun writeSVarint(out: ByteSink, value: Long) {
            val zz = if (value < 0L) (-2L * value - 1L) else (2L * value)
            writeVarint(out, zz)
        }
    }
}
