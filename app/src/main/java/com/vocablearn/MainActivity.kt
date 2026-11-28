package com.vocablearn

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.vocablearn.ui.AppRoot
import com.vocablearn.ui.theme.VocabQuestTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_OPEN_DESTINATION = "open_destination"
        const val DEST_REVIEW = "review"

        fun openDestinationFromExtra(value: String?): String? =
            value?.takeIf { it == DEST_REVIEW }

        fun openDestinationFrom(intent: Intent?): String? =
            openDestinationFromExtra(intent?.getStringExtra(EXTRA_OPEN_DESTINATION))
    }

    private var pendingOpenDestination by mutableStateOf<String?>(null)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        // Edge-to-edge so the app fills the whole screen on phones and tablets (feature #1).
        installSplashScreen()
        super.onCreate(savedInstanceState)
        pendingOpenDestination = openDestinationFrom(intent)
        enableEdgeToEdge()
        setContent {
            VocabQuestTheme {
                val windowSizeClass = calculateWindowSizeClass(this)
                AppRoot(
                    windowSizeClass = windowSizeClass,
                    pendingOpenDestination = pendingOpenDestination,
                    onPendingOpenConsumed = { pendingOpenDestination = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingOpenDestination = openDestinationFrom(intent)
    }
}
