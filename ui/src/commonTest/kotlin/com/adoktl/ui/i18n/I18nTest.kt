package com.adoktl.ui.i18n

import com.adoktl.settings.AppSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class I18nTest {

    @Test
    fun resolveStringsSupportsEnglishChineseAndAuto() {
        assertEquals("auto", AppSettings().language)

        val en = resolveStrings("en")
        assertEquals("en", en.languageCode)
        assertEquals("Open Level", en.openLevel)
        assertEquals("Collapse timeline", en.collapseTimeline)
        assertEquals("Expand timeline", en.expandTimeline)
        assertEquals("Reading level file", en.localizeLoadStage("Reading level file"))
        assertEquals("120 tiles", en.localizeLoadDetail("120 tiles"))

        val zh = resolveStrings("zh-CN")
        assertEquals("zh-CN", zh.languageCode)
        assertEquals("打开谱面", zh.openLevel)
        assertEquals("折叠时间轴", zh.collapseTimeline)
        assertEquals("展开时间轴", zh.expandTimeline)
        assertEquals("读取谱面文件", zh.localizeLoadStage("Reading level file"))
        assertEquals("120 块砖", zh.localizeLoadDetail("120 tiles"))
        assertEquals("80 拍击", zh.localizeLoadDetail("80 hits"))
        assertEquals("无音频", zh.localizeLoadDetail("No audio"))

        val zhShort = resolveStrings("zh")
        assertEquals("zh-CN", zhShort.languageCode)

        val auto = resolveStrings("auto")
        assertTrue(auto.languageCode == "en" || auto.languageCode == "zh-CN")
        assertTrue(auto.appTitle.isNotBlank())
    }
}
