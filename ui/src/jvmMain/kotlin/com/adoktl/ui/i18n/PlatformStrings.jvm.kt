package com.adoktl.ui.i18n

import com.adoktl.resources.ResourcePackManager

actual fun loadFullStringsForLanguage(resolvedLanguageCode: String): Map<String, String> {
    val folder = if (resolvedLanguageCode.startsWith("zh", ignoreCase = true)) {
        "values-zh-rCN"
    } else {
        "values"
    }
    val loaded = ResourcePackManager.loadI18nStrings(folder)
    if (loaded.isNotEmpty() || folder == "values") return loaded
    return ResourcePackManager.loadI18nStrings("values")
}
