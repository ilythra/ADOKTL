<div align="center">
  <h1>ADOKTL</h1>
  <p><b>Alone Dance of Kotlin</b> — Cross-platform <code>.adofai</code> chart player &amp; timeline previewer built with Kotlin Multiplatform, Compose Material 3, OpenGL 3.3, and OpenGL ES 3.0.</p>

  English | [简体中文](README_zh-CN.md)
</div>

---

## Download

[GitHub Releases](https://github.com/ilythra/ADOKTL/releases)

- **Android**: Signed `.apk` / `.xapk` (OpenGL ES 3.0, ABI & locale splits in XAPK)
- **Windows**: `.msi` installer / portable `.zip`
- **Linux**: `.deb` package / portable `.tar.gz`

## Features

- **Material 3 UI** — Dark theme UI with English / Simplified Chinese switching (`auto` / `en` / `zh-CN`)
- **Editor-Style Timeline** — Collapsible bottom NLE timeline with audio waveform, non-overlapping event lanes, wheel zoom, and tile stepping
- **Free Preview First** — Charts open paused (`IDLE`) so you can pan/zoom or scrub the timeline before starting playback
- **Cross-Platform GPU Rendering** — Shared GLSL shaders targeting OpenGL 3.3 Core (Desktop) & OpenGL ES 3.0 (Android)
- **Full Effects & Decorations** — Track edges, Perlin borders, gems, floor icons, multi-planet trails, hold arcs, sprite/text/object decorations, blend & mask modes, bloom, and 40+ camera filters
- **Zero-Drift Audio** — Pre-synthesized hitsounds mixed sample-for-sample with decoded music (`44.1 kHz` stereo PCM) and hardware clock PLL sync
- **`.adofai` / `.zip` / `.ilytx`** — Direct chart loading, multi-chart `.zip` selector, and compressed `.ilytx` archive support
- **Memory-Safe Texture Loading** — Background decoding with progress dialog and VRAM/RAM probe prompt to downsample oversized textures
- **Fullscreen Mode** — Borderless fullscreen on Desktop (`F11` / `Alt+Enter`); auto-landscape immersive fullscreen on Android

## Controls

- **Desktop**: `Space` Play/Pause or Hit (Manual mode) · `Left`/`Right` Step tile · `Drag`/`Wheel` Pan/Zoom (`R` reset) · `T` Toggle timeline · `F11` / `Alt+Enter` Fullscreen
- **Android**: Tap to Play/Pause or Hit · Double-tap to reset camera · Drag / Pinch to pan & zoom · Fullscreen button switches to landscape

## Development

Built with:

- [Kotlin Multiplatform](https://kotlinlang.org/docs/multiplatform.html) (`:core`, `:render`, `:ui`, `:platform:desktop`, `:platform:android:app`)
- [Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/) + Material 3
- [LWJGL 3](https://www.lwjgl.org/) (Desktop OpenGL 3.3 / `STBVorbis` / `NFD`)
- Android `GLES30` (`GLSurfaceView`), `MediaCodec`, and `AudioTrack`

> [!TIP]
> Building `:platform:android:app` locally requires **JDK 17** and **Android SDK** (`compileSdk 35`, `minSdk 26`). Set `ANDROID_HOME` or add `sdk.dir=...` in `local.properties`.

### Quick Commands

```bash
# Run all JVM tests
./gradlew :core:jvmTest :render:jvmTest :ui:jvmTest :platform:desktop:jvmTest

# Run Desktop app
./gradlew :platform:desktop:run

# Package Desktop app (distributable output: platform/desktop/build/compose/binaries/main/app/)
./gradlew :platform:desktop:createDistributable
./gradlew :platform:desktop:packageDeb      # Linux
.\gradlew.bat :platform:desktop:packageMsi  # Windows

# Build Android Debug APK
./gradlew :platform:android:app:assembleDebug
```

### Android Release Signing (CI / Local)

Release builds read signing info from environment variables (or Gradle properties):

- `ANDROID_KEYSTORE_PATH` (or GitHub Secret `ANDROID_KEYSTORE_BASE64` in [`.github/workflows/release.yml`](.github/workflows/release.yml))
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

```bash
./gradlew :platform:android:app:assembleRelease :platform:android:app:packageReleaseXapk
```

Once the 4 signing secrets are set in GitHub Repository **Settings -> Secrets and variables -> Actions**, pushing a `v*` tag builds signed `.apk` + `.xapk` and Desktop installers automatically on the GitHub Release page.
