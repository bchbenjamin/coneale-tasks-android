package com.coneale.tasks

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.coneale.tasks.cloud.WorkspaceActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkspaceInstrumentedTest {
    @get:Rule
    val compose = createAndroidComposeRule<WorkspaceActivity>()

    @Test
    fun notificationCanActuallyBePosted() {
        val activity=compose.activity
        val instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        if(android.os.Build.VERSION.SDK_INT>=33){
            instrumentation.uiAutomation.grantRuntimePermission(activity.packageName,android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val manager=activity.getSystemService(android.app.NotificationManager::class.java)
        try {
            org.junit.Assert.assertTrue(com.coneale.tasks.cloud.WorkspaceReminders.canNotify(activity))
            com.coneale.tasks.cloud.WorkspaceReminders.testNotification(activity)
            compose.waitUntil(5000){manager.activeNotifications.any{it.tag=="coneale-test"}}
            org.junit.Assert.assertTrue(manager.activeNotifications.any{it.tag=="coneale-test"})
        } finally { manager.cancel("coneale-test",1) }
    }

    @Test
    fun launcherIsConealeWorkspace() {
        val activity = compose.activity
        org.junit.Assert.assertEquals("com.coneale.tasks", activity.packageName)
        val pm = activity.packageManager
        val launcher = pm.getLaunchIntentForPackage(activity.packageName)
        org.junit.Assert.assertEquals(WorkspaceActivity::class.java.name, launcher?.component?.className)
        org.junit.Assert.assertEquals("Coneale Tasks", pm.getApplicationLabel(activity.applicationInfo).toString())
        compose.onNodeWithText("Coneale Tasks").assertIsDisplayed()
        compose.onNodeWithText("Connect workspace").assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("HTTPS server URL")).assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("Device key")).assertIsDisplayed()
        org.junit.Assert.assertTrue(compose.onAllNodes(hasText("VerveDo")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun pairingConfigurationRejectsInvalidDeviceKey() {
        compose.onNodeWithText("Coneale Tasks").assertIsDisplayed()
        compose.onNodeWithText("Paste combined pairing configuration instead").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Pairing configuration"))
            .performTextInput("""{"version":1,"server":"https://example.invalid","token":"invalid-device-key"}""")
        compose.onNodeWithText("Connect", substring = false).performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Invalid device key.")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Invalid device key.").assertIsDisplayed()
    }

    @Test
    fun rawKeyOpensManualPairingWithoutLeakingCredential() {
        val key = "ct_" + "A".repeat(43)
        compose.onNodeWithText("Paste combined pairing configuration instead").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Pairing configuration")).performTextInput(key)
        compose.onNodeWithText("Connect", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("Device key detected. Enter your workspace URL to continue.").assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("HTTPS server URL")).assertIsDisplayed()
        org.junit.Assert.assertTrue(compose.onAllNodes(hasText("cannot be converted", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun malformedPairingDoesNotExposeInput() {
        compose.onNodeWithText("Paste combined pairing configuration instead").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Pairing configuration")).performTextInput("sensitive-invalid-configuration")
        compose.onNodeWithText("Connect", substring = false).performScrollTo().performClick()
        compose.onNodeWithText("Paste the full pairing configuration, or enter a server URL and device key.").assertIsDisplayed()
    }

    @Test
    fun connectionFormRejectsInvalidDeviceKey() {
        compose.onNodeWithText("Coneale Tasks").assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("HTTPS server URL"))
            .performTextInput("https://example.invalid")
        compose.onNode(hasSetTextAction() and hasText("Device key"))
            .performTextInput("invalid-device-key")
        compose.onNodeWithText("Connect", substring = false).performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Invalid device key.")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Invalid device key.").assertIsDisplayed()
    }
}
