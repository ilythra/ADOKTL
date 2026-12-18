package com.adoktl.ui.i18n

import com.adoktl.resources.I18nLocaleFolders
import com.adoktl.resources.ResourcePackManager

actual fun loadFullStringsForLanguage(resolvedLanguageCode: String): Map<String, String> {
    for (folder in I18nLocaleFolders.foldersForLanguageTag(resolvedLanguageCode)) {
        val loaded = ResourcePackManager.loadI18nStrings(folder)
        if (loaded.isNotEmpty()) return loaded
    }
    return ResourcePackManager.loadI18nStrings("values")
}
