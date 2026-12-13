package com.adoktl.level

import com.adoktl.core.json.StringParser

data class TarHeader(
    val name: String,
    val size: Long,
    val typeFlag: Char
)

data class TarEntry(
    val name: String,
    val data: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TarEntry) return false
        return name == other.name && data.contentEquals(other.data)
    }

    override fun hashCode(): Int = 31 * name.hashCode() + data.contentHashCode()
}

/**
 * Minimal ustar tar parser matching `adojas` `tar.ts` (.ilytx multi-member container layer).
 */
object TarParser {
    const val BLOCK_SIZE: Int = 512

    fun isZeroBlock(buf: ByteArray, offset: Int = 0): Boolean {
        for (i in 0 until BLOCK_SIZE) {
            if (buf[offset + i] != 0.toByte()) return false
        }
        return true
    }

    fun parseHeader(buf: ByteArray, offset: Int = 0): TarHeader? {
        require(offset + BLOCK_SIZE <= buf.size) { "Tar header out of bounds" }
        if (isZeroBlock(buf, offset)) return null

        var sum = 0
        for (i in 0 until BLOCK_SIZE) {
            sum += if (i in 148 until 156) 0x20 else (buf[offset + i].toInt() and 0xFF)
        }
        val stored = readOctal(buf, offset + 148, 8).toInt()
        if (sum != stored) {
            throw IllegalArgumentException("[tar] Header checksum mismatch at @$offset: $sum != $stored")
        }

        val size = readOctal(buf, offset + 124, 12)
        val typeFlag = (buf[offset + 156].toInt() and 0xFF).toChar()
        val rawName = readStringZ(buf, offset, 100)
        val prefix = readStringZ(buf, offset + 345, 155)
        val fullName = if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
        return TarHeader(name = fullName, size = size, typeFlag = typeFlag)
    }

    fun paddingForSize(size: Long): Int {
        val rem = (size % BLOCK_SIZE).toInt()
        return if (rem == 0) 0 else BLOCK_SIZE - rem
    }

    fun parse(bytes: ByteArray): List<TarEntry> {
        val entries = ArrayList<TarEntry>()
        var off = 0
        while (off + BLOCK_SIZE <= bytes.size) {
            val header = parseHeader(bytes, off) ?: break
            off += BLOCK_SIZE
            val sizeInt = header.size.toInt()
            if (header.size < 0 || off.toLong() + header.size > bytes.size.toLong()) {
                throw IllegalArgumentException("[tar] Entry data out of bounds: ${header.name}")
            }
            if (header.typeFlag == '0' || header.typeFlag == '\u0000') {
                entries.add(TarEntry(header.name, bytes.copyOfRange(off, off + sizeInt)))
            }
            off += sizeInt + paddingForSize(header.size)
        }
        return entries
    }

    private fun readOctal(buf: ByteArray, off: Int, len: Int): Long {
        var v = 0L
        for (i in 0 until len) {
            val c = buf[off + i].toInt() and 0xFF
            if (c == 0 || c == 0x20) break
            if (c < 0x30 || c > 0x37) {
                throw IllegalArgumentException("[tar] Invalid octal byte 0x${c.toString(16)}")
            }
            v = v * 8L + (c - 0x30)
        }
        return v
    }

    private fun readStringZ(buf: ByteArray, off: Int, len: Int): String {
        var end = off
        val max = off + len
        while (end < max && buf[end] != 0.toByte()) end++
        return buf.decodeToString(off, end)
    }
}

data class IlytxManifest(
    val format: String = "ilytx",
    val version: Int = 1,
    val tileCount: Int = 0,
    val songFilename: String? = null,
    val audio: String? = null,
    val decor: List<String> = emptyList(),
    val bg: List<String> = emptyList()
)

