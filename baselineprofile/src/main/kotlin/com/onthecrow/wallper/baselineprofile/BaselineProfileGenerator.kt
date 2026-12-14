package com.onthecrow.wallper.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Makes the Baseline Profile (`./gradlew :app:generateBaselineProfile`): the code the app runs from its start to
 * the main list, which is also the startup profile (laid out first in the dex files), and the code that flings the
 * list to its end and back. Also on the first start after an install, the first iteration: the catalog's previews
 * arriving, the black hole's picture being made.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(packageName = PACKAGE_NAME, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        waitForMainList()
    }

    @Test
    fun scroll() = rule.collect(packageName = PACKAGE_NAME) {
        pressHome()
        startActivityAndWait()
        scrollMainList()
    }
}
