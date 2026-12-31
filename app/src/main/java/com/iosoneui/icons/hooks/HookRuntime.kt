package com.iosoneui.icons.hooks

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.os.Handler
import android.os.Looper
import com.iosoneui.icons.config.HookProfile
import com.iosoneui.icons.core.RemoteConfig
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Shared runtime for hooks loaded into the One UI Home process.
 *
 * Everything in the hook side resolves target classes from
 * [lpparam.classLoader] by name, so no HoneySpace type is referenced at
 * compile time. Reflection helpers deliberately match parameter types by
 * class name to avoid class-loader identity issues with Kotlin runtime types
 * (Continuation, Function1/Function2, ...).
 */
object HookRuntime {
    private const val LOG_PREFIX = "IosOneUiIcons"

    @Volatile
    var classLoader: ClassLoader? = null
        private set

    @Volatile
    var profile: HookProfile? = null
        private set

    @Volatile
    var appContext: Context? = null
        private set

    private var servicesStarted = false

    fun install(cl: ClassLoader, profile: HookProfile) {
        this.classLoader = cl
        this.profile = profile
    }

    fun log(message: String) {
        try {
            XposedBridge.log("$LOG_PREFIX: $message")
        } catch (_: Throwable) {
            // Nothing sensible to do if logging itself fails.
        }
    }

    fun logError(message: String, throwable: Throwable) {
        log("$message: ${throwable.javaClass.simpleName}: ${throwable.message}")
    }

    /**
     * Called from Application.attach and from every hook that receives a
     * Context. Idempotent; starts provider observation and broadcast receivers
     * once the launcher context exists.
     */
    fun attachContext(context: Context?) {
        if (context == null) return
        val app = try {
            context.applicationContext ?: context
        } catch (_: Throwable) {
            context
        }
        if (appContext == null) appContext = app

        if (!servicesStarted) {
            synchronized(this) {
                if (!servicesStarted) {
                    servicesStarted = true
                    try {
                        RemoteConfig.init(app)
                    } catch (t: Throwable) {
                        logError("RemoteConfig.init failed", t)
                    }
                    try {
                        LiveIconHooks.installReceivers(app)
                    } catch (t: Throwable) {
                        logError("LiveIconHooks.installReceivers failed", t)
                    }
                }
            }
        }
    }