data class IlybinData(
    val tileMode: Int,
    val tileCount: Int,
    val settings: Map<String, Any?>,
    val direction: List<Double>,
    val twirl: LongArray,
    val actions: List<LevelAction>,
    val decorations: List<DecorationAction>
) {
    fun toLevelData(): LevelData {
        val finalActions = if (tileMode == IlybinParser.TILE_MODE_COMPACT && actions.none { it.eventType == "Twirl" }) {
            val merged = ArrayList<LevelAction>(actions.size + 64)
            merged.addAll(actions)
            var prevTwirl = 0L
            for (i in 0 until minOf(tileCount, twirl.size)) {
                val cur = twirl[i]
                val delta = (cur - prevTwirl).coerceIn(0L, 16L).toInt()
                repeat(delta) {
                    merged.add(
                        LevelAction(
                            floor = i,
                            eventType = "Twirl",
                            rawData = mapOf("floor" to i, "eventType" to "Twirl")
                        )
                    )
                }
                prevTwirl = cur
            }
            merged
        } else {
            actions
        }
        return LevelData(
            angleData = direction,
            settings = LevelParser.buildLevelData(emptyList(), settings, null, null).settings,
            actions = finalActions,
            decorations = decorations
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IlybinData) return false
        return tileMode == other.tileMode &&
            tileCount == other.tileCount &&
            settings == other.settings &&
            direction == other.direction &&
            twirl.contentEquals(other.twirl) &&
            actions == other.actions &&
            decorations == other.decorations
    }

    override fun hashCode(): Int {
        var result = tileMode
        result = 31 * result + tileCount
        result = 31 * result + settings.hashCode()
        result = 31 * result + direction.hashCode()
        result = 31 * result + twirl.contentHashCode()
        result = 31 * result + actions.hashCode()
        result = 31 * result + decorations.hashCode()
        return result
    }
}

/**
 * Decodes `level.ilybin` (from `adojas` `.ilytx` containers) directly into [IlybinData] / [LevelData].
 */
object IlybinParser {
    const val ILYTX_MAX_VERSION: Int = 2
    const val MEMBER_LEVEL: String = "level.ilybin"
    const val MEMBER_MANIFEST: String = "manifest.json"

    const val ILYBIN_VERSION: Int = 1
    const val TILE_MODE_OBJECT: Int = 0
    const val TILE_MODE_COMPACT: Int = 1

    private const val MAGIC: Int = 0x42594C49 // "ILYB" LE
    private const val HEADER_SIZE: Int = 12

    private const val S_SETTINGS: Int = 1
    private const val S_DIRECTION: Int = 2
    private const val S_TWIRL: Int = 5
    private const val S_ACTIONS: Int = 6
    private const val S_DECORATIONS: Int = 7

    private val jsonParser = StringParser()

