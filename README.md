# iOS One UI Icons

LSPosed module + Jetpack Compose companion app + Magisk/KernelSU companion zip for **One UI Home 8.0, 8.5 and 9.0** (`com.sec.android.app.launcher`).

- Themes adaptive and legacy app icons while preserving One UI's native shape, mask, padding, inset and size.
- Keeps the **Clock** (`com.sec.android.app.clockpackage`) and **Calendar** (`com.samsung.android.calendar`) icons live, including an optional second hand.
- Ships a Compose control panel and an exported `ContentProvider` so styles can be switched live by `styleHash`.
- Includes a Magisk/KernelSU companion that checks the One UI version and flushes **only** icon caches — never `launcher.db`.

## Styles

| Mode | id | Description |
| --- | --- | --- |
| Default | `default` | Pass-through; every hook leaves native icons untouched. |
| Dark | `dark` | Charcoal `#1C1C1E` tile with subdued original artwork. |
| Clear Light | `clear_light` | Pale frosted glass tile with a slate monochrome glyph. |
| Clear Dark | `clear_dark` | Dark translucent glass tile with a white monochrome glyph. |
| Tinted Light | `tinted_light` | Light glass tile with a single-hue glyph from the accent tint. |
| Tinted Dark | `tinted_dark` | Dark glass tile with a single-hue glyph from the accent tint. |
| Flux | `flux` | Wallpaper-luminance-reactive glass using the dominant wallpaper color. |

Tint defaults to `#4F7DF3`, glass opacity is clamped to `0.15–0.95` (default `0.62`), and the second hand defaults to on.

## Project layout

```
app/                       LSPosed module, Compose UI and ContentProvider
  src/main/java/com/iosoneui/icons/
    config/                ThemeConfig, StyleMode, StylePalette, HookProfile
    core/                  StyleEngine, IconStyler, Markers, WallpaperTone, StyleRepository
    hooks/                 HookRuntime, HoneySpaceHooks, LiveIconHooks, IconCacheInvalidator
    live/                  LiveIconRenderer, LiveIconController, LiveTicker
    provider/              StyleProvider (exported config endpoint)
    ui/                    MainActivity + Compose theme
  src/main/assets/xposed_init
magisk/                    Magisk / KernelSU companion template
```

## Building

Requirements:

- JDK 17 (`JAVA_HOME=/usr/lib/jvm/java-17-openjdk`)
- Android SDK with platform `android-36` and build-tools `36.0.0` (path in `local.properties`)

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
./gradlew assembleDebug packageMagiskModule
```

Outputs:

- `app/build/outputs/apk/debug/app-debug.apk` — LSPosed module + companion app
- `build/outputs/magisk/ios-oneui-icons-magisk.zip` — Magisk/KernelSU companion

## Installation

1. Install `app-debug.apk`.
2. Enable **iOS One UI Icons** in LSPosed and scope it to **One UI Home** (`com.sec.android.app.launcher`). Reboot or restart One UI Home.
3. Optionally flash `ios-oneui-icons-magisk.zip` in Magisk/KernelSU. It verifies `ro.build.version.oneui` (fallback `ro.build.version.sem`) is `80000`, `80500` or `90000`, then removes only `Icon.db*`, `FolderIcon.db*` and launcher icon cache entries.
4. Open the companion app to pick a style. Changes propagate live through the ContentProvider; no launcher restart is required.

## Hook targets (versioned in `HookProfile`)

| Target | Purpose |
| --- | --- |
| `com.honeyspace.core.repository.l1` | `IconSource.getAppIconAndLabel(...)` cache results styled; `clearIconCacheAndDB(...)` used for cache flushes. |
| `f6.d0` | In-memory icon cache capture (`k(String, boolean)` clear) and synchronous bitmap results (`x`, `G`). |
| `com.honeyspace.ui.common.model.PackageEventOperator` | `handlePackageAdded`, `handlePackageChanged`, `handleIconCacheUpdated`, `updateIconAndLabel`, `updateAppItemIconAndLabel` so installs/updates style immediately. |
| `com.honeyspace.ui.common.iconview.LiveIconSupplier` | `$Companion.getIconFromLauncherApps`, `$Companion.getDecoratedIcon`, private `updateIcon(View)`, `get()`, `clear()`. |
| `com.honeyspace.common.iconview.LiveIconManager` | Clock/Calendar `Type` keys, `getIcons()`, update StateFlows (`getUpdateEvent`, `getUpdateEventCalendarOnce`). |
| `LauncherActivityInfoWrapper` / `SemWrapperKt` | `semGetBadgedIconForIconTray` drawable sources. |
| `androidx.core.graphics.drawable.DrawableKt` | `toBitmap` raster markers so styled drawables survive bitmap-only paths. |

All HoneySpace access is reflective via `lpparam.classLoader`; no target classes are referenced at compile time.

## ContentProvider contract

Authority: `com.iosoneui.icons.provider`
URI: `content://com.iosoneui.icons.provider/config`

Columns: `mode`, `tint_hex`, `glass_opacity`, `second_hand`, `style_hash`, `flush_token`, `updated_at`.

Supported operations:

- `query(CONFIG_URI, ...)` — current configuration snapshot.
- `update(CONFIG_URI, ContentValues)` — update any config columns (normalized, `style_hash` recomputed, observers notified).
- `call("get_config")`, `call("get_style_hash")`, `call("set_config", extras)`, `call("flush_caches")`.

`style_hash` is SHA-256 of `ios-oneui-v1|modeId|tintHex|opacity(%.2f)|secondHand`. The hook-side `RemoteConfig` observes provider changes, compares `style_hash` / `flush_token`, refreshes palettes and flushes launcher caches only when either changes.

## Live icons

- Base bitmaps from `LiveIconManager` supply the native alpha shape mask; `LiveIconRenderer` draws the themed tile and clock/calendar face into it.
- The ticker runs on the main looper: aligned to the second boundary when a clock is visible and the second hand is enabled, otherwise on the minute boundary.
- `ACTION_DATE_CHANGED`, `ACTION_TIME_CHANGED`, `ACTION_TIMEZONE_CHANGED` and `ACTION_LOCALE_CHANGED` clear Calendar entries from `LiveIconManager.getIcons()`, emit fresh `LocalDateTime` values to both update flows, and re-render immediately.
- `ACTION_WALLPAPER_CHANGED` invalidates Flux's wallpaper tone cache.

## Safety

- `launcher.db` is never deleted by the module, the installer script or the cache flush helpers.
- Default mode is a strict pass-through.
- All hooks are wrapped in defensive exception handling so a failure logs instead of crashing One UI Home.
