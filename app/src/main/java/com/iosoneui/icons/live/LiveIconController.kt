package com.iosoneui.icons.live

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.View
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.IconStyler
import com.iosoneui.icons.core.RemoteConfig
import com.iosoneui.icons.core.StyleEngine
import com.iosoneui.icons.core.WallpaperTone
import com.iosoneui.icons.hooks.HookRuntime
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference
import java.time.LocalDateTime
import java.util.WeakHashMap

/**
 * Real-time Clock / Calendar live icon controller.
 *
 * One UI's LiveIconSupplier already caches a raw icon bitmap per
 * (Type, UserHandle) in LiveIconManager and posts updates from its own timer.
 * We keep the native shape/mask from that bitmap's alpha channel and draw our
 * themed tile + live clock/calendar face on top at up to 1 Hz. Each supplier is
 * tracked with weak references so launcher views/adapters can be collected.
 */
object LiveIconController {
    private const val TAG = "LiveIconController"

    private class Entry(
        val supplierRef: WeakReference<Any>,
        var appItemRef: WeakReference<Any>,
        var viewRef: WeakReference<View>?,
        var kind: LiveIconRenderer.Kind,
        var base: Bitmap?,
        var lastSecond: Int = -1,
        var lastMinuteKey: Long = Long.MIN_VALUE,
        var lastDateKey: Int = Int.MIN_VALUE
    )

    private val entries = WeakHashMap<Any, Entry>()
    private val ticker = LiveTicker { now -> onTick(now) }

    // ---------------------------------------------------------------------
    // Hooks entry points
    // ---------------------------------------------------------------------

    fun onUpdateIconAfter(supplier: Any, view: View?) {
        runOnMain {
            val snapshot = RemoteConfig.current()
            val config = snapshot.config
            if (config.isDefault) {
                entries.remove(supplier)
                refreshTicker()
                return@runOnMain
            }
            val kind = kindOf(supplier)
            if (kind == null) {
                entries.remove(supplier)
                refreshTicker()
                return@runOnMain
            }
            val appItem = appItemOf(supplier)
            if (appItem == null) {
                entries.remove(supplier)
                refreshTicker()
                return@runOnMain
            }
            val component = componentOf(appItem)
            val entry = entries[supplier] ?: Entry(
                supplierRef = WeakReference(supplier),
                appItemRef = WeakReference(appItem),
                viewRef = view?.let { WeakReference(it) },
                kind = kind,
                base = null
            )
            entries[supplier] = entry

            entry.kind = kind
            entry.appItemRef = WeakReference(appItem)
            if (view != null) entry.viewRef = WeakReference(view)
            if (entry.viewRef?.get() == null) {
                val v = viewOf(supplier)
                if (v != null) entry.viewRef = WeakReference(v)
            }

            val base = component?.let { liveIconBitmap(it) }
                ?: bitmapFromLocalIcon(supplier)
            if (base != null) entry.base = base

            if (entry.base != null) {
                apply(supplier, entry, config, LocalDateTime.now())
            }
            refreshTicker()
        }
    }

    fun onGetAfter(supplier: Any) {
        // If the native get() ran before our update hook installed an entry,
        // schedule a refresh so the next frame shows the themed live icon.
        if (isMainThread()) {
            if (!entries.containsKey(supplier) && !RemoteConfig.current().config.isDefault) {
                val view = viewOf(supplier)
                if (view != null) onUpdateIconAfter(supplier, view)
            }
        } else {
            runOnMain {
                if (!entries.containsKey(supplier) && !RemoteConfig.current().config.isDefault) {
                    val view = viewOf(supplier)
                    if (view != null) onUpdateIconAfter(supplier, view)
                }
            }
        }
    }

    fun onClearBefore(supplier: Any) {
        runOnMain {
            entries.remove(supplier)
            refreshTicker()
        }
    }

    // ---------------------------------------------------------------------
    // Config / wallpaper / time changes
    // ---------------------------------------------------------------------

