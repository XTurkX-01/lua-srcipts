package com.xpulse.app.monitor

import android.content.Context
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.view.Display
import com.xpulse.app.core.GpuInfo
import java.io.File

/**
 * GPU data is only taken from sources an unprivileged app can reach:
 *  - GL_RENDERER / GL_VENDOR through a tiny off-screen EGL context (probed once)
 *  - sysfs busy counters, if (rarely) readable on this device
 *  - display refresh rate
 */
class GpuMonitor(private val ctx: Context) {
    private var probed = false
    private var renderer: String? = null
    private var vendor: String? = null

    private val busyPaths = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "/sys/class/kgsl/kgsl-3d0/devfreq/gpu_load",
        "/sys/kernel/gpu/gpu_busy",
        "/sys/class/devfreq/gpufreq/load"
    )

    @Synchronized
    fun read(): GpuInfo {
        if (!probed) {
            probed = true
            val (r, v) = probeEgl()
            renderer = r
            vendor = v
        }
        val busy = readBusy()
        val hz = try {
            val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            dm.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate
        } catch (e: Exception) {
            null
        }
        val note = if (busy == null) {
            "GPU yük yüzdesi okunamıyor: Android bu sayaçları root olmayan uygulamalara kapatır. Gösterilen: GPU modeli ve ekran yenileme hızı."
        } else {
            "GPU yükü sysfs sayacından okundu."
        }
        return GpuInfo(renderer, vendor, busy, hz, note)
    }

    private fun readBusy(): Float? {
        for (p in busyPaths) {
            try {
                val f = File(p)
                if (!f.canRead()) continue
                val m = Regex("\\d+").find(f.readText()) ?: continue
                return m.value.toFloat().coerceIn(0f, 100f)
            } catch (e: Exception) {
                // try next path
            }
        }
        return null
    }

    private fun probeEgl(): Pair<String?, String?> {
        var display: EGLDisplay? = null
        var eglCtx: EGLContext? = null
        var surf: EGLSurface? = null
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val ver = IntArray(2)
            if (!EGL14.eglInitialize(display, ver, 0, ver, 1)) return Pair(null, null)
            val attribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val num = IntArray(1)
            EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0)
            if (num[0] == 0) return Pair(null, null)
            val ctxAttr = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglCtx = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttr, 0)
            val sAttr = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            surf = EGL14.eglCreatePbufferSurface(display, configs[0], sAttr, 0)
            EGL14.eglMakeCurrent(display, surf, surf, eglCtx)
            return Pair(GLES20.glGetString(GLES20.GL_RENDERER), GLES20.glGetString(GLES20.GL_VENDOR))
        } catch (t: Throwable) {
            return Pair(null, null)
        } finally {
            try {
                if (display != null) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (surf != null) EGL14.eglDestroySurface(display, surf)
                    if (eglCtx != null) EGL14.eglDestroyContext(display, eglCtx)
                }
            } catch (t: Throwable) {
                // ignore cleanup errors
            }
        }
    }
}
