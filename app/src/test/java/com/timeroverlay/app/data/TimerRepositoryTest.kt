package com.timeroverlay.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TimerRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `enforces free tier 1 app limit and unlocks unlimited with pro`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "test_prefs.preferences_pb") }
        )
        val repo = TimerRepository(dataStore)

        // 1st app allowed on free tier
        assertTrue(repo.setAppTimer("com.social.app", 1800L))
        assertEquals(mapOf("com.social.app" to 1800L), repo.state.first().trackedApps)

        // Editing the same 1st app is allowed on free tier
        assertTrue(repo.setAppTimer("com.social.app", 2700L))
        assertEquals(2700L, repo.state.first().trackedApps["com.social.app"])

        // 2nd app blocked on free tier
        assertFalse(repo.setAppTimer("com.video.app", 3600L))
        assertEquals(1, repo.state.first().trackedApps.size)

        // Unlocking Pro allows unlimited apps
        repo.setProUnlocked(true)
        assertTrue(repo.setAppTimer("com.video.app", 3600L))
        assertTrue(repo.setAppTimer("com.games.app", 900L))
        assertEquals(3, repo.state.first().trackedApps.size)
    }

    @Test
    fun `removing app frees slot on free tier`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "test_remove.preferences_pb") }
        )
        val repo = TimerRepository(dataStore)

        assertTrue(repo.setAppTimer("com.app.one", 1200L))
        assertFalse(repo.setAppTimer("com.app.two", 1200L))

        repo.removeAppTimer("com.app.one")
        assertTrue(repo.setAppTimer("com.app.two", 1200L))
        assertEquals(mapOf("com.app.two" to 1200L), repo.state.first().trackedApps)
    }

    @Test
    fun `persists overlay appearance settings with opacity clamping`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "test_settings.preferences_pb") }
        )
        val repo = TimerRepository(dataStore)

        repo.setOverlayCorner(OverlayCorner.BOTTOM_LEFT)
        repo.setPillSize(PillSize.LARGE)
        repo.setOverlayOpacity(0.1f) // clamped to 0.3f
        repo.setOvertimeBehavior(OvertimeBehavior.COUNT_NEGATIVE)

        val settings = repo.state.first().overlaySettings
        assertEquals(OverlayCorner.BOTTOM_LEFT, settings.corner)
        assertEquals(PillSize.LARGE, settings.pillSize)
        assertEquals(0.3f, settings.opacity, 0.001f)
        assertEquals(OvertimeBehavior.COUNT_NEGATIVE, settings.overtimeBehavior)
    }
}
