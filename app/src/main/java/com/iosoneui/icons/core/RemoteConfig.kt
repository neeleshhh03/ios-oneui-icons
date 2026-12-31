package com.iosoneui.icons.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.iosoneui.icons.config.ProviderContract
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.ThemeConfig
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hook-side reader of the companion app's configuration provider.
 *
 * Reads run on a single background thread, throttled to at most one query per
 * few seconds (plus on every ContentObserver / package notification). Hooks
 * always read the cached [Snapshot] on their hot paths.
 */
object RemoteConfig {
    private const val MIN_REFRESH_INTERVAL_MS = 2_000L
    private const val COMPANION_PACKAGE = "com.iosoneui.icons"

    data class Snapshot(
        val config: ThemeConfig = ThemeConfig(),
        val flushToken: String = "0",
        val updatedAt: Long = 0L
    ) {
        val styleHash: String get() = config.styleHash
    }

    @Volatile
    private var snapshot = Snapshot()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var lastAttemptMs = 0L

    @Volatile
    private var initialized = false

    private val reloadScheduled = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ios-oneui-config").apply { isDaemon = true }
    }
    private val listeners = CopyOnWriteArrayList<(Snapshot, Snapshot) -> Unit>()
    private var mainHandler: Handler? = null
    private var observerRegistered = false

    fun init(context: Context) {
        val app = context.applicationContext ?: context
        appContext = app
        if (mainHandler == null) {
            mainHandler = Handler(Looper.getMainLooper())
        }
        if (!observerRegistered) {
            observerRegistered = true
            registerObserverAndReceiver(app)
        }
        initialized = true
        requestReload(force = true)
    }

    /** Fast cached read used by every hook. Triggers a throttled async refresh. */
    fun current(): Snapshot {
        if (initialized) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastAttemptMs >= MIN_REFRESH_INTERVAL_MS) {
                requestReload(force = false)
            }
        }
        return snapshot
    }

    fun addListener(listener: (newSnapshot: Snapshot, oldSnapshot: Snapshot) -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: (Snapshot, Snapshot) -> Unit) {
        listeners.remove(listener)
    }

    fun requestReload(force: Boolean) {
        if (!initialized) return
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastAttemptMs < MIN_REFRESH_INTERVAL_MS) return
        if (!reloadScheduled.compareAndSet(false, true)) return
        try {
            executor.execute {
                try {
                    loadFromProvider()
                } catch (_: Throwable) {
                    // Provider may not be installed yet; keep the last snapshot.
                } finally {
                    lastAttemptMs = SystemClock.elapsedRealtime()
                    reloadScheduled.set(false)
                }
            }
        } catch (_: Throwable) {
            reloadScheduled.set(false)
        }
    }

    private fun registerObserverAndReceiver(app: Context) {
        try {
            val resolver = app.contentResolver
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    requestReload(force = true)
                }

                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    requestReload(force = true)
                }
            }
            resolver.registerContentObserver(ProviderContract.CONFIG_URI, false, observer)
        } catch (_: Throwable) {
        }

        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addDataScheme("package")
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.data?.schemeSpecificPart == COMPANION_PACKAGE) {
                        requestReload(force = true)
                    }
                }
            }
            app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } catch (_: Throwable) {
        }
    }

    private fun loadFromProvider() {
        val ctx = appContext ?: return
        val cursor = try {
            ctx.contentResolver.query(
                ProviderContract.CONFIG_URI,
                ProviderContract.DEFAULT_COLUMNS,
                null,
                null,
                null
            )
        } catch (_: Throwable) {
            null
        } ?: return

        val parsed = try {
            cursor.use { c ->
                if (!c.moveToFirst()) return@use null
                fun value(column: String): String? {
                    val idx = c.getColumnIndex(column)
                    return if (idx >= 0 && !c.isNull(idx)) c.getString(idx) else null
                }
                val config = ThemeConfig(
                    mode = StyleMode.fromId(value(ProviderContract.COL_MODE)),
                    tintHex = ThemeConfig.normalizeTint(value(ProviderContract.COL_TINT_HEX)),
                    glassOpacity = ThemeConfig.roundOpacity(
                        ThemeConfig.clampOpacity(
                            value(ProviderContract.COL_GLASS_OPACITY)?.toFloatOrNull()
                                ?: ThemeConfig.DEFAULT_OPACITY
                        )
                    ),
                    secondHand = value(ProviderContract.COL_SECOND_HAND)?.toBooleanStrictOrNull() ?: true
                ).normalized()
                Snapshot(
                    config = config,
                    flushToken = value(ProviderContract.COL_FLUSH_TOKEN) ?: "0",
                    updatedAt = value(ProviderContract.COL_UPDATED_AT)?.toLongOrNull() ?: 0L
                )
            }
        } catch (_: Throwable) {
            null
        } ?: return

        val old = snapshot
        val changed = old.styleHash != parsed.styleHash || old.flushToken != parsed.flushToken
        snapshot = parsed
        if (changed) {
            val handler = mainHandler
            if (handler != null) {
                handler.post {
                    for (listener in listeners) {
                        try {
                            listener(parsed, old)
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        }
    }
}
