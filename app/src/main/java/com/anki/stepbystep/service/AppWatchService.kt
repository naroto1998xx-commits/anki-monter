package com.anki.stepbystep.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.provider.Settings as AndroidSettings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import com.anki.stepbystep.data.db.AppDatabase
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.data.prefs.SettingsRepository
import com.anki.stepbystep.sched.StudyEngine
import com.anki.stepbystep.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Notices which app comes to the foreground and decides whether a card is due to appear on
 * top of it — "every 60 minutes while Instagram is open" and the rules around it.
 *
 * The service reads nothing but the package name of the window that just opened; screen
 * content is never inspected (`canRetrieveWindowContent` is false in the config).
 */
class AppWatchService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val gate = Mutex()
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var engine: StudyEngine
    private var lastPackage: String = ""
    private var lastHandledAt: Long = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        settingsRepo = SettingsRepository(this)
        engine = StudyEngine(this)
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString().orEmpty()
        if (packageName.isBlank()) return
        if (packageName == this.packageName) return

        val now = System.currentTimeMillis()
        // Apps fire several window events per screen; only the first one matters.
        if (packageName == lastPackage && now - lastHandledAt < DEBOUNCE_MS) return
        lastPackage = packageName
        lastHandledAt = now

        scope.launch { gate.withLock { evaluate(packageName, now) } }
    }

    private suspend fun evaluate(packageName: String, now: Long) {
        val settings = settingsRepo.current()
        if (!settings.overlayEnabled) return
        if (settings.selectedDeckId == Settings.NO_DECK) return
        if (!canDrawOverlay()) return
        if (OverlayServiceState.isRunning) return

        // An unfinished session takes priority: reopening the locked app brings the card back
        // immediately, whatever the interval says.
        if (settings.pendingCards > 0 &&
            settings.lockedPackage == packageName &&
            now < settings.lockedUntil
        ) {
            OverlayService.start(this, packageName, settings.pendingCards)
            return
        }

        if (!TimeUtils.isWithinWindow(settings.activeStartMinute, settings.activeEndMinute)) return

        val progress = engine.progressToday(settings)
        // Once the daily target is met the user is left alone for the rest of the day.
        if (progress.remaining <= 0) return

        val trigger = AppDatabase.get(this).triggerDao().byPackage(packageName) ?: return
        if (!trigger.enabled) return
        if (now - trigger.lastTriggeredAt < trigger.intervalMinutes * 60_000L) return

        // Even pacing: only release the cards that belong to the hours already reached, so a
        // goal of 10 over a 6-hour window arrives about two an hour instead of all at once.
        val allowedNow = if (settings.evenPacing) {
            TimeUtils.pacedQuota(settings.dailyGoal, settings.activeStartMinute, settings.activeEndMinute) -
                progress.reviewed
        } else {
            progress.remaining
        }
        if (allowedNow <= 0) return

        val batch = minOf(trigger.cardsPerTrigger, progress.remaining, allowedNow).coerceAtLeast(1)
        // Interrupting someone to tell them there is nothing to review is worse than staying
        // quiet, so confirm a card actually exists before opening the window.
        if (engine.nextBatch(batch, settings).cards.isEmpty()) return

        AppDatabase.get(this).triggerDao().markTriggered(packageName, now)
        settingsRepo.startPendingSession(batch, packageName)
        // Locking is opt-in twice: globally, and per watched app.
        if (settings.lockAppUntilAnswered && trigger.strict) {
            settingsRepo.lockApp(packageName, now + LOCK_WINDOW_MS)
        }
        OverlayService.start(this, packageName, batch)
    }

    private fun canDrawOverlay(): Boolean = AndroidSettings.canDrawOverlays(this)

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val DEBOUNCE_MS = 1_500L

        /** How long a triggered app stays locked while its cards are unanswered. */
        private const val LOCK_WINDOW_MS = 30 * 60 * 1000L

        @Volatile
        private var instance: AppWatchService? = null

        val isRunning: Boolean get() = instance != null

        /** Used by strict mode to close the watched app after a deliberate escape. */
        fun sendHome() {
            instance?.performGlobalAction(GLOBAL_ACTION_HOME)
        }

        /** Whether the user has switched this service on in Android's accessibility settings. */
        fun isEnabledInSystem(context: Context): Boolean {
            val expected = "${context.packageName}/${AppWatchService::class.java.name}"
            val enabled = AndroidSettings.Secure.getString(
                context.contentResolver,
                AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            if (enabled.isEmpty()) return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabled)
            for (entry in splitter) {
                if (entry.equals(expected, ignoreCase = true)) return true
            }
            return false
        }
    }
}

/** Tiny shared flag so the watcher does not stack a second session on top of a live one. */
object OverlayServiceState {
    @Volatile
    var isRunning: Boolean = false
}
