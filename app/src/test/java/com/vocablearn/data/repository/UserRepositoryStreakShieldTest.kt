package com.vocablearn.data.repository

import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.UserEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserRepositoryStreakShieldTest {

    @Test
    fun `touchStreak gap with shield preserves streak and reports consumed`() = runTest {
        val userDao = mockk<UserDao>()
        coEvery { userDao.byId(USER_ID) } returns
            UserEntity(id = USER_ID, name = "Kid", avatarSeed = "seed", streakDays = 5, lastStreakDay = TODAY - 2)
        coEvery { userDao.setStreak(USER_ID, any(), any()) } returns Unit
        val repository = UserRepository(
            userDao = userDao,
            learnerSettingsDao = mockk(relaxed = true),
            learnerEventDao = mockk(relaxed = true),
            identityStore = mockk(relaxed = true),
        )
        var shieldConsumed = false

        val newStreak = repository.touchStreak(USER_ID, TODAY) {
            shieldConsumed = true
            true
        }

        assertEquals(5, newStreak)
        assertTrue(shieldConsumed)
        coVerify(exactly = 1) { userDao.setStreak(USER_ID, 5, TODAY) }
    }

    @Test
    fun `touchStreak first play with shield does not consume shield and starts streak at one`() = runTest {
        val userDao = mockk<UserDao>()
        coEvery { userDao.byId(USER_ID) } returns
            UserEntity(id = USER_ID, name = "Kid", avatarSeed = "seed", streakDays = 0, lastStreakDay = 0)
        coEvery { userDao.setStreak(USER_ID, any(), any()) } returns Unit
        val repository = UserRepository(
            userDao = userDao,
            learnerSettingsDao = mockk(relaxed = true),
            learnerEventDao = mockk(relaxed = true),
            identityStore = mockk(relaxed = true),
        )
        var shieldQueried = false

        val newStreak = repository.touchStreak(USER_ID, TODAY) {
            shieldQueried = true
            true
        }

        assertEquals(1, newStreak)
        assertFalse(shieldQueried)
        coVerify(exactly = 1) { userDao.setStreak(USER_ID, 1, TODAY) }
    }

    @Test
    fun `touchStreak gap without shield resets streak to one`() = runTest {
        val userDao = mockk<UserDao>()
        coEvery { userDao.byId(USER_ID) } returns
            UserEntity(id = USER_ID, name = "Kid", avatarSeed = "seed", streakDays = 5, lastStreakDay = TODAY - 2)
        coEvery { userDao.setStreak(USER_ID, any(), any()) } returns Unit
        val repository = UserRepository(
            userDao = userDao,
            learnerSettingsDao = mockk(relaxed = true),
            learnerEventDao = mockk(relaxed = true),
            identityStore = mockk(relaxed = true),
        )

        val newStreak = repository.touchStreak(USER_ID, TODAY) { false }

        assertEquals(1, newStreak)
        coVerify(exactly = 1) { userDao.setStreak(USER_ID, 1, TODAY) }
    }

    @Test
    fun `touchStreak on consecutive day extends streak without consulting shield`() = runTest {
        val userDao = mockk<UserDao>()
        coEvery { userDao.byId(USER_ID) } returns
            UserEntity(id = USER_ID, name = "Kid", avatarSeed = "seed", streakDays = 5, lastStreakDay = TODAY - 1)
        coEvery { userDao.setStreak(USER_ID, any(), any()) } returns Unit
        val repository = UserRepository(
            userDao = userDao,
            learnerSettingsDao = mockk(relaxed = true),
            learnerEventDao = mockk(relaxed = true),
            identityStore = mockk(relaxed = true),
        )
        var shieldQueried = false

        val newStreak = repository.touchStreak(USER_ID, TODAY) {
            shieldQueried = true
            false
        }

        assertEquals(6, newStreak)
        assertFalse(shieldQueried)
        coVerify(exactly = 1) { userDao.setStreak(USER_ID, 6, TODAY) }
    }

    private companion object {
        const val USER_ID = 7L
        const val TODAY = 20_000
    }
}
