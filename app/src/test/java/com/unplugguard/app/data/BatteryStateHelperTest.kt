package com.unplugguard.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryStateHelperTest {

    @Test
    fun isPluggedIn_requiresNonZeroExtraPlugged() {
        assertFalse(BatteryStateHelper.isPluggedIn(0))
        assertTrue(BatteryStateHelper.isPluggedIn(1)) // AC
        assertTrue(BatteryStateHelper.isPluggedIn(2)) // USB
        assertTrue(BatteryStateHelper.isPluggedIn(4)) // WIRELESS
    }

    @Test
    fun batteryPercentage_handlesValidAndInvalidInputs() {
        assertEquals(85, BatteryStateHelper.batteryPercentage(85, 100))
        assertEquals(50, BatteryStateHelper.batteryPercentage(1, 2))
        assertEquals(0, BatteryStateHelper.batteryPercentage(-1, 100))
        assertEquals(0, BatteryStateHelper.batteryPercentage(50, 0))
    }
}
