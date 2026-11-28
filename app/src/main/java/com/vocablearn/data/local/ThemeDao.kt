package com.vocablearn.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ThemeDao {
    @Query("SELECT * FROM user_theme_prefs WHERE userId = :userId")
    fun observe(userId: Long): Flow<UserThemePrefsEntity?>

    @Query("SELECT * FROM user_theme_prefs WHERE userId = :userId")
    suspend fun get(userId: Long): UserThemePrefsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(prefs: UserThemePrefsEntity)

    @Query("SELECT * FROM user_theme_prefs ORDER BY userId ASC")
    suspend fun all(): List<UserThemePrefsEntity>

    @Query("DELETE FROM user_theme_prefs")
    suspend fun deleteAll()
}
