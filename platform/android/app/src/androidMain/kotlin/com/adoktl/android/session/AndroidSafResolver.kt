package com.adoktl.android.session

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import com.adoktl.level.LevelData
import com.adoktl.level.LevelParser
import com.adoktl.play.LevelPlayer
import com.adoktl.util.DebugLog
import java.io.File
import java.io.FileOutputStream

/**
 * Resolves sibling audio/image assets for Android `content://` and `file://` URIs
 * under Scoped Storage, reusing persisted SAF tree permissions whenever available
 * and staging referenced files into a session temporary directory.
 */
object AndroidSafResolver {

    private const val SAF_REF_PREFIX = "saf-tree::"
    private const val SAF_DOC_DELIM = "::doc::"
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    private val AUDIO_EXTS = setOf("ogg", "wav", "mp3", "m4a", "flac")

    data class SafFolderRef(
        val treeUri: Uri,
        val dirDocId: String
    )

    sealed class OpenDocResolution {
        data class DirectFile(
            val file: File,
            val displayName: String,
            val baseDir: String?
        ) : OpenDocResolution()

        data class NeedsFolderPermission(
            val copiedFile: File,
            val displayName: String,
            val initialFolderUri: Uri?,
            val documentUri: Uri
        ) : OpenDocResolution()
    }

    fun isSafRef(value: String?): Boolean =
        !value.isNullOrBlank() && (value.startsWith(SAF_REF_PREFIX) || value.startsWith("content://"))

    fun encodeSafRef(treeUri: Uri, dirDocId: String): String {
        val encTree = Uri.encode(treeUri.toString())
        val encDoc = Uri.encode(dirDocId)
        return "$SAF_REF_PREFIX$encTree$SAF_DOC_DELIM$encDoc"
    }

    fun parseSafRef(value: String?): SafFolderRef? {
        if (value.isNullOrBlank()) return null
        if (value.startsWith(SAF_REF_PREFIX)) {
            val rest = value.removePrefix(SAF_REF_PREFIX)
            val idx = rest.indexOf(SAF_DOC_DELIM)
            if (idx <= 0) return null
            val treeStr = Uri.decode(rest.substring(0, idx))
            val docId = Uri.decode(rest.substring(idx + SAF_DOC_DELIM.length))
            val treeUri = runCatching { Uri.parse(treeStr) }.getOrNull() ?: return null
            return SafFolderRef(treeUri, docId)
        }
        if (value.startsWith("content://")) {
            val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return null
            val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
            return SafFolderRef(uri, docId)
        }
        return null
    }

    /**
     * Resolves an opened `.adofai` document [uri] (via OpenDocument or VIEW Intent).
     * Returns direct filesystem / persisted SAF folder access if available, or flags
     * [OpenDocResolution.NeedsFolderPermission] when external chart assets require folder access.
     */
    fun prepareOpenedAdofai(
        context: Context,
        uri: Uri,
        copiedFile: File,
        displayName: String
    ): OpenDocResolution {
        // 1. file:// URI directly readable from disk
        if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.let { path ->
                val f = File(path)
                if (f.isFile && f.canRead()) {
                    return OpenDocResolution.DirectFile(
                        file = f,
                        displayName = displayName,
                        baseDir = f.parentFile?.absolutePath
                    )
                }
            }
        }

        // 2. Direct filesystem check when legacy / app-scoped storage is readable
        resolveDirectExternalParentDir(uri)?.let { dir ->
            return OpenDocResolution.DirectFile(
                file = copiedFile,
                displayName = displayName,
                baseDir = dir.absolutePath
            )
        }

        // 3. Reuse an already-persisted SAF tree permission covering this chart's folder
        findCoveringTreeRef(context, uri, displayName)?.let { safRef ->
            return OpenDocResolution.DirectFile(
                file = copiedFile,
                displayName = displayName,
                baseDir = encodeSafRef(safRef.treeUri, safRef.dirDocId)
            )
        }

        // 4. Only prompt for folder permission if the chart actually references external audio/images
        if (chartNeedsExternalAssets(copiedFile)) {
            return OpenDocResolution.NeedsFolderPermission(
                copiedFile = copiedFile,
                displayName = displayName,
                initialFolderUri = buildInitialFolderUri(uri),
                documentUri = uri
            )
        }

