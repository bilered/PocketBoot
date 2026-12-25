package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiBootSpaceCheckerTest {

    @Test
    fun assessSpace_reportsOkLowAndInsufficient() {
        val gb = 1024L * 1024L * 1024L
        val ok = MultiBootSpaceChecker.assessSpace(4L * gb, 6L * gb)
        assertEquals(MultiBootSpaceStatus.OK, ok.status)
        assertFalse(ok.shouldWarn)

        val low = MultiBootSpaceChecker.assessSpace(4L * gb, 4L * gb + 32L * 1024L * 1024L)
        assertEquals(MultiBootSpaceStatus.LOW, low.status)
        assertTrue(low.shouldWarn)

        val bad = MultiBootSpaceChecker.assessSpace(6L * gb, 2L * gb)
        assertEquals(MultiBootSpaceStatus.INSUFFICIENT, bad.status)
        assertTrue(bad.shouldWarn)
        assertTrue(bad.message.contains("only has"))
    }
}
