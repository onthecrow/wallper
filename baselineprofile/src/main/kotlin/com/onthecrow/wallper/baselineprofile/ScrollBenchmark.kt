package com.onthecrow.wallper.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The main list's frames as on the first start after an install: the app's data cleared before every
 * iteration, so that the list scrolls while the catalog's previews download and the black hole's picture is
 * made. Without the Baseline Profile (the JIT's code, as an install without one runs for days) and with it (as
 * the Play Store installs the app).
 *
 * `ANDROID_SERIAL=<device> ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest` on a phone; an
 * emulator's numbers say little. It deletes everything the app keeps on that device, wallpapers too: only on a
 * phone whose Wallper holds nothing to keep.
 */
@RunWith(AndroidJUnit4::class)
class ScrollBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun freshInstallWithoutProfile() = scroll(CompilationMode.None())

    @Test
    fun freshInstallWithProfile() = scroll(CompilationMode.Partial(BaselineProfileMode.Require))

    private fun scroll(compilationMode: CompilationMode) = rule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilationMode,
        startupMode = StartupMode.COLD,
        iterations = ITERATIONS,
        setupBlock = {
            pressHome()
            // Kills the app too.
            device.executeShellCommand("pm clear $PACKAGE_NAME")
            startActivityAndWait()
        },
    ) {
        scrollMainList()
    }

    private companion object {
        const val ITERATIONS = 5
    }
}
