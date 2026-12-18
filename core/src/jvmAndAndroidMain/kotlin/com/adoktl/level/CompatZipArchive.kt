package com.adoktl.level

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

data class CompatZipEntry(
    val name: String,
    val size: Long,
    val isDirectory: Boolean
)

interface CompatZipHandle : Closeable {
    val entries: List<CompatZipEntry>
    fun getEntry(rawName: String): CompatZipEntry?
    fun getInputStream(entry: CompatZipEntry): InputStream
}

/**
 * Opens `.zip` chart archives across JDK 17+ strict CEN validation and legacy/CJK filenames:
 * 1) Fast-path [ZipFile] across UTF-8 and common CJK/DOS encodings (catching both [IOException] & [IllegalArgumentException]).
 * 2) Direct PKZIP Central Directory reader fallback when [ZipFile] rejects valid chart ZIPs
 *    (e.g. `invalid CEN header (bad entry name)` from `./`, `\`, or mixed encodings).
 */
object CompatZipArchive {

    private val CHARSET_NAMES = listOf(
        "UTF-8",
        "GB18030",
        "GBK",
        "MS932",
        "Shift_JIS",
        "x-windows-949",
        "EUC-KR",
        "IBM437"
    )

    private fun candidateCharsets(): List<Charset> {
        val out = LinkedHashSet<Charset>()
        for (name in CHARSET_NAMES) {
            runCatching { Charset.forName(name) }.getOrNull()?.let { out.add(it) }
        }
        out.add(Charset.defaultCharset())
        return out.toList()
    }

    fun open(file: File): CompatZipHandle {
        if (!file.isFile) throw IOException("ZIP file does not exist: ${file.absolutePath}")
        var lastJdkError: Throwable? = null
        for (cs in candidateCharsets()) {
            var zf: ZipFile? = null
            try {
                zf = ZipFile(file, cs)
                val listed = ArrayList<ZipEntry>()
                val en = zf.entries()
                while (en.hasMoreElements()) {
                    val e = en.nextElement()
                    // Force name access inside try block to catch deferred decoding errors
                    e.name
                    listed.add(e)
                }
                return JdkZipHandle(zf, listed)
            } catch (e: IOException) {
                runCatching { zf?.close() }
                lastJdkError = e
            } catch (e: IllegalArgumentException) {
                runCatching { zf?.close() }
                lastJdkError = e
            }
        }
        return runCatching { RawPkZipHandle.open(file) }
            .getOrElse { fallbackErr ->
                lastJdkError?.addSuppressed(fallbackErr)
                throw (lastJdkError ?: fallbackErr)
            }
    }

    private class JdkZipHandle(
        private val zipFile: ZipFile,
        rawEntries: List<ZipEntry>
    ) : CompatZipHandle {
        private val rawByName = LinkedHashMap<String, ZipEntry>(rawEntries.size * 2)
        override val entries: List<CompatZipEntry> = rawEntries.map { e ->
            rawByName[e.name] = e
            CompatZipEntry(
                name = e.name,
                size = e.size,
                isDirectory = e.isDirectory || e.name.endsWith("/") || e.name.endsWith("\\")
            )
        }
        private val wrappedByName = entries.associateBy { it.name }

        override fun getEntry(rawName: String): CompatZipEntry? = wrappedByName[rawName]

        override fun getInputStream(entry: CompatZipEntry): InputStream {
            val ze = rawByName[entry.name] ?: zipFile.getEntry(entry.name)
                ?: throw IOException("Entry not found in ZIP: ${entry.name}")
            return zipFile.getInputStream(ze)
        }

        override fun close() {
            zipFile.close()
        }
    }

    private data class RawRecord(
        val entry: CompatZipEntry,
        val method: Int,
        val flags: Int,
        val compressedSize: Long,
        val localHeaderOffset: Long
    )

