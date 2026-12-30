package com.joretro.camera.gl

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLUtils
import android.view.Surface
import com.joretro.camera.filter.OsdOverlayRenderer
import com.joretro.camera.filter.RetroFilterConfig
import com.joretro.camera.filter.RetroShaders
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

private const val EGL_RECORDABLE_ANDROID = 0x3142

/**
 * Owns the EGL14 + OpenGL ES 3.0 context, shader program, full-screen quad VAO/VBO,
 * OES camera texture, and 2D OSD overlay texture.
 */
class GlShaderEngine {

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var programId: Int = 0
    private var vaoId: Int = 0
    private var cameraTextureId: Int = 0
    private var osdTextureId: Int = 0

    private var uTexMatrixLoc: Int = -1
    private var uCameraTextureLoc: Int = -1
    private var uOsdTextureLoc: Int = -1
    private var uResolutionLoc: Int = -1
    private var uTimeLoc: Int = -1
    private var uIntensityLoc: Int = -1
    private var uModeLoc: Int = -1
    private var uOsdEnabledLoc: Int = -1
    private var uGbPaletteLoc: Int = -1

    private val osdRenderer = OsdOverlayRenderer()
    private val startTimeNanos = System.nanoTime()

    private val quadVertices = floatArrayOf(
        // X, Y, Z,  U, V
        -1f, -1f, 0f, 0f, 0f,
         1f, -1f, 0f, 1f, 0f,
        -1f,  1f, 0f, 0f, 1f,
         1f,  1f, 0f, 1f, 1f
    )

    fun init(): Int {
        if (cameraTextureId != 0) return cameraTextureId
        initEgl()
        makeCurrent(pbufferSurface)
        initShaders()
        initGeometry()
        cameraTextureId = createExternalOesTexture()
        osdTextureId = createOsdTexture()
        return cameraTextureId
    }

    fun initOrReuseTextureId(): Int = init()

    private fun initEgl() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL14 display" }

