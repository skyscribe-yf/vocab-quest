package com.vocablearn.data.p2p

import java.util.UUID

/** Helpers for stable sync identities used across family devices. */
object SyncIds {
    fun newUuid(): String = UUID.randomUUID().toString()

    fun user(localId: Long): String = "user:$localId"
    fun settings(localUserId: Long): String = "settings:$localUserId"
    fun settingsForUser(userSyncId: String): String = "settings:$userSyncId"
    fun builtinDeck(name: String): String = "builtin:deck:${name.trim().lowercase()}"
    fun builtinWord(text: String): String = "builtin:word:${text.trim().lowercase()}"
    fun deck(localId: Long): String = "deck:$localId"
    fun word(localId: Long): String = "word:$localId"
    fun raceCompletionKey(raceId: String, learnerSyncId: String): String =
        "race:$raceId:$learnerSyncId"
}
