package com.apexridge.game.engine

import android.opengl.GLES30
import android.util.Log

class ShaderProgram(vertexCode: String, fragmentCode: String, label: String = "Shader") {
    val programId: Int

    init {
        val vs = compile(GLES30.GL_VERTEX_SHADER, vertexCode, "$label-VS")
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragmentCode, "$label-FS")
        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vs)
        GLES30.glAttachShader(programId, fs)
        GLES30.glLinkProgram(programId)

        val status = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(programId)
            Log.e("ApexRidge", "Program link failed ($label): $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
    }

    fun use() {
        GLES30.glUseProgram(programId)
    }

    fun uniform(name: String): Int = GLES30.glGetUniformLocation(programId, name)

    fun setMat4(name: String, matrix: FloatArray) {
        val loc = uniform(name)
        if (loc >= 0) GLES30.glUniformMatrix4fv(loc, 1, false, matrix, 0)
    }

    fun setVec3(name: String, x: Float, y: Float, z: Float) {
        val loc = uniform(name)
        if (loc >= 0) GLES30.glUniform3f(loc, x, y, z)
    }

    fun setFloat(name: String, v: Float) {
        val loc = uniform(name)
        if (loc >= 0) GLES30.glUniform1f(loc, v)
    }

    fun setInt(name: String, v: Int) {
        val loc = uniform(name)
        if (loc >= 0) GLES30.glUniform1i(loc, v)
    }

    private fun compile(type: Int, code: String, tag: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, code)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("ApexRidge", "Shader compile failed ($tag): ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}
