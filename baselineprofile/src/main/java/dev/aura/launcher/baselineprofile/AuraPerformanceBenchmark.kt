package dev.aura.launcher.baselineprofile

import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Repeatable performance baselines for the paths users hit most often.
 *
 * Run with:
 *   ./gradlew :baselineprofile:connectedCheck
 *
 * FrameTimingMetric reports frame-duration percentiles and overrun information.
 * To evaluate 120 Hz, run on a 120 Hz device with that refresh-rate mode held fixed.
 */
@RunWith(AndroidJUnit4::class)
class AuraPerformanceBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun coldStartup() = benchmarkRule.measureRepeated(
        packageName = "dev.aura.launcher",
        metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
        iterations = 10,
        startupMode = StartupMode.COLD,
        setupBlock = {
            pressHome()
        },
        measureBlock = {
            startActivityAndWait()
            device.waitForIdle(1_000)
        }
    )

    @Test
    fun drawerOpenAndDismissFrameTiming() = benchmarkRule.measureRepeated(
        packageName = "dev.aura.launcher",
        metrics = listOf(FrameTimingMetric()),
        iterations = 10,
        startupMode = StartupMode.WARM,
        setupBlock = {
            startActivityAndWait()
            device.waitForIdle(1_000)
        },
        measureBlock = {
            val height = device.displayHeight
            val width = device.displayWidth
            device.swipe(
                width / 2,
                (height * 0.75f).toInt(),
                width / 2,
                (height * 0.20f).toInt(),
                20
            )
            device.waitForIdle(1_000)
            device.pressBack()
            device.waitForIdle(1_000)
        }
    )
}
