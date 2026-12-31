package com.iosoneui.icons.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import com.iosoneui.icons.config.ProviderContract
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.StyleRepository

/**
 * Exported configuration endpoint read by the hooks running inside One UI
 * Home. Supports both `query` (cursor) and `call` (Bundle) APIs.
 */
class StyleProvider : ContentProvider() {

    private lateinit var repository: StyleRepository

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        repository = StyleRepository(ctx)
        repository.ensureInitialized()
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        if (sUriMatcher.match(uri) != MATCH_CONFIG) return null
        val columns = projection?.takeIf { it.isNotEmpty() } ?: ProviderContract.DEFAULT_COLUMNS
        val snapshot = repository.snapshot()
        val cursor = MatrixCursor(columns)
        val values = snapshot.toContentValues()
        cursor.addRow(columns.map { column -> values.get(column) })
        cursor.setNotificationUri(context?.contentResolver, ProviderContract.CONFIG_URI)
        return cursor
    }

    override fun getType(uri: Uri): String? {
        return if (sUriMatcher.match(uri) == MATCH_CONFIG) ProviderContract.MIME_TYPE else null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        throw UnsupportedOperationException("Insert is not supported; use update() or call(set_config).")
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        throw UnsupportedOperationException("Delete is not supported.")
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        if (sUriMatcher.match(uri) != MATCH_CONFIG) return 0
        if (values == null) return 0
        repository.applyContentValues(values)
        notifyChanged()
        return 1
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        return when (method) {
            ProviderContract.METHOD_GET_CONFIG -> snapshotBundle(repository.snapshot())
            ProviderContract.METHOD_GET_STYLE_HASH -> Bundle().apply {
                val snap = repository.snapshot()
                putString(ProviderContract.COL_STYLE_HASH, snap.config.styleHash)
                putString(ProviderContract.COL_FLUSH_TOKEN, snap.flushToken)
            }
            ProviderContract.METHOD_SET_CONFIG -> {
                val snap = applyExtras(extras)
                notifyChanged()
                snapshotBundle(snap)
            }
            ProviderContract.METHOD_FLUSH_CACHES -> {
                val snap = repository.requestFlush()
                notifyChanged()
                snapshotBundle(snap)
            }
            else -> super.call(method, arg, extras)
        }
    }

    private fun applyExtras(extras: Bundle?): StyleRepository.Snapshot {
        val current = repository.snapshot()
        val mode = extras?.getString(ProviderContract.COL_MODE)?.let { StyleMode.fromId(it) } ?: current.config.mode
        val tint = extras?.getString(ProviderContract.COL_TINT_HEX) ?: current.config.tintHex
        val opacityRaw = extras?.getString(ProviderContract.COL_GLASS_OPACITY)
        val opacity = opacityRaw?.toFloatOrNull()
            ?: extras?.getFloat(ProviderContract.COL_GLASS_OPACITY)
            ?: current.config.glassOpacity
        val secondHand = extras?.getString(ProviderContract.COL_SECOND_HAND)?.toBooleanStrictOrNull()
            ?: extras?.getBoolean(ProviderContract.COL_SECOND_HAND, current.config.secondHand)
            ?: current.config.secondHand
        val updated = ThemeConfig(mode, tint, opacity, secondHand).normalized()
        var snap = repository.save(updated)
        if (extras?.getBoolean(ProviderContract.EXTRA_FLUSH, false) == true) {
            snap = repository.requestFlush()
        }
        return snap
    }

    private fun snapshotBundle(snapshot: StyleRepository.Snapshot): Bundle = Bundle().apply {
        putString(ProviderContract.COL_MODE, snapshot.config.mode.id)
        putString(ProviderContract.COL_TINT_HEX, snapshot.config.tintHex)
        putString(ProviderContract.COL_GLASS_OPACITY, ThemeConfig.formatOpacity(snapshot.config.glassOpacity))
        putString(ProviderContract.COL_SECOND_HAND, snapshot.config.secondHand.toString())
        putString(ProviderContract.COL_STYLE_HASH, snapshot.config.styleHash)
        putString(ProviderContract.COL_FLUSH_TOKEN, snapshot.flushToken)
        putString(ProviderContract.COL_UPDATED_AT, snapshot.updatedAt.toString())
    }

    private fun notifyChanged() {
        context?.contentResolver?.notifyChange(ProviderContract.CONFIG_URI, null)
    }

    companion object {
        private const val MATCH_CONFIG = 1
        private val sUriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(ProviderContract.AUTHORITY, ProviderContract.PATH_CONFIG, MATCH_CONFIG)
        }
    }
}
