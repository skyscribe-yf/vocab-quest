package com.vocablearn.data.repository

import com.vocablearn.data.local.IslandProgressEntity
import com.vocablearn.data.local.ThemeDao
import com.vocablearn.data.local.TrailDao
import com.vocablearn.data.local.UserThemePrefsEntity
import com.vocablearn.domain.theme.AppThemeId
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeRepositoryTest {

    @Test
    fun equipRejectsLockedTheme() = runTest {
        val themeDao = mockk<ThemeDao>(relaxed = true)
        val trailDao = mockk<TrailDao>()
        every { trailDao.observeIslandProgress(USER) } returns flowOf(emptyList())
        coEvery { trailDao.islandProgressForUser(USER) } returns emptyList()

        val repo = ThemeRepository(themeDao, trailDao)
        assertFalse(repo.equip(USER, AppThemeId.EMBER))
        coVerify(exactly = 0) { themeDao.upsert(any()) }
    }

    @Test
    fun equipWritesWhenUnlocked() = runTest {
        val themeDao = mockk<ThemeDao>(relaxed = true)
        val trailDao = mockk<TrailDao>()
        coEvery { trailDao.islandProgressForUser(USER) } returns listOf(
            IslandProgressEntity(userId = USER, islandId = "definition_dock", totalStars = 6),
        )
        val slot = slot<UserThemePrefsEntity>()
        coEvery { themeDao.upsert(capture(slot)) } returns Unit

        val repo = ThemeRepository(themeDao, trailDao)
        assertTrue(repo.equip(USER, AppThemeId.EMBER))
        assertEquals("ember", slot.captured.themeKey)
    }

    @Test
    fun observeClampsLockedEquippedTheme() = runTest {
        val themeDao = mockk<ThemeDao>()
        val trailDao = mockk<TrailDao>()
        every { themeDao.observe(USER) } returns flowOf(
            UserThemePrefsEntity(userId = USER, themeKey = "ember"),
        )
        every { trailDao.observeIslandProgress(USER) } returns flowOf(emptyList())

        val repo = ThemeRepository(themeDao, trailDao)
        val state = repo.observeThemeState(USER).first()
        assertEquals(AppThemeId.SUNRISE, state.equipped)
    }

    private companion object {
        const val USER = 9L
    }
}
