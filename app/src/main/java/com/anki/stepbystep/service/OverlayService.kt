package com.anki.stepbystep.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.anki.stepbystep.data.db.ReviewSource
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.data.prefs.SettingsRepository
import com.anki.stepbystep.ui.study.StudyController
import com.anki.stepbystep.ui.theme.OverlayTheme
import com.anki.stepbystep.util.AppInfo
import com.anki.stepbystep.util.CardSpeaker
import com.anki.stepbystep.util.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Owns a single overlay study session: it keeps the process alive with a foreground
 * notification, shows the card window, and tears everything down once the required cards are
 * answered (or the user takes the deliberate emergency exit).
 */
class OverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var settingsRepo: SettingsRepository
    private var window: OverlayWindow? = null
    private var controller: StudyController? = null
    private var speaker: CardSpeaker? = null
    private var triggerPackage: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settingsRepo = SettingsRepository(this)
        Notifications.ensureChannels(this)
        OverlayServiceState.isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val count = intent?.getIntExtra(EXTRA_COUNT, 1)?.coerceAtLeast(1) ?: 1
        triggerPackage = intent?.getStringExtra(EXTRA_APP).orEmpty()
        startForegroundCompat(count)

        if (window?.isShowing == true) return START_NOT_STICKY
        showSession(count)
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(remaining: Int) {
        val notification = Notifications.sessionNotification(this, remaining)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                Notifications.ID_SESSION,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(Notifications.ID_SESSION, notification)
        }
    }

    private fun showSession(count: Int) {
        val studyController = StudyController(
            context = this,
            scope = scope,
            source = ReviewSource.OVERLAY,
            triggerApp = triggerPackage,
            sessionLimit = count
        )
        controller = studyController
        speaker = CardSpeaker(this)

        val appLabel = AppInfo.labelFor(this, triggerPackage)
        val overlay = OverlayWindow(this) {
            // Back is only a way out when strict mode is off.
            scope.launch {
                val settings = settingsRepo.current()
                if (!settings.strictMode) finishSession(completed = false)
            }
        }
        window = overlay

        overlay.show {
            val appearance by settingsRepo.flow.collectAsState(initial = Settings())
            val darkCards = when (appearance.themeMode) {
                Settings.THEME_LIGHT -> false
                Settings.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }
            OverlayTheme(appearance.themeMode) {
                val state by studyController.state.collectAsState()
                OverlayContent(
                    state = state,
                    appLabel = appLabel,
                    onShowAnswer = studyController::showAnswer,
                    onAnswer = studyController::answer,
                    onTypedAnswerChange = studyController::onTypedAnswerChange,
                    onSnooze = studyController::snooze,
                    onSpeak = {
                        state.card?.let { card ->
                            speaker?.speak(if (state.answerShown) card.answerHtml else card.questionHtml)
                        }
                    },
                    onEmergencyExit = { escapeSession() },
                    onDone = { finishSession(completed = true) },
                    dark = darkCards
                )
            }
        }

        studyController.start()

        // A finished session closes itself; the user never has to dismiss anything.
        scope.launch {
            studyController.state.collect { state ->
                if (state.finished || state.noDeck) {
                    delay(if (state.noDeck) 1_200 else 900)
                    finishSession(completed = true)
                }
            }
        }
    }

    /**
     * The deliberate way out of a strict session: it is recorded, and the app that triggered
     * the card is locked for a few minutes so the escape is not a free pass.
     */
    private fun escapeSession() {
        controller?.recordBlock()
        scope.launch {
            val settings = settingsRepo.current()
            val locking = settings.lockAppUntilAnswered && triggerPackage.isNotBlank()
            if (locking) {
                settingsRepo.lockApp(
                    triggerPackage,
                    System.currentTimeMillis() + LOCK_AFTER_ESCAPE_MS
                )
            }
            AppWatchService.sendHome()
            // With locking off there is nothing to come back to, so the session ends here
            // instead of staying pending forever.
            finishSession(completed = !locking)
        }
    }

    private fun finishSession(completed: Boolean) {
        scope.launch {
            if (completed) settingsRepo.clearPendingSession()
            stopSelf()
        }
    }

    override fun onDestroy() {
        OverlayServiceState.isRunning = false
        window?.dismiss()
        window = null
        speaker?.release()
        speaker = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_APP = "trigger_app"
        private const val EXTRA_COUNT = "card_count"

        /** After an emergency exit the watched app stays locked for this long. */
        private const val LOCK_AFTER_ESCAPE_MS = 10 * 60 * 1000L

        fun start(context: Context, triggerPackage: String, cardCount: Int) {
            val intent = Intent(context, OverlayService::class.java)
                .putExtra(EXTRA_APP, triggerPackage)
                .putExtra(EXTRA_COUNT, cardCount)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
