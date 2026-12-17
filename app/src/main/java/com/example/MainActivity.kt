package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.configureAppCheck
import com.example.ui.navigation.StudioBossApp
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.theme.StudioBossProTheme

class MainActivity : ComponentActivity() {

    private val studioContainer by lazy { StudioContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)
        studioContainer.billingManager.connectAndSync()

        enableEdgeToEdge()
        setContent {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.factory(
                    studioContainer.settingsRepository,
                    studioContainer.projectRepository
                )
            )
            val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
            val settingsLoaded by settingsViewModel.settingsLoaded.collectAsStateWithLifecycle()

            LaunchedEffect(settingsLoaded, settings.isProSubscriber) {
                if (settingsLoaded) {
                    studioContainer.adMobManager.initializeIfNeeded(settings.isProSubscriber)
                }
            }

            StudioBossProTheme(darkTheme = settings.isDarkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StudioBossApp(
                        container = studioContainer,
                        settingsViewModel = settingsViewModel
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        studioContainer.billingManager.connectAndSync()
    }

    override fun onDestroy() {
        if (isFinishing) {
            studioContainer.billingManager.destroy()
        }
        super.onDestroy()
    }
}
