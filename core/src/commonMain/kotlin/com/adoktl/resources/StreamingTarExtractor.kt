package com.adoktl.resources

import com.adoktl.level.TarParser

/**
 * Memory-bounded streaming USTAR reader that delegates decompression to the platform stream
 * and checks every header checksum + rejects unsafe relative paths before writing to disk.
 */
object StreamingTarExtractor {

    interface ByteReader {
        fun readExact(dst: ByteArray, offset: Int, length: Int): Boolean
    }

    interface StreamSink {
        fun writeFile(relativePath: String, size: Long, consumePayload: (outBuffer: ByteArray, writeChunk: (Int) -> Unit) -> Unit)
    }

    fun extract(reader: ByteReader, sink: StreamSink): List<String> {
        val headerBuf = ByteArray(TarParser.BLOCK_SIZE)
        val ioBuf = ByteArray(32 * 1024)
        val extractedPaths = ArrayList<String>()

        while (true) {
            if (!reader.readExact(headerBuf, 0, TarParser.BLOCK_SIZE)) break
            val header = TarParser.parseHeader(headerBuf, 0) ?: break
            val cleanName = sanitizeRelativePath(header.name)
            val size = header.size
            require(size >= 0L) { "Negative tar entry size for ${header.name}" }

            val isRegular = header.typeFlag == '0' || header.typeFlag == '\u0000'
            if (isRegular && cleanName.isNotEmpty()) {
                sink.writeFile(cleanName, size) { buf, writeChunk ->
                    var remaining = size
                    while (remaining > 0L) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val ok = reader.readExact(buf, 0, toRead)
                        require(ok) { "Unexpected EOF while reading tar entry $cleanName" }
                        writeChunk(toRead)
                        remaining -= toRead
                    }
                }
                extractedPaths.add(cleanName)
            } else if (size > 0L) {
                var remaining = size
                while (remaining > 0L) {
                    val toSkip = minOf(ioBuf.size.toLong(), remaining).toInt()
                    val ok = reader.readExact(ioBuf, 0, toSkip)
                    require(ok) { "Unexpected EOF skipping tar entry ${header.name}" }
                    remaining -= toSkip
                }
            }

            val pad = TarParser.paddingForSize(size)
            if (pad > 0) {
                val ok = reader.readExact(headerBuf, 0, pad)
                require(ok) { "Unexpected EOF in tar padding for ${header.name}" }
            }
        }
        return extractedPaths
    }

    fun sanitizeRelativePath(raw: String): String {
        val parts = raw.replace('\\', '/')
            .trim()
            .trimStart('/')
            .split('/')
            .filter { it.isNotEmpty() && it != "." }
        require(parts.none { it == ".." }) { "Unsafe path traversal in archive: $raw" }
        return parts.joinToString("/")
    }
}
