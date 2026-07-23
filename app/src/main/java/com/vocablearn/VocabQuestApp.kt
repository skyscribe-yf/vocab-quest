package com.vocablearn

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.vocablearn.data.SettingsManager
import com.vocablearn.data.seed.SeedData
import com.vocablearn.data.work.ReminderScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class VocabQuestApp : Application(), Configuration.Provider {

    @Inject lateinit var seedData: SeedData
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var reminderScheduler: ReminderScheduler
    @Inject lateinit var settings: SettingsManager

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // Seed the starter library on first launch, and top it up on later launches if the
        // built-in corpus has grown since this install last ran. Idempotent either way.
        appScope.launch {
            seedData.ensureSeedLibrary()
            reminderScheduler.ensureChannel()
            if (settings.reminderEnabledNow()) {
                reminderScheduler.schedule(settings.reminderHourNow())
            }
        }
    }
}