    fun parseManifest(bytes: ByteArray): IlytxManifest {
        val text = bytes.decodeToString().removePrefix("\uFEFF")
        val root = jsonParser.parse(text) as? Map<*, *>
            ?: throw IllegalArgumentException("[ilytx] Invalid manifest.json")
        return IlytxManifest(
            format = (root["format"] as? String) ?: "ilytx",
            version = (root["version"] as? Number)?.toInt() ?: 1,
            tileCount = (root["tileCount"] as? Number)?.toInt() ?: 0,
            songFilename = root["songFilename"] as? String,
            audio = root["audio"] as? String,
            decor = (root["decor"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
            bg = (root["bg"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
        )
    }

    fun toLevelData(bytes: ByteArray): LevelData = decode(bytes).toLevelData()

    fun decode(bytes: ByteArray): IlybinData {
        if (bytes.size < HEADER_SIZE) throw IllegalArgumentException("[ilybin] Truncated header")
        val header = ByteReader(bytes, 0, bytes.size)
        if (header.i32() != MAGIC) throw IllegalArgumentException("[ilybin] Invalid magic header")
        val version = header.u8()
        if (version != ILYBIN_VERSION) throw IllegalArgumentException("[ilybin] Unsupported version: $version")
        val tileMode = header.u8()
        if (tileMode != TILE_MODE_OBJECT && tileMode != TILE_MODE_COMPACT) {
            throw IllegalArgumentException("[ilybin] Invalid tileMode: $tileMode")
        }
        val sectionCount = header.u16()
        val tileCount = header.u32().toInt()

        val sections = HashMap<Int, ByteReader>(sectionCount * 2)
        for (i in 0 until sectionCount) {
            if (header.pos + 5 > bytes.size) throw IllegalArgumentException("[ilybin] Section header out of bounds")
            val id = header.u8()
            val len = header.u32().toInt()
            if (len < 0 || header.pos + len > bytes.size) {
                throw IllegalArgumentException("[ilybin] Section $id data out of bounds ($len bytes)")
            }
            sections[id] = ByteReader(bytes, header.pos, header.pos + len)
            header.pos += len
        }

        val settingsSec = sections[S_SETTINGS] ?: throw IllegalArgumentException("[ilybin] Missing settings section")
        val directionSec = sections[S_DIRECTION] ?: throw IllegalArgumentException("[ilybin] Missing direction section")
        val twirlSec = sections[S_TWIRL] ?: throw IllegalArgumentException("[ilybin] Missing twirl section")

        @Suppress("UNCHECKED_CAST")
        val settingsMap = jsonParser.parse(settingsSec.readUtf8().removePrefix("\uFEFF")) as? Map<String, Any?>
            ?: throw IllegalArgumentException("[ilybin] Invalid settings JSON")

        val direction = decodeFloatSection(directionSec, tileCount)

        val twirl = LongArray(tileCount)
        var twirlAcc = 0L
        for (i in 0 until tileCount) {
            twirlAcc += twirlSec.svarint()
            twirl[i] = twirlAcc
        }

        val actionsList = sections[S_ACTIONS]?.let { sec ->
            jsonParser.parse(sec.readUtf8().removePrefix("\uFEFF")) as? List<*>
        }
        val decosList = sections[S_DECORATIONS]?.let { sec ->
            jsonParser.parse(sec.readUtf8().removePrefix("\uFEFF")) as? List<*>
        }

        val base = LevelParser.buildLevelData(
            angleData = direction,
            settingsMap = settingsMap,
            actionsList = actionsList,
            decorationsList = decosList
        )

        return IlybinData(
            tileMode = tileMode,
            tileCount = tileCount,
            settings = settingsMap,
            direction = direction,
            twirl = twirl,
            actions = base.actions,
            decorations = base.decorations
        )
    }

    private fun decodeFloatSection(r: ByteReader, tileCount: Int): List<Double> {
        val kind = r.u8()
        val out = ArrayList<Double>(tileCount)
        when (kind) {
            0 -> {
                val scale = r.u16().toDouble()
                var acc = 0L
                for (i in 0 until tileCount) {
                    acc += r.svarint()
                    out.add(acc.toDouble() / scale)
                }
            }
            1 -> {
                for (i in 0 until tileCount) out.add(r.f64())
            }
            2 -> {
                for (i in 0 until tileCount) out.add(r.f32().toDouble())
            }
            else -> throw IllegalArgumentException("[ilybin] Unknown float section kind=$kind")
        }
        return out
    }

    private class ByteReader(
        private val buf: ByteArray,
        private val start: Int,
        private val end: Int
    ) {
        var pos: Int = start

        fun u8(): Int {
            if (pos >= end) throw IllegalArgumentException("[ilybin] Unexpected EOF")
            return buf[pos++].toInt() and 0xFF
        }

        fun u16(): Int {
            val b0 = u8()
            val b1 = u8()
            return b0 or (b1 shl 8)
        }

        fun u32(): Long {
            val b0 = u8().toLong()
            val b1 = u8().toLong()
            val b2 = u8().toLong()
            val b3 = u8().toLong()
            return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
        }

        fun i32(): Int = u32().toInt()

        fun i64(): Long {
            var res = 0L
            for (s in 0 until 8) {
                res = res or (u8().toLong() shl (s * 8))
            }
            return res
        }

        fun f32(): Float = Float.fromBits(i32())

        fun f64(): Double = Double.fromBits(i64())

        fun varint(): Long {
            var v = 0L
            var shift = 0
            while (true) {
                val b = u8()
                v = v or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return v
                shift += 7
            }
        }

        fun svarint(): Long {
            val zz = varint()
            return if ((zz and 1L) == 1L) -((zz + 1L) ushr 1) else (zz ushr 1)
        }

        fun readUtf8(): String = buf.decodeToString(start, end)
    }
}
