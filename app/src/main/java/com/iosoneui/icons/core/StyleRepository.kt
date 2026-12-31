package com.iosoneui.icons.core

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import com.iosoneui.icons.config.ThemeConfig
import java.util.UUID

/**
 * Single source of truth for the companion app. Stored in private
 * SharedPreferences and exposed to the launcher process through StyleProvider.
 */
class StyleRepository(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    data class Snapshot(
        val config: ThemeConfig,
        val flushToken: String,
        val updatedAt: Long
    ) {
        fun toContentValues(): ContentValues = ContentValues().apply {
            put(COL_MODE, config.mode.id)
            put(COL_TINT_HEX, config.tintHex)
            put(COL_GLASS_OPACITY, ThemeConfig.formatOpacity(config.glassOpacity))
            put(COL_SECOND_HAND, if (config.secondHand) "true" else "false")
            put(COL_STYLE_HASH, config.styleHash)
            put(COL_FLUSH_TOKEN, flushToken)
            put(COL_UPDATED_AT, updatedAt.toString())
        }
    }

    @Synchronized
    fun isInitialized(): Boolean = prefs.contains(COL_STYLE_HASH)

    @Synchronized
    fun ensureInitialized(): Snapshot {
        if (!prefs.contains(COL_STYLE_HASH)) {
            val config = ThemeConfig().normalized()
            saveLocked(config, config, flushToken = "0", updatedAt = System.currentTimeMillis())
        }
        return snapshot()
    }

    @Synchronized
    fun snapshot(): Snapshot {
        val config = ThemeConfig(
            mode = com.iosoneui.icons.config.StyleMode.fromId(prefs.getString(COL_MODE, null)),
            tintHex = ThemeConfig.normalizeTint(prefs.getString(COL_TINT_HEX, null)),
            glassOpacity = ThemeConfig.roundOpacity(
                ThemeConfig.clampOpacity(
                    prefs.getString(COL_GLASS_OPACITY, null)?.toFloatOrNull()
                        ?: ThemeConfig.DEFAULT_OPACITY
                )
            ),
            secondHand = prefs.getString(COL_SECOND_HAND, null)?.toBooleanStrictOrNull() ?: true
        ).normalized()
        return Snapshot(
            config = config,
            flushToken = prefs.getString(COL_FLUSH_TOKEN, "0") ?: "0",
            updatedAt = prefs.getString(COL_UPDATED_AT, "0")?.toLongOrNull() ?: 0L
        )
    }

    @Synchronized
    fun loadConfig(): ThemeConfig = snapshot().config

    @Synchronized
    fun save(config: ThemeConfig): Snapshot {
        val normalized = config.normalized()
        val token = prefs.getString(COL_FLUSH_TOKEN, "0") ?: "0"
        val updatedAt = System.currentTimeMillis()
        saveLocked(normalized, normalized, token, updatedAt)
        return snapshot()
    }

    @Synchronized
    fun requestFlush(): Snapshot {
        val config = snapshot().config
        val token = UUID.randomUUID().toString()
        saveLocked(config, config, token, System.currentTimeMillis())
        return snapshot()
    }

    @Synchronized
    fun applyContentValues(values: ContentValues): Snapshot {
        val current = snapshot()
        val mode = values.getAsString(COL_MODE)?.let { com.iosoneui.icons.config.StyleMode.fromId(it) }
            ?: current.config.mode
        val tint = values.getAsString(COL_TINT_HEX) ?: current.config.tintHex
        val opacity = values.getAsString(COL_GLASS_OPACITY)?.toFloatOrNull()
            ?: values.getAsFloat(COL_GLASS_OPACITY)
            ?: current.config.glassOpacity
        val secondHand = parseBoolean(values.get(COL_SECOND_HAND), current.config.secondHand)
        val updatedConfig = ThemeConfig(
            mode = mode,
            tintHex = tint,
            glassOpacity = opacity,
            secondHand = secondHand
        ).normalized()
        var token = current.flushToken
        var updatedAt = System.currentTimeMillis()
        if (values.containsKey(COL_FLUSH_TOKEN)) {
            token = values.getAsString(COL_FLUSH_TOKEN)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        }
        saveLocked(updatedConfig, updatedConfig, token, updatedAt.takeIf { it > 0 } ?: System.currentTimeMillis())
        return snapshot()
    }

    private fun saveLocked(
        config: ThemeConfig,
        normalized: ThemeConfig,
        flushToken: String,
        updatedAt: Long
    ) {
        prefs.edit()
            .putString(COL_MODE, normalized.mode.id)
            .putString(COL_TINT_HEX, normalized.tintHex)
            .putString(COL_GLASS_OPACITY, ThemeConfig.formatOpacity(normalized.glassOpacity))
            .putString(COL_SECOND_HAND, normalized.secondHand.toString())
            .putString(COL_STYLE_HASH, normalized.styleHash)
            .putString(COL_FLUSH_TOKEN, flushToken)
            .putString(COL_UPDATED_AT, updatedAt.toString())
            .apply()
    }

    companion object {
        const val PREFS_NAME = "ios_oneui_icons_prefs"

        const val COL_MODE = "mode"
        const val COL_TINT_HEX = "tint_hex"
        const val COL_GLASS_OPACITY = "glass_opacity"
        const val COL_SECOND_HAND = "second_hand"
        const val COL_STYLE_HASH = "style_hash"
        const val COL_FLUSH_TOKEN = "flush_token"
        const val COL_UPDATED_AT = "updated_at"

        fun parseBoolean(value: Any?, fallback: Boolean): Boolean = when (value) {
            null -> fallback
            is Boolean -> value
            is Number -> value.toInt() != 0
            is String -> when (value.trim().lowercase()) {
                "true", "1", "yes", "on" -> true
                "false", "0", "no", "off" -> false
                else -> fallback
            }
            else -> fallback
        }

        fun cursorToSnapshot(cursor: Cursor): Snapshot? {
            if (!cursor.moveToFirst()) return null
            fun value(name: String): String? {
                val idx = cursor.getColumnIndex(name)
                return if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
            }
            val config = ThemeConfig(
                mode = com.iosoneui.icons.config.StyleMode.fromId(value(COL_MODE)),
                tintHex = ThemeConfig.normalizeTint(value(COL_TINT_HEX)),
                glassOpacity = ThemeConfig.roundOpacity(
                    ThemeConfig.clampOpacity(value(COL_GLASS_OPACITY)?.toFloatOrNull() ?: ThemeConfig.DEFAULT_OPACITY)
                ),
                secondHand = value(COL_SECOND_HAND)?.toBooleanStrictOrNull() ?: true
            ).normalized()
            return Snapshot(
                config = config,
                flushToken = value(COL_FLUSH_TOKEN) ?: "0",
                updatedAt = value(COL_UPDATED_AT)?.toLongOrNull() ?: 0L
            )
        }
    }
}
