package com.adoktl.play

/** Colour helpers shared by the player and the renderer. */
object ColorUtil {

    /** Parses `RRGGBB`, `RRGGBBAA` (with optional leading '#') into ARGB. */
    fun parse(argbHex: String?, default: Int = 0xFFFFFFFF.toInt()): Int {
        if (argbHex.isNullOrBlank()) return default
        var text = argbHex.trim()
        if (text.startsWith("#")) text = text.substring(1)
        if (text.startsWith("0x", ignoreCase = true)) text = text.substring(2)
        return when (text.length) {
            3 -> {
                val r = text[0].digitToIntOrNull(16) ?: return default
                val g = text[1].digitToIntOrNull(16) ?: return default
                val b = text[2].digitToIntOrNull(16) ?: return default
                (0xFF shl 24) or (r * 17 shl 16) or (g * 17 shl 8) or (b * 17)
            }
            6 -> {
                val rgb = text.toLongOrNull(16) ?: return default
                (0xFF shl 24) or rgb.toInt()
            }
            8 -> {
                val rgba = text.toLongOrNull(16) ?: return default
                val r = ((rgba shr 24) and 0xFF).toInt()
                val g = ((rgba shr 16) and 0xFF).toInt()
                val b = ((rgba shr 8) and 0xFF).toInt()
                val a = (rgba and 0xFF).toInt()
                (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            else -> default
        }
    }

    fun alpha(color: Int): Float = ((color ushr 24) and 0xFF) / 255f
    fun red(color: Int): Float = ((color ushr 16) and 0xFF) / 255f
    fun green(color: Int): Float = ((color ushr 8) and 0xFF) / 255f
    fun blue(color: Int): Float = (color and 0xFF) / 255f
}