    fun onConfigChanged(oldConfig: ThemeConfig, newConfig: ThemeConfig) {
        runOnMain {
            LiveIconRenderer.clearCaches()
            IconStyler.clearCaches()
            WallpaperTone.invalidate()

            val previousSuppliers = entries.keys.toList()
            val wasDefault = newConfig.isDefault

            // Invalidate LiveIconManager's cached base images so they are
            // rebuilt through our drawable hooks under the new style.
            clearLiveMapAll()

            if (wasDefault) {
                entries.clear()
                for (supplier in previousSuppliers) {
                    resetSupplierToNative(supplier)
                }
                refreshTicker()
                return@runOnMain
            }

            val now = LocalDateTime.now()
            emitUpdateEvents(now)
            for (supplier in previousSuppliers) {
                val entry = entries[supplier] ?: continue
                if (entry.appItemRef.get() == null) continue
                val view = entry.viewRef?.get() ?: viewOf(supplier)?.also {
                    entry.viewRef = WeakReference(it)
                }
                if (view != null) {
                    invokeNativeUpdateIcon(supplier, view)
                }
                if (entry.base != null) {
                    apply(supplier, entry, newConfig, now)
                }
            }
            refreshTicker()
        }
    }

    fun onWallpaperChanged() {
        runOnMain {
            WallpaperTone.invalidate()
            IconStyler.clearCaches()
            LiveIconRenderer.clearCaches()
            val config = RemoteConfig.current().config
            if (config.isDefault || config.mode != StyleMode.FLUX) {
                if (!config.isDefault) {
                    // Non-flux modes are unaffected by the wallpaper; nothing to do.
                }
                refreshTicker()
                return@runOnMain
            }
            val now = LocalDateTime.now()
            for ((supplier, entry) in entries.entries.toList()) {
                if (entry.appItemRef.get() == null) continue
                if (entry.base != null) {
                    apply(supplier, entry, config, now)
                }
            }
            refreshTicker()
        }
    }

    /**
     * ACTION_DATE_CHANGED / ACTION_TIME_CHANGED / timezone / locale changes:
     * invalidate calendar entries immediately without waiting for midnight.
     */
    fun onTimeOrDateChanged() {
        runOnMain {
            val now = LocalDateTime.now()
            clearCalendarLiveMap()
            emitUpdateEvents(now)
            LiveIconRenderer.clearCaches()
            val config = RemoteConfig.current().config
            if (config.isDefault) {
                refreshTicker()
                return@runOnMain
            }
            for ((supplier, entry) in entries.entries.toList()) {
                if (entry.appItemRef.get() == null) continue
                val view = entry.viewRef?.get() ?: viewOf(supplier)?.also {
                    entry.viewRef = WeakReference(it)
                }
                if (view != null) {
                    invokeNativeUpdateIcon(supplier, view)
                }
                if (entry.base != null) {
                    apply(supplier, entry, config, now)
                }
            }
            refreshTicker()
        }
    }

    /** Called after an icon cache flush; refreshes live icons too. */
    fun onCachesFlushed() {
        runOnMain {
            LiveIconRenderer.clearCaches()
            val config = RemoteConfig.current().config
            if (config.isDefault) {
                entries.clear()
                refreshTicker()
                return@runOnMain
            }
            val now = LocalDateTime.now()
            for ((supplier, entry) in entries.entries.toList()) {
                if (entry.appItemRef.get() == null) continue
                val view = entry.viewRef?.get() ?: viewOf(supplier)
                if (view != null) invokeNativeUpdateIcon(supplier, view)
                if (entry.base != null) apply(supplier, entry, config, now)
            }
            refreshTicker()
        }
    }

    // ---------------------------------------------------------------------
    // Ticker
    // ---------------------------------------------------------------------

