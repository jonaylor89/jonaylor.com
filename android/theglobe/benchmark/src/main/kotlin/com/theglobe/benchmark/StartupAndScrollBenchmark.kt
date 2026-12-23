package com.theglobe.benchmark

import android.content.Intent
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PACKAGE_NAME = "com.theglobe.app"

@RunWith(AndroidJUnit4::class)
class StartupAndScrollBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun startupColdWithBaselineProfile() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        iterations = 5,
        startupMode = StartupMode.COLD,
    ) {
        pressHome()
        startActivityAndWait(
            Intent().apply {
                setClassName(PACKAGE_NAME, "$PACKAGE_NAME.MainActivity")
            },
        )
    }

    @Test
    fun scrollDiscoverAndLibraryZeroJank() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        iterations = 5,
        startupMode = StartupMode.WARM,
        setupBlock = {
            pressHome()
            startActivityAndWait(
                Intent().apply {
                    setClassName(PACKAGE_NAME, "$PACKAGE_NAME.MainActivity")
                    putExtra("start_route", "movies")
                },
            )
            device.waitForIdle()
        },
    ) {
        val list = device.findObject(By.scrollable(true))
        if (list != null) {
            repeat(4) {
                list.fling(Direction.DOWN)
                device.waitForIdle()
            }
            repeat(2) {
                list.fling(Direction.UP)
                device.waitForIdle()
            }
        }
    }
}

@RunWith(AndroidJUnit4::class)
class GlobeBaselineProfileGenerator {

    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generateBaselineAndStartupProfile() = baselineProfileRule.collect(
        packageName = PACKAGE_NAME,
        includeInStartupProfile = true,
    ) {
        pressHome()
        startActivityAndWait(
            Intent().apply {
                setClassName(PACKAGE_NAME, "$PACKAGE_NAME.MainActivity")
                putExtra("start_route", "discover")
            },
        )
        device.waitForIdle()
        listOf("TV Shows", "Music", "Server", "Movies").forEach { tab ->
            device.findObject(By.text(tab))?.click()
            device.waitForIdle()
        }
    }
}
