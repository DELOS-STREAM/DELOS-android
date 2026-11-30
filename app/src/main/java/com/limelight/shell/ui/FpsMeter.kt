package com.limelight.shell.ui

import android.app.Activity
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.FrameMetrics
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Debug and bench builds only (owner, 2026-11-30): the interface's own frame rate in the top-left corner, from the window's frame
 * metrics, the same numbers `dumpsys gfxinfo` reports (docs/gui/PERFORMANCE.md). Once a second it shows how many frames the window
 * really drew, the longest interval between two of them while it was drawing (16 ms is 60 fps, 33 ms a dropped frame) and how many
 * frames came late. A still screen draws none and shows 0. A plain TextView updated once a second, so the meter adds no frame of its
 * own between updates.
 */
object FpsMeter {
    fun attach(activity: Activity) {
        val label = TextView(activity).apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(170, 0, 0, 0))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(12, 6, 12, 6)
        }
        activity.addContentView(label, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START))
        val handler = Handler(Looper.getMainLooper())
        var frames = 0
        var worst = 0L
        var late = 0
        var lastVsync = 0L
        activity.window.addOnFrameMetricsAvailableListener({ _, metrics, _ ->
            val vsync = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
            val interval = if (lastVsync == 0L) 0L else vsync - lastVsync
            lastVsync = vsync
            frames++
            // An interval longer than a quarter second is a pause between two movements, not a slow frame
            if (interval in 1 until PAUSE_NANOS) {
                if (interval > worst) worst = interval
                if (interval > LATE_NANOS) late++
            }
        }, handler)
        handler.post(object : Runnable {
            override fun run() {
                label.text = "GUI $frames fps · worst ${worst / 1_000_000} ms · late $late" // l10n-ignore
                frames = 0
                worst = 0L
                late = 0
                handler.postDelayed(this, 1000L)
            }
        })
    }

    /** Longer than one 60 Hz interval: a frame came late. */
    private const val LATE_NANOS = 20_000_000L

    /** Longer than this, the window was idle between two movements. */
    private const val PAUSE_NANOS = 250_000_000L
}
