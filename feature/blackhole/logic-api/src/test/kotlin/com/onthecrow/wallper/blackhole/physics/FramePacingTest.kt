package com.onthecrow.wallper.blackhole.physics

import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FramePacingTest {

    private val frames = FrameParams()

    @Test
    fun `target follows activity, power save and heat`() {
        val medium = QualityLevel.MEDIUM
        assertEquals(60, FramePacing.targetFps(true, false, ThermalLevel.NORMAL, frames, medium))
        assertEquals(30, FramePacing.targetFps(false, false, ThermalLevel.NORMAL, frames, medium))
        assertEquals(15, FramePacing.targetFps(true, true, ThermalLevel.NORMAL, frames, medium))
        assertEquals(FramePacing.STILL, FramePacing.targetFps(false, true, ThermalLevel.NORMAL, frames, medium))
        assertEquals(24, FramePacing.targetFps(false, false, ThermalLevel.MODERATE, frames, medium))
        assertEquals(FramePacing.STILL, FramePacing.targetFps(true, false, ThermalLevel.SEVERE, frames, medium))
        assertEquals(30, FramePacing.targetFps(true, false, ThermalLevel.NORMAL, frames, QualityLevel.LOW))
    }

    @Test
    fun `a GPU that keeps up stays on High, however long its frames take at a low rate`() {
        val controller = QualityController(sampleCount = 10, warmupCount = 0)

        // 25 ms at 30 fps: a clocked-down GPU looks just like this, the old 2.5 ms rule dropped it to Low.
        repeat(10) { assertNull(controller.onGpuTime(25.0, 30)) }
        repeat(20) { assertNull(controller.onGpuTime(50.0, 30)) } // settled: no second measurement

        assertEquals(QualityLevel.HIGH, controller.level)
        assertFalse(controller.isMeasuring)
    }

    @Test
    fun `an overloaded GPU steps down until it keeps up`() {
        val controller = QualityController(sampleCount = 4, warmupCount = 0)

        repeat(3) { controller.onGpuTime(40.0, 30) }
        assertEquals(QualityLevel.MEDIUM, controller.onGpuTime(40.0, 30))
        repeat(3) { controller.onGpuTime(20.0, 60) } // 1.2 frames' worth at 60 fps
        assertEquals(QualityLevel.LOW, controller.onGpuTime(20.0, 60))
        repeat(10) { assertNull(controller.onGpuTime(40.0, 30)) } // nothing below Low

        assertEquals(QualityLevel.LOW, controller.level)
    }

    @Test
    fun `the median decides, so a few slow frames don't`() {
        val controller = QualityController(sampleCount = 10, warmupCount = 0)

        repeat(4) { controller.onGpuTime(60.0, 30) }
        repeat(6) { controller.onGpuTime(10.0, 30) }

        assertEquals(QualityLevel.HIGH, controller.level)
    }

    @Test
    fun `warm-up and still frames don't count`() {
        val controller = QualityController(sampleCount = 4, warmupCount = 5)

        repeat(5) { assertNull(controller.onGpuTime(100.0, 30)) } // the unlock animation
        repeat(10) { assertNull(controller.onGpuTime(100.0, FramePacing.STILL)) }
        repeat(3) { controller.onGpuTime(10.0, 30) }

        assertNull(controller.onGpuTime(10.0, 30))
        assertEquals(QualityLevel.HIGH, controller.level)
    }

    @Test
    fun `without a GPU timer Auto stays on Medium`() {
        assertEquals(QualityLevel.MEDIUM, QualityController().onNoGpuTimer())
        assertNull(QualityController(QualityLevel.LOW).onNoGpuTimer())
    }

    @Test
    fun `heat lowers the quality only while it lasts`() {
        val controller = QualityController(initial = QualityLevel.HIGH)

        assertEquals(QualityLevel.MEDIUM, controller.onThermal(ThermalLevel.MODERATE))
        assertNull(controller.onThermal(ThermalLevel.SEVERE))
        assertEquals(QualityLevel.HIGH, controller.onThermal(ThermalLevel.NORMAL))
        // Another hot spell goes no lower than the first one.
        assertEquals(QualityLevel.MEDIUM, controller.onThermal(ThermalLevel.MODERATE))
        assertEquals(QualityLevel.HIGH, controller.onThermal(ThermalLevel.NORMAL))
    }

    @Test
    fun `a hot GPU isn't measured and the measurement starts over once it cools`() {
        val controller = QualityController(sampleCount = 4, warmupCount = 2)

        repeat(5) { controller.onGpuTime(10.0, 30) }
        controller.onThermal(ThermalLevel.MODERATE)
        repeat(10) { assertNull(controller.onGpuTime(10.0, 30)) }
        controller.onThermal(ThermalLevel.NORMAL)

        repeat(5) { assertNull(controller.onGpuTime(50.0, 30)) }
        assertEquals(QualityLevel.MEDIUM, controller.onGpuTime(50.0, 30))
    }

    @Test
    fun `a measurement comes from one visible stretch`() {
        val controller = QualityController(sampleCount = 4, warmupCount = 2)

        repeat(5) { controller.onGpuTime(10.0, 30) }
        controller.onHidden()

        repeat(5) { assertNull(controller.onGpuTime(50.0, 30)) }
        assertEquals(QualityLevel.MEDIUM, controller.onGpuTime(50.0, 30))
    }
}

