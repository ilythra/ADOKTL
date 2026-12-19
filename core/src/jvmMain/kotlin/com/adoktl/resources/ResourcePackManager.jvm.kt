package com.adoktl.resources

import com.adoktl.version.BuildVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

actual object ResourcePackManager {

    private const val BUNDLED_ARCHIVE_RESOURCE = "adoktl-resources.adoktl.xz"
    private const val BUNDLED_INDEX_RESOURCE = "adoktl-resources.index"
    private const val BUNDLED_MANIFEST_RESOURCE = "manifest.json"
    private val XZ_MAGIC = byteArrayOf(0xFD.toByte(), 0x37, 0x7A, 0x58, 0x5A, 0x00)

    private val cachedClasspathIndex: List<String> by lazy {
        val stream = ResourcePackManager::class.java.classLoader?.getResourceAsStream(BUNDLED_INDEX_RESOURCE)
            ?: return@lazy emptyList()
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
    }

    private val lock = Any()
    private val _state = MutableStateFlow(ResourcePackState())
    actual val state: StateFlow<ResourcePackState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    @Volatile
    private var customRootDir: File? = null

    fun configureRootDir(dir: File) {
        synchronized(lock) {
            customRootDir = dir
            initialized = false
        }
        initializeIfNeeded()
    }

    private fun rootDir(): File {
        customRootDir?.let { return it }
        System.getProperty("adoktl.resourceRoot")?.takeIf { it.isNotBlank() }?.let {
            return File(it)
        }
        val os = System.getProperty("os.name")?.lowercase() ?: ""
        val userHome = System.getProperty("user.home") ?: "."
        return when {
            os.contains("win") -> {
                val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                if (appData != null) File(appData, "ADOKTL/resources")
                else File(userHome, ".adoktl/resources")
            }
            os.contains("mac") -> File(userHome, "Library/Application Support/ADOKTL/resources")
            else -> {
                val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                if (xdg != null) File(xdg, "adoktl/resources")
                else File(userHome, ".local/share/adoktl/resources")
            }
        }
    }

    private fun externalArchiveFile(): File = File(rootDir(), "external/adoktl-resources.adoktl.xz")
    private fun externalExtractedDir(): File = File(rootDir(), "external/unpacked")
    private fun bundledExtractedDir(): File = File(rootDir(), "bundled/unpacked")

    private fun testAssetsDir(): File? {
        val raw = System.getProperty("adoktl.testAssetsDir")?.takeIf { it.isNotBlank() } ?: return null
        return File(raw).takeIf { it.isDirectory }
    }

    private fun testI18nDir(): File? {
        val raw = System.getProperty("adoktl.testI18nDir")?.takeIf { it.isNotBlank() } ?: return null
        return File(raw).takeIf { it.isDirectory }
    }

    actual fun initializeIfNeeded() {
        synchronized(lock) {
            if (!initialized) {
                ensureExternalExtractedLocked()
                ensureBundledExtractedLocked()
                initialized = true
            }
            _state.value = computeStateLocked()
        }
    }

    actual fun refreshState(): ResourcePackState {
        synchronized(lock) {
            ensureExternalExtractedLocked()
            ensureBundledExtractedLocked()
            val s = computeStateLocked()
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

        ResourcePackManager::class.java.classLoader?.getResourceAsStream(norm)?.use {
            return it.readBytes()
        }

        testAssetsDir()?.let { td ->
            val f = File(td, norm)
            if (f.isFile) return f.readBytes()
        }
        return null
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
        for (entry in cachedClasspathIndex) {
            if (normPrefix.isEmpty() || entry == normPrefix || entry.startsWith("$normPrefix/")) {
                results.add(entry)
            }
        }
        testAssetsDir()?.let { collect(it) }
        return results.toList().sorted()
    }

    actual fun loadI18nStrings(languageFolder: String): Map<String, String> {
        initializeIfNeeded()
        val normFolder = normalizeRel(languageFolder) ?: return emptyMap()
        val extDir = externalExtractedDir()
        if (hasValidAssets(extDir)) {
            val f = File(extDir, "i18n/$normFolder/strings.xml")
            return if (f.isFile) XmlStringsParser.parse(f.readText(Charsets.UTF_8)) else emptyMap()
        }
        val bundledDir = bundledExtractedDir()
        if (hasValidAssets(bundledDir)) {
            val f = File(bundledDir, "i18n/$normFolder/strings.xml")
            if (f.isFile) return XmlStringsParser.parse(f.readText(Charsets.UTF_8))
        }
        ResourcePackManager::class.java.classLoader?.getResourceAsStream("i18n/$normFolder/strings.xml")?.use {
            return XmlStringsParser.parse(it.reader(Charsets.UTF_8).readText())
        }
        testAssetsDir()?.let { td ->
            val f = File(td, "i18n/$normFolder/strings.xml")
            if (f.isFile) return XmlStringsParser.parse(f.readText(Charsets.UTF_8))
        }
        testI18nDir()?.let { dir ->
            val f = File(dir, "$normFolder/strings.xml")
            if (f.isFile) return XmlStringsParser.parse(f.readText(Charsets.UTF_8))
        }
        return emptyMap()
    }

    actual fun installFromLocalPath(path: String): ResourcePackState {
        val src = File(path)
        if (!src.isFile) throw InvalidResourcePackException("File does not exist: $path")
        synchronized(lock) {
            installArchiveFileLocked(src)
            initialized = true
            val s = computeStateLocked()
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
        synchronized(lock) {
            File(rootDir(), "external").deleteRecursively()
            ensureBundledExtractedLocked()
            val s = computeStateLocked()
            _state.value = s
            return s
        }
    }

    private fun ensureExternalExtractedLocked() {
        val extDir = externalExtractedDir()
        val extArchive = externalArchiveFile()
        if (hasValidAssets(extDir)) return
        if (extArchive.isFile) {
            runCatching {
                extractVerifiedArchive(extArchive, extDir)
            }.onFailure {
                extDir.deleteRecursively()
            }
        }
    }

    private fun ensureBundledExtractedLocked() {
        val bundledDir = bundledExtractedDir()
        val markerFile = File(bundledDir, ".bundled_tag")
        val targetTag = "${BuildVersion.RAW_TAG}:${BuildVersion.VARIANT}"
        if (hasValidAssets(bundledDir) && markerFile.isFile && markerFile.readText() == targetTag) {
            return
        }
        val stream = ResourcePackManager::class.java.classLoader.getResourceAsStream(BUNDLED_ARCHIVE_RESOURCE)
            ?: return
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

    private fun hasClasspathUnpackedAssets(): Boolean {
        val loader = ResourcePackManager::class.java.classLoader ?: return false
        return loader.getResource("assets/planets/planet_red.png") != null &&
            loader.getResource("assets/planets/planet_blue.png") != null
    }

    private fun computeStateLocked(): ResourcePackState {
        val hasExternal = hasValidAssets(externalExtractedDir())
        val hasClasspathUnpacked = hasClasspathUnpackedAssets()
        val hasBundled = hasClasspathUnpacked ||
            hasValidAssets(bundledExtractedDir()) ||
            ResourcePackManager::class.java.classLoader.getResource(BUNDLED_ARCHIVE_RESOURCE) != null
        val hasTestDir = testAssetsDir()?.let { hasValidAssets(it) } == true

        val source = when {
            hasExternal -> ResourceSource.EXTERNAL
            hasBundled -> ResourceSource.BUNDLED
            hasTestDir -> ResourceSource.TEST_DIR
            else -> ResourceSource.NONE
        }
        val activeDir = when (source) {
            ResourceSource.EXTERNAL -> externalExtractedDir()
            ResourceSource.BUNDLED -> bundledExtractedDir().takeIf { hasValidAssets(it) }
            ResourceSource.TEST_DIR -> testAssetsDir()
            ResourceSource.NONE -> null
        }
        val ver = activeDir?.let { parseManifestVersion(File(it, "manifest.json")) }
            ?.takeIf { it.isNotBlank() }
            ?: if (source == ResourceSource.BUNDLED && hasClasspathUnpacked) parseClasspathManifestVersion() else ""
        val count = activeDir?.walkTopDown()?.count { it.isFile && !it.name.startsWith(".") }
            ?: if (source == ResourceSource.BUNDLED && hasClasspathUnpacked) cachedClasspathIndex.size else 0
        val langs = discoverAvailableLanguagesLocked(source, activeDir)
        return ResourcePackState(
            source = source,
            versionTag = ver,
            hasBundledFallback = hasBundled,
            hasExternalOverride = hasExternal,
            activeFileCount = count,
            availableLanguages = langs
        )
    }

    private fun discoverAvailableLanguagesLocked(source: ResourceSource, activeDir: File?): List<String> {
        val i18nDir = when (source) {
            ResourceSource.EXTERNAL, ResourceSource.BUNDLED -> activeDir?.let { File(it, "i18n") }
            ResourceSource.TEST_DIR -> {
                val sub = activeDir?.let { File(it, "i18n") }
                if (sub != null && sub.isDirectory) sub else testI18nDir()
            }
            ResourceSource.NONE -> null
        }
        if (i18nDir != null && i18nDir.isDirectory) {
            val tags = i18nDir.listFiles()
                ?.filter { it.isDirectory && File(it, "strings.xml").isFile }
                ?.mapNotNull { I18nLocaleFolders.folderToLanguageTag(it.name) }
                ?: emptyList()
            return I18nLocaleFolders.sortLanguageTags(tags)
        }
        if (source == ResourceSource.BUNDLED && cachedClasspathIndex.isNotEmpty()) {
            val tags = cachedClasspathIndex
                .filter { it.startsWith("i18n/") && it.endsWith("/strings.xml") }
                .mapNotNull { entry ->
                    val folder = entry.removePrefix("i18n/").substringBefore('/')
                    I18nLocaleFolders.folderToLanguageTag(folder)
                }
                .distinct()
            return I18nLocaleFolders.sortLanguageTags(tags)
        }
        return emptyList()
    }

    private fun parseClasspathManifestVersion(): String {
        val text = ResourcePackManager::class.java.classLoader
            ?.getResourceAsStream(BUNDLED_MANIFEST_RESOURCE)
            ?.use { it.reader(Charsets.UTF_8).readText() }
            ?: return ""
        val match = Regex(""""version"\s*:\s*"([^"]*)"""").find(text)
        return match?.groupValues?.getOrNull(1) ?: ""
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
