package io.github.muserooms.ui.glass

import android.opengl.GLES20

/** The whole scene, blurred as frosted glass blurs it. Half as wide and high as the scene; that is plenty for glass. */
internal class Blur {
    private class Level(val w: Int, val h: Int) {
        val texture = Shader.texture(GLES20.GL_TEXTURE_2D)
        val frame = IntArray(1).also { GLES20.glGenFramebuffers(1, it, 0) }[0]

        init {
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frame)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texture, 0)
        }

        fun into(draw: (Int, Int) -> Unit) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frame)
            // All of it is drawn over: the GPU need not load what was there.
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            draw(w, h)
        }

        fun delete() {
            GLES20.glDeleteFramebuffers(1, intArrayOf(frame), 0)
            GLES20.glDeleteTextures(1, intArrayOf(texture), 0)
        }
    }

    private val down = Shader.down()
    private val up = Shader.up()
    private var levels = emptyList<Level>()

    /** The blurred scene. */
    val texture: Int get() = levels.getOrNull(1)?.texture ?: 0

    /** Blurs a scene of [w]x[h] that [scene] draws. */
    fun run(w: Int, h: Int, scene: (Int, Int) -> Unit) {
        if (levels.firstOrNull()?.let { it.w == w / 2 && it.h == h / 2 } != true) {
            levels.forEach { it.delete() }
            levels = (1..DEPTH).map { Level((w shr it).coerceAtLeast(1), (h shr it).coerceAtLeast(1)) }
        }
        levels[0].into(scene)
        for (i in 1 until DEPTH) step(down, levels[i - 1], levels[i])
        for (i in DEPTH - 1 downTo 2) step(up, levels[i], levels[i - 1])
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun step(shader: Shader, from: Level, to: Level) =
        to.into { w, h -> shader.draw(from.texture, w, h, UPRIGHT, SPREAD / from.w, SPREAD / from.h) }

    private companion object {
        /** How often the scene is halved: each makes the blur about twice as wide. */
        const val DEPTH = 4
        const val SPREAD = 0.75f
    }
}
