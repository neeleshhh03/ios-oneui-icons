package com.iosoneui.icons.config

/**
 * Icon appearance modes supported by the theming engine.
 *
 * The ids are part of the ContentProvider / SharedPreferences contract and must
 * stay stable across releases.
 */
enum class StyleMode(val id: String, val displayName: String, val description: String) {
    DEFAULT(
        "default",
        "Default",
        "Untouched One UI Home icons (all hooks are pass-through)."
    ),
    DARK(
        "dark",
        "Dark",
        "Charcoal #1C1C1E tile with subdued original foreground artwork."
    ),
    CLEAR_LIGHT(
        "clear_light",
        "Clear Light",
        "Pale frosted translucent glass tile with a slate monochrome glyph."
    ),
    CLEAR_DARK(
        "clear_dark",
        "Clear Dark",
        "Dark translucent glass tile with a white monochrome glyph."
    ),
    TINTED_LIGHT(
        "tinted_light",
        "Tinted Light",
        "Light glass tile with a single-hue monochrome glyph from your accent color."
    ),
    TINTED_DARK(
        "tinted_dark",
        "Tinted Dark",
        "Dark glass tile with a single-hue monochrome glyph from your accent color."
    ),
    FLUX(
        "flux",
        "Flux",
        "Adaptive glass that reacts to wallpaper luminance and dominant tone."
    );

    companion object {
        fun fromId(id: String?): StyleMode {
            if (id.isNullOrBlank()) return DEFAULT
            val needle = id.trim()
            return entries.firstOrNull { it.id.equals(needle, ignoreCase = true) } ?: DEFAULT
        }
    }
}
