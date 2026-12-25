package app.meridian.calendar

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaunchSmokeTest {
    @Test
    fun coldLaunchReachesHomeScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val activity = InstrumentationRegistry.getInstrumentation().startActivitySync(
            android.content.Intent(context, MainActivity::class.java).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        assertNotNull(activity)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        Thread.sleep(1500)
        assertFalse("MainActivity finished unexpectedly", activity.isFinishing)
        assertFalse("MainActivity destroyed", activity.isDestroyed)
        activity.finish()
    }
}