class StarMathTest {

    private val layer = StarLayer(cells = 256, density = 0.3, flux = 0.15)

    @Test
    fun `a few more stars only raise the density`() {
        assertEquals(StarLayer(256, 0.6, 0.15), StarMath.effectiveLayer(layer, 2.0))
    }

    @Test
    fun `many more stars get a finer grid with the exact count`() {
        val dense = StarMath.effectiveLayer(layer, 10.0)

        assertTrue(dense.cells > layer.cells)
        assertTrue(dense.density <= StarMath.MAX_CELL_DENSITY)
        val count = dense.density * dense.cells * dense.cells
        assertEquals(10 * layer.density * layer.cells * layer.cells, count, 1e-6 * count)
    }

    @Test
    fun `sharper stars are smaller and widen less`() {
        assertTrue(StarMath.sizePx(1.0) < StarMath.sizePx(0.0))
        assertTrue(StarMath.footprintWidening(1.0) < StarMath.footprintWidening(0.0))
        assertEquals(0.25, StarMath.footprintWidening(0.0), 1e-12) // §9.3 at the softest
        assertEquals(0.6, StarMath.sharpnessOf(StarMath.sizePx(0.6)), 1e-12)
    }

    @Test
    fun `a star keeps its size while its cells have room for it`() {
        val sigma = StarMath.sigmaRad(sizePx = 1.0, tanHalfFovY = tan(PI * 53 / 360), screenHeightPx = 2772)

        assertEquals(sigma, StarMath.layerSigmaRad(StarLayer(cells = 51, density = 0.8, flux = 2.5), sigma))
    }

    @Test
    fun `a star of small cells stops growing where its narrowest cell would cut it off`() {
        val sigma = StarMath.sigmaRad(sizePx = 1.0, tanHalfFovY = tan(PI * 53 / 360), screenHeightPx = 2772)
        val small = StarLayer(cells = 496, density = 0.8, flux = 0.15)
        val capped = StarMath.layerSigmaRad(small, sigma * 10)

        assertTrue(capped < sigma)
        assertEquals(capped, StarMath.layerSigmaRad(small, sigma * 20))
        assertTrue(StarMath.layerSigmaRad(small.copy(cells = 170), sigma * 10) > capped)
    }

    @Test
    fun `the cap holds in every cell of a face`() {
        // The cell size of sky.glsl at every cell centre of a face.
        val cells = 64
        var narrowest = Double.MAX_VALUE
        for (i in 0 until cells) for (j in 0 until cells) {
            val tu = tan(((i + 0.5) / cells * 2 - 1) * PI / 4)
            val tv = tan(((j + 0.5) / cells * 2 - 1) * PI / 4)
            val w = 1 + tu * tu + tv * tv
            val jacobian = PI * PI / 16 * (1 + tu * tu) * (1 + tv * tv) / (w * sqrt(w))
            narrowest = minOf(narrowest, sqrt(jacobian) * 2 / cells)
        }
        val capped = StarMath.layerSigmaRad(StarLayer(cells = cells, density = 0.8, flux = 1.0), 1.0)

        assertTrue(capped * StarMath.EDGE_SIGMAS <= StarMath.CELL_MARGIN * narrowest)
        assertEquals(StarMath.CELL_MARGIN * narrowest, capped * StarMath.EDGE_SIGMAS, 0.02 * narrowest)
    }
}
