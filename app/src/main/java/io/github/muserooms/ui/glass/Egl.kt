package io.github.muserooms.ui.glass

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface

/** A GL context on this thread, and the surfaces it draws to. Throws where GL is not to be had. */
internal class Egl {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: EGLContext
    private val none: EGLSurface

    init {
        check(EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)) { "no EGL" }
        val found = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        EGL14.eglChooseConfig(display, intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE,
        ), 0, found, 0, 1, count, 0)
        config = checkNotNull(found[0]) { "no EGL config" }
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "no GL context" }
        none = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        check(useNone()) { "GL context does not start" }
    }

    /** Null when [texture] is gone already. */
    fun surface(texture: SurfaceTexture): EGLSurface? =
        runCatching { EGL14.eglCreateWindowSurface(display, config, texture, intArrayOf(EGL14.EGL_NONE), 0) }.getOrNull()
            ?.takeIf { it != EGL14.EGL_NO_SURFACE }

    fun use(surface: EGLSurface): Boolean = EGL14.eglMakeCurrent(display, surface, surface, context).also {
        // Never wait for a view that is not drawn just now: a newer frame takes the place of the older one.
        if (it) EGL14.eglSwapInterval(display, 0)
    }

    /** For work that goes to no surface. */
    fun useNone(): Boolean = EGL14.eglMakeCurrent(display, none, none, context)

    /** Throws when the context is lost; a surface that is gone is only passed over. */
    fun show(surface: EGLSurface) {
        if (!EGL14.eglSwapBuffers(display, surface)) check(EGL14.eglGetError() != EGL14.EGL_CONTEXT_LOST) { "GL context lost" }
    }

    fun drop(surface: EGLSurface) {
        useNone()
        EGL14.eglDestroySurface(display, surface)
    }

    fun close() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, none)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
    }
}
