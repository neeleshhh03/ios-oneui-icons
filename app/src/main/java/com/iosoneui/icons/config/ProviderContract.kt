package com.iosoneui.icons.config

import android.net.Uri

/**
 * Shared contract between the companion app's ContentProvider and the hook-side
 * RemoteConfig reader.
 */
object ProviderContract {
    const val AUTHORITY = "com.iosoneui.icons.provider"
    const val PATH_CONFIG = "config"
    const val MIME_TYPE = "vnd.android.cursor.item/vnd.com.iosoneui.icons.config"
    val CONFIG_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_CONFIG")

    const val COL_MODE = ThemeConfig.KEY_MODE
    const val COL_TINT_HEX = ThemeConfig.KEY_TINT_HEX
    const val COL_GLASS_OPACITY = ThemeConfig.KEY_GLASS_OPACITY
    const val COL_SECOND_HAND = ThemeConfig.KEY_SECOND_HAND
    const val COL_STYLE_HASH = ThemeConfig.KEY_STYLE_HASH
    const val COL_FLUSH_TOKEN = ThemeConfig.KEY_FLUSH_TOKEN
    const val COL_UPDATED_AT = ThemeConfig.KEY_UPDATED_AT

    val DEFAULT_COLUMNS = arrayOf(
        COL_MODE,
        COL_TINT_HEX,
        COL_GLASS_OPACITY,
        COL_SECOND_HAND,
        COL_STYLE_HASH,
        COL_FLUSH_TOKEN,
        COL_UPDATED_AT
    )

    const val METHOD_GET_CONFIG = "get_config"
    const val METHOD_GET_STYLE_HASH = "get_style_hash"
    const val METHOD_SET_CONFIG = "set_config"
    const val METHOD_FLUSH_CACHES = "flush_caches"

    const val EXTRA_FLUSH = "flush"
    const val EXTRA_FLUSH_TOKEN = "flush_token"
}
