package com.onthecrow.wallper.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

/** The app as the Play Store and these tests know it. */
internal const val PACKAGE_NAME = "com.onthecrow.wallper"

/** How long the list may take to show its first cards after a start, a fresh install's first one included. */
private const val LIST_TIMEOUT_MS = 15_000L

/** The main list, once it shows. */
internal fun MacrobenchmarkScope.waitForMainList(): UiObject2 =
    checkNotNull(device.wait(Until.findObject(By.scrollable(true)), LIST_TIMEOUT_MS)) { "No list" }

/**
 * The main list's journey: it waits for the list, flings it to its end and back to its top. A fresh install's list
 * is the black hole and the catalog's videos, whose previews come in the meantime.
 */
internal fun MacrobenchmarkScope.scrollMainList(flings: Int = 4) {
    val list = waitForMainList()
    // Away from the system's back gesture at the edges.
    list.setGestureMargin(device.displayWidth / 5)
    repeat(flings) {
        list.fling(Direction.DOWN)
        device.waitForIdle()
    }
    repeat(flings) {
        list.fling(Direction.UP)
        device.waitForIdle()
    }
}
