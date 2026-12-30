package com.unplugguard.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeWordMatcherTest {

    @Test
    fun normalize_stripsWhitespaceCaseAndTrailingDotOrBang() {
        assertEquals("stolen", SafeWordMatcher.normalize("  STOLEN  "))
        assertEquals("stolen", SafeWordMatcher.normalize("Stolen!"))
        assertEquals("stolen", SafeWordMatcher.normalize("Stolen."))
        assertEquals("stolen", SafeWordMatcher.normalize("Stolen…"))
        assertEquals("stolen", SafeWordMatcher.normalize("stolen! . ! …"))
        assertEquals("stolen", SafeWordMatcher.normalize("\u200B\u200EStolen\uFEFF!"))
        assertEquals("red alert", SafeWordMatcher.normalize("  Red   \t  Alert! "))
        assertEquals("stolen?", SafeWordMatcher.normalize("Stolen?"))
        assertEquals("", SafeWordMatcher.normalize("  ...!!!…  "))
    }

    @Test
    fun matches_exactOnly_ignoresSentencesAndQuestionsAndBlankWord() {
        assertTrue(SafeWordMatcher.matches("stolen", "stolen"))
        assertTrue(SafeWordMatcher.matches("stolen", "Stolen"))
        assertTrue(SafeWordMatcher.matches("stolen", "  STOLEN!! "))
        assertTrue(SafeWordMatcher.matches("stolen", "\u200BStolen…"))
        assertTrue(SafeWordMatcher.matches("Stolen.", "stolen"))
        assertTrue(SafeWordMatcher.matches("red alert", "RED   alert."))

        assertFalse(SafeWordMatcher.matches("stolen", "my bat was stolen"))
        assertFalse(SafeWordMatcher.matches("stolen", "Stolen?"))
        assertFalse(SafeWordMatcher.matches("stolen", "stolen phone"))
        assertFalse(SafeWordMatcher.matches("", "stolen"))
        assertFalse(SafeWordMatcher.matches("  ", "  "))
    }

    @Test
    fun isFresh_ignoresStaleNotificationsAndFailsClosed() {
        val connected = 100_000L
        assertFalse(SafeWordMatcher.isFresh(90_000L, connected))
        assertTrue(SafeWordMatcher.isFresh(96_000L, connected, nowMs = 100_000L)) // within 5s slack
        assertTrue(SafeWordMatcher.isFresh(105_000L, connected, nowMs = 110_000L))
        assertFalse(SafeWordMatcher.isFresh(0L, connected))
        assertFalse(SafeWordMatcher.isFresh(105_000L, 0L)) // fail closed when listener not connected
        assertFalse(SafeWordMatcher.isFresh(105_000L, -1L)) // fail closed on invalid watermark
        assertFalse(SafeWordMatcher.isFresh(105_000L, connected, nowMs = 230_000L, maxAgeMs = 120_000L))
        assertTrue(SafeWordMatcher.isFresh(105_000L, connected, nowMs = 225_000L, maxAgeMs = 120_000L))
    }

    @Test
    fun dedupeTracker_blocksRepostsAndBoundsMemory() {
        val tracker = SafeWordDedupeTracker(maxEntries = 2)
        assertTrue(tracker.markIfNew("k1", 1000L, "Stolen"))
        assertFalse(tracker.markIfNew("k1", 1000L, "stolen!")) // same normalized message
        assertTrue(tracker.markIfNew("k1", 2000L, "stolen"))   // newer message timestamp
        assertTrue(tracker.markIfNew("k2", 3000L, "stolen"))   // evicts oldest (k1, 1000)
        assertTrue(tracker.markIfNew("k1", 1000L, "stolen"))   // evicted -> accepted again
    }

    @Test
    fun dedupeTracker_nonMessagingCooldownBlocksRapidReposts() {
        val tracker = SafeWordDedupeTracker(maxEntries = 10)
        assertTrue(tracker.allowNonMessagingTrigger("sms:1", "Stolen!", nowMs = 10_000L, cooldownMs = 4_000L))
        assertFalse(tracker.allowNonMessagingTrigger("sms:1", "stolen.", nowMs = 12_500L, cooldownMs = 4_000L))
        assertTrue(tracker.allowNonMessagingTrigger("sms:1", "stolen", nowMs = 14_000L, cooldownMs = 4_000L))
        assertTrue(tracker.allowNonMessagingTrigger("sms:2", "stolen", nowMs = 14_500L, cooldownMs = 4_000L))
        tracker.clear()
        assertTrue(tracker.allowNonMessagingTrigger("sms:1", "stolen", nowMs = 14_600L, cooldownMs = 4_000L))
    }
}
