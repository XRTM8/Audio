package com.otium.audio.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun isNewerVersion_handlesSemanticAndPrefixedVersions() {
        assertTrue(UpdateChecker.isNewerVersion("v8.2.0", "8.1.0"))
        assertTrue(UpdateChecker.isNewerVersion("9.0.0", "v8.1.0"))
        assertTrue(UpdateChecker.isNewerVersion("8.1.1", "8.1.0"))
        assertTrue(UpdateChecker.isNewerVersion("8.2.0-beta1", "8.1.0"))

        assertFalse(UpdateChecker.isNewerVersion("8.1.0", "8.1.0"))
        assertFalse(UpdateChecker.isNewerVersion("v8.1.0", "8.1.0"))
        assertFalse(UpdateChecker.isNewerVersion("8.0.9", "8.1.0"))
        assertFalse(UpdateChecker.isNewerVersion("", "8.1.0"))
    }
}
