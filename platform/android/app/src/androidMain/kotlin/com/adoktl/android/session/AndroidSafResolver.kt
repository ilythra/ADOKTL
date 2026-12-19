package com.adoktl.android.session

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.adoktl.level.LevelData
import com.adoktl.play.LevelPlayer
import com.adoktl.util.DebugLog
import java.io.File

/**
 * Resolves Android `content://` and `file://` URIs directly on disk whenever possible
 * (e.g. with All Files Access or legacy storage), or directly via SAF document URIs
 * without copying chart files or assets into app cache directories.
 */
object AndroidSafResolver {

    private const val SAF_REF_PREFIX = "saf-tree::"
    private const val SAF_DOC_DELIM = "::doc::"
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    private const val DOWNLOADS_AUTHORITY = "com.android.providers.downloads.documents"
    private const val MEDIA_DOCUMENTS_AUTHORITY = "com.android.providers.media.documents"

    private val AUDIO_EXTS = setOf("ogg", "wav", "mp3", "m4a", "flac")
    private val EXTERNAL_ASSET_HINT_REGEX = Regex(
        """"(?:songFilename|bgImage|trackTexture|decorationImage)"\s*:\s*"([^"]+)""""
    )

    data class SafFolderRef(
        val treeUri: Uri,
        val dirDocId: String
    )

    data class ResolvedSafAssets(
        val audioUri: Uri?,
        val audioName: String?,
        val imageUris: Map<String, Uri>
    )

    sealed class OpenDocResolution {
        data class DirectFile(
            val file: File,
            val displayName: String,
            val baseDir: String?
        ) : OpenDocResolution()

        data class DirectUri(
            val uri: Uri,
            val displayName: String,
            val baseDir: String?
        ) : OpenDocResolution()

        data class NeedsFolderPermission(
            val documentUri: Uri,
            val displayName: String,
            val initialFolderUri: Uri?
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
     * Attempts to resolve a [Uri] directly to a readable [File] on local storage.
     * Works with All Files Access (`MANAGE_EXTERNAL_STORAGE`), legacy storage, `file://`,
     * and raw ExternalStorage / Downloads document URIs without copying anything.
     */
    fun resolveDirectFile(context: Context, uri: Uri): File? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.let { path ->
                val f = File(path)
                if (f.isFile && f.canRead()) return f
            }
        }

