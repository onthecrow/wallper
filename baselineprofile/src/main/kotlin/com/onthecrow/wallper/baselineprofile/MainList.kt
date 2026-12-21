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

/** The main list's suggests come one after the other on a first start; a second after the list, then at once. */
private const val SUGGEST_SETTLE_MS = 1_500L
private const val SUGGEST_NEXT_MS = 800L
private const val SUGGESTS = 2

/**
 * Closes the suggests a first start shows over the main list, which would take the flings for themselves: a tap
 * on the bar's title for each. With none on screen the tap does nothing, the title being only drawn. They are
 * part of the journey all the same: the profile has the code that shows them.
 */
private fun MacrobenchmarkScope.closeSuggests() {
    Thread.sleep(SUGGEST_SETTLE_MS)
    repeat(SUGGESTS) {
        device.click(device.displayWidth / 2, device.displayHeight / 16)
        Thread.sleep(SUGGEST_NEXT_MS)
    }
}

/**
 * The main list's journey: it waits for the list, closes the suggests of a first start, flings it to its end and
 * back to its top. A fresh install's list
 * is the black hole and the catalog's videos, whose previews come in the meantime.
 */
internal fun MacrobenchmarkScope.scrollMainList(flings: Int = 4) {
    val list = waitForMainList()
    closeSuggests()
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
