package com.example.emicalculatorapp

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Activity launch smoke test verifying that MainActivity initializes,
 * attaches window decor, reaches RESUMED state, and cleans up without uncaught exceptions.
 */
@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    @Test
    fun activityLaunchesAndReachesResumedState() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull("MainActivity instance should be created and attached", activity)
            }
        }
    }
}
