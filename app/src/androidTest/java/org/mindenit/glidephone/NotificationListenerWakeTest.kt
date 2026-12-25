package org.mindenit.glidephone

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A permitted listener that Android left unbound comes back when the app asks for it. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 34)
class NotificationListenerWakeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val listener = ComponentName(context, GlideNotificationListener::class.java)

    private fun shell(command: String) {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command)
        ).use { it.readBytes() }
    }

    private fun waitFor(listening: Boolean): Boolean {
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline) {
            if (NotificationBridge.listening == listening) return true
            Thread.sleep(100)
        }
        return false
    }

    @Before
    fun allow() = shell("cmd notification allow_listener ${listener.flattenToString()}")

    @After
    fun disallow() = shell("cmd notification disallow_listener ${listener.flattenToString()}")

    @Test
    fun anUnboundListenerIsStartedAgain() {
        assertTrue("the permission starts it", waitFor(true))
        NotificationListenerService.requestUnbind(listener)
        assertTrue("Android let it go", waitFor(false))
        NotificationBridge.wake(context)
        assertTrue("it runs again", waitFor(true))
    }
}
