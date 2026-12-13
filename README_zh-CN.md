<div align="center">
  <h1>ADOKTL</h1>
  <p><b>Alone Dance of Kotlin</b> — 基于 Kotlin Multiplatform、Compose Material 3、OpenGL 3.3 与 OpenGL ES 3.0 的跨平台 <code>.adofai</code> 谱面播放器与时间轴预览器。</p>

  [English](README.md) · 简体中文
</div>

---

## 下载

[GitHub Releases](https://github.com/ilythra/ADOKTL/releases)

- **Android**：已签名 `.apk` / `.xapk`（OpenGL ES 3.0，XAPK 按 CPU 架构库与语言文件拆分）
- **Windows**：`.msi` 安装包 / 便携版 `.zip`
- **Linux**：`.deb` 安装包 / 便携版 `.tar.gz`

## 功能特性

- **Material 3 界面** — 深色现代风格，内置英文 / 简体中文切换（`auto` / `en` / `zh-CN`）
- **剪辑风底部时间轴** — 可折叠设计，自带音频波形、多事件自动防重叠分层、滚轮缩放与逐砖步进
- **打开即自由预览** — 加载完成后先停在 `IDLE` 预览态，可拖拽缩放画布、拖进度条后再开播
- **双端统一 GPU 渲染** — 共享同一套 GLSL 着色器目录，分别编译至桌面端 OpenGL 3.3 Core 与 Android OpenGL ES 3.0
- **特效与装饰还原** — 轨道边缘渐变、Perlin 噪点、宝石轨道、砖块图标、多行星拖尾、长按 Hold、图片/文字/对象装饰、混合与遮罩、泛光及 40+ 滤镜
- **音画同步混音器** — 打拍音预合成并与音乐逐采样混合（`44.1 kHz` 立体声 PCM），搭配硬件时钟锁相防漂移
- **多格式导入** — 直接打开 `.adofai`、`.zip`（含多谱面列表选择）与 `.ilytx` 压缩归档
- **显存防爆保护** — 异步加载弹窗显示进度，遇到超大贴图时自动探测显存/内存并提示降采样压缩
- **自适应全屏** — 桌面端无边框全屏（`F11` / `Alt+Enter`）；Android 端日常允许竖屏，点全屏自动切横屏并在退出时恢复

## 操作说明

- **桌面端**：`Space` 播放/暂停或打拍（手动模式） · `Left`/`Right` 前后步进一砖 · 鼠标拖拽/滚轮平移缩放（`R` 重置） · `T` 折叠时间轴 · `F11` / `Alt+Enter` 全屏
- **Android 端**：单击播放/暂停或打拍 · 双击重置视角 · 单指拖拽/双指捏合缩放 · 右上角全屏按钮一键切换横屏

## 开发与构建配置

技术栈：

- [Kotlin Multiplatform](https://kotlinlang.org/docs/multiplatform.html)（`:core`、`:render`、`:ui`、`:platform:desktop`、`:platform:android:app`）
- [Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/) + Material 3
- [LWJGL 3](https://www.lwjgl.org/)（桌面端 OpenGL 3.3 / `STBVorbis` / 原生文件弹窗）
- Android `GLES30`（`GLSurfaceView`）、`MediaCodec`、`AudioTrack`

> [!TIP]
> 本地编译 Android 模块（`:platform:android:app`）需要 **JDK 17** 与 **Android SDK**（`compileSdk 35`、`minSdk 26`）。请配置 `ANDROID_HOME` 环境变量，或在项目根目录新建 `local.properties` 写入 `sdk.dir=你的SDK路径`。

### 常用命令

```powershell
# 运行全量 JVM 单元测试
.\gradlew.bat :core:jvmTest :render:jvmTest :ui:jvmTest :platform:desktop:jvmTest

# 启动桌面端
.\gradlew.bat :platform:desktop:run

# 桌面端打包（输出位于 platform/desktop/build/compose/binaries/main/app/）
.\gradlew.bat :platform:desktop:createDistributable
.\gradlew.bat :platform:desktop:packageMsi  # Windows
./gradlew :platform:desktop:packageDeb      # Linux

# 编译 Android Debug APK
.\gradlew.bat :platform:android:app:assembleDebug
```

### Android 签名与 Tag 自动发布

Release 签名会从以下环境变量读取证书信息（支持 V1 + V2 + V3 签名）：

- `ANDROID_KEYSTORE_PATH`（GitHub Actions 中由 Secret `ANDROID_KEYSTORE_BASE64` 解码生成，见 [`.github/workflows/release.yml`](.github/workflows/release.yml)）
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

```powershell
.\gradlew.bat :platform:android:app:assembleRelease :platform:android:app:packageReleaseXapk
```

在 GitHub 仓库 **Settings -> Secrets and variables -> Actions** 配好以上 4 个 Secret 后，推送 `v*` Tag 即可自动测试并将已签名 `.apk`、拆分库/语言的 `.xapk` 以及桌面端安装包发布到 Release 页面。
