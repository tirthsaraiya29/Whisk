package com.whisk.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerUtilsTest {

    @Test
    fun testSemVerComparisonCases() {
        // 1.2.6 vs 2.0.0
        assertTrue(SemVerUtils.isUpdateAvailable("2.0.0", "1.2.6"))
        assertTrue(SemVerUtils.compareSemVer("1.2.6", "2.0.0") < 0)

        // v2.0.0 vs 2.0.0
        assertEquals(0, SemVerUtils.compareSemVer("v2.0.0", "2.0.0"))
        assertFalse(SemVerUtils.isUpdateAvailable("v2.0.0", "2.0.0"))

        // 2.0.1 vs 2.0.0
        assertTrue(SemVerUtils.isUpdateAvailable("2.0.1", "2.0.0"))
        assertTrue(SemVerUtils.compareSemVer("2.0.1", "2.0.0") > 0)

        // 2.1.0-beta1 vs 2.1.0
        assertTrue(SemVerUtils.compareSemVer("2.1.0-beta1", "2.1.0") < 0)
        assertFalse(SemVerUtils.isUpdateAvailable("2.1.0-beta1", "2.1.0"))
        assertTrue(SemVerUtils.isUpdateAvailable("2.1.0", "2.1.0-beta1"))
    }

    @Test
    fun testPreReleaseComparisons() {
        assertTrue(SemVerUtils.compareSemVer("2.1.0-beta2", "2.1.0-beta1") > 0)
        assertEquals(0, SemVerUtils.compareSemVer("v3.0.0-rc1", "3.0.0-rc1"))
    }
}
