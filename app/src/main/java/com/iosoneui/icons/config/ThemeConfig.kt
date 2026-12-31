package com.iosoneui.icons.config

import java.security.MessageDigest
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Immutable theme configuration shared between the companion app and the hooks.
 */
data class ThemeConfig(
    val mode: StyleMode = StyleMode.DEFAULT,
    val tintHex: String = DEFAULT_TINT,
    val glassOpacity: Float = DEFAULT_OPACITY,
    val secondHand: Boolean = true
) {
    val isDefault: Boolean get() = mode == StyleMode.DEFAULT

    /** Accent color as opaque ARGB. */
    val tintColor: Int get() = parseTint(tintHex)

    /** Opacity applied to glass tiles, clamped to [MIN_OPACITY, MAX_OPACITY]. */
    val normalizedOpacity: Float get() = clampOpacity(glassOpacity)

    fun normalized(): ThemeConfig = ThemeConfig(
        mode = mode,
        tintHex = normalizeTint(tintHex),
        glassOpacity = roundOpacity(clampOpacity(glassOpacity)),
        secondHand = secondHand
    )

    /** Stable identifier of everything that affects rendering. */
    val styleHash: String get() = styleHashOf(mode, normalizedTintHex(), roundOpacity(clampOpacity(glassOpacity)), secondHand)

    fun toMap(): Map<String, String> = linkedMapOf(
        KEY_MODE to mode.id,
        KEY_TINT_HEX to normalizeTint(tintHex),
        KEY_GLASS_OPACITY to formatOpacity(roundOpacity(clampOpacity(glassOpacity))),
        KEY_SECOND_HAND to secondHand.toString(),
        KEY_STYLE_HASH to styleHash
    )

    companion object {
        const val KEY_MODE = "mode"
        const val KEY_TINT_HEX = "tint_hex"
        const val KEY_GLASS_OPACITY = "glass_opacity"
        const val KEY_SECOND_HAND = "second_hand"
        const val KEY_STYLE_HASH = "style_hash"
        const val KEY_FLUSH_TOKEN = "flush_token"
        const val KEY_UPDATED_AT = "updated_at"

        const val DEFAULT_TINT = "#4F7DF3"
        const val DEFAULT_OPACITY = 0.62f
        const val MIN_OPACITY = 0.15f
        const val MAX_OPACITY = 0.95f
        const val SCHEMA_VERSION = "ios-oneui-v1"

        private val TINT_REGEX = Regex("^#?([0-9a-fA-F]{6})$")

        fun normalizeTint(input: String?): String {
            val raw = input?.trim().orEmpty()
            val match = TINT_REGEX.matchEntire(raw)
            if (match != null) {
                return "#" + match.groupValues[1].uppercase(Locale.US)
            }
            // Accept #RGB shorthand.
            val short = Regex("^#?([0-9a-fA-F]{3})$").matchEntire(raw)
            if (short != null) {
                val h = short.groupValues[1].uppercase(Locale.US)
                return "#" + h[0] + h[0] + h[1] + h[1] + h[2] + h[2]
            }
            return DEFAULT_TINT
        }

        fun parseTint(hex: String): Int {
            val clean = normalizeTint(hex).removePrefix("#")
            val rgb = clean.toLong(16).toInt() and 0xFFFFFF
            return (0xFF shl 24) or rgb
        }

        fun clampOpacity(value: Float): Float {
            if (value.isNaN()) return DEFAULT_OPACITY
            return value.coerceIn(MIN_OPACITY, MAX_OPACITY)
        }

        fun roundOpacity(value: Float): Float = (value * 100f).roundToInt() / 100f

        fun formatOpacity(value: Float): String = String.format(Locale.US, "%.2f", value)

        fun styleHashOf(mode: StyleMode, tintHex: String, opacity: Float, secondHand: Boolean): String {
            val canonical = "$SCHEMA_VERSION|${mode.id}|${normalizeTint(tintHex)}|${formatOpacity(opacity)}|$secondHand"
            val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun fromMap(values: Map<String, String?>): ThemeConfig = ThemeConfig(
            mode = StyleMode.fromId(values[KEY_MODE]),
            tintHex = normalizeTint(values[KEY_TINT_HEX]),
            glassOpacity = roundOpacity(clampOpacity(values[KEY_GLASS_OPACITY]?.toFloatOrNull() ?: DEFAULT_OPACITY)),
            secondHand = values[KEY_SECOND_HAND]?.toBooleanStrictOrNull() ?: true
        ).normalized()
    }

    private fun normalizedTintHex(): String = normalizeTint(tintHex)
}
