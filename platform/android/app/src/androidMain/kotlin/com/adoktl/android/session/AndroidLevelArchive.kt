package com.adoktl.android.session

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.adoktl.level.IlybinParser
import com.adoktl.level.LevelData
import com.adoktl.level.LevelParser
import com.adoktl.level.TarParser
import com.adoktl.ui.ZipLevelChoice
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Android importer for SAF content URIs, `.adofai`, `.zip` (multi-chart selection),
 * and `adojas` `.ilytx` archives inside app cache.
 */
object AndroidLevelArchive {

    private val AUDIO_EXTS = listOf(".ogg", ".wav", ".mp3", ".m4a", ".flac")
    private val IMAGE_EXTS = setOf(".png", ".jpg", ".jpeg", ".gif", ".webp", ".bmp")

    data class CopiedInputFile(
        val file: File,
        val displayName: String
    )

    data class ZipSessionContext(
        val levelData: LevelData,
        val entryDir: String,
        val allFileNames: List<String>,
        val normalizedToRawName: Map<String, String>,
        val tempDir: File,
        private val zipFile: ZipFile
    ) : AutoCloseable {
        override fun close() {
            zipFile.close()
        }
    }

    data class ExtractedIlytx(
        val levelData: LevelData,
        val tempDir: File,
        val explicitAudio: String?
    )

    fun isZipFile(file: File): Boolean = file.extension.equals("zip", ignoreCase = true)

    fun isIlytxFile(file: File): Boolean = file.extension.equals("ilytx", ignoreCase = true)

