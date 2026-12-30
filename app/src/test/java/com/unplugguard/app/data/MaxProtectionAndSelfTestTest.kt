package com.unplugguard.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaxProtectionAndSelfTestTest {

    @Test
    fun maxProtection_effectiveEnforcesStrictRules() {
        val weak = GuardSettings(
            graceSec = 5,
            strobe = false,
            vibrate = false,
            autoArmOnScreenOff = false,
            rearmOnPlugIn = false,
            disarmOnReplug = true,
            maxProtection = true
        )
        val effective = weak.effective()
        assertEquals(0, effective.graceSec)
        assertTrue(effective.strobe)
        assertTrue(effective.vibrate)
        assertTrue(effective.autoArmOnScreenOff)
        assertTrue(effective.rearmOnPlugIn)
        assertFalse(effective.disarmOnReplug)
        assertTrue(effective.maxProtection)
    }

    @Test
    fun maxProtectionOff_preservesCustomRules() {
        val custom = GuardSettings(
            graceSec = 3,
            strobe = false,
            vibrate = true,
            autoArmOnScreenOff = false,
            rearmOnPlugIn = true,
            disarmOnReplug = true,
            maxProtection = false
        )
        assertEquals(custom, custom.effective())
    }

    @Test
    fun selfTestReport_countsSeveritiesAccurately() {
        val report = SelfTestReport(
            items = listOf(
                SelfTestItem("a", "A", "ok", SelfTestSeverity.PASS),
                SelfTestItem("b", "B", "ok", SelfTestSeverity.PASS),
                SelfTestItem("c", "C", "warn", SelfTestSeverity.WARN),
                SelfTestItem("d", "D", "fail", SelfTestSeverity.FAIL)
            )
        )
        assertEquals(4, report.totalCount)
        assertEquals(2, report.passCount)
        assertEquals(1, report.warnCount)
        assertEquals(1, report.failCount)
        assertFalse(report.allPassed)
        assertTrue(report.hasFailures)

        val allPass = SelfTestReport(listOf(SelfTestItem("a", "A", "ok", SelfTestSeverity.PASS)))
        assertTrue(allPass.allPassed)
        assertFalse(allPass.hasFailures)
    }
}