        val version = IntArray(2)
        check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            "Unable to initialize EGL14"
        }

        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )

        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        check(
            EGL14.eglChooseConfig(
                eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0
            ) && numConfigs[0] > 0
        ) { "Unable to find a suitable EGLConfig" }

        eglConfig = configs[0]

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
            EGL14.EGL_NONE
        )
        eglContext = EGL14.eglCreateContext(
            eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0
        )
        check(eglContext != EGL14.EGL_NO_CONTEXT) { "Failed to create EGLContext" }

        val pbufferAttribs = intArrayOf(
            EGL14.EGL_WIDTH, 1,
            EGL14.EGL_HEIGHT, 1,
            EGL14.EGL_NONE
        )
        pbufferSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbufferAttribs, 0)
        check(pbufferSurface != EGL14.EGL_NO_SURFACE) { "Failed to create pbuffer surface" }
    }

    private fun initShaders() {
        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, RetroShaders.VERTEX_SHADER)
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, RetroShaders.FRAGMENT_SHADER)

        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vertexShader)
        GLES30.glAttachShader(programId, fragmentShader)
        GLES30.glLinkProgram(programId)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] != GLES30.GL_TRUE) {
            val info = GLES30.glGetProgramInfoLog(programId)
            GLES30.glDeleteProgram(programId)
            error("GL program link failed: $info")
        }

        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)

        uTexMatrixLoc = GLES30.glGetUniformLocation(programId, "uTexMatrix")
        uCameraTextureLoc = GLES30.glGetUniformLocation(programId, "uCameraTexture")
        uOsdTextureLoc = GLES30.glGetUniformLocation(programId, "uOsdTexture")
        uResolutionLoc = GLES30.glGetUniformLocation(programId, "uResolution")
        uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
        uIntensityLoc = GLES30.glGetUniformLocation(programId, "uIntensity")
        uModeLoc = GLES30.glGetUniformLocation(programId, "uMode")
        uOsdEnabledLoc = GLES30.glGetUniformLocation(programId, "uOsdEnabled")
        uGbPaletteLoc = GLES30.glGetUniformLocation(programId, "uGbPalette")
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES30.GL_TRUE) {
            val info = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            error("Shader compile failed ($type): $info")
        }
        return shader
    }

    private fun initGeometry() {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]

        val vertexBuffer: FloatBuffer = ByteBuffer
            .allocateDirect(quadVertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(quadVertices)
                position(0)
            }

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            quadVertices.size * 4,
            vertexBuffer,
            GLES30.GL_STATIC_DRAW
        )

        val stride = 5 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, stride, 3 * 4)

        GLES30.glBindVertexArray(0)
    }

    private fun createExternalOesTexture(): Int {
        val tex = IntArray(1)
        GLES30.glGenTextures(1, tex, 0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex[0])
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_MIN_FILTER,
            GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_MAG_FILTER,
            GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_WRAP_S,
            GLES30.GL_CLAMP_TO_EDGE
        )
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_WRAP_T,
            GLES30.GL_CLAMP_TO_EDGE
        )
        return tex[0]
    }

    private fun createOsdTexture(): Int {
        val tex = IntArray(1)
        GLES30.glGenTextures(1, tex, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, osdRenderer.bitmap, 0)
        return tex[0]
    }

    fun createWindowSurface(surface: Surface): EGLSurface {
        val attribs = intArrayOf(EGL14.EGL_NONE)
        val eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, attribs, 0)
        check(eglSurface != EGL14.EGL_NO_SURFACE) { "Failed to create EGLSurface for output" }
        return eglSurface
    }

    fun destroyWindowSurface(eglSurface: EGLSurface) {
        if (eglSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
        }
    }

    fun makeCurrent(eglSurface: EGLSurface) {
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
    }

    fun updateOsdIfNeeded(
        config: RetroFilterConfig,
        isRecording: Boolean,
        elapsedMillis: Long
    ) {
        if (!config.vhsTimestampEnabled) return
        val changed = osdRenderer.updateIfNeeded(
            isRecording = isRecording,
            elapsedMillis = elapsedMillis,
            nowMillis = System.currentTimeMillis(),
            retroYearOverride = config.vhsRetroYear
        )
        if (changed) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, osdTextureId)
            GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, osdRenderer.bitmap)
        }
    }

    fun renderToOutput(
        eglSurface: EGLSurface,
        width: Int,
        height: Int,
        texMatrix: FloatArray,
        timestampNanos: Long,
        config: RetroFilterConfig
    ) {
        makeCurrent(eglSurface)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glUseProgram(programId)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextureId)
        GLES30.glUniform1i(uCameraTextureLoc, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, osdTextureId)
        GLES30.glUniform1i(uOsdTextureLoc, 1)

        GLES30.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)
        GLES30.glUniform2f(uResolutionLoc, width.toFloat(), height.toFloat())
        val elapsedSec = (System.nanoTime() - startTimeNanos) / 1_000_000_000f
        GLES30.glUniform1f(uTimeLoc, elapsedSec)
        GLES30.glUniform1f(uIntensityLoc, config.clampedIntensity())
        GLES30.glUniform1i(uModeLoc, config.mode.id)
        GLES30.glUniform1i(uOsdEnabledLoc, if (config.vhsTimestampEnabled) 1 else 0)
        GLES30.glUniform1i(uGbPaletteLoc, config.gameBoyPalette.id)

        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)

        EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, timestampNanos)
        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    fun release() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(
                eglDisplay,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_CONTEXT
            )
            if (programId != 0) GLES30.glDeleteProgram(programId)
            if (pbufferSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, pbufferSurface)
            }
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
            }
            EGL14.eglTerminate(eglDisplay)
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        pbufferSurface = EGL14.EGL_NO_SURFACE
    }
}
