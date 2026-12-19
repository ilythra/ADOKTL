package com.adoktl.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.adoktl.resources.I18nLocaleFolders
import com.adoktl.resources.XmlStringsParser

expect fun systemLanguageTag(): String

expect fun languageNativeDisplayName(languageTag: String): String

expect fun loadFullStringsForLanguage(resolvedLanguageCode: String): Map<String, String>

enum class AppLanguage(val code: String) {
    AUTO("auto"),
    EN("en"),
    ZH_CN("zh-CN");

    companion object {
        fun fromCode(code: String?): AppLanguage = when {
            code.isNullOrBlank() || code.equals("auto", ignoreCase = true) -> AUTO
            code.startsWith("zh", ignoreCase = true) -> ZH_CN
            else -> EN
        }
    }
}

data class Strings(
    val languageCode: String,

    // Bootstrap & Resource Files
    val appName: String,
    val appTitle: String,
    val resourceMissingTitle: String,
    val resourceMissingMessage: String,
    val resourceWhatIsThis: String,
    val resourceImport: String,
    val resourceDownload: String,
    val resourceDownloadTitle: String,
    val resourceDownloadUrlLabel: String,
    val resourceDownloadUrlHint: String,
    val resourceDownloading: String,
    val resourceInstalling: String,
    val resourceDownloadProgress: (String, String) -> String,
    val resourceInstallSuccess: String,
    val resourceInvalidError: String,
    val resourceDownloadFailed: (String) -> String,
    val resourceFilePickerTitle: String,

    // Welcome
    val openLevel: String,
    val openLevelSubtitle: String,
    val welcomeSubtitle: String,
    val settings: String,
    val recentCharts: String,
    val recentChartsEmpty: String,
    val resourceBadgeBundled: String,
    val resourceBadgeExternal: String,

    // Level Select
    val selectLevelTitle: String,
    val chooseAdofaiPrompt: String,
    val pickAdofaiHint: String,
    val levelsFoundCount: (Int) -> String,
    val chooseAnotherFile: String,

    // Game Screen & TopBar
    val unknownLevel: String,
    val back: String,
    val openAnotherLevel: String,
    val showTimeline: String,
    val hideTimeline: String,
    val collapseTimeline: String,
    val expandTimeline: String,
    val fullscreen: String,
    val exitFullscreen: String,

    // Viewport HUD
    val statePreview: String,
    val statePlaying: String,
    val statePaused: String,
    val stateFinished: String,
    val stateDead: String,
    val fpsUnit: String,
    val bpmUnit: String,
    val multiPlanetBadge: (Int) -> String,
    val tileCounter: (current: Int, total: Int) -> String,
    val previewHint: String,
    val resetCamera: String,
    val judgePerfect: String,
    val judgeEarlyPerfect: String,
    val judgeLatePerfect: String,
    val judgeEarly: String,
    val judgeLate: String,
    val judgeTooEarly: String,
    val judgeMissed: String,
    val judgeFail: String,
    val judgeAuto: String,

    // Compose fallback view
    val tapOrSpaceToStart: String,
    val levelComplete: String,
    val scoreLabel: (Int) -> String,
    val maxComboLabel: (Int) -> String,

    // Loading Dialog
    val loadingLevel: String,
    val loadFailed: String,
    val preparing: String,
    val progressLabel: String,
    val loadingTip: String,
    val unknownError: String,
    val stagePreparing: String,
    val stageReadingFile: String,
    val stageInspectingArchive: String,
    val stageExtractingZip: String,
    val stageDecompressingIlytx: String,
    val stageReadingAssets: String,
    val stageParsingLevel: String,
    val stageBuildingTimeline: String,
    val stageLoadingMusic: String,
    val stageLoadingHitsounds: String,
    val stageSynthesizingHitsounds: String,
    val stageDecodingTextures: String,
    val stageUploadingTextures: String,
    val stageInitializingPreview: String,
    val stageReady: String,
    val stageFailed: String,
    val stageWaitingTextureDecision: String,
    val vramWarningTitle: String,
    val vramWarningBody: (
        estimatedMb: Int,
        compressedMb: Int,
        imageCount: Int,
        maxW: Int,
        maxH: Int,
        targetMaxEdge: Int,
        availableVramMb: Int?,
        availableRamMb: Int,
        exceedsMaxTex: Boolean
    ) -> String,
    val vramCompressContinue: String,
    val vramKeepOriginal: String,
    val detailNoAudio: String,
    val detailTiles: (String) -> String,
    val detailHits: (String) -> String,
    val detailImages: (String) -> String,

    // Timeline Panel
    val resizeTimeline: String,
    val play: String,
    val pause: String,
    val stopToPreview: String,
    val previousTile: String,
    val nextTile: String,
    val modeManual: String,
    val modeAuto: String,
    val followPlayhead: String,
    val zoomOut: String,
    val zoomFit: String,
    val zoomIn: String,
    val laneTime: String,
    val laneAudio: String,
    val laneFlow: String,
    val laneCamera: String,
    val laneTrack: String,
    val laneFx: String,

    // Settings & Theme
    val close: String,
    val cancel: String,
    val confirm: String,
    val apply: String,
    val sectionGeneral: String,
    val languageLabel: String,
    val langAuto: String,
    val langEnglish: String,
    val langChinese: String,
    val colorModeLabel: String,
    val colorModeSystem: String,
    val colorModeLight: String,
    val colorModeDark: String,
    val dynamicColorTitle: String,
    val dynamicColorSubtitle: String,
    val amoledDarkTitle: String,
    val amoledDarkSubtitle: String,
    val themePresetLabel: String,
    val themePresetOcean: String,
    val themePresetSakura: String,
    val themePresetForest: String,
    val themePresetAmber: String,
    val themePresetSlate: String,
    val sectionRendering: String,
    val rendererBackend: String,
    val rendererAuto: String,
    val rendererOpenGl: String,
    val rendererDirectX: String,
    val renderPipeline: String,
    val pipelineSync: String,
    val pipelineAsync: String,
    val targetFramerate: String,
    val framerateAuto: String,
    val framerateUnlimited: String,
    val sectionVisualTrail: String,
    val planetTrailTitle: String,
    val planetTrailSubtitle: String,
    val trailSampling: String,
    val trailSamplingBpm: String,
    val trailSamplingFixed: String,
    val fpsHudTitle: String,
    val fpsHudSubtitle: String,
    val sectionAudioLoading: String,
    val hitsoundsTitle: String,
    val hitsoundsSubtitle: String,
    val oggCompressionTitle: String,
    val oggCompressionSubtitle: String,
    val chartLoader: String,
    val loaderSync: String,
    val loaderAsync: String,

    // Resource Pack & Version Updates in Settings
    val sectionResources: String,
    val resourceStatusTitle: String,
    val resourceStatusExternal: String,
    val resourceStatusBundled: String,
    val resourceStatusMissing: String,
    val resourceClearOverride: String,
    val resourceClearOverrideDesc: String,
    val sectionAbout: String,
    val versionTitle: String,
    val channelStable: String,
    val channelBeta: String,
    val channelAlpha: String,
    val variantFull: String,
    val variantBase: String,
    val checkUpdatesTitle: String,
    val checkUpdatesIdleBeta: String,
    val checkUpdatesIdleStable: String,
    val checkUpdatesChecking: String,
    val checkUpdatesUptodate: String,
    val checkUpdatesAvailable: (String) -> String,
    val checkUpdatesOpenRelease: String,
    val checkUpdatesFailed: (String) -> String,

    // Android Permissions
    val sectionPermissions: String,
    val permissionsSummary: String,
    val permissionGranted: String,
    val permissionNotGranted: String,
    val permissionRequest: String,
    val permissionOpenSettings: String,
    val permissionAllFilesTitle: String,
    val permissionAllFilesDesc: String,
    val permissionNotificationsTitle: String,
    val permissionNotificationsDesc: String,

    // Zip Level Chooser & Import Error
    val zipDialogTitle: String,
    val zipDialogHint: String,
    val importErrorTitle: String,
    val zipNoLevelsError: String,
    val dismiss: String
) {
    fun localizeLoadStage(raw: String): String = when (raw) {
        "", "Preparing" -> stagePreparing
        "Reading level file" -> stageReadingFile
        "Inspecting archive" -> stageInspectingArchive
        "Extracting ZIP archive" -> stageExtractingZip
        "Decompressing ilytx archive" -> stageDecompressingIlytx
        "Reading level assets" -> stageReadingAssets
        "Parsing level" -> stageParsingLevel
        "Building chart & timeline" -> stageBuildingTimeline
        "Loading music" -> stageLoadingMusic
        "Loading hitsounds" -> stageLoadingHitsounds
        "Synthesizing hitsounds" -> stageSynthesizingHitsounds
        "Loading textures" -> stageDecodingTextures
        "Uploading GPU textures" -> stageUploadingTextures
        "Initializing preview" -> stageInitializingPreview
        "Ready" -> stageReady
        "Failed to load level" -> stageFailed
        "Waiting for texture compression choice" -> stageWaitingTextureDecision
        else -> raw
    }

    fun localizeLoadDetail(raw: String): String = when {
        raw == "No audio" -> detailNoAudio
        raw.endsWith(" tiles") -> detailTiles(raw.removeSuffix(" tiles"))
        raw.endsWith(" hits") -> detailHits(raw.removeSuffix(" hits"))
        raw.endsWith(" images") -> detailImages(raw.removeSuffix(" images"))
        else -> raw
    }

    companion object {
        fun fromMaps(
            languageCode: String,
            bootstrap: Map<String, String>,
            full: Map<String, String>
        ): Strings {
            val isZh = languageCode.startsWith("zh", ignoreCase = true)
            fun s(key: String, fallback: String): String =
                full[key]?.takeIf { it.isNotEmpty() }
                    ?: bootstrap[key]?.takeIf { it.isNotEmpty() }
                    ?: fallback

            return Strings(
                languageCode = languageCode,
                appName = s("app_name", "ADOKTL"),
                appTitle = s("app_title", "Alone Dance of Kotlin"),
                resourceMissingTitle = s("resource_missing_title", if (isZh) "需要资源文件" else "Resource Files Required"),
                resourceMissingMessage = s("resource_missing_message", if (isZh) "ADOKTL 需要一些资源文件才能正常工作。" else "ADOKTL needs resource files to work properly."),
                resourceWhatIsThis = s("resource_what_is_this", if (isZh) "这是什么" else "What is this?"),
                resourceImport = s("resource_import", if (isZh) "导入" else "Import"),
                resourceDownload = s("resource_download", if (isZh) "下载" else "Download"),
                resourceDownloadTitle = s("resource_download_title", if (isZh) "下载资源文件" else "Download Resource Files"),
                resourceDownloadUrlLabel = s("resource_download_url_label", if (isZh) "资源文件链接 (.adoktl.xz)" else "Resource files URL (.adoktl.xz)"),
                resourceDownloadUrlHint = s("resource_download_url_hint", ""),
                resourceDownloading = s("resource_downloading", if (isZh) "正在下载资源文件…" else "Downloading resource files…"),
                resourceInstalling = s("resource_installing", if (isZh) "正在校验并安装资源文件…" else "Installing resource files…"),
                resourceDownloadProgress = { cur, tot -> XmlStringsParser.format(s("resource_download_progress", "%1\$s / %2\$s MB"), cur, tot) },
                resourceInstallSuccess = s("resource_install_success", if (isZh) "资源文件安装完成。" else "Resource files installed."),
                resourceInvalidError = s("resource_invalid_error", if (isZh) "无效的 .adoktl.xz 资源文件。" else "Invalid .adoktl.xz resource file."),
                resourceDownloadFailed = { err -> XmlStringsParser.format(s("resource_download_failed", "%1\$s"), err) },
                resourceFilePickerTitle = s("resource_file_picker_title", if (isZh) "选择 .adoktl.xz 资源文件" else "Select .adoktl.xz Resource File"),

                openLevel = s("open_level", if (isZh) "打开谱面" else "Open Level"),
                openLevelSubtitle = s("open_level_subtitle", "Supports .adofai, .zip, .ilytx"),
                welcomeSubtitle = s("welcome_subtitle", "Pure player"),
                settings = s("settings", if (isZh) "设置" else "Settings"),
                recentCharts = s("recent_charts", if (isZh) "最近打开的谱面" else "Recent Charts"),
                recentChartsEmpty = s("recent_charts_empty", ""),
                resourceBadgeBundled = s("resource_badge_bundled", if (isZh) "内置资源" else "Bundled resources"),
                resourceBadgeExternal = s("resource_badge_external", if (isZh) "已加载外置资源文件" else "External resource files active"),

                selectLevelTitle = s("select_level_title", "Select Level"),
                chooseAdofaiPrompt = s("choose_adofai_prompt", "Choose an ADOFAI level file"),
                pickAdofaiHint = s("pick_adofai_hint", "Pick a .adofai, .zip, or .ilytx chart file to play"),
                levelsFoundCount = { n -> XmlStringsParser.format(s("levels_found_count", "%1\$d level(s) found"), n) },
                chooseAnotherFile = s("choose_another_file", "Choose Another File"),

                unknownLevel = s("unknown_level", "Unknown Level"),
                back = s("back", if (isZh) "返回" else "Back"),
                openAnotherLevel = s("open_another_level", "Open another level"),
                showTimeline = s("show_timeline", "Show timeline"),
                hideTimeline = s("hide_timeline", "Hide timeline"),
                collapseTimeline = s("collapse_timeline", if (isZh) "折叠时间轴" else "Collapse timeline"),
                expandTimeline = s("expand_timeline", if (isZh) "展开时间轴" else "Expand timeline"),
                fullscreen = s("fullscreen", if (isZh) "全屏 (F11 / Alt+Enter)" else "Fullscreen (F11 / Alt+Enter)"),
                exitFullscreen = s("exit_fullscreen", "Exit fullscreen"),

                statePreview = s("state_preview", "PREVIEW"),
                statePlaying = s("state_playing", "PLAYING"),
                statePaused = s("state_paused", "PAUSED"),
                stateFinished = s("state_finished", "FINISHED"),
                stateDead = s("state_dead", "DEAD"),
                fpsUnit = s("fps_unit", "FPS"),
                bpmUnit = s("bpm_unit", "BPM"),
                multiPlanetBadge = { n -> XmlStringsParser.format(s("multi_planet_badge", if (isZh) "%1\$d 星球" else "%1\$dP"), n) },
                tileCounter = { cur, tot -> XmlStringsParser.format(s("tile_counter", "Tile %1\$d/%2\$d"), cur, tot) },
                previewHint = s("preview_hint", "Drag to pan · Wheel zoom · Space to play"),
                resetCamera = s("reset_camera", "Reset Cam"),
                judgePerfect = s("judge_perfect", "PERFECT"),
                judgeEarlyPerfect = s("judge_early_perfect", "E.PERF"),
                judgeLatePerfect = s("judge_late_perfect", "L.PERF"),
                judgeEarly = s("judge_early", "EARLY!"),
                judgeLate = s("judge_late", "LATE!"),
                judgeTooEarly = s("judge_too_early", "TOO EARLY"),
                judgeMissed = s("judge_missed", "MISSED"),
                judgeFail = s("judge_fail", "FAIL"),
                judgeAuto = s("judge_auto", "AUTO"),

                tapOrSpaceToStart = s("tap_or_space_to_start", "Tap or press Space to start"),
                levelComplete = s("level_complete", "Level Complete!"),
                scoreLabel = { sc -> XmlStringsParser.format(s("score_label", "Score: %1\$d"), sc) },
                maxComboLabel = { mc -> XmlStringsParser.format(s("max_combo_label", "Max Combo: %1\$d"), mc) },

                loadingLevel = s("loading_level", "Loading Level"),
                loadFailed = s("load_failed", "Load Failed"),
                preparing = s("preparing", "Preparing…"),
                progressLabel = s("progress_label", "Progress"),
                loadingTip = s("loading_tip", ""),
                unknownError = s("unknown_error", if (isZh) "未知错误" else "Unknown error"),
                stagePreparing = s("stage_preparing", "Preparing"),
                stageReadingFile = s("stage_reading_file", if (isZh) "读取谱面文件" else "Reading level file"),
                stageInspectingArchive = s("stage_inspecting_archive", "Scanning archive"),
                stageExtractingZip = s("stage_extracting_zip", "Extracting ZIP archive"),
                stageDecompressingIlytx = s("stage_decompressing_ilytx", "Decompressing ilytx archive"),
                stageReadingAssets = s("stage_reading_assets", if (isZh) "正在读取谱面资源" else "Reading level assets"),
                stageParsingLevel = s("stage_parsing_level", "Parsing level"),
                stageBuildingTimeline = s("stage_building_timeline", "Building chart & timeline"),
                stageLoadingMusic = s("stage_loading_music", "Loading music"),
                stageLoadingHitsounds = s("stage_loading_hitsounds", "Loading hitsounds"),
                stageSynthesizingHitsounds = s("stage_synthesizing_hitsounds", "Synthesizing hitsounds"),
                stageDecodingTextures = s("stage_decoding_textures", "Loading decoration textures"),
                stageUploadingTextures = s("stage_uploading_textures", "Uploading GPU textures"),
                stageInitializingPreview = s("stage_initializing_preview", "Initializing preview"),
                stageReady = s("stage_ready", "Ready"),
                stageFailed = s("stage_failed", "Failed to load level"),
                stageWaitingTextureDecision = s("stage_waiting_texture_decision", if (isZh) "等待纹理压缩确认" else "Waiting for confirmation"),
                vramWarningTitle = s("vram_warning_title", if (isZh) "显存 / 内存可能不足" else "Insufficient Texture Memory"),
                vramWarningBody = { estMb, compMb, count, maxW, maxH, maxEdge, vramMb, ramMb, exceedsMax ->
                    val intro = XmlStringsParser.format(
                        s("vram_warning_body_intro", "This chart uses %1\$d texture(s) (up to %2\$d×%3\$d) requiring ~%4\$d MB."),
                        count, maxW, maxH, estMb
                    )
                    val memLine = if (vramMb != null) {
                        XmlStringsParser.format(s("vram_warning_mem_both", "VRAM: ~%1\$d MB · RAM: ~%2\$d MB."), vramMb, ramMb)
                    } else {
                        XmlStringsParser.format(s("vram_warning_mem_ram", "Memory: ~%1\$d MB."), ramMb)
                    }
                    val tip = XmlStringsParser.format(
                        s("vram_warning_compress_tip", "Compressing textures above %1\$dpx reduces usage to ~%2\$d MB."),
                        maxEdge, compMb
                    )
                    val capNote = if (exceedsMax) "\n" + s("vram_warning_cap_note", "") else ""
                    "$intro\n$memLine\n$tip$capNote"
                },
                vramCompressContinue = s("vram_compress_continue", if (isZh) "压缩纹理并继续" else "Compress & Continue"),
                vramKeepOriginal = s("vram_keep_original", if (isZh) "保持原图加载" else "Keep Original"),
                detailNoAudio = s("detail_no_audio", if (isZh) "无音频" else "No audio"),
                detailTiles = { c -> XmlStringsParser.format(s("detail_tiles", if (isZh) "%1\$s 块砖" else "%1\$s tiles"), c) },
                detailHits = { c -> XmlStringsParser.format(s("detail_hits", if (isZh) "%1\$s 拍击" else "%1\$s hits"), c) },
                detailImages = { c -> XmlStringsParser.format(s("detail_images", if (isZh) "%1\$s 项资源" else "%1\$s images"), c) },

                resizeTimeline = s("resize_timeline", "Resize timeline"),
                play = s("play", "Play"),
                pause = s("pause", "Pause"),
                stopToPreview = s("stop_to_preview", "Stop to preview"),
                previousTile = s("previous_tile", "Previous tile"),
                nextTile = s("next_tile", "Next tile"),
                modeManual = s("mode_manual", "Manual"),
                modeAuto = s("mode_auto", "Auto"),
                followPlayhead = s("follow_playhead", "Follow"),
                zoomOut = s("zoom_out", "Zoom out"),
                zoomFit = s("zoom_fit", "Fit"),
                zoomIn = s("zoom_in", "Zoom in"),
                laneTime = s("lane_time", "TIME"),
                laneAudio = s("lane_audio", "Audio"),
                laneFlow = s("lane_flow", "Flow"),
                laneCamera = s("lane_camera", "Camera"),
                laneTrack = s("lane_track", "Track"),
                laneFx = s("lane_fx", "FX"),

                close = s("close", if (isZh) "关闭" else "Close"),
                cancel = s("cancel", if (isZh) "取消" else "Cancel"),
                confirm = s("confirm", if (isZh) "确认" else "Confirm"),
                apply = s("apply", if (isZh) "应用" else "Apply"),
                sectionGeneral = s("section_general", if (isZh) "外观与常规" else "General & Appearance"),
                languageLabel = s("language_label", if (isZh) "界面语言" else "Language"),
                langAuto = s("lang_auto", if (isZh) "跟随系统" else "Follow System"),
                langEnglish = s("lang_english", "English"),
                langChinese = s("lang_chinese", "简体中文"),
                colorModeLabel = s("color_mode_label", if (isZh) "深浅色模式" else "Theme Mode"),
                colorModeSystem = s("color_mode_system", if (isZh) "跟随系统" else "System"),
                colorModeLight = s("color_mode_light", if (isZh) "浅色" else "Light"),
                colorModeDark = s("color_mode_dark", if (isZh) "深色" else "Dark"),
                dynamicColorTitle = s("dynamic_color_title", if (isZh) "动态取色 (Material You)" else "Dynamic Color"),
                dynamicColorSubtitle = s("dynamic_color_subtitle", ""),
                amoledDarkTitle = s("amoled_dark_title", if (isZh) "AMOLED 纯黑模式" else "Pure Black Dark Mode"),
                amoledDarkSubtitle = s("amoled_dark_subtitle", ""),
                themePresetLabel = s("theme_preset_label", if (isZh) "预设主题配色" else "Color Palette"),
                themePresetOcean = s("theme_preset_ocean", if (isZh) "海渊蓝" else "Ocean Blue"),
                themePresetSakura = s("theme_preset_sakura", if (isZh) "樱花粉" else "Sakura Rose"),
                themePresetForest = s("theme_preset_forest", if (isZh) "翡翠绿" else "Emerald Forest"),
                themePresetAmber = s("theme_preset_amber", if (isZh) "琥珀橙" else "Warm Amber"),
                themePresetSlate = s("theme_preset_slate", if (isZh) "极简石板" else "Mono Slate"),

                sectionRendering = s("section_rendering", if (isZh) "渲染与性能" else "Rendering & Performance"),
                rendererBackend = s("renderer_backend", "Backend"),
                rendererAuto = s("renderer_auto", "Auto"),
                rendererOpenGl = s("renderer_opengl", "OpenGL"),
                rendererDirectX = s("renderer_directx", "DirectX 11"),
                renderPipeline = s("render_pipeline", "Pipeline"),
                pipelineSync = s("pipeline_sync", "Sync"),
                pipelineAsync = s("pipeline_async", "Async"),
                targetFramerate = s("target_framerate", "Target Framerate"),
                framerateAuto = s("framerate_auto", "Auto"),
                framerateUnlimited = s("framerate_unlimited", "Unlimited"),

                sectionVisualTrail = s("section_visual_trail", "Visual & Trail"),
                planetTrailTitle = s("planet_trail_title", "Planet Trail"),
                planetTrailSubtitle = s("planet_trail_subtitle", ""),
                trailSampling = s("trail_sampling", "Trail Sampling"),
                trailSamplingBpm = s("trail_sampling_bpm", "BPM Adaptive"),
                trailSamplingFixed = s("trail_sampling_fixed", "Fixed Step"),
                fpsHudTitle = s("fps_hud_title", "Performance HUD"),
                fpsHudSubtitle = s("fps_hud_subtitle", ""),

                sectionAudioLoading = s("section_audio_loading", "Audio & Chart Loading"),
                hitsoundsTitle = s("hitsounds_title", "Hitsounds"),
                hitsoundsSubtitle = s("hitsounds_subtitle", ""),
                oggCompressionTitle = s("ogg_compression_title", "OGG Compression"),
                oggCompressionSubtitle = s("ogg_compression_subtitle", ""),
                chartLoader = s("chart_loader", "Chart Loader"),
                loaderSync = s("loader_sync", "Sync"),
                loaderAsync = s("loader_async", "Async"),

                sectionResources = s("section_resources", if (isZh) "资源文件" else "Resource Files"),
                resourceStatusTitle = s("resource_status_title", if (isZh) "当前资源来源" else "Active Resource Source"),
                resourceStatusExternal = s("resource_status_external", if (isZh) "外置资源文件（优先级高于内置）" else "External resource files"),
                resourceStatusBundled = s("resource_status_bundled", if (isZh) "内置资源" else "Bundled resource files"),
                resourceStatusMissing = s("resource_status_missing", if (isZh) "尚未安装资源文件" else "Not installed"),
                resourceClearOverride = s("resource_clear_override", if (isZh) "移除外置资源文件" else "Remove External Resource Files"),
                resourceClearOverrideDesc = s("resource_clear_override_desc", ""),

                sectionAbout = s("section_about", if (isZh) "版本与更新" else "Version & Updates"),
                versionTitle = s("version_title", if (isZh) "当前版本" else "Current Version"),
                channelStable = s("channel_stable", if (isZh) "正式版" else "Stable"),
                channelBeta = s("channel_beta", if (isZh) "测试版 (Beta)" else "Beta"),
                channelAlpha = s("channel_alpha", if (isZh) "内测版 (Alpha)" else "Alpha"),
                variantFull = s("variant_full", if (isZh) "完整版 (Full)" else "Full"),
                variantBase = s("variant_base", if (isZh) "基础版 (Base)" else "Base"),
                checkUpdatesTitle = s("check_updates_title", if (isZh) "检查更新" else "Check for Updates"),
                checkUpdatesIdleBeta = s("check_updates_idle_beta", ""),
                checkUpdatesIdleStable = s("check_updates_idle_stable", ""),
                checkUpdatesChecking = s("check_updates_checking", if (isZh) "正在检查 GitHub Release…" else "Checking GitHub Releases…"),
                checkUpdatesUptodate = s("check_updates_uptodate", if (isZh) "当前已是最新版本" else "Up to date"),
                checkUpdatesAvailable = { v -> XmlStringsParser.format(s("check_updates_available", "New version: %1\$s"), v) },
                checkUpdatesOpenRelease = s("check_updates_open_release", if (isZh) "前往发布页" else "View Release"),
                checkUpdatesFailed = { e -> XmlStringsParser.format(s("check_updates_failed", "Failed: %1\$s"), e) },

                sectionPermissions = s("section_permissions", if (isZh) "应用权限" else "Permissions"),
                permissionsSummary = s("permissions_summary", if (isZh) "管理所有文件访问与后台保活通知权限" else "Manage file access and notification permissions"),
                permissionGranted = s("permission_granted", if (isZh) "已授权" else "Granted"),
                permissionNotGranted = s("permission_not_granted", if (isZh) "未授权" else "Not granted"),
                permissionRequest = s("permission_request", if (isZh) "请求权限" else "Request Permission"),
                permissionOpenSettings = s("permission_open_settings", if (isZh) "前往设置" else "Open Settings"),
                permissionAllFilesTitle = s("permission_all_files_title", if (isZh) "所有文件访问权限" else "All Files Access"),
                permissionAllFilesDesc = s("permission_all_files_desc", if (isZh) "授予此权限后，可直接读取本地目录及谱面关联资源，加载谱面时无需逐次授权文件夹。" else "Grants direct access to local folders and chart companion assets without per-folder prompts."),
                permissionNotificationsTitle = s("permission_notifications_title", if (isZh) "通知权限" else "Notification Permission"),
                permissionNotificationsDesc = s("permission_notifications_desc", if (isZh) "用于开启后台保活通知，允许应用在后台持续加载大型谱面与播放音频。" else "Allows keep-alive notifications for reliable background chart loading and playback."),

                zipDialogTitle = s("zip_dialog_title", "Choose Level in ZIP"),
                zipDialogHint = s("zip_dialog_hint", ""),
                importErrorTitle = s("import_error_title", "Failed to Open File"),
                zipNoLevelsError = s("zip_no_levels_error", ""),
                dismiss = s("dismiss", if (isZh) "关闭" else "Dismiss")
            )
        }
    }
}

