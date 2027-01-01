# iOS OneUI Icons

LSPosed + Magisk/KernelSU module (`com.iosoneui.icons`) bringing iOS 26 Liquid Glass-style icon theming to **Samsung One UI 8.0, 8.5, and 9.0** (`com.sec.android.app.launcher`).

- **Preserves native One UI shape:** never alters icon mask, shape, padding, inset, or size.
- **Zero hardcoded app lists:** automatically styles existing and newly installed/updated third-party apps.
- **Safe cache handling:** never deletes or modifies `launcher.db*`.
- **Tested on device:** all 18 hooks verified cleanly on One UI 9.0 (`code=90000`, Android SDK 37).

## Icon Modes

| Mode | Appearance |
| :--- | :--- |
| **Default** | Original untouched One UI icons (strict pass-through). |
| **Dark** | Deep obsidian gradient (`#1E1E22` → `#17171A` → `#111113`), subtle wallpaper-tinted diagonal rim, vibrant full-color glyphs (`1.08f` saturation). |
| **Clear Light** | Translucent frosted glass tinted ~10–14% by the wallpaper, crisp diagonal specular rim, smooth shaded slate/charcoal monochrome glyphs. |
| **Clear Dark** | Translucent smoked glass (`#14161B`–`#242833` shifted by wallpaper hue), cool specular rim, luminous silver-white shaded glyphs. |
| **Tinted Light / Tinted Dark** | Pulls the accent hue from the wallpaper's most saturated color (or a manual custom tint) with luminance-mapped monochrome glyphs. |
| **Flux** | Auto-selects light/dark polarity from wallpaper luminance with a multi-stop diagonal liquid-glass gradient and contrasting shaded glyph. |

All applicable modes automatically adapt **polarity, glass opacity, tint hue, rim highlight strength, and gradient stops** to wallpaper changes.

## Companion App UI

Material You + frosted-paper/glass **Customize** sheet inspired by iOS 26:

- **Blurred wallpaper backdrop** via native `RenderEffect.createBlurEffect` (API 33+) with dynamic wallpaper tone fallback and subtle paper grain.
- **Live home-screen preview** featuring ticking Clock & Calendar icons plus sample icons that react in real time to every control.
- **5-mode selector row:** `Default`, `Dark`, `Clear`, `Tinted`, `Flux`.
- **Pill sliders with hollow ring thumbs & haptics:** rainbow **Hue** and **Tint Intensity**.
- **Quick actions:** `Auto-Match`, `Reset & Flush`, and `Custom Hex`.
- **Bottom polarity pill:** `Light | Dark | Auto`.

Configuration is shared with the launcher hooks via `StyleProvider`:
`content://com.iosoneui.icons.provider/config` (`mode`, `tint_hex`, `glass_opacity`, `second_hand`, `style_hash`, `flush_token`, `updated_at`).

## Architecture Highlights

- **v2 Liquid Glass Engine (`core/LiquidGlass.kt`):** shared 3-stop diagonal gradient, soft radial specular wash, chamfered mask-edge rim lighting, and pure-JVM `Argb` pixel helpers.
- **Resilient Silhouette Extraction (`SilhouetteExtractor`):** broken-mask guard with smooth luminance fallback for flat/legacy full-bleed icons.
- **Live Icons (`LiveIconHooks` / `LiveIconController`):** Clock and Calendar stay live and update on config change, wallpaper change, and tick (optional Clock second hand).
- **Instant Cache Invalidation (`IconCacheInvalidator`):** clears in-memory `f6.d0` cache and invokes `clearIconCacheAndDB` on mode switch and flush without touching `launcher.db*`.

## Requirements

- Rooted Samsung device running **One UI 8.0 / 8.5 / 9.0**
- **Magisk**, **KernelSU**, or **APatch** + **LSPosed**
- Development host: **JDK 17** and Android SDK (`platforms/android-36`, `build-tools/36.0.0`, `minSdk 33`)

## Build & Test

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk

# Build debug APK and run offline unit tests
./gradlew assembleDebug testDebugUnitTest --console=plain
```

### Samsung One UI Home Mockup Preview (No Phone Needed)

Render all 7 modes on both dark and light wallpapers inside a 540×1170 One UI Home frame:

```bash
./gradlew testDebugUnitTest --tests "*.SamsungMockupPreviewTest" --rerun-tasks --console=plain
```

Generated PNGs are written to `build/reports/samsung_mockup/`:
- `all_modes_dark_wallpaper.png`
- `all_modes_light_wallpaper.png`
- Individual `<mode>.png` and `<mode>_light.png` previews

Drop extra edge-case icon PNGs into `test_icons/` to preview how they render across every mode.

## Install & Debug

```bash
# Install the APK
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Push the module zip to Downloads (flash in Magisk/KernelSU/APatch)
ZIP=$(ls -t *.zip build/outputs/*/*.zip 2>/dev/null | head -n1)
adb push "$ZIP" /sdcard/Download/
```

1. Flash the zip in **Magisk / KernelSU / APatch**.
2. Open **LSPosed** → enable **iOS OneUI Icons** and check **One UI Home** in scope.
3. **Reboot** the device.

### Check Hook Logs (One UI 9.0)

```bash
adb logcat -d -s LSPosedFramework:* | grep -i "IosOneUiIcons"
```
