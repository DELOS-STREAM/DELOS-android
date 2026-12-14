package com.limelight.shell.platform

import android.app.ActivityManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import com.limelight.shell.settings.DeviceDetails
import java.io.File

/**
 * The Android device's [DeviceDetails]: Build's maker and model, the Android version, the chip (Build.SOC_* from Android 12, else a
 * known Build.HARDWARE id) with the kernel's CPU count, GL_RENDERER and GL_VERSION of a tiny EGL context ([GlStrings]), the default
 * display ([platformGpuDisplay]) and the total memory (ActivityManager). Blocks for the EGL context the first time; call it off the
 * main thread.
 */
internal fun platformDeviceDetails(context: Context): DeviceDetails {
    val memory = context.getSystemService(ActivityManager::class.java)?.let { manager ->
        ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }.totalMem
    }
    val gb = memory?.let { DeviceDetails.memoryGb(it) }
    val gl = GlStrings.read()
    val chip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) DeviceDetails.chipName(Build.SOC_MANUFACTURER, Build.SOC_MODEL)
        else DeviceDetails.knownChip(Build.HARDWARE)
    return DeviceDetails(
        device = DeviceDetails.deviceName(Build.MANUFACTURER, Build.MODEL, gb),
        platform = "Android ${Build.VERSION.RELEASE}", // l10n-ignore: the system's name
        processor = chip,
        cores = DeviceDetails.coreCount(runCatching { File("/sys/devices/system/cpu/possible").readText() }.getOrNull())
            ?: Runtime.getRuntime().availableProcessors(),
        graphicsChip = DeviceDetails.graphicsChip(gl?.first),
        graphicsDriver = DeviceDetails.graphicsDriver(gl?.second),
        display = runCatching { platformGpuDisplay(context) }.getOrNull(),
        memoryGb = gb,
    )
}

/** GL_RENDERER and GL_VERSION, read once from a 1 × 1 pbuffer context (OpenGL ES 3, else 2) and kept for the process. */
private object GlStrings {
    @Volatile private var cached: Pair<String?, String?>? = null
    @Volatile private var tried = false

    @Synchronized
    fun read(): Pair<String?, String?>? {
        if (!tried) {
            cached = query(3) ?: query(2)
            tried = true
        }
        return cached
    }

    private fun query(version: Int): Pair<String?, String?>? {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (!EGL14.eglInitialize(display, IntArray(2), 0, IntArray(2), 0)) return null
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            // EGL_OPENGL_ES3_BIT_KHR (0x40) or EGL_OPENGL_ES2_BIT
            val renderable = if (version >= 3) 0x40 else EGL14.EGL_OPENGL_ES2_BIT
            if (!EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_RENDERABLE_TYPE, renderable,
                    EGL14.EGL_NONE), 0, configs, 0, 1, count, 0) || count[0] == 0) return null
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, version, EGL14.EGL_NONE), 0)
            if (context == EGL14.EGL_NO_CONTEXT) return null
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null
            GLES20.glGetString(GLES20.GL_RENDERER) to GLES20.glGetString(GLES20.GL_VERSION)
        } catch (e: Exception) {
            null
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglReleaseThread()
            }
        }
    }
}
