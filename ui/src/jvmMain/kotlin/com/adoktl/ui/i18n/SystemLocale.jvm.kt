package com.adoktl.ui.i18n

import java.util.Locale

actual fun systemLanguageTag(): String = Locale.getDefault().toLanguageTag()

actual fun languageNativeDisplayName(languageTag: String): String {
    val locale = Locale.forLanguageTag(languageTag)
    val display = locale.getDisplayName(locale).trim()
    return display.ifBlank { languageTag }
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}
