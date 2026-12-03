package com.anki.stepbystep

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.anki.stepbystep.ui.AppNav
import com.anki.stepbystep.ui.MainViewModel
import com.anki.stepbystep.ui.theme.AnkiStepTheme
import com.anki.stepbystep.work.WorkScheduler

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var startOnStudy = mutableStateOf(false)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        WorkScheduler.ensureScheduled(this)
        handleIntent(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val settings by viewModel.settings.collectAsState()
            AnkiStepTheme(themeMode = settings.themeMode) {
                // The interface is written in Arabic, so it is laid out right-to-left
                // regardless of the device's system language.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AppNav(viewModel = viewModel, startOnStudy = startOnStudy.value)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshHome()
    }

    /** Handles "open with" on a .apkg file and the widget's study shortcut. */
    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data?.let(viewModel::importApkg)
            ACTION_STUDY -> startOnStudy.value = true
        }
    }

    companion object {
        const val ACTION_STUDY = "com.anki.stepbystep.action.STUDY"
    }
}
