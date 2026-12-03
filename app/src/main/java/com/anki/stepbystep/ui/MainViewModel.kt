package com.anki.stepbystep.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.anki.stepbystep.apkg.ApkgImporter
import com.anki.stepbystep.data.db.AppDatabase
import com.anki.stepbystep.data.db.AppTriggerEntity
import com.anki.stepbystep.data.db.DailyStatEntity
import com.anki.stepbystep.data.db.DeckEntity
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.data.prefs.SettingsRepository
import com.anki.stepbystep.data.repo.Badge
import com.anki.stepbystep.data.repo.StatsRepository
import com.anki.stepbystep.data.repo.WeeklyComparison
import com.anki.stepbystep.sched.StudyEngine
import com.anki.stepbystep.util.AppInfo
import com.anki.stepbystep.widget.DueWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.get(app)
    private val settingsRepo = SettingsRepository(app)
    private val statsRepo = StatsRepository(app)
    private val engine = StudyEngine(app)

    val settings: StateFlow<Settings> =
        settingsRepo.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    val decks: StateFlow<List<DeckEntity>> =
        db.deckDao().observeAll().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val triggers: StateFlow<List<AppTriggerEntity>> =
        db.triggerDao().observeAll().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // ---------------------------------------------------------------- import

    sealed interface ImportState {
        data object Idle : ImportState
        data class Running(val percent: Int) : ImportState
        data class Done(
            val deckName: String,
            val cards: Int,
            val skipped: Int,
            val mediaFiles: Int
        ) : ImportState
        data class Failed(val message: String) : ImportState
    }

    private val _importState = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _importState.asStateFlow()

    fun importApkg(uri: Uri) {
        viewModelScope.launch {
            _importState.value = ImportState.Running(0)
            val result = ApkgImporter(getApplication()).import(uri) { percent ->
                _importState.value = ImportState.Running(percent)
            }
            _importState.value = when (result) {
                is ApkgImporter.Result.Success -> {
                    // The first imported deck becomes the active one, so the app is usable
                    // immediately after setup.
                    if (settingsRepo.current().selectedDeckId == Settings.NO_DECK) {
                        settingsRepo.setSelectedDeck(result.deckId)
                    }
                    refreshHome()
                    DueWidgetProvider.refresh(getApplication())
                    ImportState.Done(
                        result.deckName,
                        result.imported,
                        result.skipped,
                        result.mediaFiles
                    )
                }

                is ApkgImporter.Result.Failure -> ImportState.Failed(
                    when (result.reason) {
                        ApkgImporter.Reason.NOT_A_ZIP ->
                            "الملف ليس بصيغة APKG — هذا التطبيق يقرأ ملفات أنكي فقط"
                        ApkgImporter.Reason.NO_COLLECTION ->
                            "لم يُعثر على مجموعة بطاقات داخل الملف"
                        ApkgImporter.Reason.UNREADABLE_COLLECTION ->
                            "تعذّرت قراءة محتوى الملف: ${result.detail.take(120)}"
                        ApkgImporter.Reason.EMPTY -> "الملف لا يحتوي على أي بطاقة"
                        ApkgImporter.Reason.IO -> "تعذّر فتح الملف: ${result.detail.take(120)}"
                    }
                )
            }
        }
    }

    fun clearImportState() {
        _importState.value = ImportState.Idle
    }

    fun deleteDeck(deck: DeckEntity) {
        viewModelScope.launch {
            db.deckDao().delete(deck.id)
            withContext(Dispatchers.IO) {
                // The deck folder holds the extracted media; remove it with the deck.
                File(deck.mediaDir).parentFile?.deleteRecursively()
            }
            if (settingsRepo.current().selectedDeckId == deck.id) {
                settingsRepo.setSelectedDeck(
                    db.deckDao().all().firstOrNull()?.id ?: Settings.NO_DECK
                )
            }
            refreshHome()
        }
    }

    fun selectDeck(deckId: Long) {
        viewModelScope.launch {
            settingsRepo.setSelectedDeck(deckId)
            refreshHome()
            DueWidgetProvider.refresh(getApplication())
        }
    }

    fun resetDeckProgress(deckId: Long) {
        viewModelScope.launch {
            db.cardDao().resetProgress(deckId)
            refreshHome()
        }
    }

    // ---------------------------------------------------------------- home

    class HomeState(
        val availableToday: Int = 0,
        val neverShown: Int = 0,
        val total: Int = 0,
        val leeches: Int = 0,
        val progress: StudyEngine.DayProgress? = null,
        val streak: Int = 0,
        val week: List<DailyStatEntity> = emptyList()
    )

    private val _home = MutableStateFlow(HomeState())
    val home: StateFlow<HomeState> = _home.asStateFlow()

    fun refreshHome() {
        viewModelScope.launch {
            val current = settingsRepo.current()
            val deckId = current.selectedDeckId
            val rotation = engine.rotationCounts(current)
            _home.value = HomeState(
                availableToday = rotation.first,
                neverShown = rotation.second,
                total = if (deckId == Settings.NO_DECK) 0 else db.cardDao().countAll(deckId),
                leeches = if (deckId == Settings.NO_DECK) 0 else db.cardDao().countLeeches(deckId),
                progress = engine.progressToday(current),
                streak = statsRepo.currentStreak(),
                week = statsRepo.history(7)
            )
        }
    }

    // ---------------------------------------------------------------- stats

    data class StatsState(
        val comparison: WeeklyComparison? = null,
        val history: List<DailyStatEntity> = emptyList(),
        val badges: List<Badge> = emptyList(),
        val streak: Int = 0,
        val longestStreak: Int = 0,
        val lifetime: Int = 0,
        val loading: Boolean = true
    )

    private val _stats = MutableStateFlow(StatsState())
    val stats: StateFlow<StatsState> = _stats.asStateFlow()

    fun refreshStats() {
        viewModelScope.launch {
            _stats.value = _stats.value.copy(loading = true)
            val goal = settingsRepo.current().dailyGoal
            _stats.value = StatsState(
                comparison = statsRepo.weeklyComparison(goal),
                history = statsRepo.history(84),
                badges = statsRepo.badges(),
                streak = statsRepo.currentStreak(),
                longestStreak = statsRepo.longestStreak(),
                lifetime = statsRepo.lifetimeReviews(),
                loading = false
            )
        }
    }

    // ---------------------------------------------------------------- triggers

    private val _installedApps = MutableStateFlow<List<AppInfo.Entry>>(emptyList())
    val installedApps: StateFlow<List<AppInfo.Entry>> = _installedApps.asStateFlow()

    fun loadInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = withContext(Dispatchers.IO) {
                AppInfo.launchableApps(getApplication())
            }
        }
    }

    fun addTrigger(packageName: String, label: String, intervalMinutes: Int, cards: Int) {
        viewModelScope.launch {
            val existing = db.triggerDao().byPackage(packageName)
            db.triggerDao().upsert(
                (existing ?: AppTriggerEntity(packageName = packageName, label = label)).copy(
                    label = label,
                    intervalMinutes = intervalMinutes,
                    cardsPerTrigger = cards
                )
            )
        }
    }

    fun updateTrigger(trigger: AppTriggerEntity) {
        viewModelScope.launch { db.triggerDao().upsert(trigger) }
    }

    fun deleteTrigger(packageName: String) {
        viewModelScope.launch { db.triggerDao().delete(packageName) }
    }

    // ---------------------------------------------------------------- settings

    fun updateSettings(block: suspend SettingsRepository.() -> Unit) {
        viewModelScope.launch {
            settingsRepo.block()
            refreshHome()
        }
    }
}