        if (uri.authority == EXTERNAL_STORAGE_AUTHORITY) {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            if (docId != null) {
                val colon = docId.indexOf(':')
                if (colon > 0) {
                    val root = docId.substring(0, colon)
                    val rel = docId.substring(colon + 1)
                    val candidate = when {
                        root.equals("raw", ignoreCase = true) -> File(rel)
                        root.equals("primary", ignoreCase = true) -> {
                            @Suppress("DEPRECATION")
                            File(Environment.getExternalStorageDirectory(), rel)
                        }
                        root.equals("home", ignoreCase = true) -> {
                            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), rel)
                        }
                        else -> File("/storage/$root/$rel")
                    }
                    if (candidate.isFile && candidate.canRead()) return candidate
                }
            }
        }

        if (uri.authority == DOWNLOADS_AUTHORITY) {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            if (docId != null) {
                if (docId.startsWith("raw:", ignoreCase = true)) {
                    val candidate = File(docId.substring(4))
                    if (candidate.isFile && candidate.canRead()) return candidate
                }
                val idPart = when {
                    docId.startsWith("msf:", ignoreCase = true) || docId.startsWith("msd:", ignoreCase = true) ->
                        docId.substring(4)
                    else -> docId
                }
                idPart.toLongOrNull()?.let { numericId ->
                    val lookupUris = buildList {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
                        }
                        add(MediaStore.Files.getContentUri("external"))
                    }
                    for (baseUri in lookupUris) {
                        queryMediaStoreFileById(context, baseUri, numericId)?.let { return it }
                    }
                    for (prefix in arrayOf(
                        "content://downloads/public_downloads",
                        "content://downloads/my_downloads"
                    )) {
                        val dlUri = ContentUris.withAppendedId(Uri.parse(prefix), numericId)
                        queryContentFile(context, dlUri)?.let { return it }
                    }
                }
            }
        }

        if (uri.authority == MEDIA_DOCUMENTS_AUTHORITY) {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            if (docId != null) {
                val colon = docId.indexOf(':')
                if (colon > 0) {
                    val type = docId.substring(0, colon)
                    val numericId = docId.substring(colon + 1).toLongOrNull()
                    if (numericId != null) {
                        val contentUri = when (type.lowercase()) {
                            "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                            "downloads" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                MediaStore.Downloads.EXTERNAL_CONTENT_URI
                            } else {
                                MediaStore.Files.getContentUri("external")
                            }
                            else -> MediaStore.Files.getContentUri("external")
                        }
                        queryMediaStoreFileById(context, contentUri, numericId)?.let { return it }
                        if (contentUri != MediaStore.Files.getContentUri("external")) {
                            queryMediaStoreFileById(context, MediaStore.Files.getContentUri("external"), numericId)?.let { return it }
                        }
                    }
                }
            }
        }

        // Generic MediaStore / content provider _data or RELATIVE_PATH + DISPLAY_NAME lookup
        if (uri.scheme.equals("content", ignoreCase = true)) {
            queryContentFile(context, uri)?.let { return it }
            val allFiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                true
            }
            DebugLog.log(
                "SAF resolveDirectFile returned null: uri=$uri authority=${uri.authority} " +
                    "sdk=${Build.VERSION.SDK_INT} allFiles=$allFiles"
            )
        }
        return null
    }

    private fun queryMediaStoreFileById(context: Context, collectionUri: Uri, id: Long): File? {
        return queryFileFromCursor(
            context = context,
            uri = collectionUri,
            selection = "${MediaStore.MediaColumns._ID} = ?",
            selectionArgs = arrayOf(id.toString())
        )
    }

    private fun queryContentFile(context: Context, uri: Uri): File? {
        return queryFileFromCursor(context, uri, null, null)
    }

    private fun queryFileFromCursor(
        context: Context,
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?
    ): File? {
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            arrayOf(
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.RELATIVE_PATH,
                MediaStore.MediaColumns.DISPLAY_NAME
            )
        } else {
            @Suppress("DEPRECATION")
            arrayOf(MediaStore.MediaColumns.DATA)
        }
        return runCatching {
            context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                @Suppress("DEPRECATION")
                val dataIdx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                if (dataIdx >= 0) {
                    val dataPath = c.getString(dataIdx)
                    if (!dataPath.isNullOrBlank()) {
                        val candidate = File(dataPath)
                        if (candidate.isFile && candidate.canRead()) return@use candidate
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val relIdx = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val rel = if (relIdx >= 0) c.getString(relIdx) else null
                    val name = if (nameIdx >= 0) c.getString(nameIdx) else null
                    if (!rel.isNullOrBlank() && !name.isNullOrBlank()) {
                        @Suppress("DEPRECATION")
                        val candidate = File(File(Environment.getExternalStorageDirectory(), rel), name)
                        if (candidate.isFile && candidate.canRead()) return@use candidate
                    }
                }
                null
            }
        }.getOrNull()
    }

    /**
     * Resolves an opened `.adofai` document [uri] (via OpenDocument or VIEW Intent) directly
     * without copying it into app cache directories.
     */
    fun prepareOpenedAdofai(
        context: Context,
        uri: Uri,
        displayName: String
    ): OpenDocResolution {
        // 1. Direct filesystem path readable on disk (All Files Access / legacy / file://)
        resolveDirectFile(context, uri)?.let { directFile ->
            return OpenDocResolution.DirectFile(
                file = directFile,
                displayName = displayName,
                baseDir = directFile.parentFile?.absolutePath
            )
        }

        // 2. Reuse an already-persisted SAF tree permission covering this chart's folder
        findCoveringTreeRef(context, uri, displayName)?.let { safRef ->
            return OpenDocResolution.DirectUri(
                uri = uri,
                displayName = displayName,
                baseDir = encodeSafRef(safRef.treeUri, safRef.dirDocId)
            )
        }

        // 3. Fast check without double-parsing: prompt for folder access only if chart references assets
        if (uriChartNeedsExternalAssets(context, uri)) {
            return OpenDocResolution.NeedsFolderPermission(
                documentUri = uri,
                displayName = displayName,
                initialFolderUri = buildInitialFolderUri(uri)
            )
        }

        return OpenDocResolution.DirectUri(
            uri = uri,
            displayName = displayName,
            baseDir = null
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
     * Resolves SAF document URIs for audio and required images directly without copying
     * them into any cache/staging directory.
     */
    fun resolveNeededSafAssets(
        context: Context,
        safRef: SafFolderRef,
        level: LevelData,
        player: LevelPlayer,
        isCancelled: () -> Boolean = { false }
    ): ResolvedSafAssets {
        val dirCache = HashMap<String, List<DocChild>>()
        val rootChildren = listChildrenCached(context, safRef.treeUri, safRef.dirDocId, dirCache)

        var audioUri: Uri? = null
        var audioName: String? = null
        val songName = level.settings.songFilename.trim()
        if (songName.isNotBlank()) {
            resolveRelativeDoc(context, safRef.treeUri, safRef.dirDocId, songName, dirCache)?.let { child ->
                audioUri = DocumentsContract.buildDocumentUriUsingTree(safRef.treeUri, child.docId)
                audioName = child.name
            }
        }
        if (audioUri == null) {
            val stem = level.settings.song.trim()
            if (stem.isNotBlank()) {
                val match = rootChildren.firstOrNull { c ->
                    !c.isDir && AUDIO_EXTS.any { ext -> c.name.equals("$stem.$ext", ignoreCase = true) }
                }
                if (match != null) {
                    audioUri = DocumentsContract.buildDocumentUriUsingTree(safRef.treeUri, match.docId)
                    audioName = match.name
                }
            }
        }
        if (audioUri == null) {
            val fallback = rootChildren.firstOrNull { c ->
                !c.isDir && c.name.substringAfterLast('.', "").lowercase() in AUDIO_EXTS
            }
            if (fallback != null) {
                audioUri = DocumentsContract.buildDocumentUriUsingTree(safRef.treeUri, fallback.docId)
                audioName = fallback.name
            }
        }

        val neededRelImages = LinkedHashSet<String>()
        for (p in player.requiredImages) {
            if (p.isNotBlank()) neededRelImages.add(p)
        }
        if (level.settings.trackTexture.isNotBlank()) neededRelImages.add(level.settings.trackTexture)
        if (level.settings.bgImage.isNotBlank()) neededRelImages.add(level.settings.bgImage)

        val imageUris = LinkedHashMap<String, Uri>(neededRelImages.size * 2)
        for (rawImg in neededRelImages) {
            if (isCancelled()) break
            val child = resolveRelativeDoc(context, safRef.treeUri, safRef.dirDocId, rawImg, dirCache)
            if (child != null) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(safRef.treeUri, child.docId)
                imageUris[rawImg] = docUri
                imageUris[rawImg.replace('\\', '/').trim().removePrefix("./")] = docUri
            }
        }

        return ResolvedSafAssets(
            audioUri = audioUri,
            audioName = audioName,
            imageUris = imageUris
        )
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

    private fun uriChartNeedsExternalAssets(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buf = CharArray(8192)
                var tail = ""
                while (true) {
                    val n = reader.read(buf)
                    if (n <= 0) break
                    val chunk = tail + String(buf, 0, n)
                    for (m in EXTERNAL_ASSET_HINT_REGEX.findAll(chunk)) {
                        if (m.groupValues[1].isNotBlank()) return true
                    }
                    tail = if (chunk.length > 256) chunk.substring(chunk.length - 256) else chunk
                }
                false
            } ?: false
        } catch (_: Throwable) {
            false
        }
    }
}
