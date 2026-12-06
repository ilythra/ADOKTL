package com.adoktl.play

/** ADOFAI boolean-ish values: true/false, "Enabled"/"Disabled", numbers, null. */
fun isEnabled(value: Any?, defaultValue: Boolean = false): Boolean {
    return when (value) {
        null -> defaultValue
        is Boolean -> value
        is Number -> value.toDouble() != 0.0
        is String -> when (value.trim().lowercase()) {
            "enabled", "true", "1", "yes", "on" -> true
            "disabled", "false", "0", "no", "off" -> false
            else -> defaultValue
        }
        else -> true
    }
}

fun isFieldEnabled(event: Map<String, Any?>, field: String): Boolean {
    val disabled = event["disabled"] as? Map<*, *>
    return !isEnabled(disabled?.get(field), false)
}

fun isEventActive(event: Map<String, Any?>?): Boolean {
    if (event == null) return false
    if (!isEnabled(event["active"], true)) return false
    val disabled = event["disabled"] as? Map<*, *>
    if (isEnabled(disabled?.get("active"), false)) return false
    if (isEnabled(event["editorOnly"], false)) return false
    return true
}

private val MOVEMENT_TYPES = listOf("Player", "Tile", "Global", "LastPosition", "LastPositionNoRotation")

fun parseMovementType(raw: Any?): String? {
    return when (raw) {
        null -> null
        is String -> if (raw in MOVEMENT_TYPES) raw else null
        is Number -> MOVEMENT_TYPES.getOrNull(raw.toInt()) ?: "Player"
        else -> null
    }
}
