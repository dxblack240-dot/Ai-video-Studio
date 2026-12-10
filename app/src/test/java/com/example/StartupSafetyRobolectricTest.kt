package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.di.AppContainer
import com.example.firebase.FirebaseAvailability
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tes ini harus lulus baik saat google-services.json TIDAK ada (build lokal)
 * maupun saat ada (CI yang memasang secret GOOGLE_SERVICES_JSON).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class StartupSafetyRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    /** True jika plugin google-services menghasilkan resource konfigurasi Firebase. */
    private fun hasFirebaseConfig(context: Context): Boolean =
        context.resources.getIdentifier("google_app_id", "string", context.packageName) != 0

    @Test
    fun `firebase availability is consistent with google-services presence`() {
        val context = ApplicationProvider.getApplicationContext<Application>() as Context
        FirebaseApp.clearInstancesForTest()

        val configured = hasFirebaseConfig(context)

        // Tidak boleh melempar exception dalam kondisi apa pun.
        assertEquals(configured, FirebaseAvailability.isInitialized(context))

        val auth = FirebaseAvailability.authOrNull(context)
        FirebaseAvailability.firestoreOrNull(context) // hanya memastikan tidak crash

        val container = AppContainer(context)
        if (configured) {
            assertNotNull(auth)
        } else {
            assertNull(auth)
            assertNull(FirebaseAvailability.firestoreOrNull(context))
            assertNull(container.firestore)
            assertNull(container.cloudSyncRepository)
        }
    }

    @Test
    fun `main activity passes startup and renders home screen`() {
        // Firebase Auth dapat memulai pemeriksaan sesi asinkron pada CI ketika
        // google-services.json dipasang. Tunggu sampai AuthScreen selesai memeriksa
        // sesi atau Home benar-benar dirender; satu waitForIdle() tidak menunggu
        // pekerjaan jaringan/credential yang berjalan di coroutine.
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithTag("auth_local_studio_button")
                .fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Hybrid Film Workstation")
                    .fetchSemanticsNodes().isNotEmpty()
        }

        // Jika Firebase terkonfigurasi dan belum login, lanjutkan ke mode studio
        // lokal setelah tombolnya tersedia.
        val authShown = composeRule.onAllNodesWithTag("auth_local_studio_button")
            .fetchSemanticsNodes().isNotEmpty()
        if (authShown) {
            composeRule.onNodeWithTag("auth_local_studio_button").performClick()
        }

        // Tunggu transisi navigasi dan komposisi Home selesai, bukan hanya idle
        // pada frame ketika tombol Auth baru saja ditekan.
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText("Hybrid Film Workstation")
                .fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("nav_home")
                    .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Hybrid Film Workstation").assertExists()
        composeRule.onNodeWithTag("nav_home").assertExists()
    }
}