    private class RawPkZipHandle private constructor(
        private val file: File,
        private val records: List<RawRecord>
    ) : CompatZipHandle {

        override val entries: List<CompatZipEntry> = records.map { it.entry }
        private val byName = records.associateBy { it.entry.name }

        override fun getEntry(rawName: String): CompatZipEntry? = byName[rawName]?.entry

        override fun getInputStream(entry: CompatZipEntry): InputStream {
            val rec = byName[entry.name] ?: throw IOException("Entry not found in ZIP: ${entry.name}")
            val header = ByteArray(30)
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(rec.localHeaderOffset)
                raf.readFully(header)
            }
            val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val sig = bb.getInt(0)
            if (sig != 0x04034B50) {
                throw IOException("Invalid ZIP local file header signature for ${entry.name}")
            }
            val nameLen = bb.getShort(26).toInt() and 0xFFFF
            val extraLen = bb.getShort(28).toInt() and 0xFFFF
            val dataOffset = rec.localHeaderOffset + 30L + nameLen + extraLen

            val fis = FileInputStream(file)
            try {
                skipFully(fis, dataOffset)
                val bounded: InputStream = if (rec.method == 8 && (rec.flags and 0x0008) != 0 && rec.compressedSize == 0L) {
                    BufferedInputStream(fis, 32 * 1024)
                } else {
                    BoundedInputStream(BufferedInputStream(fis, 32 * 1024), rec.compressedSize)
                }
                return when (rec.method) {
                    0 -> bounded
                    8 -> InflatingStream(bounded)
                    else -> {
                        bounded.close()
                        throw IOException("Unsupported ZIP compression method ${rec.method} for ${entry.name}")
                    }
                }
            } catch (t: Throwable) {
                runCatching { fis.close() }
                throw t
            }
        }

        override fun close() {}

