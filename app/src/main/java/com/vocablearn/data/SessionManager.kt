package com.vocablearn.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Holds the currently-active learner id so multiple users can share one install. */
private val Context.sessionStore: DataStore<Preferences> by preferencesDataStore(name = "session")

class SessionManager(private val context: Context) {
    private val key = longPreferencesKey("current_user_id")

    val currentUserId: Flow<Long?> = context.sessionStore.data.map { it[key] }

    suspend fun setCurrentUser(id: Long) {
        context.sessionStore.edit { it[key] = id }
    }

    suspend fun clear() {
        context.sessionStore.edit { it.remove(key) }
    }
}