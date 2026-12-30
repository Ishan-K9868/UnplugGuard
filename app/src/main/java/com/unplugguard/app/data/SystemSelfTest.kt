package com.unplugguard.app.data

enum class SelfTestSeverity {
    PASS,
    WARN,
    FAIL
}

enum class SelfTestFixAction {
    NONE,
    ENABLE_ZERO_GRACE,
    ENABLE_MAX_PROTECTION,
    FIX_BATTERY,
    FIX_FULL_SCREEN,
    FIX_NOTIFICATIONS,
    FIX_DND,
    FIX_ALARM_STREAM,
    OPEN_LOCK_SETTINGS,
    FIX_NOTIFICATION_ACCESS
}

data class SelfTestItem(
    val id: String,
    val title: String,
    val detail: String,
    val severity: SelfTestSeverity,
    val fixLabel: String = "Fix",
    val fixAction: SelfTestFixAction = SelfTestFixAction.NONE
)

data class SelfTestReport(
    val items: List<SelfTestItem>
) {
    val passCount: Int get() = items.count { it.severity == SelfTestSeverity.PASS }
    val warnCount: Int get() = items.count { it.severity == SelfTestSeverity.WARN }
    val failCount: Int get() = items.count { it.severity == SelfTestSeverity.FAIL }
    val totalCount: Int get() = items.size
    val allPassed: Boolean get() = failCount == 0 && warnCount == 0
    val hasFailures: Boolean get() = failCount > 0
}