fun Strings.languageDisplayName(tag: String): String {
    val norm = I18nLocaleFolders.normalizeLanguageTag(tag)
    return when {
        norm.equals("auto", ignoreCase = true) -> langAuto
        norm == "en" -> langEnglish
        norm == "zh-CN" -> langChinese
        else -> languageNativeDisplayName(norm).ifBlank { norm }
    }
}

fun matchAvailableLanguage(requestedCode: String, availableLanguages: List<String>): String {
    val norm = I18nLocaleFolders.normalizeLanguageTag(requestedCode)
    if (availableLanguages.isEmpty()) return norm
    availableLanguages.firstOrNull { it.equals(norm, ignoreCase = true) }?.let { return it }
    val primaryLang = norm.substringBefore('-').lowercase()
    availableLanguages.firstOrNull {
        it.substringBefore('-').equals(primaryLang, ignoreCase = true)
    }?.let { return it }
    return availableLanguages.firstOrNull { it.equals("en", ignoreCase = true) }
        ?: availableLanguages.first()
}

fun resolveStrings(
    languageCode: String?,
    availableLanguages: List<String> = emptyList()
): Strings {
    val requested = if (languageCode.isNullOrBlank() || languageCode.equals("auto", ignoreCase = true)) {
        I18nLocaleFolders.normalizeLanguageTag(systemLanguageTag())
    } else {
        I18nLocaleFolders.normalizeLanguageTag(languageCode)
    }
    val effectiveCode = matchAvailableLanguage(requested, availableLanguages)
    val bootstrapMap = if (effectiveCode.startsWith("zh", ignoreCase = true)) {
        BootstrapStrings.zhCn
    } else {
        BootstrapStrings.en
    }
    val fullMap = loadFullStringsForLanguage(effectiveCode)
    return Strings.fromMaps(effectiveCode, bootstrapMap, fullMap)
}

val EnStrings: Strings get() = resolveStrings("en")
val ZhCnStrings: Strings get() = resolveStrings("zh-CN")

val LocalStrings = staticCompositionLocalOf { EnStrings }
