package com.iosoneui.icons.hooks

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Drawable
import android.view.View
import com.iosoneui.icons.config.HookProfile
import com.iosoneui.icons.core.IconStyler
import com.iosoneui.icons.core.RemoteConfig
import com.iosoneui.icons.core.WallpaperTone
import com.iosoneui.icons.live.LiveIconController

/**
 * Hooks for One UI's live Clock / Calendar icon pipeline:
 *
 *  - `LiveIconSupplier$Companion.getIconFromLauncherApps(Context, ComponentKey)`
 *  - `LiveIconSupplier$Companion.getDecoratedIcon(Drawable, Context, ComponentKey)`
 *  - `LiveIconSupplier.updateIcon(View)` (private)
 *  - `LiveIconSupplier.get()` (public supplier)
 *  - `LiveIconSupplier.clear()`
 *
 * plus dynamic receivers for time/date/timezone/locale/wallpaper changes.
 */
object LiveIconHooks {
    private const val TAG = "LiveIconHooks"

    @Volatile
    private var receiversRegistered = false

    // Keeps strong references to registered receivers for the process lifetime.
    private var timeReceiver: BroadcastReceiver? = null
    private var wallpaperReceiver: BroadcastReceiver? = null

    fun install(cl: ClassLoader, profile: HookProfile) {
        val companionClass = HookRuntime.targetClass(profile.liveIconSupplierCompanionClass)
        val supplierClass = HookRuntime.targetClass(profile.liveIconSupplierClass)
        if (companionClass != null) {
            hookCompanion(companionClass, profile)
        }
        if (supplierClass != null) {
            hookSupplier(supplierClass)
        }
    }

    private fun hookCompanion(companionClass: Class<*>, profile: HookProfile) {
        // private Drawable getIconFromLauncherApps(Context, ComponentKey)
        HookRuntime.hook(
            companionClass,
            "getIconFromLauncherApps",
            listOf("android.content.Context", profile.componentKeyClass),
            label = "LiveIconSupplier\$Companion.getIconFromLauncherApps",
            before = before@{
                val context = it.args?.getOrNull(0) as? Context
                HookRuntime.attachContext(context)
            },
            after = after@{
                val param = it
                val context = param.args?.getOrNull(0) as? Context
                val component = param.args?.getOrNull(1)
                val result = param.result as? Drawable ?: return@after
                val snapshot = RemoteConfig.current()
                if (snapshot.config.isDefault) return@after
                val styled = IconStyler.styleDrawable(
                    context,
                    result,
                    HookRuntime.componentKeyString(component),
                    snapshot.config
                )
                if (styled != null && styled !== result) {
                    param.result = styled
                }
            }
        )

        // private Drawable getDecoratedIcon(Drawable, Context, ComponentKey)
        HookRuntime.hook(
            companionClass,
            "getDecoratedIcon",
            listOf(
                "android.graphics.drawable.Drawable",
                "android.content.Context",
                profile.componentKeyClass
            ),
            label = "LiveIconSupplier\$Companion.getDecoratedIcon",
            before = before@{
                val param = it
                val context = param.args?.getOrNull(1) as? Context
                HookRuntime.attachContext(context)
                val drawable = param.args?.getOrNull(0) as? Drawable ?: return@before
                val snapshot = RemoteConfig.current()
                if (snapshot.config.isDefault) return@before
                val styled = IconStyler.styleDrawable(
                    context,
                    drawable,
                    HookRuntime.componentKeyString(param.args?.getOrNull(2)),
                    snapshot.config
                )
                if (styled != null && styled !== drawable) {
                    param.args[0] = styled
                }
            },
            after = after@{
                val param = it
                val context = param.args?.getOrNull(1) as? Context
                val component = param.args?.getOrNull(2)
                val result = param.result as? Drawable ?: return@after
                val snapshot = RemoteConfig.current()
                if (snapshot.config.isDefault) return@after
                val styled = IconStyler.styleDrawable(
                    context,
                    result,
                    HookRuntime.componentKeyString(component),
                    snapshot.config
                )
                if (styled != null && styled !== result) {
                    param.result = styled
                }
            }
        )
    }

