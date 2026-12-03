package com.anki.stepbystep.ui.study

import android.content.Context
import com.anki.stepbystep.data.db.CardEntity
import com.anki.stepbystep.data.db.Rating
import com.anki.stepbystep.data.db.ReviewSource
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.data.prefs.SettingsRepository
import com.anki.stepbystep.sched.StudyEngine
import com.anki.stepbystep.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Drives one study session, whether it runs inside the app or in the overlay above another
 * app. Keeping a single controller means the restrictions (minimum reading time, typing
 * check, limited postponing) behave identically in both places.
 */
class StudyController(
    context: Context,
    private val scope: CoroutineScope,
    private val source: Int = ReviewSource.IN_APP,
    private val triggerApp: String = "",
    /** How many cards this session must deliver. In-app sessions pass a large number. */
    private val sessionLimit: Int = 30
) {

    private val appContext = context.applicationContext
    private val engine = StudyEngine(appContext)
    private val settingsRepo = SettingsRepository(appContext)

    data class State(
        val loading: Boolean = true,
        val card: CardEntity? = null,
        val answerShown: Boolean = false,
        val settings: Settings = Settings(),
        val reviewedToday: Int = 0,
        val goal: Int = 0,
        val availableTotal: Int = 0,
        val neverShownTotal: Int = 0,
        val skipsLeft: Int = 0,
        val answeredInSession: Int = 0,
        val sessionTarget: Int = 0,
        /** Wall-clock time before which the answer stays hidden. */
        val revealAllowedAt: Long = 0,
        val typedAnswer: String = "",
        val typingWrong: Boolean = false,
        val finished: Boolean = false,
        val outsideWindow: Boolean = false,
        val noDeck: Boolean = false,
        val message: String? = null,
        val buttonLabels: List<String> = emptyList()
    ) {
        val canReveal: Boolean get() = System.currentTimeMillis() >= revealAllowedAt
        val sessionRemaining: Int get() = (sessionTarget - answeredInSession).coerceAtLeast(0)
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var queue: MutableList<CardEntity> = mutableListOf()
    private var shownAt: Long = 0L

    fun start() {
        scope.launch { load(initial = true) }
    }

    private suspend fun load(initial: Boolean) {
        val settings = settingsRepo.current()
        if (settings.selectedDeckId == Settings.NO_DECK) {
            _state.value = _state.value.copy(loading = false, noDeck = true, settings = settings)
            return
        }

        val progress = engine.progressToday(settings)
        val batch = engine.nextBatch(sessionLimit, settings)
        queue = batch.cards.toMutableList()

        val target = if (initial) minOf(sessionLimit, queue.size) else _state.value.sessionTarget

        if (queue.isEmpty()) {
            _state.value = _state.value.copy(
                loading = false,
                card = null,
                finished = true,
                settings = settings,
                reviewedToday = progress.reviewed,
                goal = progress.goal,
                availableTotal = batch.availableTotal,
                neverShownTotal = batch.neverShownTotal,
                skipsLeft = progress.skipsLeft,
                sessionTarget = target
            )
            return
        }

        present(queue.first(), settings, progress, batch, target)
    }

    private fun present(
        card: CardEntity,
        settings: Settings,
        progress: StudyEngine.DayProgress,
        batch: StudyEngine.Queue,
        target: Int
    ) {
        shownAt = System.currentTimeMillis()
        _state.value = _state.value.copy(
            loading = false,
            card = card,
            answerShown = false,
            settings = settings,
            reviewedToday = progress.reviewed,
            goal = progress.goal,
            availableTotal = batch.availableTotal,
            neverShownTotal = batch.neverShownTotal,
            skipsLeft = progress.skipsLeft,
            sessionTarget = target,
            revealAllowedAt = shownAt + settings.minReadSeconds * 1000L,
            typedAnswer = "",
            typingWrong = false,
            finished = false,
            noDeck = false,
            outsideWindow = !TimeUtils.isWithinWindow(settings.activeStartMinute, settings.activeEndMinute),
            message = null,
            // In full-deck rotation mode the rating is kept for statistics, but every card
            // waits until a later pass instead of returning on an SM-2 interval.
            buttonLabels = emptyList()
        )
    }

    fun showAnswer() {
        val current = _state.value
        if (current.card == null || current.answerShown) return
        if (!current.canReveal) {
            _state.value = current.copy(message = "اقرأ السؤال أولاً…")
            return
        }
        if (current.settings.requireTyping && !typedAnswerMatches(current)) {
            _state.value = current.copy(typingWrong = true)
            return
        }
        _state.value = current.copy(answerShown = true, message = null, typingWrong = false)
    }

    fun onTypedAnswerChange(value: String) {
        _state.value = _state.value.copy(typedAnswer = value, typingWrong = false)
    }

    /**
     * Typing mode is a soft check: it compares against the answer's plain text, ignoring case,
     * punctuation and Arabic diacritics, so a near-miss still counts.
     */
    private fun typedAnswerMatches(state: State): Boolean {
        val card = state.card ?: return true
        val expected = normalise(com.anki.stepbystep.apkg.TemplateRenderer.stripHtml(card.answerHtml))
        val typed = normalise(state.typedAnswer)
        if (typed.isBlank()) return false
        return expected.contains(typed) || typed.contains(expected)
    }

    private fun normalise(value: String): String = value
        .replace(Regex("[\\u064B-\\u0652\\u0670]"), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ى', 'ي').replace('ة', 'ه')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .lowercase()

    fun answer(rating: Int) {
        val current = _state.value
        val card = current.card ?: return
        if (!current.answerShown) return

        scope.launch {
            val elapsed = System.currentTimeMillis() - shownAt
            val result = engine.answer(card, rating, elapsed, source, triggerApp)
            queue.removeAll { it.id == card.id }

            val answered = current.answeredInSession + 1
            _state.value = _state.value.copy(
                answeredInSession = answered,
                message = if (result.becameLeech) "بطاقة صعبة: تكرر نسيانها كثيراً" else null
            )

            if (source == ReviewSource.OVERLAY) settingsRepo.consumePendingCard()

            val sessionDone = answered >= current.sessionTarget && current.sessionTarget > 0
            if (sessionDone || queue.isEmpty()) {
                finish()
            } else {
                val settings = settingsRepo.current()
                val progress = engine.progressToday(settings)
                val batch = engine.nextBatch(sessionLimit, settings)
                val next = queue.firstOrNull() ?: batch.cards.firstOrNull()
                if (next == null) finish() else present(next, settings, progress, batch, current.sessionTarget)
            }
        }
    }

    /** Postpones the current card if the day's budget allows it. */
    fun snooze() {
        val card = _state.value.card ?: return
        scope.launch {
            val allowed = engine.snooze(card)
            if (!allowed) {
                _state.value = _state.value.copy(
                    message = "انتهى رصيد التأجيل لهذا اليوم — لا بد من الإجابة"
                )
                return@launch
            }
            queue.removeAll { it.id == card.id }
            load(initial = false)
        }
    }

    fun suspendCard() {
        val card = _state.value.card ?: return
        scope.launch {
            engine.suspendCard(card.id)
            queue.removeAll { it.id == card.id }
            load(initial = false)
        }
    }

    /** Records that strict mode had to force the user out of the watched app. */
    fun recordBlock() {
        scope.launch { engine.recordBlock() }
    }

    fun dismissMessage() {
        _state.value = _state.value.copy(message = null)
    }

    private suspend fun finish() {
        val settings = settingsRepo.current()
        val progress = engine.progressToday(settings)
        _state.value = _state.value.copy(
            card = null,
            finished = true,
            reviewedToday = progress.reviewed,
            goal = progress.goal,
            skipsLeft = progress.skipsLeft
        )
    }
}