        return OpenDocResolution.DirectFile(
            file = copiedFile,
            displayName = displayName,
            baseDir = copiedFile.parentFile?.absolutePath
        )
    }

    fun resolveTreeForDocument(
        context: Context,
        treeUri: Uri,
        originalDocUri: Uri?,
        displayName: String
    ): String {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val treeRootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return treeUri.toString()

        if (originalDocUri != null && originalDocUri.authority == EXTERNAL_STORAGE_AUTHORITY &&
            treeUri.authority == EXTERNAL_STORAGE_AUTHORITY
        ) {
            val docId = runCatching { DocumentsContract.getDocumentId(originalDocUri) }.getOrNull()
            val parentDocId = docId?.let { parentDocumentId(it) }
            if (parentDocId != null && isAncestorDocId(treeRootId, parentDocId)) {
                if (canQueryChildren(context, treeUri, parentDocId)) {
                    return encodeSafRef(treeUri, parentDocId)
                }
            }
        }

        // Fallback: search the granted tree (up to 3 levels) for a folder containing displayName
        val foundParentId = findParentDocIdByFileName(context, treeUri, treeRootId, displayName, maxDepth = 3)
        return encodeSafRef(treeUri, foundParentId ?: treeRootId)
    }

    fun buildInitialFolderUri(documentUri: Uri): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return try {
            if (documentUri.authority == EXTERNAL_STORAGE_AUTHORITY) {
                val docId = DocumentsContract.getDocumentId(documentUri)
                val parentId = parentDocumentId(docId)
                if (parentId != null) {
                    DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, parentId)
                } else {
                    documentUri
                }
            } else {
                documentUri
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Stages audio and required decoration/background/track images referenced by [level] & [player]
     * from the SAF folder described by [safRef] into [stagingDir].
     * Returns the staged audio [File] if found.
     */
    fun stageNeededAssets(
        context: Context,
        safRef: SafFolderRef,
        level: LevelData,
        player: LevelPlayer,
        stagingDir: File,
        isCancelled: () -> Boolean = { false },
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): File? {
        val dirCache = HashMap<String, List<DocChild>>()
        val rootChildren = listChildrenCached(context, safRef.treeUri, safRef.dirDocId, dirCache)

        val neededRelImages = LinkedHashSet<String>()
        for (p in player.requiredImages) {
            if (p.isNotBlank()) neededRelImages.add(p)
        }
        if (level.settings.trackTexture.isNotBlank()) neededRelImages.add(level.settings.trackTexture)
        if (level.settings.bgImage.isNotBlank()) neededRelImages.add(level.settings.bgImage)

        // Locate audio document
        var audioDoc: Pair<String, Uri>? = null
        val songName = level.settings.songFilename.trim()
        if (songName.isNotBlank()) {
            resolveRelativeDoc(context, safRef.treeUri, safRef.dirDocId, songName, dirCache)?.let { child ->
                audioDoc = child.name to DocumentsContract.buildDocumentUriUsingTree(safRef.treeUri, child.docId)
            }
        }
        if (audioDoc == null) {
            val stem = level.settings.song.trim()
            if (stem.isNotBlank()) {
                val match = rootChildren.firstOrNull { c ->
                    !c.isDir && AUDIO_EXTS.any { ext -> c.name.equals("$stem.$ext", ignoreCase = true) }
                }
                if (match != null) {
                    audioDoc = match.name to DocumentsContract.buildDocumentUriUsingTree(safRef.treeUri, match.docId)
                }
            }
        }
        if (audioDoc == null) {
            val fallback = rootChildren.firstOrNull { c ->
                !c.isDir && c.name.substringAfterLast('.', "").lowercase() in AUDIO_EXTS
            }
            if (fallback != null) {
                audioDoc = fallback.name to DocumentsContract.buildDocumentUriUsingTree(safRef.treeUri, fallback.docId)
            }
        }

        val totalSteps = (if (audioDoc != null) 1 else 0) + neededRelImages.size
        var doneSteps = 0

        var stagedAudioFile: File? = null
        if (audioDoc != null && !isCancelled()) {
            val (name, docUri) = audioDoc!!
            val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val dest = File(stagingDir, safeName)
            if (copyDocumentToFile(context, docUri, dest)) {
                stagedAudioFile = dest
            }
            doneSteps++
            onProgress(doneSteps, totalSteps.coerceAtLeast(1))
        }

        for (rawImg in neededRelImages) {
            if (isCancelled()) break
            val child = resolveRelativeDoc(context, safRef.treeUri, safRef.dirDocId, rawImg, dirCache)
            if (child != null) {
                val normRel = normalizeSafeRelPath(rawImg)
                if (normRel.isNotEmpty()) {
                    val dest = File(stagingDir, normRel)
                    dest.parentFile?.mkdirs()
                    if (!dest.exists()) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(safRef.treeUri, child.docId)
                        copyDocumentToFile(context, docUri, dest)
                    }
                }
            }
            doneSteps++
            onProgress(doneSteps, totalSteps.coerceAtLeast(1))
        }

        return stagedAudioFile
    }

    private data class DocChild(
        val docId: String,
        val name: String,
        val isDir: Boolean
    )

    private fun resolveRelativeDoc(
        context: Context,
        treeUri: Uri,
        rootDocId: String,
        rawPath: String,
        dirCache: MutableMap<String, List<DocChild>>
    ): DocChild? {
        val parts = rawPath.replace('\\', '/').trim().removePrefix("./")
            .split('/')
            .filter { it.isNotEmpty() && it != "." && it != ".." }
        if (parts.isEmpty()) return null

        var curDocId = rootDocId
        for (i in 0 until parts.size - 1) {
            val children = listChildrenCached(context, treeUri, curDocId, dirCache)
            val seg = parts[i]
            val nextDir = children.firstOrNull { it.isDir && it.name == seg }
                ?: children.firstOrNull { it.isDir && it.name.equals(seg, ignoreCase = true) }
                ?: return null
            curDocId = nextDir.docId
        }
        val leaf = parts.last()
        val children = listChildrenCached(context, treeUri, curDocId, dirCache)
        return children.firstOrNull { !it.isDir && it.name == leaf }
            ?: children.firstOrNull { !it.isDir && it.name.equals(leaf, ignoreCase = true) }
    }

    private fun normalizeSafeRelPath(rawPath: String): String =
        rawPath.replace('\\', '/').trim().removePrefix("./")
            .split('/')
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .joinToString("/")

    private fun listChildrenCached(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        cache: MutableMap<String, List<DocChild>>
    ): List<DocChild> {
        cache[parentDocId]?.let { return it }
        val result = ArrayList<DocChild>()
        try {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                val idCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (c.moveToNext()) {
                    val id = if (idCol >= 0) c.getString(idCol) else continue
                    val name = if (nameCol >= 0) c.getString(nameCol) else continue
                    val mime = if (mimeCol >= 0) c.getString(mimeCol) else null
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    result.add(DocChild(id, name, isDir))
                }
            }
        } catch (t: Throwable) {
            DebugLog.log("SAF listChildren failed for $parentDocId: ${t.message}")
        }
        cache[parentDocId] = result
        return result
    }

    private fun copyDocumentToFile(context: Context, docUri: Uri, dest: File): Boolean = try {
        context.contentResolver.openInputStream(docUri)?.use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output, 64 * 1024) }
        } != null && dest.exists()
    } catch (t: Throwable) {
        DebugLog.log("SAF copy failed for ${dest.name}: ${t.message}")
        false
    }

    private fun resolveDirectExternalParentDir(uri: Uri): File? {
        if (uri.authority != EXTERNAL_STORAGE_AUTHORITY) return null
        val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
        val colon = docId.indexOf(':')
        if (colon <= 0) return null
        val root = docId.substring(0, colon)
        val rel = docId.substring(colon + 1)
        val file = when (root) {
            "raw" -> File(rel)
            "primary" -> {
                @Suppress("DEPRECATION")
                val base = Environment.getExternalStorageDirectory()
                File(base, rel)
            }
            else -> return null
        }
        val parent = file.parentFile ?: return null
        return if (parent.isDirectory && parent.canRead() && file.canRead()) parent else null
    }

    private fun findCoveringTreeRef(context: Context, docUri: Uri, displayName: String): SafFolderRef? {
        val perms = try {
            context.contentResolver.persistedUriPermissions
        } catch (_: Throwable) {
            return null
        }
        if (perms.isEmpty()) return null

        val docId = if (docUri.authority == EXTERNAL_STORAGE_AUTHORITY) {
            runCatching { DocumentsContract.getDocumentId(docUri) }.getOrNull()
        } else null
        val parentDocId = docId?.let { parentDocumentId(it) }

        for (perm in perms) {
            if (!perm.isReadPermission) continue
            val treeUri = perm.uri
            val treeRootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
            if (parentDocId != null && treeUri.authority == EXTERNAL_STORAGE_AUTHORITY &&
                isAncestorDocId(treeRootId, parentDocId) && canQueryChildren(context, treeUri, parentDocId)
            ) {
                return SafFolderRef(treeUri, parentDocId)
            }
        }

        // Secondary search inside persisted trees when URI wasn't from ExternalStorageProvider
        for (perm in perms) {
            if (!perm.isReadPermission) continue
            val treeUri = perm.uri
            val treeRootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
            val found = findParentDocIdByFileName(context, treeUri, treeRootId, displayName, maxDepth = 2)
            if (found != null) return SafFolderRef(treeUri, found)
        }
        return null
    }

    private fun findParentDocIdByFileName(
        context: Context,
        treeUri: Uri,
        dirDocId: String,
        targetName: String,
        maxDepth: Int
    ): String? {
        val cache = HashMap<String, List<DocChild>>()
        fun search(curId: String, depth: Int): String? {
            val children = listChildrenCached(context, treeUri, curId, cache)
            if (children.any { !it.isDir && it.name.equals(targetName, ignoreCase = true) }) {
                return curId
            }
            if (depth <= 0) return null
            for (c in children) {
                if (c.isDir) {
                    search(c.docId, depth - 1)?.let { return it }
                }
            }
            return null
        }
        return search(dirDocId, maxDepth)
    }

    private fun canQueryChildren(context: Context, treeUri: Uri, dirDocId: String): Boolean = try {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
        context.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
            null,
            null,
            null
        )?.use { true } ?: false
    } catch (_: Throwable) {
        false
    }

    private fun parentDocumentId(docId: String): String? {
        val colon = docId.indexOf(':')
        if (colon < 0) return null
        val root = docId.substring(0, colon)
        val rel = docId.substring(colon + 1)
        val slash = rel.lastIndexOf('/')
        val parentRel = if (slash >= 0) rel.substring(0, slash) else ""
        return "$root:$parentRel"
    }

    private fun isAncestorDocId(treeRootId: String, targetParentId: String): Boolean {
        val tc = treeRootId.indexOf(':')
        val pc = targetParentId.indexOf(':')
        if (tc <= 0 || pc <= 0) return false
        val tRoot = treeRootId.substring(0, tc)
        val pRoot = targetParentId.substring(0, pc)
        if (!tRoot.equals(pRoot, ignoreCase = true)) return false
        val tRel = treeRootId.substring(tc + 1).trimEnd('/')
        val pRel = targetParentId.substring(pc + 1).trimEnd('/')
        return tRel.isEmpty() || pRel.equals(tRel, ignoreCase = true) ||
            pRel.startsWith("$tRel/", ignoreCase = true)
    }

    private fun chartNeedsExternalAssets(file: File): Boolean {
        return try {
            val raw = file.readText()
            val parsed = LevelParser.parse(raw)
            parsed.settings.songFilename.isNotBlank() ||
                parsed.settings.bgImage.isNotBlank() ||
                parsed.settings.trackTexture.isNotBlank() ||
                parsed.decorations.any { it.getString("decorationImage").isNotBlank() } ||
                parsed.actions.any { a ->
                    a.getString("bgImage").isNotBlank() ||
                        a.getString("decorationImage").isNotBlank() ||
                        a.getString("trackTexture").isNotBlank()
                }
        } catch (_: Throwable) {
            false
        }
    }
}