    private fun hookSupplier(supplierClass: Class<*>) {
        // Track every LiveIconSupplier as soon as it is constructed. Calendar
        // suppliers may not invoke updateIcon(View) at all until midnight, so
        // constructor registration guarantees both Clock and Calendar entries
        // exist for config/wallpaper/tick refreshes.
        val ctor = supplierClass.declaredConstructors.firstOrNull { ctor ->
            ctor.parameterTypes.size >= 3 &&
                ctor.parameterTypes[0].name == "java.lang.ref.WeakReference" &&
                ctor.parameterTypes[1].name == "java.lang.ref.WeakReference"
        }
        if (ctor != null) {
            try {
                de.robv.android.xposed.XposedBridge.hookMethod(
                    ctor,
                    object : de.robv.android.xposed.XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            try {
                                val supplier = param.thisObject ?: return
                                LiveIconController.onSupplierRegistered(supplier)
                            } catch (t: Throwable) {
                                HookRuntime.logError("$TAG supplier registration failed", t)
                            }
                        }
                    }
                )
                HookRuntime.log("Hooked LiveIconSupplier constructor")
            } catch (t: Throwable) {
                HookRuntime.logError("$TAG unable to hook LiveIconSupplier constructor", t)
            }
        }

        // Hook private updateIcon(View) only (there are bridge overloads).
        HookRuntime.hook(
            supplierClass,
            "updateIcon",
            listOf("android.view.View"),
            label = "LiveIconSupplier.updateIcon(View)",
            after = after@{
                val supplier = it.thisObject ?: return@after
                val view = it.args?.getOrNull(0) as? View
                LiveIconController.onUpdateIconAfter(supplier, view)
            }
        )

        // public Drawable get()
        HookRuntime.hook(
            supplierClass,
            "get",
            emptyList(),
            label = "LiveIconSupplier.get()",
            after = after@{
                val supplier = it.thisObject ?: return@after
                LiveIconController.onGetAfter(supplier)
            }
        )

        // public void clear()
        HookRuntime.hook(
            supplierClass,
            "clear",
            emptyList(),
            label = "LiveIconSupplier.clear()",
            before = before@{
                val supplier = it.thisObject ?: return@before
                LiveIconController.onClearBefore(supplier)
            }
        )
    }

    @Synchronized
    fun installReceivers(context: Context) {
        if (receiversRegistered) return
        receiversRegistered = true
        val app = context.applicationContext ?: context

        val timeFilter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
        }
        val tReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                HookRuntime.log("$TAG time/date broadcast: ${intent?.action}")
                try {
                    LiveIconController.onTimeOrDateChanged()
                } catch (t: Throwable) {
                    HookRuntime.logError("$TAG time/date refresh failed", t)
                }
            }
        }
        timeReceiver = tReceiver
        try {
            app.registerReceiver(tReceiver, timeFilter, Context.RECEIVER_EXPORTED)
        } catch (t: Throwable) {
            HookRuntime.logError("$TAG unable to register time receiver", t)
        }

        val wallpaperFilter = IntentFilter().apply {
            addAction(Intent.ACTION_WALLPAPER_CHANGED)
        }
        val wReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                HookRuntime.log("$TAG wallpaper changed")
                try {
                    WallpaperTone.invalidate()
                    IconStyler.clearCaches()
                    LiveIconController.onWallpaperChanged()
                    val snapshot = RemoteConfig.current()
                    if (!snapshot.config.isDefault) {
                        // Every mode adapts to wallpaper tone now (Dark rim tint,
                        // Clear/Tinted glass tint & accent, Flux polarity), so
                        // flush the launcher icon cache for all non-default modes.
                        IconCacheInvalidator.flush(
                            "ios-oneui:wallpaper:${snapshot.styleHash.take(12)}",
                            true
                        )
                        LiveIconController.onCachesFlushed()
                    }
                } catch (t: Throwable) {
                    HookRuntime.logError("$TAG wallpaper refresh failed", t)
                }
            }
        }
        wallpaperReceiver = wReceiver
        try {
            app.registerReceiver(wReceiver, wallpaperFilter, Context.RECEIVER_EXPORTED)
        } catch (t: Throwable) {
            HookRuntime.logError("$TAG unable to register wallpaper receiver", t)
        }
    }
}
