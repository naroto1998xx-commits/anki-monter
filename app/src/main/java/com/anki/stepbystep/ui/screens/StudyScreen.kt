package com.anki.stepbystep.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.anki.stepbystep.ai.SecureAiKeyStore
import com.anki.stepbystep.data.db.ReviewSource
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.ui.MainViewModel
import com.anki.stepbystep.ui.study.AiCoachSheet
import com.anki.stepbystep.ui.study.StudyController
import com.anki.stepbystep.ui.study.StudyPane
import com.anki.stepbystep.util.CardSpeaker

/** A normal, unrestricted study session started from inside the app. */
@Composable
fun StudyScreen(viewModel: MainViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val speaker = remember { CardSpeaker(context) }
    val coachKey = remember { SecureAiKeyStore(context).readApiKey().orEmpty() }
    var showCoach by remember { mutableStateOf(false) }

    val controller = remember {
        StudyController(
            context = context,
            scope = scope,
            source = ReviewSource.IN_APP,
            sessionLimit = IN_APP_SESSION_LIMIT
        ).also { it.start() }
    }

    DisposableEffect(Unit) {
        onDispose {
            speaker.release()
            viewModel.refreshHome()
        }
    }

    val state by controller.state.collectAsState()
    val currentCard = state.card
    val darkCards = when (state.settings.themeMode) {
        Settings.THEME_LIGHT -> false
        Settings.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            StudyPane(
                state = state,
                onShowAnswer = controller::showAnswer,
                onAnswer = controller::answer,
                onTypedAnswerChange = controller::onTypedAnswerChange,
                onSnooze = controller::snooze,
                onCoach = if (coachKey.isNotBlank()) ({ showCoach = true }) else null,
                onSpeak = if (state.settings.ttsEnabled) {
                    {
                        state.card?.let { card ->
                            speaker.speak(if (state.answerShown) card.answerHtml else card.questionHtml)
                        }
                    }
                } else {
                    null
                },
                dark = darkCards,
                header = {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق")
                        }
                        Text(
                            "دوران بلا تكرار — لم تظهر ${state.neverShownTotal}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                }
            )

            if (showCoach && coachKey.isNotBlank() && currentCard != null) {
                AiCoachSheet(
                    card = currentCard,
                    apiKey = coachKey,
                    onDismiss = { showCoach = false }
                )
            }
        }
    }
}

/** In-app sessions are not the interruption mechanism, so they run until the queue empties. */
private const val IN_APP_SESSION_LIMIT = 200
