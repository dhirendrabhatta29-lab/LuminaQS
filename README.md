# LuminaQS

[![Version](https://img.shields.io/badge/version-v1.0.0-blue.svg)](https://github.com/dhirendrabhatta29-lab/LuminaQS/releases/latest)
[![Platform](https://img.shields.io/badge/One%20UI-8%2B%20(Android%2013--16)-1428A0.svg)](https://github.com/dhirendrabhatta29-lab/LuminaQS)
[![Xposed](https://img.shields.io/badge/libxposed-API%20101%2F102-green.svg)](https://github.com/libxposed/api)
[![License](https://img.shields.io/badge/DEX-Single%20DEX-orange.svg)](https://github.com/dhirendrabhatta29-lab/LuminaQS/releases)

LuminaQS is an Xposed/LSPosed module for Samsung One UI that replaces the stock Quick Settings and notification surfaces with an AGSL optical glass renderer, and adds Glyphbar status bar icon customization inside the same companion app.

## Screenshots

| Quick Settings | Notifications |
| :---: | :---: |
| <img src="screenshots/qs_portrait.png" width="280" alt="Quick Settings" /> | <img src="screenshots/notifs_portrait.png" width="280" alt="Notifications" /> |

| Studio & Shader Tuning | Status Bar Icons |
| :---: | :---: |
| <img src="screenshots/studio_tab.png" width="280" alt="Studio Tab" /> | <img src="screenshots/icons_tab.png" width="280" alt="Icons Tab" /> |

## Features

- **Optical glass renderer:** AGSL `LENS` shader with 4-sample soft backdrop blur, 180 ms smoothstep reveal, Pure Outline mode with adjustable border brightness and interior tint opacity, and per-style fine tuning (refraction, tint, edge shine, edge glow, color strength, depth).
- **Independent notification styling:** Separate glass material and tuning for notification cards and the Now Bar media player, without the 60fps `semSetBlurInfo(null)` idle loop.
- **Status bar icon packs (Glyphbar):** Restyle Signal, Wi-Fi, 5G, 4G/LTE, and System status icons with live vector previews and 70%–130% size sliders, plus optional custom Glyph battery, charging chip, and charging ripple shader.
- **Separate portrait and landscape layouts:** Portrait and landscape grids store their own card placements, pins, tile rows, and 2-pane sizing independently.
- **Tactile feedback and motion:** Critically damped panel-switch settle, optional panel-swipe lock, MetroTaptic progressive notification-swipe ratchet, and long-press app launch for tiles without a sheet.
- **Companion app:** Jetpack Compose UI with a live blurred home wallpaper backdrop, Developer Settings (tap the version label in the top bar), GitHub update checker, and diagnostic log exporter.

## Requirements

- Rooted Samsung Galaxy device running One UI 8+ (Android 13–16)
- Vector or LSPosed (`libxposed` API 101/102)

## Installation

1. Download the signed `LuminaQS-v1.0.0.apk` from [Releases](https://github.com/dhirendrabhatta29-lab/LuminaQS/releases/latest) and install it.
2. Enable **LuminaQS** in Vector or LSPosed Manager with **System UI** (`com.android.systemui`) selected in its scope.
3. Open LuminaQS and tap the restart button in the top-right corner (or reboot) to reload System UI.

## Building from Source

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:test :app:assembleRelease
```

Signing keys (`*.jks`) are excluded from the repository; configure `signingConfigs.release` in `app/build.gradle` with your own keystore when building locally.

## Credits

- Built on the open-source **ColorCC** (`v0.99.130`) Quick Settings and glass engine.
- Status bar icon packs and battery/charging hooks adapted from [q444222/Glyphbar](https://github.com/q444222/Glyphbar).
- Companion app liquid glass controls inspired by [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass).