    fun queryDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") {
            uri.path?.let { return File(it).name }
        }
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = c.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "level.adofai"
    }

    fun copyUriToCache(context: Context, uri: Uri): CopiedInputFile {
        val displayName = queryDisplayName(context, uri)
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val importsDir = File(context.cacheDir, "adoktl_imports").apply { mkdirs() }
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dest = File(importsDir, "${System.currentTimeMillis()}_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output, 64 * 1024) }
        } ?: throw IllegalStateException("Unable to open selected file: $displayName")

        // Ensure extension is recognized if provider stripped extension.
        if (ext.isEmpty()) {
            val magic = ByteArray(6)
            FileInputStream(dest).use { it.read(magic) }
            val isZip = magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
            val isXz = magic[0] == 0xFD.toByte() && magic[1] == 0x37.toByte() && magic[2] == 0x7A.toByte()
            val inferred = when {
                isZip -> File(dest.parentFile, "${dest.name}.zip")
                isXz -> File(dest.parentFile, "${dest.name}.ilytx")
                else -> File(dest.parentFile, "${dest.name}.adofai")
            }
            if (dest.renameTo(inferred)) return CopiedInputFile(inferred, displayName)
        }
        return CopiedInputFile(dest, displayName)
    }

    fun createSessionTempDir(context: Context, prefix: String): File {
        val root = File(context.cacheDir, "adoktl_sessions").apply { mkdirs() }
        return File(root, "${prefix}_${System.nanoTime()}").apply { mkdirs() }
    }

    fun inspectZipLevels(file: File): List<ZipLevelChoice> {
        openZipWithCharsetFallback(file).use { zip ->
            val out = ArrayList<ZipLevelChoice>()
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val e = entries.nextElement()
                if (e.isDirectory) continue
                val norm = e.name.replace('\\', '/')
                if (isIgnoredMetadataEntry(norm)) continue
                if (norm.lowercase().endsWith(".adofai")) {
                    out.add(ZipLevelChoice(entryPath = e.name, sizeBytes = e.size.coerceAtLeast(0L)))
                }
            }
            out.sortBy { it.entryPath.lowercase() }
            return out
        }
    }

    fun openZipChart(context: Context, file: File, targetEntryPath: String?): ZipSessionContext {
        val zip = openZipWithCharsetFallback(file)
        try {
            val allEntries = ArrayList<ZipEntry>()
            val en = zip.entries()
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                if (!e.isDirectory && !isIgnoredMetadataEntry(e.name.replace('\\', '/'))) {
                    allEntries.add(e)
                }
            }
            val chosen: ZipEntry = if (!targetEntryPath.isNullOrBlank()) {
                val targetNorm = targetEntryPath.replace('\\', '/')
                allEntries.firstOrNull { it.name == targetEntryPath }
                    ?: allEntries.firstOrNull { it.name.replace('\\', '/').equals(targetNorm, ignoreCase = true) }
                    ?: throw IllegalArgumentException("Entry not found in ZIP: $targetEntryPath")
            } else {
                allEntries
                    .filter { it.name.replace('\\', '/').lowercase().endsWith(".adofai") }
                    .minByOrNull { it.name.lowercase() }
                    ?: throw IllegalArgumentException("No .adofai file found in ZIP")
            }

            val jsonText = zip.getInputStream(chosen).use { it.readBytes().toString(Charsets.UTF_8) }
            val levelData = LevelParser.parse(jsonText)
            val chosenNorm = chosen.name.replace('\\', '/')
            val entryDir = chosenNorm.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
            val tempDir = createSessionTempDir(context, "zip")
            val normToRaw = HashMap<String, String>(allEntries.size * 2)
            for (e in allEntries) {
                normToRaw[e.name.replace('\\', '/')] = e.name
            }
            return ZipSessionContext(
                levelData = levelData,
                entryDir = entryDir,
                allFileNames = allEntries.map { it.name.replace('\\', '/') },
                normalizedToRawName = normToRaw,
                tempDir = tempDir,
                zipFile = zip
            )
        } catch (t: Throwable) {
            try { zip.close() } catch (_: Throwable) {}
            throw t
        }
    }

    fun extractZipAudio(ctx: ZipSessionContext, zipRawFile: File): File? {
        val settings = ctx.levelData.settings
        val pickedEntry = findAudioEntry(
            entryDir = ctx.entryDir,
            files = ctx.allFileNames,
            songFilename = settings.songFilename.trim(),
            songTitle = settings.song.trim()
        ) ?: return null

        openZipWithCharsetFallback(zipRawFile).use { zip ->
            val rawName = ctx.normalizedToRawName[pickedEntry] ?: pickedEntry
            val ze = zip.getEntry(rawName) ?: findEntryCaseInsensitive(zip, pickedEntry) ?: return null
            val ext = pickedEntry.substringAfterLast('.', "").lowercase()
            val outName = if (ext.isNotEmpty()) "__adoktl_audio__.$ext" else "__adoktl_audio__"
            val target = File(ctx.tempDir, outName)
            zip.getInputStream(ze).use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
            return target
        }
    }

    fun extractZipImages(
        ctx: ZipSessionContext,
        zipRawFile: File,
        imagePaths: List<String>,
        isCancelled: () -> Boolean = { false },
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ) {
        if (imagePaths.isEmpty()) return
        openZipWithCharsetFallback(zipRawFile).use { zip ->
            val total = imagePaths.size
            val extractedTargets = HashMap<String, File>()
            for ((index, rawPath) in imagePaths.withIndex()) {
                if (isCancelled()) return
                val entryName = pickZipImageEntry(ctx.entryDir, rawPath, ctx.allFileNames)
                if (entryName != null) {
                    val safeRel = sanitizeRelativePath(rawPath)
                    val target = File(ctx.tempDir, safeRel)
                    target.parentFile?.mkdirs()
                    val existing = extractedTargets[entryName]
                    if (existing != null && existing.exists()) {
                        if (existing.absolutePath != target.absolutePath && !target.exists()) {
                            existing.copyTo(target, overwrite = false)
                        }
                    } else if (!target.exists()) {
                        val rawName = ctx.normalizedToRawName[entryName] ?: entryName
                        val ze = zip.getEntry(rawName) ?: findEntryCaseInsensitive(zip, entryName)
                        if (ze != null) {
                            zip.getInputStream(ze).use { input ->
                                FileOutputStream(target).use { output -> input.copyTo(output) }
                            }
                            extractedTargets[entryName] = target
                        }
                    }
                }
                val done = index + 1
                if (done == total || (done and 3) == 0) onProgress(done, total)
            }
        }
    }

    fun extractIlytx(
        context: Context,
        file: File,
        isCancelled: () -> Boolean = { false },
        onProgress: (stage: String, fraction: Float) -> Unit = { _, _ -> }
    ): ExtractedIlytx {
        val tempDir = createSessionTempDir(context, "ilytx")
        try {
            val fileBytes = file.length().coerceAtLeast(1L)
            var levelBytes: ByteArray? = null
            var manifestBytes: ByteArray? = null
            var extractedAudio: File? = null

            val counting = CountingInputStream(BufferedInputStream(FileInputStream(file), 64 * 1024))
            XZInputStream(counting).use { xzIn ->
                val headerBuf = ByteArray(TarParser.BLOCK_SIZE)
                val copyBuf = ByteArray(64 * 1024)
                while (!isCancelled()) {
                    if (!readFullyOrEof(xzIn, headerBuf)) break
                    val header = TarParser.parseHeader(headerBuf, 0) ?: break
                    val size = header.size
                    val name = header.name.replace('\\', '/').removePrefix("./")

                    onProgress("Decompressing ilytx archive", (counting.bytesRead.toDouble() / fileBytes).toFloat().coerceIn(0f, 1f))

                    if (header.typeFlag == '0' || header.typeFlag == '\u0000') {
                        when {
                            name == IlybinParser.MEMBER_LEVEL -> levelBytes = readExactBytes(xzIn, size, copyBuf)
                            name == IlybinParser.MEMBER_MANIFEST -> manifestBytes = readExactBytes(xzIn, size, copyBuf)
                            name.startsWith("audio/") -> {
                                val rawAudioName = name.removePrefix("audio/").substringAfterLast('/')
                                val ext = rawAudioName.substringAfterLast('.', "").lowercase()
                                val target = File(tempDir, if (ext.isNotEmpty()) "__adoktl_audio__.$ext" else "__adoktl_audio__")
                                streamExactToFile(xzIn, size, target, copyBuf)
                                extractedAudio = target
                            }
                            name.startsWith("decor/") -> {
                                val rel = sanitizeRelativePath(name.removePrefix("decor/"))
                                val target = File(tempDir, rel)
                                target.parentFile?.mkdirs()
                                streamExactToFile(xzIn, size, target, copyBuf)
                            }
                            name.startsWith("bg/") -> {
                                val rel = sanitizeRelativePath(name.removePrefix("bg/"))
                                val target = File(tempDir, rel)
                                target.parentFile?.mkdirs()
                                streamExactToFile(xzIn, size, target, copyBuf)
                            }
                            else -> skipExact(xzIn, size, copyBuf)
                        }
                    } else {
                        skipExact(xzIn, size, copyBuf)
                    }

                    val pad = TarParser.paddingForSize(size)
                    if (pad > 0) skipExact(xzIn, pad.toLong(), copyBuf)
                }
            }

            if (isCancelled()) {
                tempDir.deleteRecursively()
                throw InterruptedException("Cancelled")
            }

            if (manifestBytes != null) {
                val manifest = IlybinParser.parseManifest(manifestBytes)
                if (manifest.version > IlybinParser.ILYTX_MAX_VERSION) {
                    throw IllegalArgumentException(
                        "Unsupported .ilytx version ${manifest.version} (supports <= ${IlybinParser.ILYTX_MAX_VERSION})"
                    )
                }
            }

            val rawLevel = levelBytes ?: throw IllegalStateException("Missing ${IlybinParser.MEMBER_LEVEL} in .ilytx")
            onProgress("Parsing level", 1f)
            return ExtractedIlytx(
                levelData = IlybinParser.toLevelData(rawLevel),
                tempDir = tempDir,
                explicitAudio = extractedAudio?.absolutePath
            )
        } catch (t: Throwable) {
            tempDir.deleteRecursively()
            throw t
        }
    }

    private fun findAudioEntry(
        entryDir: String,
        files: List<String>,
        songFilename: String,
        songTitle: String
    ): String? {
        val normSong = songFilename.replace('\\', '/').trim().removePrefix("./").lowercase()
        val normBase = normSong.substringAfterLast('/')
        val stem = normBase.substringBeforeLast('.')

        val audioFiles = files.filter { f ->
            val low = f.lowercase()
            AUDIO_EXTS.any { low.endsWith(it) }
        }
        if (audioFiles.isEmpty()) return null

        fun score(path: String): Int {
            val low = path.lowercase()
            val inSub = entryDir.isEmpty() || low.startsWith(entryDir.lowercase())
            val rel = if (entryDir.isNotEmpty() && low.startsWith(entryDir.lowercase())) {
                low.removePrefix(entryDir.lowercase())
            } else low
            val base = low.substringAfterLast('/')
            val baseStem = base.substringBeforeLast('.')

            if (normSong.isNotEmpty()) {
                if (inSub && rel == normSong) return 0
                if (inSub && AUDIO_EXTS.any { rel == "$normSong$it" }) return 1
                if (low == normSong) return 2
                if (inSub && base == normBase) return 3
                if (inSub && stem.isNotEmpty() && baseStem == stem) return 4
                if (base == normBase) return 5
                if (stem.isNotEmpty() && baseStem == stem) return 6
            }
            if (songTitle.isNotEmpty()) {
                val lowTitle = songTitle.lowercase()
                if (inSub && baseStem == lowTitle) return 7
                if (baseStem == lowTitle) return 8
            }
            return if (inSub) 9 else 10
        }

        return audioFiles.minWithOrNull(
            compareBy<String>({ score(it) }, { extPriority(it) }, { it.count { ch -> ch == '/' } }, { it.lowercase() })
        )
    }

    private fun pickZipImageEntry(entryDir: String, imageName: String, files: List<String>): String? {
        val target = imageName.replace('\\', '/').trim().removePrefix("./").lowercase()
        if (target.isEmpty()) return null
        val targetBase = target.substringAfterLast('/')
        val prefix = entryDir.lowercase()

        var best: String? = null
        var bestKind = Int.MAX_VALUE
        var bestDepth = Int.MAX_VALUE

        for (f in files) {
            val low = f.lowercase()
            val ext = "." + low.substringAfterLast('.', "")
            if (ext !in IMAGE_EXTS) continue

            val inSub = prefix.isNotEmpty() && low.startsWith(prefix)
            val rel = if (inSub) low.removePrefix(prefix) else low
            val kind = when {
                inSub && (rel == target || rel == "$target$ext") -> 0
                low == target || low == "$target$ext" -> 1
                inSub && (low.endsWith("/$target") || low.endsWith("/$target$ext")) -> 2
                low.endsWith("/$target") || low.endsWith("/$target$ext") -> 3
                inSub && (rel == targetBase || rel == "$targetBase$ext" || low.endsWith("/$targetBase") || low.endsWith("/$targetBase$ext")) -> 4
                low == targetBase || low == "$targetBase$ext" || low.endsWith("/$targetBase") || low.endsWith("/$targetBase$ext") -> 5
                else -> Int.MAX_VALUE
            }
            if (kind == Int.MAX_VALUE) continue
            val depth = low.count { it == '/' }
            if (kind < bestKind ||
                (kind == bestKind && depth < bestDepth) ||
                (kind == bestKind && depth == bestDepth && low < (best?.lowercase() ?: ""))
            ) {
                best = f
                bestKind = kind
                bestDepth = depth
            }
        }
        return best
    }

    private fun extPriority(path: String): Int {
        val low = path.lowercase()
        return when {
            low.endsWith(".ogg") -> 0
            low.endsWith(".wav") -> 1
            else -> 2
        }
    }

    private fun isIgnoredMetadataEntry(norm: String): Boolean {
        if (norm.startsWith("__MACOSX/", ignoreCase = true)) return true
        return norm.substringAfterLast('/').startsWith("._")
    }

    private fun sanitizeRelativePath(raw: String): String {
        val parts = raw.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
        return if (parts.isEmpty()) "asset" else parts.joinToString("/")
    }

    private fun findEntryCaseInsensitive(zip: ZipFile, normalizedName: String): ZipEntry? {
        zip.getEntry(normalizedName)?.let { return it }
        val en = zip.entries()
        while (en.hasMoreElements()) {
            val e = en.nextElement()
            if (e.name.replace('\\', '/').equals(normalizedName, ignoreCase = true)) return e
        }
        return null
    }

    private fun openZipWithCharsetFallback(file: File): ZipFile {
        val candidates = listOf(Charsets.UTF_8, runCatching { Charset.forName("GBK") }.getOrNull(), Charset.defaultCharset())
            .filterNotNull()
            .distinct()
        var lastErr: Throwable? = null
        for (cs in candidates) {
            try {
                return ZipFile(file, cs)
            } catch (e: IllegalArgumentException) {
                lastErr = e
            }
        }
        throw lastErr ?: IllegalArgumentException("Failed to open ZIP: ${file.name}")
    }

    private fun readFullyOrEof(input: InputStream, buf: ByteArray): Boolean {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) return false
            off += n
        }
        return true
    }

    private fun readExactBytes(input: InputStream, size: Long, tmp: ByteArray): ByteArray {
        val len = size.toInt()
        val out = ByteArrayOutputStream(len.coerceAtLeast(256))
        var rem = size
        while (rem > 0L) {
            val want = minOf(rem, tmp.size.toLong()).toInt()
            val n = input.read(tmp, 0, want)
            if (n < 0) throw IllegalStateException("Unexpected EOF inside tar entry")
            out.write(tmp, 0, n)
            rem -= n
        }
        return out.toByteArray()
    }

    private fun streamExactToFile(input: InputStream, size: Long, dest: File, tmp: ByteArray) {
        FileOutputStream(dest).use { out ->
            var rem = size
            while (rem > 0L) {
                val want = minOf(rem, tmp.size.toLong()).toInt()
                val n = input.read(tmp, 0, want)
                if (n < 0) throw IllegalStateException("Unexpected EOF inside tar entry")
                out.write(tmp, 0, n)
                rem -= n
            }
        }
    }

    private fun skipExact(input: InputStream, size: Long, tmp: ByteArray) {
        var rem = size
        while (rem > 0L) {
            val want = minOf(rem, tmp.size.toLong()).toInt()
            val n = input.read(tmp, 0, want)
            if (n < 0) throw IllegalStateException("Unexpected EOF skipping tar entry")
            rem -= n
        }
    }

    private class CountingInputStream(private val inner: InputStream) : InputStream() {
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = inner.read()
            if (b >= 0) bytesRead++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = inner.read(b, off, len)
            if (n > 0) bytesRead += n
            return n
        }

        override fun close() = inner.close()
    }
}
