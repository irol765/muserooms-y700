package io.github.muserooms.ui.glass

import android.opengl.GLES11Ext
import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val VERTEX = """
attribute vec2 at;
uniform mat4 place;
varying highp vec2 uv;
void main() { gl_Position = vec4(at * 2.0 - 1.0, 0.0, 1.0); uv = (place * vec4(at, 0.0, 1.0)).xy; }
"""

private const val VIDEO = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
uniform samplerExternalOES image;
varying highp vec2 uv;
void main() { gl_FragColor = vec4(texture2D(image, uv).rgb, 1.0); }
"""

/** Dual Kawase: each step down halves the picture and each step up doubles it, blurring a little wider every time. */
private const val DOWN = """
precision mediump float;
uniform sampler2D image;
uniform highp vec2 texel;
varying highp vec2 uv;
void main() {
  vec3 c = texture2D(image, uv).rgb * 4.0;
  c += texture2D(image, uv - texel).rgb + texture2D(image, uv + texel).rgb;
  c += texture2D(image, uv + vec2(texel.x, -texel.y)).rgb + texture2D(image, uv - vec2(texel.x, -texel.y)).rgb;
  gl_FragColor = vec4(c / 8.0, 1.0);
}
"""

private const val UP = """
precision mediump float;
uniform sampler2D image;
uniform highp vec2 texel;
varying highp vec2 uv;
void main() {
  vec3 c = texture2D(image, uv + vec2(-texel.x * 2.0, 0.0)).rgb + texture2D(image, uv + vec2(texel.x * 2.0, 0.0)).rgb;
  c += texture2D(image, uv + vec2(0.0, -texel.y * 2.0)).rgb + texture2D(image, uv + vec2(0.0, texel.y * 2.0)).rgb;
  c += (texture2D(image, uv + texel).rgb + texture2D(image, uv - texel).rgb) * 2.0;
  c += (texture2D(image, uv + vec2(texel.x, -texel.y)).rgb + texture2D(image, uv - vec2(texel.x, -texel.y)).rgb) * 2.0;
  gl_FragColor = vec4(c / 12.0, 1.0);
}
"""

/** A little noise, less than one step of brightness, keeps soft dark areas from showing bands. */
private const val PANE = """
precision mediump float;
uniform sampler2D image;
varying highp vec2 uv;
void main() {
  highp float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
  gl_FragColor = vec4(texture2D(image, uv).rgb + (n - 0.5) / 255.0, 1.0);
}
"""

/** One of the programs; each fills the surface or picture it draws to. */
internal class Shader(fragment: String, private val target: Int = GLES20.GL_TEXTURE_2D) {
    private val program = GLES20.glCreateProgram().also { p ->
        for ((type, source) in listOf(GLES20.GL_VERTEX_SHADER to VERTEX, GLES20.GL_FRAGMENT_SHADER to fragment)) {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source.trim())
            GLES20.glCompileShader(shader)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { GLES20.glGetShaderInfoLog(shader) }
            GLES20.glAttachShader(p, shader)
        }
        GLES20.glBindAttribLocation(p, 0, "at")
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { GLES20.glGetProgramInfoLog(p) }
    }
    private val place = GLES20.glGetUniformLocation(program, "place")
    private val texel = GLES20.glGetUniformLocation(program, "texel")

    /** Draws [texture] over [w]x[h] pixels; [matrix] says which part, [dx] and [dy] how far apart a blur reads. */
    fun draw(texture: Int, w: Int, h: Int, matrix: FloatArray, dx: Float = 0f, dy: Float = 0f) {
        GLES20.glViewport(0, 0, w, h)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(target, texture)
        GLES20.glUniformMatrix4fv(place, 1, false, matrix, 0)
        if (texel >= 0) GLES20.glUniform2f(texel, dx, dy)
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, corners)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    companion object {
        fun video() = Shader(VIDEO, GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        fun down() = Shader(DOWN)
        fun up() = Shader(UP)
        fun pane() = Shader(PANE)

        private val corners = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)); position(0)
        }

        fun texture(target: Int): Int {
            val id = IntArray(1)
            GLES20.glGenTextures(1, id, 0)
            GLES20.glBindTexture(target, id[0])
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            return id[0]
        }
    }
}
