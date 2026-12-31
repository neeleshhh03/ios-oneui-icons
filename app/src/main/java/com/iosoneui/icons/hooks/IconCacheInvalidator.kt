package com.iosoneui.icons.hooks

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.lang.ref.WeakReference
import java.lang.reflect.Method

/**
 * Flushes One UI Home's icon caches without touching launcher.db.
 *
 * The IconSource (`l1`) instance is captured from its constructor. We call the
 * coroutine entry point `clearIconCacheAndDB(reason, updateCacheOnly=true,
 * forceClear=false, continuation)` using a Continuation proxy implementing the
 * launcher's own Kotlin interface. As an immediate, synchronous supplement we
 * also clear the in-memory `f6.d0` icon map through `k(reason, false)`, so the
 * launcher is guaranteed to re-request icons from our drawable hooks even if
 * the coroutine path defers disk work.
 */
object IconCacheInvalidator {
    private const val TAG = "IconCacheInvalidator"

    private var iconSourceRef: WeakReference<Any>? = null
    private var iconCacheRef: WeakReference<Any>? = null

    @Volatile
    private var lastFlushAt = 0L

    fun attachIconSource(instance: Any) {
        iconSourceRef = WeakReference(instance)
    }

    fun attachIconCache(instance: Any) {
        iconCacheRef = WeakReference(instance)
    }

    fun iconCacheInstance(): Any? = iconCacheRef?.get()

    fun flush(reason: String, bypassThrottle: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!bypassThrottle && now - lastFlushAt < 500L) return
        lastFlushAt = now

        val handler = Handler(Looper.getMainLooper())
        val run = Runnable {
            try {
                clearInMemoryCache(reason)
            } catch (t: Throwable) {
                HookRuntime.logError("$TAG in-memory clear failed", t)
            }
            try {
                clearThroughIconSource(reason)
            } catch (t: Throwable) {
                HookRuntime.logError("$TAG IconSource clear failed", t)
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            handler.post(run)
        } else {
            handler.post(run)
        }
    }

    private fun clearInMemoryCache(reason: String) {
        val cache = iconCacheInstance() ?: return
        val method: Method? = HookRuntime.findMethodByNames(
            cache.javaClass,
            "k",
            listOf("java.lang.String", "boolean")
        )
        if (method != null) {
            method.invoke(cache, reason, false)
            HookRuntime.log("$TAG cleared f6.d0 in-memory cache: $reason")
        } else {
            HookRuntime.log("$TAG f6.d0.k not found; relying on IconSource clear")
        }
    }

    private fun clearThroughIconSource(reason: String) {
        val source = iconSourceRef?.get() ?: return
        val method = HookRuntime.findMethodByNames(
            source.javaClass,
            "clearIconCacheAndDB",
            listOf(
                "java.lang.String",
                "boolean",
                "boolean",
                "kotlin.coroutines.Continuation"
            )
        ) ?: HookRuntime.findMethodByNames(
            source.javaClass,
            "clearIconCacheAndDB",
            null
        ) { it.parameterTypes.size == 4 }
        if (method == null) {
            HookRuntime.log("$TAG clearIconCacheAndDB not found")
            return
        }
        val targetLoader = source.javaClass.classLoader ?: HookRuntime.classLoader ?: return
        val continuation = HookRuntime.createTargetContinuation(targetLoader)
            ?: return
        try {
            method.invoke(source, reason, true, false, continuation)
            HookRuntime.log("$TAG clearIconCacheAndDB invoked: $reason")
        } catch (t: Throwable) {
            HookRuntime.logError("$TAG clearIconCacheAndDB invocation failed", t)
        }
    }
}
