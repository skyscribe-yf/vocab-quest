package com.vocablearn.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores locally-picked avatar images inside app-private storage. The returned file name is
 * what gets persisted (as `local:<fileName>` on the learner profile); the bytes never leave
 * the device (ponytail: not included in backup snapshots or P2P sync).
 */
@Singleton
class AvatarImageStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val dir: File = File(context.filesDir, "avatars").apply { mkdirs() }

    /** Copies [uri] into internal storage; returns the new file name, or null on failure. */
    suspend fun saveFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        val fileName = UUID.randomUUID().toString() + ".img"
        val out = File(dir, fileName)
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
        }.getOrNull() != null
        if (ok && out.length() > 0L) {
            fileName
        } else {
            out.delete()
            null
        }
    }

    fun fileOf(fileName: String): File = File(dir, fileName)

    fun delete(fileName: String) {
        if (fileName.isBlank()) return
        File(dir, fileName).delete()
    }
}
