package com.iosoneui.icons

import com.iosoneui.icons.config.HookProfile
import com.iosoneui.icons.config.OneUiRelease
import com.iosoneui.icons.hooks.HoneySpaceHooks
import com.iosoneui.icons.hooks.HookRuntime
import com.iosoneui.icons.hooks.LiveIconHooks
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * LSPosed entry point. Only hooks One UI Home (`com.sec.android.app.launcher`),
 * which hosts HoneySpace and the live Clock/Calendar icon pipeline.
 */
class XposedEntry : IXposedHookLoadPackage, IXposedHookZygoteInit {

    override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam) {
        HookRuntime.log("zygote init (modulePath=${startupParam.modulePath})")
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != TARGET_PACKAGE) return
        if (!lpparam.isFirstApplication) return

        try {
            val cl = lpparam.classLoader
            val oneUiCode = HookProfile.detectOneUiCode()
            val release = OneUiRelease.fromCode(oneUiCode)
            val profile = HookProfile.forRelease(release)
            if (profile == null) {
                HookRuntime.log(
                    "Unsupported One UI version code=$oneUiCode (sdk=${android.os.Build.VERSION.SDK_INT}); skipping hooks"
                )
                return
            }

            HookRuntime.log(
                "Loading hooks for ${lpparam.packageName} on ${release.label} (code=$oneUiCode, sdk=${android.os.Build.VERSION.SDK_INT})"
            )
            HookRuntime.install(cl, profile)

            // Capture the launcher Application context as early as possible.
            HookRuntime.hookApplicationAttach()

            HoneySpaceHooks.install(cl, profile)
            LiveIconHooks.install(cl, profile)

            HookRuntime.log("All hook groups installed")
        } catch (t: Throwable) {
            HookRuntime.logError("Fatal error installing hooks", t)
            try {
                XposedBridge.log(t)
            } catch (_: Throwable) {
            }
        }
    }

    companion object {
        private const val TARGET_PACKAGE = "com.sec.android.app.launcher"
    }
}
