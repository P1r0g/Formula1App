package com.example.formula1app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.formula1app.screens.RegistrationScreen
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegistrationScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var registeredLogin: String? = null

    @Before
    fun openRegistration() {
        compose.setContent {
            MaterialTheme {
                RegistrationScreen(
                    onRegistrationComplete = { registeredLogin = it },
                    onSaveProfile = { _, _ -> error("An invalid form must not save a profile") },
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun showsRequiredErrorsForEmptyAndPartiallyFilledForm() {
        submit()

        assertErrorDisplayed(R.string.error_email_required)
        assertErrorDisplayed(R.string.error_login_required)
        assertErrorDisplayed(R.string.error_password_required)
        assertErrorDisplayed(R.string.error_confirmation_required)

        input("registration_email", "driver@example.com")
        input("registration_login", "f1_driver")
        submit()

        errorNode(R.string.error_email_required).assertDoesNotExist()
        errorNode(R.string.error_email_invalid).assertDoesNotExist()
        errorNode(R.string.error_login_required).assertDoesNotExist()
        errorNode(R.string.error_login_invalid).assertDoesNotExist()
        assertErrorDisplayed(R.string.error_password_required)
        assertErrorDisplayed(R.string.error_confirmation_required)
        compose.runOnIdle { assertNull(registeredLogin) }
    }

    @Test
    fun showsInvalidEmailErrorWhenOtherFieldsAreValid() {
        input("registration_email", "driver.example.com")
        input("registration_login", "f1_driver")
        input("registration_password", "LapTime42")
        input("registration_confirmation", "LapTime42")

        submit()

        assertErrorDisplayed(R.string.error_email_invalid)
        errorNode(R.string.error_login_required).assertDoesNotExist()
        errorNode(R.string.error_confirmation_required).assertDoesNotExist()
        errorNode(R.string.error_password_mismatch).assertDoesNotExist()
        compose.runOnIdle { assertNull(registeredLogin) }
    }

    private fun input(tag: String, value: String) {
        compose.onNodeWithTag(tag).performScrollTo().performTextInput(value)
    }

    private fun submit() {
        compose.onNodeWithText(text(R.string.register_action)).performScrollTo().performClick()
    }

    private fun assertErrorDisplayed(message: Int) {
        errorNode(message).performScrollTo().assertIsDisplayed()
    }

    private fun errorNode(message: Int) =
        compose.onNodeWithText(text(message), useUnmergedTree = true)

    private fun text(resource: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resource)
}
