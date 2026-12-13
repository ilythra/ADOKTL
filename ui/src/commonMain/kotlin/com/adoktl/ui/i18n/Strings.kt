package com.adoktl.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf

expect fun systemLanguageTag(): String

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

    // App & Welcome
    val appTitle: String,
    val openLevel: String,
    val settings: String,
    val recentCharts: String,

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

    // Settings Dialog
    val close: String,
    val cancel: String,
    val apply: String,
    val sectionGeneral: String,
    val languageLabel: String,
    val langAuto: String,
    val langEnglish: String,
    val langChinese: String,
    val sectionRendering: String,
    val rendererBackend: String,
    val rendererAuto: String,
    val rendererOpenGl: String,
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

    // Zip Level Chooser & Import Error
    val zipDialogTitle: String,
    val zipDialogHint: String,
    val importErrorTitle: String,
    val zipNoLevelsError: String,

    // Notifications
    val dismiss: String
) {
    fun localizeLoadStage(raw: String): String = when (raw) {
        "", "Preparing" -> stagePreparing
        "Reading level file" -> stageReadingFile
        "Inspecting archive" -> stageInspectingArchive
        "Extracting ZIP archive" -> stageExtractingZip
        "Decompressing ilytx archive" -> stageDecompressingIlytx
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
}

val EnStrings = Strings(
    languageCode = "en",
    appTitle = "Alone Dance of Kotlin",
    openLevel = "Open Level",
    settings = "Settings",
    recentCharts = "Recent Charts",
    selectLevelTitle = "Select Level",
    chooseAdofaiPrompt = "Choose an ADOFAI level file",
    pickAdofaiHint = "Pick a .adofai, .zip, or .ilytx chart file to play",
    levelsFoundCount = { n -> "$n level(s) found" },
    chooseAnotherFile = "Choose Another File",
    unknownLevel = "Unknown Level",
    back = "Back",
    openAnotherLevel = "Open another level",
    showTimeline = "Show timeline",
    hideTimeline = "Hide timeline (clean playback / recording)",
    collapseTimeline = "Collapse timeline",
    expandTimeline = "Expand timeline",
    fullscreen = "Fullscreen (F11 / Alt+Enter)",
    exitFullscreen = "Exit fullscreen (F11 / Esc)",
    statePreview = "PREVIEW",
    statePlaying = "PLAYING",
    statePaused = "PAUSED",
    stateFinished = "FINISHED",
    stateDead = "DEAD",
    fpsUnit = "FPS",
    bpmUnit = "BPM",
    multiPlanetBadge = { n -> "${n}P" },
    tileCounter = { cur, total -> "Tile $cur/$total" },
    previewHint = "Drag to pan · Wheel zoom · Space to play",
    resetCamera = "Reset Cam",
    judgePerfect = "PERFECT",
    judgeEarlyPerfect = "E.PERF",
    judgeLatePerfect = "L.PERF",
    judgeEarly = "EARLY!",
    judgeLate = "LATE!",
    judgeTooEarly = "TOO EARLY",
    judgeMissed = "MISSED",
    judgeFail = "FAIL",
    judgeAuto = "AUTO",
    tapOrSpaceToStart = "Tap or press Space to start",
    levelComplete = "Level Complete!",
    scoreLabel = { s -> "Score: $s" },
    maxComboLabel = { c -> "Max Combo: $c" },
    loadingLevel = "Loading Level",
    loadFailed = "Load Failed",
    preparing = "Preparing...",
    progressLabel = "Progress",
    loadingTip = "Large charts may take a moment to parse and synthesize hitsounds.",
    unknownError = "Unknown error",
    stagePreparing = "Preparing",
    stageReadingFile = "Reading level file",
    stageInspectingArchive = "Scanning archive",
    stageExtractingZip = "Extracting ZIP archive",
    stageDecompressingIlytx = "Decompressing ilytx archive",
    stageParsingLevel = "Parsing level",
    stageBuildingTimeline = "Building chart & timeline",
    stageLoadingMusic = "Loading music",
    stageLoadingHitsounds = "Loading hitsounds",
    stageSynthesizingHitsounds = "Synthesizing hitsounds",
    stageDecodingTextures = "Loading decoration textures",
    stageUploadingTextures = "Uploading GPU textures",
    stageInitializingPreview = "Initializing preview",
    stageReady = "Ready",
    stageFailed = "Failed to load level",
    stageWaitingTextureDecision = "Waiting for confirmation",
    vramWarningTitle = "Insufficient Texture Memory",
    vramWarningBody = { estMb, compMb, count, maxW, maxH, maxEdge, vramMb, ramMb, exceedsMax ->
        val memLine = if (vramMb != null) {
            "Available VRAM: ~${vramMb} MB · Free RAM: ~${ramMb} MB."
        } else {
            "Available memory: ~${ramMb} MB."
        }
        val capNote = if (exceedsMax) {
            "\nNote: Some textures exceed the GPU's maximum texture dimension and may fail or crash without compression."
        } else ""
        "This chart uses $count texture(s) (up to ${maxW}×${maxH}) requiring ~${estMb} MB of uncompressed GPU/RAM memory, which may exceed available capacity and cause a crash.\n" +
            "$memLine\n" +
            "Compressing textures above ${maxEdge}px reduces usage to ~${compMb} MB while keeping visual scale identical.$capNote"
    },
    vramCompressContinue = "Compress & Continue",
    vramKeepOriginal = "Keep Original",
    detailNoAudio = "No audio",
    detailTiles = { count -> "$count tiles" },
    detailHits = { count -> "$count hits" },
    detailImages = { count -> "$count images" },
    resizeTimeline = "Resize timeline",
    play = "Play",
    pause = "Pause",
    stopToPreview = "Stop to preview",
    previousTile = "Previous tile",
    nextTile = "Next tile",
    modeManual = "Manual",
    modeAuto = "Auto",
    followPlayhead = "Follow",
    zoomOut = "Zoom out",
    zoomFit = "Fit",
    zoomIn = "Zoom in",
    laneTime = "TIME",
    laneAudio = "Audio",
    laneFlow = "Flow",
    laneCamera = "Camera",
    laneTrack = "Track",
    laneFx = "FX",
    close = "Close",
    cancel = "Cancel",
    apply = "Apply",
    sectionGeneral = "General",
    languageLabel = "Language",
    langAuto = "Auto (System)",
    langEnglish = "English",
    langChinese = "简体中文",
    sectionRendering = "Rendering",
    rendererBackend = "Backend",
    rendererAuto = "Auto",
    rendererOpenGl = "OpenGL",
    renderPipeline = "Pipeline",
    pipelineSync = "Sync",
    pipelineAsync = "Async",
    targetFramerate = "Target Framerate",
    framerateAuto = "Auto",
    framerateUnlimited = "Unlimited",
    sectionVisualTrail = "Visual & Trail",
    planetTrailTitle = "Planet Trail",
    planetTrailSubtitle = "Render BPM-adaptive glowing planet trails",
    trailSampling = "Trail Sampling",
    trailSamplingBpm = "BPM Adaptive",
    trailSamplingFixed = "Fixed Step",
    fpsHudTitle = "Top-Left FPS & Stats HUD",
    fpsHudSubtitle = "Show real-time framerate and frame time",
    sectionAudioLoading = "Audio & Loading",
    hitsoundsTitle = "Hitsounds",
    hitsoundsSubtitle = "Play tile hit feedback during playback",
    oggCompressionTitle = "OGG Compression",
    oggCompressionSubtitle = "Decode compressed audio tracks in memory",
    chartLoader = "Chart Loader",
    loaderSync = "Sync",
    loaderAsync = "Async",
    zipDialogTitle = "Choose Level in ZIP",
    zipDialogHint = "Select an .adofai file from this ZIP archive to load.",
    importErrorTitle = "Failed to Open File",
    zipNoLevelsError = "No .adofai chart file was found inside this ZIP archive.",
    dismiss = "Dismiss"
)

val ZhCnStrings = Strings(
    languageCode = "zh-CN",
    appTitle = "Alone Dance of Kotlin",
    openLevel = "打开谱面",
    settings = "设置",
    recentCharts = "最近打开的谱面",
    selectLevelTitle = "选择谱面",
    chooseAdofaiPrompt = "选择一个 ADOFAI 谱面文件",
    pickAdofaiHint = "请选择 .adofai、.zip 或 .ilytx 谱面文件以开始预览与游玩",
    levelsFoundCount = { n -> "共找到 $n 个谱面" },
    chooseAnotherFile = "选择其他文件",
    unknownLevel = "未知谱面",
    back = "返回",
    openAnotherLevel = "打开其他谱面",
    showTimeline = "显示时间轴",
    hideTimeline = "隐藏时间轴（纯净播放 / 录制）",
    collapseTimeline = "折叠时间轴",
    expandTimeline = "展开时间轴",
    fullscreen = "全屏 (F11 / Alt+Enter)",
    exitFullscreen = "退出全屏 (F11 / Esc)",
    statePreview = "自由预览",
    statePlaying = "播放中",
    statePaused = "已暂停",
    stateFinished = "已完成",
    stateDead = "失败",
    fpsUnit = "FPS",
    bpmUnit = "BPM",
    multiPlanetBadge = { n -> "$n 星球" },
    tileCounter = { cur, total -> "第 $cur/$total 砖" },
    previewHint = "拖拽平移 · 滚轮缩放 · 空格开始播放",
    resetCamera = "重置视角",
    judgePerfect = "完美",
    judgeEarlyPerfect = "快完美",
    judgeLatePerfect = "慢完美",
    judgeEarly = "过快",
    judgeLate = "过慢",
    judgeTooEarly = "太快了",
    judgeMissed = "漏击",
    judgeFail = "失误",
    judgeAuto = "自动",
    tapOrSpaceToStart = "点击屏幕或按空格键开始",
    levelComplete = "谱面完成！",
    scoreLabel = { s -> "得分：$s" },
    maxComboLabel = { c -> "最大连击：$c" },
    loadingLevel = "正在加载谱面",
    loadFailed = "加载失败",
    preparing = "准备中...",
    progressLabel = "加载进度",
    loadingTip = "大型谱面解析与打击音预合成可能需要片刻。",
    unknownError = "未知错误",
    stagePreparing = "准备中",
    stageReadingFile = "读取谱面文件",
    stageInspectingArchive = "扫描压缩包结构",
    stageExtractingZip = "正在解压 ZIP 压缩包",
    stageDecompressingIlytx = "正在解压 ilytx 谱面",
    stageParsingLevel = "解析谱面数据",
    stageBuildingTimeline = "构建轨道与时间轴",
    stageLoadingMusic = "加载音乐文件",
    stageLoadingHitsounds = "加载打击音效",
    stageSynthesizingHitsounds = "预合成打击音轨",
    stageDecodingTextures = "解码装饰与背景贴图",
    stageUploadingTextures = "上传 GPU 纹理",
    stageInitializingPreview = "初始化预览视口",
    stageReady = "加载完成",
    stageFailed = "谱面加载失败",
    stageWaitingTextureDecision = "等待纹理压缩确认",
    vramWarningTitle = "显存 / 内存可能不足",
    vramWarningBody = { estMb, compMb, count, maxW, maxH, maxEdge, vramMb, ramMb, exceedsMax ->
        val memLine = if (vramMb != null) {
            "当前可用显存约 ${vramMb} MB · 可用内存约 ${ramMb} MB。"
        } else {
            "当前可用内存约 ${ramMb} MB。"
        }
        val capNote = if (exceedsMax) {
            "\n注意：存在超过当前显卡最大纹理尺寸限制的贴图，不压缩可能无法显示或直接崩溃。"
        } else ""
        "当前谱面包含 $count 张贴图（最大 ${maxW}×${maxH}），未压缩需占用约 ${estMb} MB 显存与内存，继续加载可能因爆内存而崩溃。\n" +
            "$memLine\n" +
            "将超大纹理限制在 ${maxEdge}px 以内可降至约 ${compMb} MB，且世界尺寸与排版比例保持不变。$capNote"
    },
    vramCompressContinue = "压缩纹理并继续",
    vramKeepOriginal = "保持原图加载",
    detailNoAudio = "无音频",
    detailTiles = { count -> "$count 块砖" },
    detailHits = { count -> "$count 拍击" },
    detailImages = { count -> "$count 项资源" },
    resizeTimeline = "调整时间轴高度",
    play = "播放",
    pause = "暂停",
    stopToPreview = "停止并回到预览",
    previousTile = "上一块砖",
    nextTile = "下一块砖",
    modeManual = "手动",
    modeAuto = "自动",
    followPlayhead = "跟随",
    zoomOut = "缩小",
    zoomFit = "适配",
    zoomIn = "放大",
    laneTime = "时间",
    laneAudio = "音频",
    laneFlow = "节奏流",
    laneCamera = "运镜",
    laneTrack = "轨道",
    laneFx = "特效",
    close = "关闭",
    cancel = "取消",
    apply = "应用",
    sectionGeneral = "常规",
    languageLabel = "界面语言",
    langAuto = "跟随系统",
    langEnglish = "English",
    langChinese = "简体中文",
    sectionRendering = "渲染",
    rendererBackend = "渲染后端",
    rendererAuto = "自动",
    rendererOpenGl = "OpenGL",
    renderPipeline = "渲染管线",
    pipelineSync = "同步",
    pipelineAsync = "异步",
    targetFramerate = "目标帧率",
    framerateAuto = "自动",
    framerateUnlimited = "无限制",
    sectionVisualTrail = "视觉与拖尾",
    planetTrailTitle = "星球拖尾",
    planetTrailSubtitle = "启用适配高 BPM 的平滑发光拖尾",
    trailSampling = "拖尾采样",
    trailSamplingBpm = "BPM 自适应",
    trailSamplingFixed = "固定步长",
    fpsHudTitle = "左上角帧率与性能 HUD",
    fpsHudSubtitle = "显示实时帧率与单帧耗时",
    sectionAudioLoading = "音频与加载",
    hitsoundsTitle = "打击音效",
    hitsoundsSubtitle = "播放期间触发砖块打击音反馈",
    oggCompressionTitle = "OGG 压缩缓存",
    oggCompressionSubtitle = "在内存中解码压缩音频音轨",
    chartLoader = "谱面加载模式",
    loaderSync = "同步",
    loaderAsync = "异步",
    zipDialogTitle = "选择压缩包中的谱面",
    zipDialogHint = "请选择要从该 ZIP 压缩包中加载的 .adofai 文件。",
    importErrorTitle = "打开文件失败",
    zipNoLevelsError = "该 ZIP 压缩包内未找到 .adofai 谱面文件。",
    dismiss = "关闭"
)

fun resolveStrings(languageCode: String?): Strings {
    val resolved = when (AppLanguage.fromCode(languageCode)) {
        AppLanguage.AUTO -> AppLanguage.fromCode(systemLanguageTag())
        AppLanguage.EN -> AppLanguage.EN
        AppLanguage.ZH_CN -> AppLanguage.ZH_CN
    }
    return when (resolved) {
        AppLanguage.ZH_CN -> ZhCnStrings
        AppLanguage.EN, AppLanguage.AUTO -> EnStrings
    }
}

val LocalStrings = staticCompositionLocalOf { EnStrings }
