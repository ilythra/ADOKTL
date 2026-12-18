package com.adoktl.resources

enum class ResourceSource {
    NONE,
    BUNDLED,
    EXTERNAL,
    TEST_DIR
}

data class ResourcePackState(
    val source: ResourceSource = ResourceSource.NONE,
    val versionTag: String = "",
    val hasBundledFallback: Boolean = false,
    val hasExternalOverride: Boolean = false,
    val activeFileCount: Int = 0
) {
    val isReady: Boolean get() = source != ResourceSource.NONE
}

data class ResourceTransferProgress(
    val stage: String, // "downloading" | "installing"
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L
)

class InvalidResourcePackException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

/**
 * Pure Kotlin parser & formatter for Android-style `strings.xml` files.
 * Keeps `shared-i18n/` XML as the single source of truth across Android ARSC and Desktop/JAR.
 */
object XmlStringsParser {

    private val STRING_TAG_REGEX =
        Regex("""<string\s+name\s*=\s*"([^"]+)"[^>]*>([\s\S]*?)</string>""")

    fun parse(xmlContent: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (match in STRING_TAG_REGEX.findAll(xmlContent)) {
            val key = match.groupValues[1]
            val raw = match.groupValues[2]
            result[key] = unescape(decodeXmlEntities(raw))
        }
        return result
    }

    fun format(template: String, vararg args: Any?): String {
        var out = template
        args.forEachIndexed { idx, arg ->
            val pos = idx + 1
            val str = arg?.toString() ?: ""
            out = out
                .replace("%$pos\$s", str)
                .replace("%$pos\$d", str)
        }
        if (args.isNotEmpty() && !out.contains("$")) {
            for (arg in args) {
                val str = arg?.toString() ?: ""
                val nextIdx = out.indexOfFirstPlaceholder()
                if (nextIdx >= 0) {
                    out = out.substring(0, nextIdx) + str + out.substring(nextIdx + 2)
                }
            }
        }
        return out
    }

    private fun String.indexOfFirstPlaceholder(): Int {
        val sIdx = indexOf("%s")
        val dIdx = indexOf("%d")
        return when {
            sIdx >= 0 && dIdx >= 0 -> minOf(sIdx, dIdx)
            sIdx >= 0 -> sIdx
            else -> dIdx
        }
    }

    private fun decodeXmlEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")

    private fun unescape(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    '\'', '"', '\\' -> { sb.append(next); i += 2 }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }
}
