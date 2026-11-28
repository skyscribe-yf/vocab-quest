package com.vocablearn.ui.backup

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vocablearn.R
import com.vocablearn.data.backup.BackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class BackupUiState(
    val busy: Boolean = false,
    val message: String = "",
    val lastExportFile: File? = null,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupRepo: BackupRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    fun export(context: Context) {
        _state.value = _state.value.copy(busy = true, message = "")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = backupRepo.export()
                val backupsDir = File(context.filesDir, "backups").apply { mkdirs() }
                val file = File(backupsDir, "vocab_quest_backup_${System.currentTimeMillis()}.json")
                file.writeText(json)
                _state.value = BackupUiState(
                    busy = false,
                    message = appContext.getString(R.string.msg_exported_to, file.name),
                    lastExportFile = file,
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    busy = false,
                    message = appContext.getString(R.string.msg_export_failed, e.message.orEmpty()),
                )
            }
        }
    }

    fun restoreFromFile(uri: android.net.Uri, context: Context) {
        _state.value = _state.value.copy(busy = true, message = "")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.use { it.reader().readText() }
                    ?: throw IllegalStateException(appContext.getString(R.string.err_cannot_open_file))
                val summary = backupRepo.restore(text)
                _state.value = _state.value.copy(
                    busy = false,
                    message = appContext.getString(
                        R.string.msg_restored_summary,
                        summary.userCount,
                        summary.wordCount,
                        summary.progressCount,
                    ),
                    lastExportFile = null,
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    busy = false,
                    message = appContext.getString(R.string.msg_restore_failed, e.message.orEmpty()),
                )
            }
        }
    }
}