        companion object {
            private const val EOCD_SIG = 0x06054B50
            private const val ZIP64_LOC_SIG = 0x07064B50
            private const val ZIP64_EOCD_SIG = 0x06064B50
            private const val CEN_SIG = 0x02014B50

            fun open(file: File): RawPkZipHandle {
                val len = file.length()
                if (len < 22L) throw IOException("File too small to be a ZIP archive: ${file.name}")

                RandomAccessFile(file, "r").use { raf ->
                    val searchLen = minOf(len, 65_557L).toInt()
                    val tailStart = len - searchLen
                    val tail = ByteArray(searchLen)
                    raf.seek(tailStart)
                    raf.readFully(tail)

                    var eocdRel = -1
                    for (i in (searchLen - 22) downTo 0) {
                        if (tail[i] == 0x50.toByte() &&
                            tail[i + 1] == 0x4B.toByte() &&
                            tail[i + 2] == 0x05.toByte() &&
                            tail[i + 3] == 0x06.toByte()
                        ) {
                            val cmtLen = ((tail[i + 21].toInt() and 0xFF) shl 8) or (tail[i + 20].toInt() and 0xFF)
                            if (i + 22 + cmtLen == searchLen) {
                                eocdRel = i
                                break
                            }
                        }
                    }
                    if (eocdRel < 0) throw IOException("ZIP End of Central Directory not found: ${file.name}")

                    val eocdAbs = tailStart + eocdRel
                    val eocdBb = ByteBuffer.wrap(tail, eocdRel, 22).order(ByteOrder.LITTLE_ENDIAN)
                    var cenSize = eocdBb.getInt(12).toLong() and 0xFFFFFFFFL
                    var cenOffset = eocdBb.getInt(16).toLong() and 0xFFFFFFFFL
                    val entryCount16 = eocdBb.getShort(10).toInt() and 0xFFFF

                    if (cenSize == 0xFFFFFFFFL || cenOffset == 0xFFFFFFFFL || entryCount16 == 0xFFFF) {
                        val locAbs = eocdAbs - 20L
                        if (locAbs >= 0L) {
                            val loc = ByteArray(20)
                            raf.seek(locAbs)
                            raf.readFully(loc)
                            val locBb = ByteBuffer.wrap(loc).order(ByteOrder.LITTLE_ENDIAN)
                            if (locBb.getInt(0) == ZIP64_LOC_SIG) {
                                val z64EocdOff = locBb.getLong(8)
                                if (z64EocdOff >= 0L && z64EocdOff + 56L <= len) {
                                    val z64 = ByteArray(56)
                                    raf.seek(z64EocdOff)
                                    raf.readFully(z64)
                                    val z64Bb = ByteBuffer.wrap(z64).order(ByteOrder.LITTLE_ENDIAN)
                                    if (z64Bb.getInt(0) == ZIP64_EOCD_SIG) {
                                        cenSize = z64Bb.getLong(40)
                                        cenOffset = z64Bb.getLong(48)
                                    }
                                }
                            }
                        }
                    }

                    if (cenOffset < 0L || cenSize < 0L || cenOffset + cenSize > len || cenSize > Int.MAX_VALUE) {
                        throw IOException("Invalid ZIP Central Directory bounds: ${file.name}")
                    }
                    val cenBytes = ByteArray(cenSize.toInt())
                    raf.seek(cenOffset)
                    raf.readFully(cenBytes)
                    val cenBb = ByteBuffer.wrap(cenBytes).order(ByteOrder.LITTLE_ENDIAN)
                    val records = ArrayList<RawRecord>()
                    var pos = 0
                    val decodeCharsets = candidateCharsets()

                    while (pos + 46 <= cenBytes.size) {
                        if (cenBb.getInt(pos) != CEN_SIG) {
                            throw IOException("Invalid CEN entry signature at $pos in ${file.name}")
                        }
                        val flags = cenBb.getShort(pos + 8).toInt() and 0xFFFF
                        val method = cenBb.getShort(pos + 10).toInt() and 0xFFFF
                        var compSize = cenBb.getInt(pos + 20).toLong() and 0xFFFFFFFFL
                        var uncompSize = cenBb.getInt(pos + 24).toLong() and 0xFFFFFFFFL
                        val nameLen = cenBb.getShort(pos + 28).toInt() and 0xFFFF
                        val extraLen = cenBb.getShort(pos + 30).toInt() and 0xFFFF
                        val commentLen = cenBb.getShort(pos + 32).toInt() and 0xFFFF
                        var localOff = cenBb.getInt(pos + 42).toLong() and 0xFFFFFFFFL

                        val recEnd = pos + 46 + nameLen + extraLen + commentLen
                        if (recEnd > cenBytes.size) break

                        val name = decodeEntryName(
                            bytes = cenBytes,
                            offset = pos + 46,
                            length = nameLen,
                            utf8Flag = (flags and 0x0800) != 0,
                            charsets = decodeCharsets
                        )

                        if (extraLen >= 4 && (compSize == 0xFFFFFFFFL || uncompSize == 0xFFFFFFFFL || localOff == 0xFFFFFFFFL)) {
                            var ep = pos + 46 + nameLen
                            val eEnd = ep + extraLen
                            while (ep + 4 <= eEnd) {
                                val hid = cenBb.getShort(ep).toInt() and 0xFFFF
                                val hsz = cenBb.getShort(ep + 2).toInt() and 0xFFFF
                                if (hid == 0x0001 && ep + 4 + hsz <= eEnd) {
                                    var fp = ep + 4
                                    if (uncompSize == 0xFFFFFFFFL && fp + 8 <= ep + 4 + hsz) {
                                        uncompSize = cenBb.getLong(fp); fp += 8
                                    }
                                    if (compSize == 0xFFFFFFFFL && fp + 8 <= ep + 4 + hsz) {
                                        compSize = cenBb.getLong(fp); fp += 8
                                    }
                                    if (localOff == 0xFFFFFFFFL && fp + 8 <= ep + 4 + hsz) {
                                        localOff = cenBb.getLong(fp)
                                    }
                                    break
                                }
                                ep += 4 + hsz
                            }
                        }

                        val isDir = name.endsWith("/") || name.endsWith("\\")
                        records.add(
                            RawRecord(
                                entry = CompatZipEntry(name = name, size = uncompSize, isDirectory = isDir),
                                method = method,
                                flags = flags,
                                compressedSize = compSize,
                                localHeaderOffset = localOff
                            )
                        )
                        pos = recEnd
                    }

                    return RawPkZipHandle(file, records)
                }
            }

            private fun decodeEntryName(
                bytes: ByteArray,
                offset: Int,
                length: Int,
                utf8Flag: Boolean,
                charsets: List<Charset>
            ): String {
                if (utf8Flag) {
                    return String(bytes, offset, length, Charsets.UTF_8)
                }
                val buf = ByteBuffer.wrap(bytes, offset, length)
                for (cs in charsets) {
                    buf.rewind()
                    val dec = cs.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                    val decoded = runCatching { dec.decode(buf).toString() }.getOrNull()
                    if (decoded != null) return decoded
                }
                return String(bytes, offset, length, Charsets.ISO_8859_1)
            }
        }
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val skipBuf = ByteArray(8192)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val n = input.read(skipBuf, 0, minOf(remaining, skipBuf.size.toLong()).toInt())
                if (n < 0) throw EOFException("Unexpected EOF seeking ZIP entry")
                remaining -= n
            }
        }
    }

    private class BoundedInputStream(
        input: InputStream,
        private var remaining: Long
    ) : FilterInputStream(input) {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            val b = super.read()
            if (b >= 0) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val want = minOf(len.toLong(), remaining).toInt()
            val n = super.read(b, off, want)
            if (n > 0) remaining -= n
            return n
        }
    }

    private class InflatingStream(
        source: InputStream
    ) : InflaterInputStream(source, Inflater(true), 32 * 1024) {
        override fun close() {
            try {
                super.close()
            } finally {
                inf.end()
            }
        }
    }
}
