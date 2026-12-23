package com.onthecrow.wallper.blackhole.renderer

import android.content.Context
import com.onthecrow.wallper.blackhole.data.LensTablesRepository
import com.onthecrow.wallper.blackhole.physics.BlackHoleParams
import com.onthecrow.wallper.blackhole.physics.BlackHoleScene
import com.onthecrow.wallper.blackhole.physics.QualityLevel
import com.onthecrow.wallper.blackhole.physics.lensTableKey
import com.onthecrow.wallper.core.gl.OffscreenGl
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/** Renders a still of the black hole off screen into a PNG, for the wallpaper list. */
@Singleton
internal class BlackHolePreviewRenderer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val tablesRepository: LensTablesRepository,
) {
    private val gl = OffscreenGl("BlackHolePreview")

    /** False if this device has no OpenGL ES 3.0 or the shaders don't build. */
    suspend fun render(params: BlackHoleParams, file: File, width: Int, height: Int): Boolean {
        val quality = QualityLevel.MEDIUM
        val tables = tablesRepository.get(lensTableKey(params, quality))
        return try {
            gl.drawTo(file, width, height) { framebuffer ->
                val renderer = BlackHoleRenderer(context.assets).apply {
                    fadeIn = false
                    setQuality(quality)
                    setParams(params)
                    setTables(tables)
                    onSurfaceSize(width, height)
                }
                try {
                    renderer.render(BlackHoleScene(params).frame(0), nowNanos = 0, outputFramebuffer = framebuffer)
                        .also { drawn -> if (!drawn) renderer.failure?.let { throw it } }
                } finally {
                    renderer.release()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) { // the memory for the tables too
            Timber.tag(TAG).e(e, "Preview failed")
            false
        }
    }

    private companion object {
        const val TAG = "BlackHole"
    }
}
