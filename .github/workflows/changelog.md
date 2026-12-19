### 增加
- 新增 Windows Direct3D 11 渲染后端 (@ilythra)
- 新增桌面端 Vulkan 1.1+ 渲染后端（GLSL 450 + Shaderc SPIR-V 编译） (@ilythra)
- 新增图形 API 支持能力探测，设置中仅显示受支持后端，并在初始化失败时弹出本地化自动回退提示 (@ilythra)
- 新增 macOS `.dmg` 构建与自动发布流程，并精简无关原生库以缩小安装包体积 (@CHT-1192)
- 新增堆外流式纹理加载管线（原生 SIMD 缩放、SHA-256 贴图去重、动态压缩预算下探至 128px），解决超大型谱面加载内存溢出问题 (@ilythra)

### 修改
- 统一版本号管理至 `gradle.properties`，并将对外应用名称、窗口标题与关于页面图标统一为 `ADOKTL` (@ilythra)
- 完整版构建直接铺开内置资源文件，并将 Android XAPK 语言分包精简为已支持语言 (@ilythra)
- 全面补齐桌面端、Android 与 Compose UI 的国际化多语言文本 (@ilythra)
- 优化谱面解析、并行加载流程与场景渲染合批性能，解除 OpenGL / Direct3D 11 下的 60 FPS 帧率上限 (@ilythra)

### 修复
- 修复视口外全局装饰遮罩占满着色器槽位导致部分谱面全后端黑屏的问题，并兼容反转的遮罩深度区间 (@ilythra)
- 修复条纹/扫描线滤镜显示异常与 `ColorsHSV` 着色器编译错误 (@ilythra)
- 修复窗口最大化进入无边框全屏、退出全屏后再还原时未恢复原始窗口尺寸的问题 (@ilythra)
- 修复 Android 11 上仍走 SAF `content://` 路径导致资源无法加载以及打击音合成后短暂停顿的问题 (@ilythra)
- 修复 macOS 上的 `jpackage` 目标格式、系统外观与文件选择器兼容性（改用 AWT `FileDialog`） (@CHT-1192)
- 修复 ProGuard 混淆导致 Release 构建渲染接口类加载失败的问题 (@CHT-1192, @ilythra)
