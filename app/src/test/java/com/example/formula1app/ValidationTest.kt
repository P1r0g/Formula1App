package com.example.formula1app

import com.example.formula1app.ui.Validation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidationTest {
    @Test
    fun rejectsBlankLoginAndLoginWithDisallowedCharacters() {
        assertEquals(R.string.error_login_required, Validation.loginError("   "))
        assertEquals(R.string.error_login_invalid, Validation.loginError("f1-driver"))
    }

    @Test
    fun acceptsValidLoginWithSurroundingSpaces() {
        assertNull(Validation.loginError("  f1_driver7  "))
    }
}
