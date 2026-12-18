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
    val activeFileCount: Int = 0,
    val availableLanguages: List<String> = emptyList()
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

/**
 * Maps between Android-style `i18n/values*` folder names inside `.adoktl.xz` and BCP-47 language tags.
 */
object I18nLocaleFolders {

    private val QUALIFIER_PREFIXES = setOf(
        "night", "notnight", "land", "port", "round", "notround",
        "ldrtl", "ldltr", "watch", "car", "television", "desk", "appliance", "vrheadset"
    )

    fun folderToLanguageTag(folderName: String): String? {
        val name = folderName.trim()
        if (name == "values") return "en"
        if (!name.startsWith("values-")) return null
        val suffix = name.removePrefix("values-")
        if (suffix.isEmpty()) return null
        if (suffix.startsWith("b+")) {
            val tag = suffix.removePrefix("b+").replace('+', '-')
            return normalizeLanguageTag(tag).takeIf { it.isNotBlank() }
        }
        val parts = suffix.split('-')
        val lang = parts[0].lowercase()
        if (lang in QUALIFIER_PREFIXES) return null
        if (lang.length !in 2..3 || !lang.all { it in 'a'..'z' }) return null
        val regionPart = parts.getOrNull(1)
        val rawTag = if (regionPart != null && regionPart.startsWith("r") && regionPart.length >= 3) {
            "$lang-${regionPart.substring(1).uppercase()}"
        } else {
            lang
        }
        return normalizeLanguageTag(rawTag)
    }

    fun normalizeLanguageTag(raw: String): String {
        val cleaned = raw.trim().replace('_', '-')
        if (cleaned.isEmpty()) return "en"
        if (cleaned.equals("auto", ignoreCase = true)) return "auto"
        val parts = cleaned.split('-').filter { it.isNotBlank() }
        if (parts.isEmpty()) return "en"
        val lang = parts[0].lowercase()
        val tail = parts.drop(1)
        if (lang == "en" && (tail.isEmpty() || tail.last().equals("US", ignoreCase = true))) {
            return "en"
        }
        if (lang == "zh") {
            val hasHantOrTwHkMo = tail.any {
                it.equals("Hant", ignoreCase = true) ||
                    it.equals("TW", ignoreCase = true) ||
                    it.equals("HK", ignoreCase = true) ||
                    it.equals("MO", ignoreCase = true)
            }
            if (!hasHantOrTwHkMo) return "zh-CN"
        }
        return buildString {
            append(lang)
            tail.forEach { seg ->
                append('-')
                append(
                    when {
                        seg.length == 2 -> seg.uppercase()
                        seg.length == 4 -> seg.lowercase().replaceFirstChar { it.uppercaseChar() }
                        else -> seg
                    }
                )
            }
        }
    }

    fun foldersForLanguageTag(tag: String): List<String> {
        val norm = normalizeLanguageTag(tag)
        if (norm == "en") return listOf("values-en", "values")
        val parts = norm.split('-')
        val lang = parts[0].lowercase()
        val region = parts.drop(1).lastOrNull { it.length == 2 && it.all { c -> c in 'A'..'Z' || c in '0'..'9' } }
        val result = LinkedHashSet<String>()
        if (region != null) {
            result.add("values-$lang-r$region")
            result.add("values-b+$lang+$region")
        }
        if (norm.contains('-')) {
            result.add("values-b+${norm.replace('-', '+')}")
        }
        result.add("values-$lang")
        if (lang == "en") result.add("values")
        return result.toList()
    }

    fun sortLanguageTags(tags: Iterable<String>): List<String> =
        tags.map { normalizeLanguageTag(it) }
            .filter { it.isNotBlank() && it != "auto" }
            .distinct()
            .sortedWith(
                compareBy<String>(
                    { if (it == "en") 0 else if (it == "zh-CN") 1 else 2 },
                    { it }
                )
            )
}
