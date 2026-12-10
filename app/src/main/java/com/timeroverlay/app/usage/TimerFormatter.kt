package com.timeroverlay.app.usage

import com.timeroverlay.app.data.OvertimeBehavior
import java.util.Locale
import kotlin.math.abs

enum class PillVisualState {
    NORMAL,
    WARNING,
    OVER_LIMIT
}

data class FormattedTimer(
    val text: String,
    val state: PillVisualState
)

object TimerFormatter {
    const val WARNING_THRESHOLD_SECONDS = 5L * 60L // 5 minutes

    fun formatRemaining(
        remainingSeconds: Long,
        overtimeBehavior: OvertimeBehavior
    ): FormattedTimer {
        val state = when {
            remainingSeconds <= 0L -> PillVisualState.OVER_LIMIT
            remainingSeconds <= WARNING_THRESHOLD_SECONDS -> PillVisualState.WARNING
            else -> PillVisualState.NORMAL
        }

        val text = when {
            remainingSeconds >= 3600L -> {
                val hours = remainingSeconds / 3600L
                val minutes = (remainingSeconds % 3600L) / 60L
                String.format(Locale.US, "%dh %02dm", hours, minutes)
            }
            remainingSeconds > 0L -> {
                val minutes = remainingSeconds / 60L
                val seconds = remainingSeconds % 60L
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
            remainingSeconds == 0L || overtimeBehavior == OvertimeBehavior.STOP_AT_ZERO -> {
                "00:00"
            }
            else -> {
                val absSeconds = abs(remainingSeconds)
                if (absSeconds >= 3600L) {
                    val hours = absSeconds / 3600L
                    val minutes = (absSeconds % 3600L) / 60L
                    String.format(Locale.US, "-%dh %02dm", hours, minutes)
                } else {
                    val minutes = absSeconds / 60L
                    val seconds = absSeconds % 60L
                    String.format(Locale.US, "-%02d:%02d", minutes, seconds)
                }
            }
        }

        return FormattedTimer(text = text, state = state)
    }

    fun formatDurationHuman(totalSeconds: Long): String {
        val safeSeconds = totalSeconds.coerceAtLeast(0L)
        val hours = safeSeconds / 3600L
        val minutes = (safeSeconds % 3600L) / 60L
        val seconds = safeSeconds % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            minutes > 0L -> "${minutes}m"
            else -> "${seconds}s"
        }
    }
}
