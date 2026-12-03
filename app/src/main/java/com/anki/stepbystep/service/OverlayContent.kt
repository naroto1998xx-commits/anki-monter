package com.anki.stepbystep.service

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.anki.stepbystep.ui.study.OverlayHeader
import com.anki.stepbystep.ui.study.StudyController
import com.anki.stepbystep.ui.study.StudyPane
import kotlinx.coroutines.delay

/**
 * What the user sees over Instagram: the card, and — depending on how strict they configured
 * the app — either a plain "later" button or a deliberate three-second hold to escape.
 */
@Composable
fun OverlayContent(
    state: StudyController.State,
    appLabel: String,
    onShowAnswer: () -> Unit,
    onAnswer: (Int) -> Unit,
    onTypedAnswerChange: (String) -> Unit,
    onSnooze: () -> Unit,
    onSpeak: () -> Unit,
    onEmergencyExit: () -> Unit,
    onDone: () -> Unit,
    dark: Boolean = true
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        StudyPane(
            state = state,
            onShowAnswer = onShowAnswer,
            onAnswer = onAnswer,
            onTypedAnswerChange = onTypedAnswerChange,
            onSnooze = onSnooze,
            onSpeak = if (state.settings.ttsEnabled) onSpeak else null,
            dark = dark,
            header = {
                OverlayHeader(appLabel = appLabel, remaining = state.sessionRemaining)
            },
            footer = {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    when {
                        state.finished -> TextButton(
                            onClick = onDone,
                            modifier = Modifier.align(Alignment.Center)
                        ) { Text("إغلاق") }

                        state.settings.strictMode -> HoldToExit(onEmergencyExit)

                        else -> TextButton(
                            onClick = onEmergencyExit,
                            modifier = Modifier.align(Alignment.Center)
                        ) { Text("لاحقاً") }
                    }
                }
            }
        )
    }
}

/**
 * Escape hatch for strict mode. It exists so the app can never trap someone mid-emergency,
 * but it costs three deliberate seconds, is counted in the statistics, and locks the watched
 * app for ten minutes afterwards.
 */
@Composable
private fun HoldToExit(onExit: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var progress by remember { mutableStateOf(0f) }

    LaunchedEffect(pressed) {
        if (!pressed) {
            progress = 0f
            return@LaunchedEffect
        }
        val start = System.currentTimeMillis()
        while (progress < 1f) {
            delay(16)
            progress = ((System.currentTimeMillis() - start) / HOLD_MILLIS.toFloat()).coerceIn(0f, 1f)
        }
        onExit()
    }

    val animated by animateFloatAsState(targetValue = progress, label = "hold")

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {}, interactionSource = interactionSource) {
                Text(
                    text = if (pressed) "جارٍ تجهيز الخروج…" else "اضغط مطولًا 3 ثوانٍ للخروج الآمن",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        if (pressed) {
            LinearProgressIndicator(
                progress = { animated },
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
    }
}

private const val HOLD_MILLIS = 3000L
