package com.iosoneui.icons.hooks

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import com.iosoneui.icons.config.HookProfile
import com.iosoneui.icons.core.IconStyler
import com.iosoneui.icons.core.Markers
import com.iosoneui.icons.core.RemoteConfig
import com.iosoneui.icons.live.LiveIconController
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.reflect.Constructor
import java.lang.reflect.Method

/**
 * Static (non-live) icon theming hooks inside com.sec.android.app.launcher:
 *
 *  - `l1` (IconSource) constructor capture + getAppIconAndLabel bitmap fallback
 *  - `f6.d0` in-memory icon cache capture + x/G bitmap fallbacks
 *  - `LauncherActivityInfoWrapper.semGetBadgedIconForIconTray`
 *  - `SemWrapperKt.semGetApplicationIconForIconTray`
 *  - `LauncherActivityInfo.getBadgedIcon(int)` fallback
 *  - `androidx.core.graphics.drawable.DrawableKt.toBitmap` raster markers
 *  - `PackageEventOperator` package lifecycle hooks
 */
object HoneySpaceHooks {
    private const val TAG = "HoneySpaceHooks"

    fun install(cl: ClassLoader, profile: HookProfile) {
        RemoteConfig.addListener { newSnapshot, oldSnapshot ->
            HookRuntime.log(
                "$TAG config changed: ${oldSnapshot.config.mode.id} -> ${newSnapshot.config.mode.id} " +
                    "hash=${newSnapshot.styleHash.take(12)} flush=${newSnapshot.flushToken}"
            )
            IconStyler.clearCaches()
            LiveIconController.onConfigChanged(oldSnapshot.config, newSnapshot.config)
            if (oldSnapshot.styleHash != newSnapshot.styleHash ||
                oldSnapshot.flushToken != newSnapshot.flushToken
            ) {
                IconCacheInvalidator.flush(
                    "ios-oneui:config:${newSnapshot.styleHash.take(12)}",
                    bypassThrottle = true
                )
                LiveIconController.onCachesFlushed()
            }
        }

        hookIconSource(cl, profile)
        hookDrawableSources(cl, profile)
        hookToBitmap()
        hookPackageEvents(cl, profile)
    }

    // ---------------------------------------------------------------------
    // IconSource (l1) / f6.d0
    // ---------------------------------------------------------------------

    private fun hookIconSource(cl: ClassLoader, profile: HookProfile) {
        val l1Class = HookRuntime.targetClass(profile.iconSourceClass)
        val cacheClass = HookRuntime.targetClass(profile.iconCacheClass)
        if (l1Class != null) {
            val ctor = findConstructor(l1Class) { ctor ->
                ctor.parameterTypes.size == 1 &&
                    ctor.parameterTypes[0].name == profile.iconCacheClass
            }
            if (ctor != null) {
                try {
                    XposedBridge.hookMethod(ctor, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            try {
                                val source = param.thisObject
                                IconCacheInvalidator.attachIconSource(source)
                                val cache = param.args.getOrNull(0)
                                if (cache != null) {
                                    IconCacheInvalidator.attachIconCache(cache)
                                    val ctx = try {
                                        XposedHelpers.getObjectField(cache, "f9056a") as? Context
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    HookRuntime.attachContext(ctx)
                                }
                                HookRuntime.log("$TAG captured IconSource instance")
                            } catch (t: Throwable) {
                                HookRuntime.logError("$TAG l1 constructor hook failed", t)
                            }
                        }
                    })
                } catch (t: Throwable) {
                    HookRuntime.logError("$TAG unable to hook l1 constructor", t)
                }
            } else {
                HookRuntime.log("$TAG l1 constructor not found")
            }

            // getAppIconAndLabel(ComponentKey, boolean, boolean, boolean, boolean, Continuation)
            HookRuntime.hook(
                l1Class,
                "getAppIconAndLabel",
                listOf(
                    profile.componentKeyClass,
                    "boolean",
                    "boolean",
                    "boolean",
                    "boolean",
                    "kotlin.coroutines.Continuation"
                ),
                label = "IconSource.getAppIconAndLabel",
                after = after@{
                    val param = it
                    val result = param.result ?: return@after
                    val replaced = styleIconAndLabelResult(
                        result,
                        HookRuntime.componentKeyString(param.args?.getOrNull(0)),
                        profile
                    )
                    if (replaced != null && replaced !== result) {
                        param.result = replaced
                    }
                }
            )
        }

