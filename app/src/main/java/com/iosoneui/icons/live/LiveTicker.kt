package com.iosoneui.icons.live

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.time.LocalDateTime

/**
 * 1 Hz / minute-aligned main-looper ticker for live icons.
 *
 * The callback returns whether second-resolution ticks are required. When a
 * second hand is visible ticks are aligned to the wall-clock second boundary;
 * otherwise ticks are aligned to the next minute boundary (calendar icons only
 * need a refresh at midnight, which the minute tick catches immediately).
 */
class LiveTicker(private val onTick: (LocalDateTime) -> Boolean) {
    private val handler = Handler(Looper.getMainLooper())
    private var scheduled = false

    @Volatile
    private var active = false

    private val runnable = object : Runnable {
        override fun run() {
            scheduled = false
            if (!active) return
            val needSeconds = try {
                onTick(LocalDateTime.now())
            } catch (_: Throwable) {
                false
            }
            if (active) schedule(needSeconds)
        }
    }

    /** Starts or reschedules the ticker on the main looper. */
    fun restart(needSeconds: Boolean) {
        active = true
        handler.removeCallbacks(runnable)
        scheduled = false
        schedule(needSeconds)
    }

    fun stop() {
        active = false
        handler.removeCallbacks(runnable)
        scheduled = false
    }

    private fun schedule(needSeconds: Boolean) {
        if (!active || scheduled) return
        scheduled = true
        handler.postDelayed(runnable, nextDelayMs(needSeconds))
    }

    companion object {
        fun nextDelayMs(needSeconds: Boolean): Long {
            return if (needSeconds) {
                val delay = 1000L - (SystemClock.uptimeMillis() % 1000L) + 12L
                delay.coerceAtLeast(16L)
            } else {
                val now = System.currentTimeMillis()
                val nextMinute = now - (now % 60_000L) + 60_000L + 45L
                (nextMinute - now).coerceAtLeast(16L)
            }
        }
    }
}
