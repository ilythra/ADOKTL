# ADOKTL Resource Files (`.adoktl.xz`)

## What are ADOKTL Resource Files?

To keep installer sizes small and allow assets and UI localizations to update independently, ADOKTL separates its core runtime binary from its media & localization assets (tile textures, planets, floor icons, hold sprites, hitsound WAVs, and UI translation XMLs).

## `-base` vs `-full` vs `.xapk`

- **`-base` builds** (`adoktl-*-base.*`):
  Contain **only** the core program and minimal bootstrap strings. They do not bundle textures, sounds, or full UI translations. On first launch, ADOKTL asks you to **Import** or **Download** the `.adoktl.xz` resource file.
- **`-full` builds** (`adoktl-*-full.*`):
  Bundle `adoktl-resources.adoktl.xz` inside the package so you can play immediately offline.
- **Android `.xapk`**:
  Packages one unique `base.apk`, split ABI libraries (`arm64-v8a`, `armeabi-v7a`, etc.), split language resources, and the `adoktl_resources` asset pack so compatible installers let you select only what your device needs.

## Priority & Custom Overrides

Even on a **`-full`** build, you can open **Settings -> Resource Files** to **Import** or **Download** an external `.adoktl.xz` file at any time:

> **External `.adoktl.xz` (User-installed) > Bundled Resource Files (`-full` / XAPK)**

You can also revert back to the bundled resource files anytime from **Settings -> Resource Files -> Remove External Resource Files**.

## How to Install

1. **Download directly inside ADOKTL**:
   Click **Download** on the prompt (or in Settings). The URL field pre-fills the official GitHub Release link for your current version, and you can edit it to use any mirror or custom host.
2. **Import manually**:
   Download `adoktl-resources-<version>.adoktl.xz` from the GitHub Release page, click **Import**, and pick the `.adoktl.xz` file.
