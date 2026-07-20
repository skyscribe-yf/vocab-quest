package com.vocablearn.data.repository

import com.vocablearn.data.local.UserDao
import com.vocablearn.data.local.UserEntity
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepository @Inject constructor(private val userDao: UserDao) {

    fun observeAll(): Flow<List<UserEntity>> = userDao.observeAll()

    fun observeUser(id: Long): Flow<UserEntity?> = userDao.observeById(id)

    suspend fun get(id: Long): UserEntity? = userDao.byId(id)

    suspend fun create(name: String, avatarSeed: String): Long =
        userDao.insert(UserEntity(name = name.trim(), avatarSeed = avatarSeed))

    suspend fun rename(id: Long, name: String, avatarSeed: String) {
        val u = userDao.byId(id) ?: return
        userDao.update(u.copy(name = name.trim(), avatarSeed = avatarSeed))
    }

    suspend fun delete(id: Long) = userDao.delete(id)

    suspend fun addXp(userId: Long, xp: Long) = userDao.addXp(userId, xp)

    /**
     * Update the streak for [userId] given today's epoch day. Consecutive days extend the
     * streak; a gap resets it to 1 (today counts) unless [tryConsumeStreakShield] consumes a
     * shield, in which case the streak survives the gap. Same-day re-entry is a no-op.
     */
    suspend fun touchStreak(
        userId: Long,
        todayDay: Int = todayEpochDay(),
        tryConsumeStreakShield: suspend () -> Boolean = { false },
    ): Int {
        val u = userDao.byId(userId) ?: return 0
        if (u.lastStreakDay == todayDay) return u.streakDays
        val newStreak = when {
            u.lastStreakDay == todayDay - 1 -> u.streakDays + 1
            u.lastStreakDay > 0 && u.lastStreakDay < todayDay - 1 && tryConsumeStreakShield() -> u.streakDays
            else -> 1
        }
        userDao.setStreak(userId, newStreak, todayDay)
        return newStreak
    }

    companion object {
        fun todayEpochDay(): Int = (System.currentTimeMillis() / 86_400_000L).toInt()

        /** A deterministic emoji avatar from a string seed — no image assets needed. */
        fun avatarFor(seed: String): String {
            val emojis = listOf("🦊", "🐼", "🦉", "🐯", "🐧", "🦁", "🐸", "🐵", "🦄", "🐙", "🦅", "🐺")
            val h = if (seed.isEmpty()) 0 else seed.hashCode()
            return emojis[((h % emojis.size) + emojis.size) % emojis.size]
        }
    }
}