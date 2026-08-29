package com.vocablearn.domain

/**
 * The small, offline avatar collection. Keys are persisted on the learner profile so a
 * learner's choice survives profile switches, backup, and device-to-device sync.
 */
data class LearnerAvatar(
    val key: String,
    val emoji: String,
)

/**
 * Marker keys for locally-picked avatar images. Persisted in `UserEntity.avatarSeed` as
 * `local:<fileName>` so no schema change is needed; `forSeed` falls back to a deterministic
 * emoji when the image file is absent (e.g. after backup restore or P2P sync — ponytail:
 * local image bytes are not backed up or synced, only the key).
 */
object LocalAvatar {
    const val PREFIX = "local:"

    fun key(fileName: String): String = PREFIX + fileName

    fun fileNameOf(seed: String): String? =
        seed.takeIf { it.startsWith(PREFIX) }
            ?.removePrefix(PREFIX)
            ?.takeIf { it.isNotBlank() }
}

object AvatarCatalog {
    val options: List<LearnerAvatar> = listOf(
        LearnerAvatar("fox", "🦊"),
        LearnerAvatar("panda", "🐼"),
        LearnerAvatar("owl", "🦉"),
        LearnerAvatar("tiger", "🐯"),
        LearnerAvatar("penguin", "🐧"),
        LearnerAvatar("lion", "🦁"),
        LearnerAvatar("frog", "🐸"),
        LearnerAvatar("monkey", "🐵"),
        LearnerAvatar("unicorn", "🦄"),
        LearnerAvatar("octopus", "🐙"),
        LearnerAvatar("eagle", "🦅"),
        LearnerAvatar("wolf", "🐺"),
    )

    fun contains(key: String): Boolean = options.any { it.key == key }

    /** Keeps legacy arbitrary seeds looking stable while new selections use explicit keys. */
    fun forSeed(seed: String): LearnerAvatar =
        options.firstOrNull { it.key == seed }
            ?: options[Math.floorMod(seed.hashCode(), options.size)]
}
