package com.vocablearn.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the baseline profile shipped with release builds: cold start through to the home
 * feed, plus the feed scroll. The emulator starts with no learner, so the first launch shows
 * the login screen — create one there, which also puts the home feed on screen for the scroll.
 *
 * Run with:  ./gradlew :app:generateBaselineProfile
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startupAndHomeScroll() = rule.collect(packageName = "com.vocablearn") {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()

        // First run shows the login screen: create a learner so the home feed is composed
        // (this is also the composition returning users see right after the splash).
        val nameField = device.findObject(By.res("login_name_field"))
        if (nameField != null) {
            nameField.text = "Baseline"
            device.findObject(By.res("login_start_button"))?.click()
            device.waitForIdle()
        }

        // Scroll the feed so lazy-layout composition of every home section is AOT-compiled
        // ahead of time instead of JIT-ing during the user's first scroll.
        repeat(3) {
            device.swipe(
                device.displayWidth / 2,
                device.displayHeight * 3 / 4,
                device.displayWidth / 2,
                device.displayHeight / 4,
                20,
            )
            device.waitForIdle()
        }
        repeat(2) {
            device.swipe(
                device.displayWidth / 2,
                device.displayHeight / 4,
                device.displayWidth / 2,
                device.displayHeight * 3 / 4,
                20,
            )
            device.waitForIdle()
        }
    }
}