    private fun onTick(now: LocalDateTime): Boolean {
        val config = RemoteConfig.current().config
        if (config.isDefault) {
            entries.clear()
            return false
        }
        val minuteKey = minuteKeyOf(now)
        val dateKey = dateKeyOf(now)
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val (supplier, entry) = iterator.next()
            if (entry.supplierRef.get() == null || entry.appItemRef.get() == null) {
                iterator.remove()
                continue
            }
            val base = entry.base ?: continue
            if (base.isRecycled) continue
            when (entry.kind) {
                LiveIconRenderer.Kind.CLOCK -> {
                    val due = if (config.secondHand) {
                        now.second != entry.lastSecond
                    } else {
                        minuteKey != entry.lastMinuteKey
                    }
                    if (due) {
                        apply(supplier, entry, config, now)
                    }
                }

                LiveIconRenderer.Kind.CALENDAR -> {
                    if (dateKey != entry.lastDateKey) {
                        apply(supplier, entry, config, now)
                    }
                }
            }
        }
        return needsSecondTicks(config)
    }

    private fun refreshTicker() {
        val config = RemoteConfig.current().config
        if (config.isDefault || entries.isEmpty()) {
            ticker.stop()
            return
        }
        ticker.restart(needsSecondTicks(config))
    }

    private fun needsSecondTicks(config: ThemeConfig): Boolean {
        if (config.isDefault || !config.secondHand) return false
        return entries.values.any {
            it.kind == LiveIconRenderer.Kind.CLOCK &&
                it.supplierRef.get() != null &&
                it.appItemRef.get() != null
        }
    }

    // ---------------------------------------------------------------------
    // Rendering
    // ---------------------------------------------------------------------

    private fun apply(
        supplier: Any,
        entry: Entry,
        config: ThemeConfig,
        now: LocalDateTime
    ): Boolean {
        val base = entry.base ?: return false
        if (base.isRecycled) return false
        val view = entry.viewRef?.get()
        val context: Context? = view?.context ?: HookRuntime.appContext
        if (context == null) return false
        val palette = StyleEngine.resolvePalette(context, config)
        val rendered = LiveIconRenderer.render(base, entry.kind, now, config, palette)
            ?: return false
        val drawable: Drawable = try {
            BitmapDrawable(context.resources, rendered)
        } catch (_: Throwable) {
            BitmapDrawable(rendered)
        }
        try {
            XposedHelpers.setObjectField(supplier, "localIcon", drawable)
        } catch (t: Throwable) {
            HookRuntime.logError("$TAG unable to set localIcon", t)
        }
        val appItem = entry.appItemRef.get() ?: return false
        try {
            val liveData = XposedHelpers.callMethod(appItem, "getIcon")
            if (liveData != null) {
                XposedHelpers.callMethod(liveData, "postValue", drawable)
            }
        } catch (t: Throwable) {
            HookRuntime.logError("$TAG unable to post icon update", t)
        }
        entry.lastSecond = now.second
        entry.lastMinuteKey = minuteKeyOf(now)
        entry.lastDateKey = dateKeyOf(now)
        return true
    }

    private fun resetSupplierToNative(supplier: Any) {
        try {
            XposedHelpers.setObjectField(supplier, "localIcon", null)
            val view = viewOf(supplier)
            if (view != null) {
                invokeNativeUpdateIcon(supplier, view)
            }
        } catch (_: Throwable) {
        }
    }

    private fun invokeNativeUpdateIcon(supplier: Any, view: View) {
        try {
            XposedHelpers.callMethod(supplier, "updateIcon", view)
        } catch (t: Throwable) {
            HookRuntime.logError("$TAG native updateIcon invocation failed", t)
        }
    }

    private fun minuteKeyOf(now: LocalDateTime): Long {
        return (((now.year.toLong() * 13 + now.monthValue) * 32 + now.dayOfMonth) * 24 + now.hour) * 60 + now.minute
    }

    private fun dateKeyOf(now: LocalDateTime): Int {
        return now.year * 10000 + now.monthValue * 100 + now.dayOfMonth
    }

    // ---------------------------------------------------------------------
    // Supplier / entity inspection
    // ---------------------------------------------------------------------

    private fun kindOf(supplier: Any): LiveIconRenderer.Kind? {
        val type = try {
            XposedHelpers.getObjectField(supplier, "type")
        } catch (_: Throwable) {
            null
        } ?: return null
        val profile = HookRuntime.profile
        val typeClassName = profile?.liveIconManagerTypeClass
            ?: "com.honeyspace.common.iconview.LiveIconManager\$Type"
        val typeClass = try {
            HookRuntime.targetClass(typeClassName)
        } catch (_: Throwable) {
            null
        }
        if (typeClass != null) {
            val clock = try {
                XposedHelpers.getStaticObjectField(typeClass, "CLOCK")
            } catch (_: Throwable) {
                null
            }
            if (clock != null && type === clock) return LiveIconRenderer.Kind.CLOCK
            val calendar = try {
                XposedHelpers.getStaticObjectField(typeClass, "CALENDAR")
            } catch (_: Throwable) {
                null
            }
            if (calendar != null && type === calendar) return LiveIconRenderer.Kind.CALENDAR
        }
        val name = try {
            XposedHelpers.callMethod(type, "name") as? String ?: type.toString()
        } catch (_: Throwable) {
            type.toString()
        }
        return when {
            name.contains("CLOCK", ignoreCase = true) -> LiveIconRenderer.Kind.CLOCK
            name.contains("CALENDAR", ignoreCase = true) -> LiveIconRenderer.Kind.CALENDAR
            else -> null
        }
    }

    private fun appItemOf(supplier: Any): Any? {
        return try {
            (XposedHelpers.getObjectField(supplier, "appItem") as? WeakReference<*>)?.get()
        } catch (_: Throwable) {
            null
        }
    }

    private fun componentOf(appItem: Any): Any? {
        return try {
            XposedHelpers.callMethod(appItem, "getComponent")
        } catch (_: Throwable) {
            null
        }
    }

    private fun viewOf(supplier: Any): View? {
        return try {
            val iconView = (XposedHelpers.getObjectField(supplier, "view") as? WeakReference<*>)?.get()
                ?: return null
            val v = try {
                XposedHelpers.callMethod(iconView, "getView")
            } catch (_: Throwable) {
                iconView
            }
            v as? View
        } catch (_: Throwable) {
            null
        }
    }

    private fun bitmapFromLocalIcon(supplier: Any): Bitmap? {
        return try {
            val local = XposedHelpers.getObjectField(supplier, "localIcon") as? BitmapDrawable
            local?.bitmap
        } catch (_: Throwable) {
            null
        }
    }

    private fun managerInstance(): Any? {
        val profile = HookRuntime.profile
        val name = profile?.liveIconManagerClass
            ?: "com.honeyspace.common.iconview.LiveIconManager"
        val clazz = HookRuntime.targetClass(name) ?: return null
        return try {
            XposedHelpers.getStaticObjectField(clazz, "INSTANCE")
        } catch (_: Throwable) {
            null
        }
    }

    private fun liveIconBitmap(component: Any): Bitmap? {
        val manager = managerInstance() ?: return null
        return try {
            val key = XposedHelpers.callMethod(manager, "createKey", component) ?: return null
            val map = XposedHelpers.callMethod(manager, "getIcons") as? Map<*, *> ?: return null
            synchronized(map) {
                val icon = map[key]
                if (icon == null) null else XposedHelpers.callMethod(icon, "getIcon") as? Bitmap
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun clearLiveMapAll() {
        val manager = managerInstance() ?: return
        try {
            val map = XposedHelpers.callMethod(manager, "getIcons") as? MutableMap<*, *> ?: return
            synchronized(map) { map.clear() }
        } catch (t: Throwable) {
            HookRuntime.logError("$TAG unable to clear LiveIconManager icons", t)
        }
    }

    private fun clearCalendarLiveMap() {
        val manager = managerInstance() ?: return
        val profile = HookRuntime.profile
        val typeClassName = profile?.liveIconManagerTypeClass
            ?: "com.honeyspace.common.iconview.LiveIconManager\$Type"
        val typeClass = HookRuntime.targetClass(typeClassName) ?: return
        val calendarType = try {
            XposedHelpers.getStaticObjectField(typeClass, "CALENDAR")
        } catch (_: Throwable) {
            null
        } ?: return
        try {
            val map = XposedHelpers.callMethod(manager, "getIcons") as? MutableMap<*, *> ?: return
            synchronized(map) {
                val iterator = map.entries.iterator()
                while (iterator.hasNext()) {
                    val key = iterator.next().key ?: continue
                    val type = try {
                        XposedHelpers.callMethod(key, "getType")
                    } catch (_: Throwable) {
                        null
                    }
                    if (type === calendarType) iterator.remove()
                }
            }
            HookRuntime.log("$TAG cleared CALENDAR entries from LiveIconManager")
        } catch (t: Throwable) {
            HookRuntime.logError("$TAG unable to clear calendar live icon entries", t)
        }
    }

    private fun emitUpdateEvents(now: LocalDateTime) {
        val manager = managerInstance() ?: return
        for (getter in arrayOf("getUpdateEvent", "getUpdateEventCalendarOnce")) {
            try {
                val flow = XposedHelpers.callMethod(manager, getter) ?: continue
                XposedHelpers.callMethod(flow, "setValue", now)
            } catch (t: Throwable) {
                HookRuntime.logError("$TAG unable to emit $getter", t)
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        HookRuntime.runOnMain(block)
    }

    private fun isMainThread(): Boolean = HookRuntime.isMainThread()
}
