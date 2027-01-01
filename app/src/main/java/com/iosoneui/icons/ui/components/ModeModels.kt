package com.iosoneui.icons.ui.components

import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.ThemeConfig

/** Visual family shown in the Customize sheet mode row. */
enum class ModeFamily(val label: String) {
    DEFAULT("Default"),
    DARK("Dark"),
    CLEAR("Clear"),
    TINTED("Tinted"),
    FLUX("Flux")
}

/** Bottom segmented polarity choice (Light / Dark / Auto). */
enum class Polarity(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    AUTO("Auto")
}

fun StyleMode.toModeFamily(): ModeFamily = when (this) {
    StyleMode.DEFAULT -> ModeFamily.DEFAULT
    StyleMode.DARK -> ModeFamily.DARK
    StyleMode.CLEAR_LIGHT, StyleMode.CLEAR_DARK -> ModeFamily.CLEAR
    StyleMode.TINTED_LIGHT, StyleMode.TINTED_DARK -> ModeFamily.TINTED
    StyleMode.FLUX -> ModeFamily.FLUX
}

/**
 * Maps the UI family + polarity to an existing [StyleMode] id. The provider
 * schema is unchanged: every result is one of the existing enum values.
 */
fun ModeFamily.resolveMode(polarity: Polarity, wallpaperDark: Boolean): StyleMode =
    when (this) {
        ModeFamily.DEFAULT -> StyleMode.DEFAULT
        ModeFamily.DARK -> StyleMode.DARK
        ModeFamily.CLEAR -> when (polarity) {
            Polarity.LIGHT -> StyleMode.CLEAR_LIGHT
            Polarity.DARK -> StyleMode.CLEAR_DARK
            Polarity.AUTO -> if (wallpaperDark) StyleMode.CLEAR_DARK else StyleMode.CLEAR_LIGHT
        }
        ModeFamily.TINTED -> when (polarity) {
            Polarity.LIGHT -> StyleMode.TINTED_LIGHT
            Polarity.DARK -> StyleMode.TINTED_DARK
            Polarity.AUTO -> if (wallpaperDark) StyleMode.TINTED_DARK else StyleMode.TINTED_LIGHT
        }
        ModeFamily.FLUX -> StyleMode.FLUX
    }

fun initialPolarity(mode: StyleMode): Polarity = when (mode) {
    StyleMode.CLEAR_LIGHT, StyleMode.TINTED_LIGHT -> Polarity.LIGHT
    StyleMode.CLEAR_DARK, StyleMode.TINTED_DARK -> Polarity.DARK
    StyleMode.DARK -> Polarity.DARK
    else -> Polarity.AUTO
}

val TINT_PRESETS = listOf(
    "#4F7DF3", // Default blue
    "#0A84FF", // iOS blue
    "#34C759", // Green
    "#FF9F0A", // Amber
    "#FF375F", // Pink
    "#AF52DE", // Purple
    "#5AC8FA", // Cyan
    "#8E8E93"  // Graphite
)

private val HEX_PATTERN = Regex("^#?[0-9a-fA-F]{6}$")

fun isValidHex(raw: String): Boolean = HEX_PATTERN.matches(raw.trim())

fun colorToHex(color: Int): String =
    String.format(java.util.Locale.US, "#%06X", color and 0xFFFFFF)

fun hueFractionFromTint(hex: String): Float {
    val color = ThemeConfig.parseTint(hex)
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (color ushr 16) and 0xFF,
        (color ushr 8) and 0xFF,
        color and 0xFF,
        hsv
    )
    return (hsv[0] / 360f).coerceIn(0f, 1f)
}

fun tintFromHueFraction(fraction: Float): Int {
    val hue = fraction.coerceIn(0f, 1f) * 360f
    return android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.82f, 0.95f))
}
