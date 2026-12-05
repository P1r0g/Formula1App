package com.example.formula1app

import android.os.Bundle
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import com.example.formula1app.data.AppState
import com.example.formula1app.data.LocalAppState
import com.example.formula1app.data.StandingsViewModel
import com.example.formula1app.ui.Formula1AppTheme

class MainActivity : BaseActivity() {
    private val standingsViewModel: StandingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appState = sharedAppState ?: AppState(applicationContext).also { sharedAppState = it }
        enableEdgeToEdge()

        setContent {
            Formula1App(appState, standingsViewModel, this@MainActivity, onExit = { finish() })
        }
    }

    private companion object {
        var sharedAppState: AppState? = null
    }
}

@Composable
fun Formula1App(
    appState: AppState,
    standingsViewModel: StandingsViewModel,
    activityResultRegistryOwner: ActivityResultRegistryOwner,
    onExit: () -> Unit
) {
    LaunchedEffect(appState) { appState.observeUserSettings() }

    if (appState.settingsLoaded) {
        CompositionLocalProvider(
            LocalAppState provides appState,
            LocalActivityResultRegistryOwner provides activityResultRegistryOwner
        ) {
            Formula1AppTheme {
                AppNavigation(standingsViewModel, onExit)
            }
        }
    }
}
