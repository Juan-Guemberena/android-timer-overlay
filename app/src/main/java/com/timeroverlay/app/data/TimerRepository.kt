package com.timeroverlay.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.timerDataStore: DataStore<Preferences> by preferencesDataStore(name = "timer_overlay_prefs")

class TimerRepository(
    private val dataStore: DataStore<Preferences>
) {
    val state: Flow<AppTimerState> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toAppTimerState() }

    /**
     * Adds or updates a tracked app timer.
     * Returns false if the user is on the free tier and tries to add beyond FREE_TIER_MAX_APPS.
     */
    suspend fun setAppTimer(packageName: String, dailyLimitSeconds: Long): Boolean {
        val sanitizedLimit = dailyLimitSeconds.coerceAtLeast(60L)
        var allowed = false
        dataStore.edit { prefs ->
            val current = decodeTrackedApps(prefs[KEY_TRACKED_APPS])
            val isPro = prefs[KEY_IS_PRO] ?: false
            if (isPro || packageName in current || current.size < AppTimerState.FREE_TIER_MAX_APPS) {
                val updated = current.toMutableMap().apply {
                    put(packageName, sanitizedLimit)
                }
                prefs[KEY_TRACKED_APPS] = encodeTrackedApps(updated)
                allowed = true
            } else {
                allowed = false
            }
        }
        return allowed
    }

    suspend fun removeAppTimer(packageName: String) {
        dataStore.edit { prefs ->
            val updated = decodeTrackedApps(prefs[KEY_TRACKED_APPS]).toMutableMap()
            updated.remove(packageName)
            prefs[KEY_TRACKED_APPS] = encodeTrackedApps(updated)
        }
    }

    suspend fun setServiceEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SERVICE_ENABLED] = enabled
        }
    }

    suspend fun setProUnlocked(isPro: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_IS_PRO] = isPro
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setOverlayCorner(corner: OverlayCorner) {
        dataStore.edit { prefs ->
            prefs[KEY_OVERLAY_CORNER] = corner.name
        }
    }

    suspend fun setPillSize(size: PillSize) {
        dataStore.edit { prefs ->
            prefs[KEY_PILL_SIZE] = size.name
        }
    }

    suspend fun setOverlayOpacity(opacity: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_OVERLAY_OPACITY] = opacity.coerceIn(0.3f, 1.0f)
        }
    }

    suspend fun setOvertimeBehavior(behavior: OvertimeBehavior) {
        dataStore.edit { prefs ->
            prefs[KEY_OVERTIME_BEHAVIOR] = behavior.name
        }
    }

    private fun Preferences.toAppTimerState(): AppTimerState {
        return AppTimerState(
            trackedApps = decodeTrackedApps(this[KEY_TRACKED_APPS]),
            isServiceEnabled = this[KEY_SERVICE_ENABLED] ?: false,
            isPro = this[KEY_IS_PRO] ?: false,
            hasCompletedOnboarding = this[KEY_ONBOARDING_COMPLETED] ?: false,
            overlaySettings = OverlaySettings(
                corner = OverlayCorner.fromName(this[KEY_OVERLAY_CORNER]),
                pillSize = PillSize.fromName(this[KEY_PILL_SIZE]),
                opacity = (this[KEY_OVERLAY_OPACITY] ?: 0.85f).coerceIn(0.3f, 1.0f),
                overtimeBehavior = OvertimeBehavior.fromName(this[KEY_OVERTIME_BEHAVIOR])
            )
        )
    }

    companion object {
        private val KEY_TRACKED_APPS = stringPreferencesKey("tracked_apps_v1")
        private val KEY_SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
        private val KEY_IS_PRO = booleanPreferencesKey("is_pro_unlocked")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_OVERLAY_CORNER = stringPreferencesKey("overlay_corner")
        private val KEY_PILL_SIZE = stringPreferencesKey("pill_size")
        private val KEY_OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        private val KEY_OVERTIME_BEHAVIOR = stringPreferencesKey("overtime_behavior")

        internal fun encodeTrackedApps(map: Map<String, Long>): String {
            return map.entries.joinToString(separator = "\n") { (pkg, seconds) ->
                "${pkg.replace("\n", "").replace("=", "")}=$seconds"
            }
        }

        internal fun decodeTrackedApps(raw: String?): Map<String, Long> {
            if (raw.isNullOrBlank()) return emptyMap()
            val result = LinkedHashMap<String, Long>()
            for (line in raw.lineSequence()) {
                val sep = line.indexOf('=')
                if (sep <= 0) continue
                val pkg = line.substring(0, sep).trim()
                val seconds = line.substring(sep + 1).trim().toLongOrNull() ?: continue
                if (pkg.isNotEmpty() && seconds > 0L) {
                    result[pkg] = seconds
                }
            }
            return result
        }
    }
}
