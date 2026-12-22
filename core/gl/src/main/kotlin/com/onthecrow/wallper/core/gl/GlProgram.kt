package com.onthecrow.wallper.core.gl

import android.content.res.AssetManager
import android.opengl.GLES30

/** A shader that didn't compile or link; the message holds the driver log. */
class ShaderException(message: String) : RuntimeException(message)

/**
 * Loads GLSL from the assets' [directory], resolves `#include "file"` and puts `#version 300 es` and the
 * [defines] in front.
 */
class ShaderLibrary(private val assets: AssetManager, private val directory: String) {
    private val cache = HashMap<String, String>()

    fun source(name: String, defines: Map<String, Any> = emptyMap()): String = buildString {
        append("#version 300 es\n")
        defines.forEach { (key, value) -> append("#define ").append(key).append(' ').append(value).append('\n') }
        append(resolve(name, HashSet()))
    }

    private fun resolve(name: String, seen: MutableSet<String>): String {
        if (!seen.add(name)) return ""
        val text = cache.getOrPut(name) { assets.open("$directory/$name").bufferedReader().use { it.readText() } }
        return text.lineSequence().joinToString("\n") { line ->
            val include = INCLUDE.matchEntire(line.trim())
            if (include != null) resolve(include.groupValues[1], seen) else line
        }
    }

    private companion object {
        val INCLUDE = Regex("#include\\s+\"([^\"]+)\"")
    }
}

/** A linked OpenGL ES 3.0 program with cached uniform locations. GL thread only. */
class GlProgram(vertexSource: String, fragmentSource: String, private val name: String) {
    val id: Int
    private val locations = HashMap<String, Int>()

    init {
        val vertex = compile(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fragment = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        id = GLES30.glCreateProgram()
        GLES30.glAttachShader(id, vertex)
        GLES30.glAttachShader(id, fragment)
        GLES30.glLinkProgram(id)
        GLES30.glDeleteShader(vertex)
        GLES30.glDeleteShader(fragment)
        val status = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(id)
            GLES30.glDeleteProgram(id)
            throw ShaderException("$name: link failed: $log")
        }
    }

    fun use() = GLES30.glUseProgram(id)

    private fun location(uniform: String) = locations.getOrPut(uniform) { GLES30.glGetUniformLocation(id, uniform) }

    fun set(uniform: String, value: Float) = GLES30.glUniform1f(location(uniform), value)
    fun set(uniform: String, value: Double) = GLES30.glUniform1f(location(uniform), value.toFloat())
    fun set(uniform: String, x: Float, y: Float) = GLES30.glUniform2f(location(uniform), x, y)
    fun set(uniform: String, x: Float, y: Float, z: Float) = GLES30.glUniform3f(location(uniform), x, y, z)
    fun set(uniform: String, x: Float, y: Float, z: Float, w: Float) = GLES30.glUniform4f(location(uniform), x, y, z, w)
    fun setInt(uniform: String, value: Int) = GLES30.glUniform1i(location(uniform), value)
    fun setUint(uniform: String, value: Int) = GLES30.glUniform1ui(location(uniform), value)
    fun set3v(uniform: String, values: FloatArray) = GLES30.glUniform3fv(location(uniform), values.size / 3, values, 0)
    fun set4v(uniform: String, values: FloatArray) = GLES30.glUniform4fv(location(uniform), values.size / 4, values, 0)
    fun setMat3v(uniform: String, values: FloatArray) =
        GLES30.glUniformMatrix3fv(location(uniform), values.size / 9, false, values, 0)

    /** Binds [texture] of [target] to [unit] and points the sampler [uniform] at it. */
    fun texture(uniform: String, unit: Int, target: Int, texture: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(target, texture)
        setInt(uniform, unit)
    }

    fun release() = GLES30.glDeleteProgram(id)

    private fun compile(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw ShaderException("$name: compile failed: $log")
        }
        return shader
    }
}
