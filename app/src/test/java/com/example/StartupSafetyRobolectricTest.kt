package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.di.AppContainer
import com.example.firebase.FirebaseAvailability
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class StartupSafetyRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `firebase availability returns null safely when google-services is absent`() {
        val context = ApplicationProvider.getApplicationContext<Application>() as Context
        FirebaseApp.clearInstancesForTest()

        assertFalse(FirebaseAvailability.isInitialized(context))
        assertNull(FirebaseAvailability.authOrNull(context))
        assertNull(FirebaseAvailability.firestoreOrNull(context))

        val container = AppContainer(context)
        assertNull(container.firestore)
        assertNull(container.cloudSyncRepository)
    }

    @Test
    fun `main activity passes startup without firebase and renders home screen`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Hybrid Film Workstation").assertIsDisplayed()
    }
}
