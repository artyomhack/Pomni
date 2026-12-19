package com.pomni.app.ui.description

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.ui.theme.PomniTheme
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DescriptionEditorPermissionTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `denied microphone permission shows error and settings button`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
        composeRule.setContent {
            PomniTheme {
                DescriptionEditorDialog(
                    initialBlocks = listOf(DescriptionBlock.Paragraph("")),
                    onDismiss = {},
                    onSave = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_voice_record").performClick()
        composeRule.waitForIdle()

        val request = Shadows.shadowOf(composeRule.activity).lastRequestedPermission
        assertNotNull(request)
        composeRule.runOnUiThread {
            composeRule.activity.onRequestPermissionsResult(
                request!!.requestCode,
                request.requestedPermissions,
                intArrayOf(PackageManager.PERMISSION_DENIED),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_voice_permission_error").assertExists()
        composeRule.onNodeWithTag("description_voice_settings").assertExists()
    }
}
