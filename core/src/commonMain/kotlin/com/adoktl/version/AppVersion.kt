package com.adoktl.version

enum class ReleaseChannel(val rank: Int) {
    ALPHA(0),
    BETA(1),
    STABLE(2)
}

/**
 * Semantic version with separate release channel & variant metadata.
 * Display string intentionally omits any leading 'v' (e.g. "2.6.5 beta 2", "2.6.5").
 */
data class AppVersionInfo(
    val coreVersion: String,
    val channel: ReleaseChannel = ReleaseChannel.STABLE,
    val preNumber: Int? = null,
    val displayVersion: String = formatDisplay(coreVersion, channel, preNumber),
    val rawTag: String = formatTag(coreVersion, channel, preNumber),
    val variant: String = "full"
) : Comparable<AppVersionInfo> {

    val isFullVariant: Boolean get() = !variant.equals("base", ignoreCase = true)

    fun numericParts(): List<Int> =
        coreVersion.split('.').map { it.toIntOrNull() ?: 0 }

    override fun compareTo(other: AppVersionInfo): Int {
        val a = numericParts()
        val b = other.numericParts()
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val pa = a.getOrElse(i) { 0 }
            val pb = b.getOrElse(i) { 0 }
            if (pa != pb) return pa.compareTo(pb)
        }
        if (channel.rank != other.channel.rank) {
            return channel.rank.compareTo(other.channel.rank)
        }
        if (channel == ReleaseChannel.STABLE) return 0
        return (preNumber ?: 0).compareTo(other.preNumber ?: 0)
    }

    companion object {
        private val TAG_REGEX =
            Regex("""^v?(\d+\.\d+\.\d+)(?:-(alpha|beta|rc)[._-]?(\d*))?.*$""", RegexOption.IGNORE_CASE)

        fun formatDisplay(coreVersion: String, channel: ReleaseChannel, preNumber: Int?): String = when (channel) {
            ReleaseChannel.STABLE -> coreVersion
            ReleaseChannel.BETA -> if (preNumber != null) "$coreVersion beta $preNumber" else "$coreVersion beta"
            ReleaseChannel.ALPHA -> if (preNumber != null) "$coreVersion alpha $preNumber" else "$coreVersion alpha"
        }

        fun formatTag(coreVersion: String, channel: ReleaseChannel, preNumber: Int?): String = when (channel) {
            ReleaseChannel.STABLE -> coreVersion
            ReleaseChannel.BETA -> if (preNumber != null) "$coreVersion-beta$preNumber" else "$coreVersion-beta"
            ReleaseChannel.ALPHA -> if (preNumber != null) "$coreVersion-alpha$preNumber" else "$coreVersion-alpha"
        }

        fun parseTag(
            tag: String,
            variant: String = "full",
            isPrereleaseHint: Boolean? = null
        ): AppVersionInfo {
            val trimmed = tag.trim()
            val cleaned = trimmed.removePrefix("v").removePrefix("V")
            val m = TAG_REGEX.matchEntire(trimmed)
            if (m == null) {
                val ch = if (isPrereleaseHint == true) ReleaseChannel.BETA else ReleaseChannel.STABLE
                return AppVersionInfo(
                    coreVersion = cleaned.ifBlank { "0.1.0" },
                    channel = ch,
                    preNumber = null,
                    displayVersion = cleaned.ifBlank { "0.1.0" },
                    rawTag = trimmed.ifBlank { "0.1.0" },
                    variant = variant
                )
            }
            val core = m.groupValues[1]
            val suffix = m.groupValues[2].lowercase()
            val num = m.groupValues[3].toIntOrNull()
            val channel = when (suffix) {
                "alpha" -> ReleaseChannel.ALPHA
                "beta", "rc" -> ReleaseChannel.BETA
                else -> if (isPrereleaseHint == true) ReleaseChannel.BETA else ReleaseChannel.STABLE
            }
            return AppVersionInfo(
                coreVersion = core,
                channel = channel,
                preNumber = num,
                displayVersion = formatDisplay(core, channel, num),
                rawTag = cleaned,
                variant = variant
            )
        }

        fun defaultResourcePackUrl(tag: String = BuildVersion.RAW_TAG): String {
            val cleanTag = tag.trim().ifEmpty { BuildVersion.RAW_TAG }
            return "https://github.com/ilythra/ADOKTL/releases/download/$cleanTag/adoktl-resources-$cleanTag.adoktl.xz"
        }

        fun resourceDocsUrl(languageCode: String): String =
            if (languageCode.startsWith("zh", ignoreCase = true)) {
                "https://github.com/ilythra/ADOKTL/blob/main/docs/resource_zh-CN.md"
            } else {
                "https://github.com/ilythra/ADOKTL/blob/main/docs/resource.md"
            }
    }
}