        if (cacheClass != null) {
            val ctor = findConstructor(cacheClass) { ctor ->
                ctor.parameterTypes.isNotEmpty() &&
                    ctor.parameterTypes[0].name == "android.content.Context"
            }
            if (ctor != null) {
                try {
                    XposedBridge.hookMethod(ctor, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            try {
                                val cache = param.thisObject
                                IconCacheInvalidator.attachIconCache(cache)
                                HookRuntime.attachContext(param.args.getOrNull(0) as? Context)
                            } catch (_: Throwable) {
                            }
                        }
                    })
                } catch (_: Throwable) {
                }
            }

            // x(ComponentKey, boolean, long) -> IconAndLabel (synchronous)
            HookRuntime.hook(
                cacheClass,
                "x",
                listOf(profile.componentKeyClass, "boolean", "long"),
                label = "f6.d0.x",
                after = after@{
                    val param = it
                    val result = param.result ?: return@after
                    val replaced = styleIconAndLabelResult(
                        result,
                        HookRuntime.componentKeyString(param.args?.getOrNull(0)),
                        profile
                    )
                    if (replaced != null && replaced !== result) {
                        param.result = replaced
                    }
                }
            )

            // G(ComponentKey, LauncherActivityInfo, boolean, long, ContinuationImpl)
            HookRuntime.hook(
                cacheClass,
                "G",
                listOf(
                    profile.componentKeyClass,
                    "android.content.pm.LauncherActivityInfo",
                    "boolean",
                    "long",
                    "*"
                ),
                label = "f6.d0.G",
                after = after@{
                    val param = it
                    val result = param.result ?: return@after
                    val replaced = styleIconAndLabelResult(
                        result,
                        HookRuntime.componentKeyString(param.args?.getOrNull(0)),
                        profile
                    )
                    if (replaced != null && replaced !== result) {
                        param.result = replaced
                    }
                }
            )
        }
    }

    // ---------------------------------------------------------------------
    // Drawable sources
    // ---------------------------------------------------------------------

    private fun hookDrawableSources(cl: ClassLoader, profile: HookProfile) {
        // LauncherActivityInfoWrapper.semGetBadgedIconForIconTray(LauncherActivityInfo, int)
        val wrapperClass = HookRuntime.targetClass(profile.launcherActivityInfoWrapperClass)
        if (wrapperClass != null) {
            HookRuntime.hook(
                wrapperClass,
                "semGetBadgedIconForIconTray",
                listOf("android.content.pm.LauncherActivityInfo", "int"),
                label = "LauncherActivityInfoWrapper.semGetBadgedIconForIconTray",
                after = after@{
                    val param = it
                    val result = param.result as? Drawable ?: return@after
                    val info = param.args?.getOrNull(0) as? LauncherActivityInfo
                    val snapshot = RemoteConfig.current()
                    if (snapshot.config.isDefault) return@after
                    val styled = IconStyler.styleDrawable(
                        HookRuntime.appContext,
                        result,
                        HookRuntime.componentKeyString(info),
                        snapshot.config
                    )
                    if (styled != null && styled !== result) {
                        param.result = styled
                    }
                }
            )
        }

        // SemWrapperKt.semGetApplicationIconForIconTray(PackageManager, ApplicationInfo, int)
        val semClass = HookRuntime.targetClass(profile.semWrapperClass) ?: HookRuntime.targetClass("com.honeyspace.sdk.SemWrapperKt")
        if (semClass != null) {
            HookRuntime.hook(
                semClass,
                "semGetApplicationIconForIconTray",
                listOf(
                    "android.content.pm.PackageManager",
                    "android.content.pm.ApplicationInfo",
                    "int"
                ),
                label = "SemWrapperKt.semGetApplicationIconForIconTray",
                after = after@{
                    val param = it
                    val result = param.result as? Drawable ?: return@after
                    val info = param.args?.getOrNull(1) as? ApplicationInfo
                    val snapshot = RemoteConfig.current()
                    if (snapshot.config.isDefault) return@after
                    val styled = IconStyler.styleDrawable(
                        HookRuntime.appContext,
                        result,
                        HookRuntime.componentKeyString(info),
                        snapshot.config
                    )
                    if (styled != null && styled !== result) {
                        param.result = styled
                    }
                }
            )
        }

        // Optional fallback on framework LauncherActivityInfo.getBadgedIcon(int).
        try {
            val laiClass = Class.forName("android.content.pm.LauncherActivityInfo")
            HookRuntime.hook(
                laiClass,
                "getBadgedIcon",
                listOf("int"),
                label = "LauncherActivityInfo.getBadgedIcon",
                after = after@{
                    val param = it
                    val result = param.result as? Drawable ?: return@after
                    val snapshot = RemoteConfig.current()
                    if (snapshot.config.isDefault) return@after
                    val info = param.thisObject as? LauncherActivityInfo
                    val styled = IconStyler.styleDrawable(
                        HookRuntime.appContext,
                        result,
                        HookRuntime.componentKeyString(info),
                        snapshot.config
                    )
                    if (styled != null && styled !== result) {
                        param.result = styled
                    }
                }
            )
        } catch (_: Throwable) {
        }
    }

    // ---------------------------------------------------------------------
    // DrawableKt.toBitmap raster markers
    // ---------------------------------------------------------------------

    private fun hookToBitmap() {
        val cl = HookRuntime.classLoader ?: return
        val drawableKt = try {
            XposedHelpers.findClass("androidx.core.graphics.drawable.DrawableKt", cl)
        } catch (t: Throwable) {
            HookRuntime.log("$TAG DrawableKt not found: ${t.message}")
            null
        } ?: return
        HookRuntime.hook(
            drawableKt,
            "toBitmap",
            listOf(
                "android.graphics.drawable.Drawable",
                "int",
                "int",
                "android.graphics.Bitmap\$Config"
            ),
            label = "DrawableKt.toBitmap",
            before = before@{
                val drawable = it.args?.getOrNull(0) as? Drawable ?: return@before
                Markers.beginRasterization(drawable)
            },
            after = after@{
                Markers.endRasterization(it.result)
            }
        )
    }

    // ---------------------------------------------------------------------
    // PackageEventOperator
    // ---------------------------------------------------------------------

    private fun hookPackageEvents(cl: ClassLoader, profile: HookProfile) {
        val operatorClass = HookRuntime.targetClass(profile.packageEventOperatorClass)
        if (operatorClass == null) {
            HookRuntime.log("$TAG PackageEventOperator class missing")
            return
        }

        // handlePackageAdded(List, PackageOperation$Added, Function2, Function1, Function2, Continuation)
        hookObserved(
            operatorClass,
            "handlePackageAdded",
            { m ->
                m.parameterCount == 6 &&
                    m.parameterTypes.getOrNull(1)?.name?.endsWith("PackageOperation\$Added") == true
            },
            "PackageEventOperator.handlePackageAdded"
        ) { param ->
            val pkg = packageFromEvent(param.args?.getOrNull(1))
            HookRuntime.log("$TAG handlePackageAdded package=$pkg")
            if (!RemoteConfig.current().config.isDefault) {
                IconCacheInvalidator.flush("ios-oneui:added:$pkg")
            }
        }

        // handlePackageChanged(List, PackageOperation$Changed, boolean, Function2, Function1 x5, Continuation)
        hookObserved(
            operatorClass,
            "handlePackageChanged",
            { m ->
                m.parameterCount == 10 &&
                    m.parameterTypes.getOrNull(1)?.name?.endsWith("PackageOperation\$Changed") == true
            },
            "PackageEventOperator.handlePackageChanged"
        ) { param ->
            val pkg = packageFromEvent(param.args?.getOrNull(1))
            HookRuntime.log("$TAG handlePackageChanged package=$pkg")
            if (!RemoteConfig.current().config.isDefault) {
                IconCacheInvalidator.flush("ios-oneui:changed:$pkg")
            }
        }

        // handleIconCacheUpdated(List, Continuation)
        hookObserved(
            operatorClass,
            "handleIconCacheUpdated",
            { m -> m.parameterCount == 2 },
            "PackageEventOperator.handleIconCacheUpdated"
        ) { _ ->
            // Launcher already invalidated its own cache; drop our derived
            // silhouette/bitmap caches so the next load re-styles cleanly.
            IconStyler.clearCaches()
        }

        // updateIconAndLabel(AppItem, Continuation)
        hookObserved(
            operatorClass,
            "updateIconAndLabel",
            { m ->
                m.parameterCount == 2 &&
                    m.parameterTypes.getOrNull(0)?.name == profile.appItemClass
            },
            "PackageEventOperator.updateIconAndLabel"
        ) { param ->
            val result = param.result
            if (result != null && result.javaClass.name == profile.iconAndLabelClass) {
                val appItem = param.args?.getOrNull(0)
                val component = try {
                    XposedHelpers.callMethod(appItem, "getComponent")
                } catch (_: Throwable) {
                    null
                }
                val replaced = styleIconAndLabelResult(
                    result,
                    HookRuntime.componentKeyString(component),
                    profile
                )
                if (replaced != null && replaced !== result) {
                    param.result = replaced
                }
            }
        }

        // updateAppItemIconAndLabel(AppItem, IconAndLabel) - synchronous helper.
        hookObserved(
            operatorClass,
            "updateAppItemIconAndLabel",
            { m ->
                m.parameterCount == 2 &&
                    m.parameterTypes.getOrNull(1)?.name == profile.iconAndLabelClass
            },
            "PackageEventOperator.updateAppItemIconAndLabel"
        ) { param ->
            val appItem = param.args?.getOrNull(0)
            val iconAndLabel = param.args?.getOrNull(1) ?: return@hookObserved
            val component = try {
                XposedHelpers.callMethod(appItem, "getComponent")
            } catch (_: Throwable) {
                null
            }
            val replaced = styleIconAndLabelResult(
                iconAndLabel,
                HookRuntime.componentKeyString(component),
                profile
            )
            if (replaced != null && replaced !== iconAndLabel) {
                // In-place bitmap update keeps the badge/update path unchanged.
                val styledBitmap = try {
                    XposedHelpers.callMethod(replaced, "getIcon") as? Bitmap
                } catch (_: Throwable) {
                    null
                }
                if (styledBitmap != null) {
                    try {
                        XposedHelpers.setObjectField(iconAndLabel, "icon", styledBitmap)
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    private fun hookObserved(
        clazz: Class<*>,
        methodName: String,
        predicate: (Method) -> Boolean,
        label: String,
        after: (XC_MethodHook.MethodHookParam) -> Unit
    ) {
        val method = HookRuntime.findMethodByNames(clazz, methodName, null, predicate)
        if (method == null) {
            HookRuntime.log("$TAG hook target missing: $label")
            return
        }
        HookRuntime.hookResolved(method, label, null, after)
    }

    private fun packageFromEvent(event: Any?): String {
        if (event == null) return "?"
        return try {
            XposedHelpers.callMethod(event, "getPackageName") as? String ?: event.toString()
        } catch (_: Throwable) {
            event.toString()
        }
    }

    // ---------------------------------------------------------------------
    // IconAndLabel substitution
    // ---------------------------------------------------------------------

    /**
     * Applies bitmap-level fallback styling to an IconAndLabel returned by
     * `l1.getAppIconAndLabel`, `f6.d0.x` or `f6.d0.G`. If the bitmap was
     * already produced from a styled drawable (marked by DrawableKt.toBitmap)
     * this is a cheap no-op.
     */
    private fun styleIconAndLabelResult(
        result: Any,
        componentKey: String,
        profile: HookProfile
    ): Any? {
        if (result.javaClass.name != profile.iconAndLabelClass) return null
        val snapshot = RemoteConfig.current()
        if (snapshot.config.isDefault) return result
        val original = try {
            XposedHelpers.callMethod(result, "getIcon") as? Bitmap
        } catch (_: Throwable) {
            null
        } ?: return result
        val mark = Markers.bitmapMark(original)
        if (mark != null && mark.styleHash == snapshot.styleHash) return result
        val styled = IconStyler.styleBitmap(
            HookRuntime.appContext,
            original,
            componentKey,
            snapshot.config
        ) ?: return result
        if (styled === original) return result
        val label = try {
            XposedHelpers.callMethod(result, "getLabel") as? CharSequence ?: ""
        } catch (_: Throwable) {
            ""
        }
        return try {
            val ctor: Constructor<*> = result.javaClass.getConstructor(
                Bitmap::class.java,
                CharSequence::class.java
            )
            ctor.newInstance(styled, label)
        } catch (t: Throwable) {
            HookRuntime.logError("$TAG unable to construct IconAndLabel", t)
            result
        }
    }

    private fun findConstructor(
        clazz: Class<*>,
        predicate: (Constructor<*>) -> Boolean
    ): Constructor<*>? {
        return clazz.declaredConstructors.firstOrNull(predicate)
    }
}
