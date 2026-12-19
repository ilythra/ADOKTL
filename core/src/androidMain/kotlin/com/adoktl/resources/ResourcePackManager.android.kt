package com.adoktl.resources

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import com.adoktl.version.BuildVersion
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

actual object ResourcePackManager {

    private const val BUNDLED_ARCHIVE_ASSET = "adoktl-resources.adoktl.xz"
    private val XZ_MAGIC = byteArrayOf(0xFD.toByte(), 0x37, 0x7A, 0x58, 0x5A, 0x00)

    private val lock = Any()
    private val _state = MutableStateFlow(ResourcePackState())
    actual val state: StateFlow<ResourcePackState> = _state.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    fun configure(context: Context) {
        synchronized(lock) {
            appContext = context.applicationContext
            initialized = false
        }
        initializeIfNeeded()
    }

    private fun rootDir(): File {
        val ctx = appContext ?: error("ResourcePackManager.configure(context) must be called first on Android")
        return File(ctx.filesDir, "adoktl_resources")
    }

    private fun externalArchiveFile(): File = File(rootDir(), "external/adoktl-resources.adoktl.xz")
    private fun externalExtractedDir(): File = File(rootDir(), "external/unpacked")
    private fun bundledExtractedDir(): File = File(rootDir(), "bundled/unpacked")

    actual fun initializeIfNeeded() {
        val ctx = appContext ?: return
        synchronized(lock) {
            if (!initialized) {
                ensureExternalExtractedLocked()
                ensureBundledExtractedLocked(ctx)
                initialized = true
            }
            _state.value = computeStateLocked(ctx)
        }
    }

    actual fun refreshState(): ResourcePackState {
        val ctx = appContext ?: return _state.value
        synchronized(lock) {
            ensureExternalExtractedLocked()
            ensureBundledExtractedLocked(ctx)
            val s = computeStateLocked(ctx)
            _state.value = s
            return s
        }
    }

    actual fun openAssetBytes(relativePath: String): ByteArray? {
        initializeIfNeeded()
        val norm = normalizeRel(relativePath) ?: return null
        val extFile = File(externalExtractedDir(), norm)
        if (extFile.isFile) return extFile.readBytes()

        val bundledFile = File(bundledExtractedDir(), norm)
        if (bundledFile.isFile) return bundledFile.readBytes()

        // Also check Android AssetManager directly (e.g., XAPK install-time asset pack slices)
        val ctx = appContext ?: return null
        return runCatching {
            ctx.assets.open(norm).use { it.readBytes() }
        }.getOrNull()
    }

    actual fun readTextAsset(relativePath: String): String? =
        openAssetBytes(relativePath)?.toString(Charsets.UTF_8)

    actual fun listRelativeFiles(prefix: String): List<String> {
        initializeIfNeeded()
        val normPrefix = normalizeRel(prefix)?.trimEnd('/') ?: ""
        val results = LinkedHashSet<String>()

        fun collect(baseDir: File) {
            val target = if (normPrefix.isEmpty()) baseDir else File(baseDir, normPrefix)
            if (!target.isDirectory) return
            target.walkTopDown().filter { it.isFile }.forEach { f ->
                results.add(f.relativeTo(baseDir).invariantSeparatorsPath)
            }
        }

        collect(externalExtractedDir())
        collect(bundledExtractedDir())

        appContext?.let { ctx ->
            if (normPrefix.isNotEmpty()) {
                collectApkAssets(ctx, normPrefix, results)
            }
        }
        return results.toList().sorted()
    }

    private fun collectApkAssets(ctx: Context, relDir: String, out: MutableSet<String>) {
        val children = runCatching { ctx.assets.list(relDir) }.getOrNull() ?: return
        if (children.isEmpty()) {
            out.add(relDir)
            return
        }
        for (child in children) {
            val full = "$relDir/$child"
            val sub = runCatching { ctx.assets.list(full) }.getOrNull()
            if (sub != null && sub.isNotEmpty()) {
                collectApkAssets(ctx, full, out)
            } else {
                out.add(full)
            }
        }
    }

    actual fun loadI18nStrings(languageFolder: String): Map<String, String> {
        initializeIfNeeded()
        val normFolder = normalizeRel(languageFolder) ?: return emptyMap()
        val extDir = externalExtractedDir()
        if (hasValidAssets(extDir)) {
            val f = File(extDir, "i18n/$normFolder/strings.xml")
            return if (f.isFile) XmlStringsParser.parse(f.readText(Charsets.UTF_8)) else emptyMap()
        }
        val xml = readTextAsset("i18n/$normFolder/strings.xml") ?: return emptyMap()
        return XmlStringsParser.parse(xml)
    }

    fun installFromUri(uri: Uri): ResourcePackState {
        val ctx = appContext ?: error("Android context not configured")
        val tmpDir = File(rootDir(), "tmp").apply { mkdirs() }
        val tmpFile = File(tmpDir, "import_${System.nanoTime()}.adoktl.xz")
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpFile).use { output -> input.copyTo(output, 64 * 1024) }
            } ?: throw InvalidResourcePackException("Unable to open selected resource file")
            return installFromLocalPath(tmpFile.absolutePath)
        } finally {
            tmpFile.delete()
        }
    }

    actual fun installFromLocalPath(path: String): ResourcePackState {
        val ctx = appContext ?: error("Android context not configured")
        val src = File(path)
        if (!src.isFile) throw InvalidResourcePackException("File does not exist: $path")
        synchronized(lock) {
            installArchiveFileLocked(src)
            initialized = true
            val s = computeStateLocked(ctx)
            _state.value = s
            return s
        }
    }

    actual fun downloadAndInstall(
        url: String,
        isCancelled: () -> Boolean,
        onProgress: (ResourceTransferProgress) -> Unit
    ): ResourcePackState {
        val trimmedUrl = url.trim()
        require(trimmedUrl.startsWith("http://", ignoreCase = true) || trimmedUrl.startsWith("https://", ignoreCase = true)) {
            "URL must start with http:// or https://"
        }
        val tmpDir = File(rootDir(), "tmp").apply { mkdirs() }
        val tmpFile = File(tmpDir, "download_${System.nanoTime()}.adoktl.xz")
        try {
            downloadUrlWithRedirects(trimmedUrl, tmpFile, isCancelled, onProgress)
            if (isCancelled()) throw InterruptedException("Cancelled")
            onProgress(ResourceTransferProgress("installing", tmpFile.length(), tmpFile.length()))
            return installFromLocalPath(tmpFile.absolutePath)
        } finally {
            tmpFile.delete()
        }
    }

    actual fun clearExternalOverride(): ResourcePackState {
        val ctx = appContext ?: return _state.value
        synchronized(lock) {
            File(rootDir(), "external").deleteRecursively()
            ensureBundledExtractedLocked(ctx)
            val s = computeStateLocked(ctx)
            _state.value = s
            return s
        }
    }

    private fun ensureExternalExtractedLocked() {
        val extDir = externalExtractedDir()
        val extArchive = externalArchiveFile()
        if (hasValidAssets(extDir)) return
        if (extArchive.isFile) {
            runCatching { extractVerifiedArchive(extArchive, extDir) }
                .onFailure { extDir.deleteRecursively() }
        }
    }

    private fun ensureBundledExtractedLocked(ctx: Context) {
        val bundledDir = bundledExtractedDir()
        val markerFile = File(bundledDir, ".bundled_tag")
        val targetTag = "${BuildVersion.RAW_TAG}:${BuildVersion.VARIANT}"
        if (hasValidAssets(bundledDir) && markerFile.isFile && markerFile.readText() == targetTag) {
            return
        }
        val stream = runCatching { ctx.assets.open(BUNDLED_ARCHIVE_ASSET) }.getOrNull() ?: return
        val tmpDir = File(rootDir(), "tmp").apply { mkdirs() }
        val tmpArc = File(tmpDir, "bundled_${System.nanoTime()}.adoktl.xz")
        try {
            stream.use { input ->
                FileOutputStream(tmpArc).use { output -> input.copyTo(output, 64 * 1024) }
            }
            extractVerifiedArchive(tmpArc, bundledDir)
            markerFile.writeText(targetTag)
        } finally {
            tmpArc.delete()
        }
    }

    private fun installArchiveFileLocked(srcFile: File) {
        val extRoot = File(rootDir(), "external").apply { mkdirs() }
        val extDir = externalExtractedDir()
        val extArchive = externalArchiveFile()
        val stageDir = File(rootDir(), "tmp/stage_${System.nanoTime()}")
        try {
            extractVerifiedArchive(srcFile, stageDir)
            val tmpSavedArc = File(extRoot, "adoktl-resources.adoktl.xz.new")
            srcFile.copyTo(tmpSavedArc, overwrite = true)
            if (extDir.exists()) extDir.deleteRecursively()
            if (!stageDir.renameTo(extDir)) {
                stageDir.copyRecursively(extDir, overwrite = true)
            }
            if (extArchive.exists()) extArchive.delete()
            if (!tmpSavedArc.renameTo(extArchive)) {
                tmpSavedArc.copyTo(extArchive, overwrite = true)
                tmpSavedArc.delete()
            }
        } finally {
            stageDir.deleteRecursively()
        }
    }

    private fun extractVerifiedArchive(archiveFile: File, targetDir: File) {
        verifyXzMagic(archiveFile)
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        try {
            FileInputStream(archiveFile).use { fis ->
                BufferedInputStream(fis, 64 * 1024).use { bis ->
                    XZInputStream(bis).use { xzis ->
                        val reader = object : StreamingTarExtractor.ByteReader {
                            override fun readExact(dst: ByteArray, offset: Int, length: Int): Boolean {
                                var total = 0
                                while (total < length) {
                                    val n = xzis.read(dst, offset + total, length - total)
                                    if (n < 0) {
                                        if (total == 0) return false
                                        throw InvalidResourcePackException("Unexpected end of tar stream")
                                    }
                                    total += n
                                }
                                return true
                            }
                        }
                        val sink = object : StreamingTarExtractor.StreamSink {
                            override fun writeFile(
                                relativePath: String,
                                size: Long,
                                consumePayload: (ByteArray, (Int) -> Unit) -> Unit
                            ) {
                                val dest = File(targetDir, relativePath)
                                dest.parentFile?.mkdirs()
                                val buf = ByteArray(32 * 1024)
                                BufferedOutputStream(FileOutputStream(dest), 32 * 1024).use { out ->
                                    consumePayload(buf) { count -> out.write(buf, 0, count) }
                                }
                            }
                        }
                        StreamingTarExtractor.extract(reader, sink)
                    }
                }
            }
        } catch (e: InvalidResourcePackException) {
            targetDir.deleteRecursively()
            throw e
        } catch (t: Throwable) {
            targetDir.deleteRecursively()
            throw InvalidResourcePackException("Invalid .adoktl.xz archive: ${t.message}", t)
        }

        if (!hasValidAssets(targetDir)) {
            targetDir.deleteRecursively()
            throw InvalidResourcePackException("Resource archive missing required assets/")
        }
    }

    private fun verifyXzMagic(file: File) {
        if (file.length() < XZ_MAGIC.size) {
            throw InvalidResourcePackException("File too small to be a valid .adoktl.xz archive")
        }
        val magic = ByteArray(XZ_MAGIC.size)
        FileInputStream(file).use { it.read(magic) }
        if (!magic.contentEquals(XZ_MAGIC)) {
            throw InvalidResourcePackException("File header does not match XZ format (.adoktl.xz)")
        }
    }

    private fun hasValidAssets(dir: File): Boolean =
        dir.isDirectory &&
            File(dir, "assets/planets/planet_red.png").isFile &&
            File(dir, "assets/planets/planet_blue.png").isFile

    private fun hasRawApkAssets(ctx: Context): Boolean = runCatching {
        ctx.assets.open("assets/planets/planet_red.png").close()
        true
    }.getOrDefault(false)

    private fun computeStateLocked(ctx: Context): ResourcePackState {
        val hasExternal = hasValidAssets(externalExtractedDir())
        val hasBundled = hasValidAssets(bundledExtractedDir()) || hasRawApkAssets(ctx) || runCatching {
            ctx.assets.open(BUNDLED_ARCHIVE_ASSET).close(); true
        }.getOrDefault(false)

        val source = when {
            hasExternal -> ResourceSource.EXTERNAL
            hasBundled -> ResourceSource.BUNDLED
            else -> ResourceSource.NONE
        }
        val activeDir = when (source) {
            ResourceSource.EXTERNAL -> externalExtractedDir()
            ResourceSource.BUNDLED -> bundledExtractedDir()
            else -> null
        }
        val ver = activeDir?.let { parseManifestVersion(File(it, "manifest.json")) }
            ?.takeIf { it.isNotBlank() }
            ?: if (source == ResourceSource.BUNDLED) {
                runCatching {
                    ctx.assets.open("manifest.json").use { it.reader(Charsets.UTF_8).readText() }
                }.getOrNull()?.let { text ->
                    Regex(""""version"\s*:\s*"([^"]*)"""").find(text)?.groupValues?.getOrNull(1)
                } ?: ""
            } else ""
        val count = activeDir?.walkTopDown()?.count { it.isFile && !it.name.startsWith(".") }
            ?.takeIf { it > 0 }
            ?: if (source == ResourceSource.BUNDLED) {
                runCatching {
                    ctx.assets.open("adoktl-resources.index").bufferedReader(Charsets.UTF_8).useLines { lines ->
                        lines.count { it.isNotBlank() }
                    }
                }.getOrDefault(0)
            } else 0
        val langs = discoverAvailableLanguagesLocked(ctx, source, activeDir)
        return ResourcePackState(
            source = source,
            versionTag = ver,
            hasBundledFallback = hasBundled,
            hasExternalOverride = hasExternal,
            activeFileCount = count,
            availableLanguages = langs
        )
    }

    private fun discoverAvailableLanguagesLocked(
        ctx: Context,
        source: ResourceSource,
        activeDir: File?
    ): List<String> {
        if (source == ResourceSource.NONE) return emptyList()
        val discovered = LinkedHashSet<String>()
        val i18nDir = activeDir?.let { File(it, "i18n") }
        if (i18nDir != null && i18nDir.isDirectory) {
            i18nDir.listFiles()
                ?.filter { it.isDirectory && File(it, "strings.xml").isFile }
                ?.mapNotNullTo(discovered) { I18nLocaleFolders.folderToLanguageTag(it.name) }
        }
        if (source == ResourceSource.BUNDLED) {
            val apkFolders = runCatching { ctx.assets.list("i18n") }.getOrNull()
            apkFolders?.forEach { folder ->
                val hasStrings = runCatching {
                    ctx.assets.open("i18n/$folder/strings.xml").close()
                    true
                }.getOrDefault(false)
                if (hasStrings) {
                    I18nLocaleFolders.folderToLanguageTag(folder)?.let { discovered.add(it) }
                }
            }
            if (discovered.isEmpty()) {
                discovered.addAll(detectArscLanguages(ctx))
            }
        }
        return I18nLocaleFolders.sortLanguageTags(discovered)
    }

    private fun detectArscLanguages(ctx: Context): List<String> {
        val pkg = ctx.packageName
        val probeId = ctx.resources.getIdentifier("section_rendering", "string", pkg)
        if (probeId == 0) return emptyList()
        val enCfg = Configuration(ctx.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        val enText = runCatching { ctx.createConfigurationContext(enCfg).resources.getString(probeId) }.getOrNull()
            ?: return emptyList()
        val langs = LinkedHashSet<String>()
        langs.add("en")
        for (rawTag in ctx.assets.locales) {
            if (rawTag.isNullOrBlank()) continue
            val norm = I18nLocaleFolders.normalizeLanguageTag(rawTag)
            if (norm == "en") continue
            val loc = Locale.forLanguageTag(norm)
            val cfg = Configuration(ctx.resources.configuration).apply { setLocale(loc) }
            val text = runCatching { ctx.createConfigurationContext(cfg).resources.getString(probeId) }.getOrNull()
            if (text != null && text != enText) {
                langs.add(norm)
            }
        }
        return langs.toList()
    }

    private fun parseManifestVersion(manifest: File): String {
        if (!manifest.isFile) return ""
        val text = runCatching { manifest.readText() }.getOrNull() ?: return ""
        val match = Regex(""""version"\s*:\s*"([^"]*)"""").find(text)
        return match?.groupValues?.getOrNull(1) ?: ""
    }

    private fun normalizeRel(raw: String): String? {
        val parts = raw.replace('\\', '/').trim().trimStart('/').split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }

    private fun downloadUrlWithRedirects(
        startUrl: String,
        dest: File,
        isCancelled: () -> Boolean,
        onProgress: (ResourceTransferProgress) -> Unit
    ) {
        var currentUrl = startUrl
        for (redirect in 0 until 6) {
            if (isCancelled()) throw InterruptedException("Cancelled")
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "ADOKTL/${BuildVersion.RAW_TAG}")
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location") ?: error("Redirect missing Location header")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    continue
                }
                if (code !in 200..299) {
                    error("HTTP $code")
                }
                val total = conn.contentLengthLong
                var downloaded = 0L
                val buf = ByteArray(32 * 1024)
                onProgress(ResourceTransferProgress("downloading", 0L, total))
                conn.inputStream.use { input ->
                    BufferedOutputStream(FileOutputStream(dest), 32 * 1024).use { out ->
                        while (true) {
                            if (isCancelled()) throw InterruptedException("Cancelled")
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            downloaded += n
                            onProgress(ResourceTransferProgress("downloading", downloaded, total))
                        }
                    }
                }
                return
            } finally {
                conn.disconnect()
            }
        }
        error("Too many HTTP redirects")
    }
}
