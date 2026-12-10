package com.timeroverlay.app.data

enum class OverlayCorner(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    TOP_CUTOUT_LEFT("Left of Camera"),
    TOP_CUTOUT_RIGHT("Right of Camera"),
    TOP_CENTER("Top Center"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_RIGHT("Bottom Right");

    companion object {
        fun fromName(name: String?): OverlayCorner =
            entries.firstOrNull { it.name == name } ?: TOP_RIGHT
    }
}

enum class PillSize(val label: String, val textSizeSp: Float, val horizontalPaddingDp: Int, val verticalPaddingDp: Int) {
    SMALL("Small", 12f, 8, 4),
    MEDIUM("Medium", 14f, 10, 5),
    LARGE("Large", 16f, 12, 6);

    companion object {
        fun fromName(name: String?): PillSize =
            entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

enum class OvertimeBehavior(val label: String) {
    STOP_AT_ZERO("Stop at 00:00"),
    COUNT_NEGATIVE("Count negative overtime");

    companion object {
        fun fromName(name: String?): OvertimeBehavior =
            entries.firstOrNull { it.name == name } ?: STOP_AT_ZERO
    }
}

data class OverlaySettings(
    val corner: OverlayCorner = OverlayCorner.TOP_RIGHT,
    val pillSize: PillSize = PillSize.MEDIUM,
    val opacity: Float = 0.85f,
    val overtimeBehavior: OvertimeBehavior = OvertimeBehavior.STOP_AT_ZERO
)

data class AppTimerState(
    val trackedApps: Map<String, Long> = emptyMap(), // packageName -> dailyLimitSeconds
    val isServiceEnabled: Boolean = false,
    val isPro: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val overlaySettings: OverlaySettings = OverlaySettings()
) {
    fun canAddOrEdit(packageName: String): Boolean {
        if (isPro) return true
        if (packageName in trackedApps) return true
        return trackedApps.size < FREE_TIER_MAX_APPS
    }

    fun isFreeTierLimitReached(packageName: String? = null): Boolean {
        if (isPro) return false
        if (packageName != null && packageName in trackedApps) return false
        return trackedApps.size >= FREE_TIER_MAX_APPS
    }

    companion object {
        const val FREE_TIER_MAX_APPS = 1
    }
}
