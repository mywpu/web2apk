package com.example

import com.example.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun versionComparisonHandlesSemverAndTags() {
        assertTrue(UpdateChecker.isNewerVersion("v2.1.0", "2.0.0"))
        assertTrue(UpdateChecker.isNewerVersion("v2.0.1", "2.0.0"))
        assertTrue(UpdateChecker.isNewerVersion("v2.0.10", "2.0.2"))
        assertTrue(UpdateChecker.isNewerVersion("3.0", "2.9.9"))
        assertFalse(UpdateChecker.isNewerVersion("v2.0.0", "2.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("2.0.0", "v2.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("v1.9.9", "2.0.0"))
        assertFalse(UpdateChecker.isNewerVersion("v2.0.0-beta1", "2.0.0"))
    }

    @Test
    fun normalizeVersionStripsPrefixAndSuffix() {
        assertEquals("2.1.0", UpdateChecker.normalizeVersion("v2.1.0"))
        assertEquals("2.1.0", UpdateChecker.normalizeVersion("V2.1.0-rc1"))
        assertEquals("1.0.5", UpdateChecker.normalizeVersion("1.0.5+42"))
    }
}