    /** Hooks Application.attach in the target process to capture the app context. */
    fun hookApplicationAttach() {
        try {
            val attach = Application::class.java.getDeclaredMethod("attach", Context::class.java)
            attach.isAccessible = true
            XposedBridge.hookMethod(attach, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        attachContext((param.thisObject as? Application)?.applicationContext ?: param.thisObject as? Context)
                    } catch (t: Throwable) {
                        logError("Application.attach hook failed", t)
                    }
                }
            })
        } catch (t: Throwable) {
            logError("Unable to hook Application.attach", t)
        }
    }

    fun targetClass(name: String): Class<*>? {
        val cl = classLoader ?: return null
        return try {
            XposedHelpers.findClass(name, cl)
        } catch (t: Throwable) {
            log("Target class not found: $name (${t.javaClass.simpleName})")
            null
        }
    }

    fun findMethodByNames(
        clazz: Class<*>,
        name: String,
        paramTypeNames: List<String>? = null,
        predicate: ((Method) -> Boolean)? = null
    ): Method? {
        val visited = HashSet<Class<*>>()
        var current: Class<*>? = clazz
        while (current != null && current != Any::class.java) {
            if (visited.add(current)) {
                for (m in current.declaredMethods) {
                    if (m.name != name) continue
                    if (paramTypeNames != null) {
                        val types = m.parameterTypes
                        if (types.size != paramTypeNames.size) continue
                        var matches = true
                        for (i in types.indices) {
                            val expected = paramTypeNames[i]
                            if (expected == "*") continue
                            if (types[i].name != expected) {
                                matches = false
                                break
                            }
                        }
                        if (!matches) continue
                    }
                    if (predicate != null && !predicate(m)) continue
                    try {
                        m.isAccessible = true
                    } catch (_: Throwable) {
                    }
                    return m
                }
            }
            current = current.superclass
        }
        return null
    }

    fun hook(
        clazz: Class<*>,
        methodName: String,
        paramTypeNames: List<String>? = null,
        label: String = methodName,
        before: ((XC_MethodHook.MethodHookParam) -> Unit)? = null,
        after: ((XC_MethodHook.MethodHookParam) -> Unit)? = null
    ): Boolean {
        val method = findMethodByNames(clazz, methodName, paramTypeNames)
        if (method == null) {
            log("Hook target missing: ${clazz.name}.$methodName ${paramTypeNames ?: ""}")
            return false
        }
        return hookResolved(method, label, before, after)
    }

    fun hookResolved(
        method: Method,
        label: String,
        before: ((XC_MethodHook.MethodHookParam) -> Unit)? = null,
        after: ((XC_MethodHook.MethodHookParam) -> Unit)? = null
    ): Boolean {
        return try {
            XposedBridge.hookMethod(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (before == null) return
                    try {
                        before(param)
                    } catch (t: Throwable) {
                        logError("$label before-hook failed", t)
                    }
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    if (after == null) return
                    try {
                        after(param)
                    } catch (t: Throwable) {
                        logError("$label after-hook failed", t)
                    }
                }
            })
            log("Hooked $label")
            true
        } catch (t: Throwable) {
            logError("Unable to hook $label", t)
            false
        }
    }

    fun componentKeyString(componentKey: Any?): String {
        if (componentKey == null) return "unknown"
        return try {
            val cn = XposedHelpers.callMethod(componentKey, "getComponentName") as? ComponentName
            if (cn != null) {
                val userId = try {
                    XposedHelpers.callMethod(componentKey, "getUserId") as? Int
                } catch (_: Throwable) {
                    null
                }
                "${cn.flattenToString()}#${userId ?: 0}"
            } else {
                componentKey.toString()
            }
        } catch (_: Throwable) {
            componentKey.toString()
        }
    }

    fun componentKeyString(info: LauncherActivityInfo?): String {
        if (info == null) return "unknown"
        return try {
            "${info.componentName.flattenToString()}#0"
        } catch (_: Throwable) {
            "launcher-info"
        }
    }

    fun componentKeyString(info: ApplicationInfo?): String {
        if (info == null) return "unknown"
        return "${info.packageName}/app#0"
    }

    /**
     * Builds an object implementing the target process' own
     * kotlin.coroutines.Continuation interface. This avoids ever passing a
     * module-classloader Kotlin object into HoneySpace coroutine machinery.
     */
    fun createTargetContinuation(cl: ClassLoader): Any? {
        return try {
            val continuationClass = Class.forName("kotlin.coroutines.Continuation", false, cl)
            val emptyContext = try {
                val emptyClass = Class.forName("kotlin.coroutines.EmptyCoroutineContext", false, cl)
                XposedHelpers.getStaticObjectField(emptyClass, "INSTANCE")
            } catch (_: Throwable) {
                null
            }
            Proxy.newProxyInstance(cl, arrayOf(continuationClass)) { proxy, method, args ->
                when (method.name) {
                    "getContext" -> emptyContext
                    "resumeWith" -> null // Result is inspected by the coroutine itself.
                    "equals" -> proxy === args?.firstOrNull()
                    "hashCode" -> System.identityHashCode(proxy)
                    "toString" -> "IosOneUiIconsContinuation"
                    else -> null
                }
            }
        } catch (t: Throwable) {
            logError("Unable to create target Continuation", t)
            null
        }
    }

    fun mainHandler(): Handler = Handler(Looper.getMainLooper())

    fun isMainThread(): Boolean = Looper.myLooper() == Looper.getMainLooper()

    fun runOnMain(block: () -> Unit) {
        if (isMainThread()) {
            block()
        } else {
            mainHandler().post(block)
        }
    }
}
