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
        assertEquals("Professional chart player", en.welcomeSubtitle)
        assertEquals("Collapse timeline", en.collapseTimeline)
        assertEquals("Expand timeline", en.expandTimeline)
        assertEquals("Fullscreen (F11 / Alt+Enter)", en.fullscreen)
        assertEquals("3P", en.multiPlanetBadge(3))
        assertEquals("Reading level file", en.localizeLoadStage("Reading level file"))
        assertEquals("120 tiles", en.localizeLoadDetail("120 tiles"))

        val zh = resolveStrings("zh-CN")
        assertEquals("zh-CN", zh.languageCode)
        assertEquals("打开谱面", zh.openLevel)
        assertEquals("专业的谱面播放器", zh.welcomeSubtitle)
        assertEquals("折叠时间轴", zh.collapseTimeline)
        assertEquals("展开时间轴", zh.expandTimeline)
        assertEquals("全屏 (F11 / Alt+Enter)", zh.fullscreen)
        assertEquals("3 星球", zh.multiPlanetBadge(3))
        assertEquals("读取谱面文件", zh.localizeLoadStage("Reading level file"))
        assertEquals("等待纹理压缩确认", zh.localizeLoadStage("Waiting for texture compression choice"))
        assertEquals("显存 / 内存可能不足", zh.vramWarningTitle)
        assertEquals("压缩纹理并继续", zh.vramCompressContinue)
        assertEquals("120 块砖", zh.localizeLoadDetail("120 tiles"))
        assertEquals("80 拍击", zh.localizeLoadDetail("80 hits"))
        assertEquals("无音频", zh.localizeLoadDetail("No audio"))

        assertEquals("Waiting for confirmation", en.localizeLoadStage("Waiting for texture compression choice"))
        assertEquals("Insufficient Texture Memory", en.vramWarningTitle)
        assertEquals("Compress & Continue", en.vramCompressContinue)
        assertTrue(en.vramWarningBody(1130, 120, 4, 11809, 11431, 2048, 512, 4096, true).contains("2048px"))
        assertTrue(zh.vramWarningBody(1130, 120, 4, 11809, 11431, 2048, 512, 4096, true).contains("2048px"))

        val zhShort = resolveStrings("zh")
        assertEquals("zh-CN", zhShort.languageCode)

        val auto = resolveStrings("auto")
        assertTrue(auto.languageCode == "en" || auto.languageCode == "zh-CN")
        assertTrue(auto.appTitle.isNotBlank())

        // Falls back to an available language when the pack only ships a subset
        val onlyEn = resolveStrings("zh-CN", availableLanguages = listOf("en"))
        assertEquals("en", onlyEn.languageCode)
        assertEquals("Settings", onlyEn.settings)
        assertEquals("加载音频与贴图", zh.localizeLoadStage("Loading audio & textures"))
        assertEquals("正在解码音频", zh.localizeLoadStage("Decoding audio"))
        assertEquals("读取贴图信息", zh.localizeLoadStage("Reading texture metadata"))
        assertEquals("Vulkan", en.backendDisplayName("vulkan"))
        assertEquals("渲染后端已自动回退", zh.backendFallbackTitle)
        assertTrue(zh.backendFallbackMessage("Vulkan", "ERR", "OpenGL").contains("Vulkan"))
        assertTrue(zh.backendFallbackMessage("Vulkan", "ERR", "OpenGL").contains("OpenGL"))
        assertEquals("开源协议", zh.licenseTitle)
        assertEquals("License", en.licenseTitle)
        assertEquals("读取 ZIP 压缩包失败", zh.localizeErrorMessage("FAILED_READ_ZIP"))
        assertEquals("打开所选文件失败", zh.localizeErrorMessage("FAILED_OPEN_FILE"))
        assertTrue(zh.localizeErrorMessage("OOM_TEXTURES:heap").contains("heap"))
        assertEquals("zh-CN", matchAvailableLanguage("zh-HK", listOf("en", "zh-CN")))
        assertEquals("ja", matchAvailableLanguage("ja-JP", listOf("en", "zh-CN", "ja")))
    }
}
