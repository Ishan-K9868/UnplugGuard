package com.unplugguard.app.data

import java.util.Locale

/**
 * Pure-Kotlin matcher and deduplicator for remote safe-word notification triggers.
 *
 * Matching rules:
 * - Case-insensitive
 * - Strips zero-width/bidi format chars (\u200B-\u200F, \uFEFF)
 * - Trims leading/trailing whitespace and collapses internal whitespace runs
 * - Strips trailing '.', '!', and '…' (so "Stolen!" / "Stolen." / "Stolen…" match in panic mode)
 * - Keeps '?' and multi-word sentences non-matching (exact word/phrase only)
 */
object SafeWordMatcher {

    private val INVISIBLE_CHARS = Regex("[\u200B-\u200F\uFEFF]")
    private val WHITESPACE_RUN = Regex("\\s+")

    fun normalize(raw: String): String {
        var text = raw.replace(INVISIBLE_CHARS, "").trim()
        while (text.isNotEmpty() && (text.last() == '.' || text.last() == '!' || text.last() == '…')) {
            text = text.dropLast(1).trimEnd()
        }
        return text.replace(WHITESPACE_RUN, " ").lowercase(Locale.ROOT)
    }

    fun isConfigured(safeWord: String): Boolean = normalize(safeWord).isNotEmpty()

    fun matches(safeWord: String, messageText: String): Boolean {
        val target = normalize(safeWord)
        if (target.isEmpty()) return false
        return normalize(messageText) == target
    }

    /**
     * Fails closed when not connected/armed yet, rejects messages older than the
     * listener/arm watermark (with small clock jitter slack), and caps absolute message age.
     */
    fun isFresh(
        messageTimestampMs: Long,
        minTimestampWatermarkMs: Long,
        nowMs: Long = messageTimestampMs,
        slackMs: Long = 5_000L,
        maxAgeMs: Long = 120_000L
    ): Boolean {
        if (minTimestampWatermarkMs <= 0L) return false
        if (messageTimestampMs <= 0L) return false
        if (messageTimestampMs < minTimestampWatermarkMs - slackMs) return false
        if (nowMs > 0L && nowMs - messageTimestampMs > maxAgeMs) return false
        return true
    }
}

/**
 * Bounded LRU-style deduplicator so updated, grouped, or reposted notifications
 * cannot re-trigger the alarm after the user disarms.
 */
class SafeWordDedupeTracker(private val maxEntries: Int = 200) {
    private val seen = LinkedHashMap<String, Unit>(maxEntries, 0.75f, true)
    private val lastNonMessagingTriggerMs = LinkedHashMap<String, Long>(64, 0.75f, true)

    @Synchronized
    fun markIfNew(notificationKey: String, messageTimestampMs: Long, rawMessageText: String): Boolean {
        val signature = "$notificationKey|$messageTimestampMs|${SafeWordMatcher.normalize(rawMessageText)}"
        if (seen.containsKey(signature)) {
            return false
        }
        seen[signature] = Unit
        while (seen.size > maxEntries) {
            val oldest = seen.entries.iterator()
            if (oldest.hasNext()) {
                oldest.next()
                oldest.remove()
            }
        }
        return true
    }

    /**
     * Additional short cooldown for non-MessagingStyle reposts where sbn.postTime refreshes.
     */
    @Synchronized
    fun allowNonMessagingTrigger(
        notificationKey: String,
        rawMessageText: String,
        nowMs: Long,
        cooldownMs: Long = 4_000L
    ): Boolean {
        val key = "$notificationKey|${SafeWordMatcher.normalize(rawMessageText)}"
        val previous = lastNonMessagingTriggerMs[key]
        if (previous != null && nowMs - previous < cooldownMs) {
            return false
        }
        lastNonMessagingTriggerMs[key] = nowMs
        while (lastNonMessagingTriggerMs.size > 64) {
            val oldest = lastNonMessagingTriggerMs.entries.iterator()
            if (oldest.hasNext()) {
                oldest.next()
                oldest.remove()
            }
        }
        return true
    }

    @Synchronized
    fun clear() {
        seen.clear()
        lastNonMessagingTriggerMs.clear()
    }
}
