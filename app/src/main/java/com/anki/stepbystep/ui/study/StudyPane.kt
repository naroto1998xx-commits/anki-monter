package com.anki.stepbystep.ui.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anki.stepbystep.data.db.Rating
import com.anki.stepbystep.ui.components.CardHtml
import com.anki.stepbystep.ui.components.CardWebView
import com.anki.stepbystep.ui.theme.Amber
import com.anki.stepbystep.ui.theme.Emerald
import com.anki.stepbystep.ui.theme.IndigoSoft
import com.anki.stepbystep.ui.theme.Rose
import kotlinx.coroutines.delay

/**
 * A focused, colorful study surface shared by the in-app session and the overlay session.
 * The card remains the visual hero, while every action has a clear state and color.
 */
@Composable
fun StudyPane(
    state: StudyController.State,
    onShowAnswer: () -> Unit,
    onAnswer: (Int) -> Unit,
    onTypedAnswerChange: (String) -> Unit,
    onSnooze: () -> Unit,
    onSpeak: (() -> Unit)? = null,
    onCoach: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    dark: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null
) {
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(state.card?.id, state.revealAllowedAt) {
        while (System.currentTimeMillis() < state.revealAllowedAt) {
            delay(250)
            tick = System.currentTimeMillis()
        }
        tick = System.currentTimeMillis()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        header?.invoke()

        val card = state.card
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            return@Column
        }
        if (card == null) {
            SessionDone(state)
            footer?.invoke()
            return@Column
        }

        val sessionProgress = if (state.sessionTarget > 0) {
            (state.answeredInSession.toFloat() / state.sessionTarget).coerceIn(0f, 1f)
        } else 0f
        var textScale by remember(card.id) { mutableStateOf(85) }
        val html = remember(card.id, state.answerShown, dark, textScale) {
            CardHtml.build(
                bodyHtml = if (state.answerShown) card.answerHtml else card.questionHtml,
                deckCss = card.css,
                dark = dark,
                textScale = textScale
            )
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (state.answerShown) "إجابة البطاقة" else "وقت التركيز",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.answerShown) Emerald else IndigoSoft
                    )
                    Text(
                        text = "بطاقة ${state.answeredInSession + 1} من ${state.sessionTarget.coerceAtLeast(1)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = Amber)
                        Spacer(Modifier.width(5.dp))
                        Text("${state.sessionRemaining} متبقية", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            LinearProgressIndicator(
                progress = { sessionProgress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                color = if (state.answerShown) Emerald else IndigoSoft,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }

        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (dark) Color(0xFF17171F) else MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (state.answerShown) Emerald.copy(alpha = 0.15f) else IndigoSoft.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = if (state.answerShown) "الإجابة" else "السؤال",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (state.answerShown) Emerald else IndigoSoft
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$textScale%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FilledTonalIconButton(
                            onClick = { textScale = (textScale - 10).coerceAtLeast(65) },
                            enabled = textScale > 65,
                            modifier = Modifier.size(38.dp)
                        ) { Icon(Icons.Filled.Remove, contentDescription = "تصغير النص") }
                        FilledTonalIconButton(
                            onClick = { textScale = (textScale + 10).coerceAtMost(125) },
                            enabled = textScale < 125,
                            modifier = Modifier.size(38.dp)
                        ) { Icon(Icons.Filled.Add, contentDescription = "تكبير النص") }
                    }
                }

                Box(Modifier.weight(1f).fillMaxWidth().padding(8.dp)) {
                    CardWebView(html = html, modifier = Modifier.fillMaxSize())
                    if (onSpeak != null) {
                        FilledTonalIconButton(
                            onClick = onSpeak,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        ) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = "قراءة صوتية", tint = IndigoSoft)
                        }
                    }
                }
            }
        }

        if (onCoach != null && state.settings.aiCoachEnabled) {
            FilledTonalButton(
                onClick = onCoach,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Filled.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp), tint = Amber)
                Spacer(Modifier.width(7.dp))
                Text("اسأل مدرب أنكي")
            }
        }

        state.message?.let { message ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                color = Amber.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = message,
                    color = Amber,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        AnimatedVisibility(visible = !state.answerShown && state.settings.requireTyping) {
            OutlinedTextField(
                value = state.typedAnswer,
                onValueChange = onTypedAnswerChange,
                label = { Text("اكتب إجابتك قبل الكشف") },
                isError = state.typingWrong,
                supportingText = { if (state.typingWrong) Text("الإجابة غير مطابقة، حاول مرة أخرى") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                shape = RoundedCornerShape(16.dp)
            )
        }

        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (!state.answerShown) {
                val secondsLeft = ((state.revealAllowedAt - maxOf(tick, System.currentTimeMillis())) / 1000)
                    .coerceAtLeast(0)
                Button(
                    onClick = onShowAnswer,
                    enabled = secondsLeft <= 0L,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (secondsLeft > 0) "اقرأ السؤال أولًا • ${secondsLeft + 1}" else "إظهار الإجابة",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GradeButton("أعد", state.buttonLabels.getOrNull(0), Rose, Modifier.weight(1f)) { onAnswer(Rating.AGAIN) }
                    GradeButton("صعب", state.buttonLabels.getOrNull(1), Amber, Modifier.weight(1f)) { onAnswer(Rating.HARD) }
                    GradeButton("جيد", state.buttonLabels.getOrNull(2), Emerald, Modifier.weight(1f)) { onAnswer(Rating.GOOD) }
                    GradeButton("سهل", state.buttonLabels.getOrNull(3), IndigoSoft, Modifier.weight(1f)) { onAnswer(Rating.EASY) }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "اليوم ${state.reviewedToday}/${state.goal}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.settings.dailySkipBudget > 0) {
                    TextButton(onClick = onSnooze, enabled = state.skipsLeft > 0) {
                        Icon(Icons.Filled.Bedtime, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("تأجيل (${state.skipsLeft})")
                    }
                } else {
                    Text("التأجيل معطّل", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        footer?.invoke()
    }
}

@Composable
private fun GradeButton(label: String, interval: String?, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(66.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color.copy(alpha = 0.18f),
            contentColor = color
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            if (!interval.isNullOrBlank()) Text(interval, style = MaterialTheme.typography.bodyMedium, color = color.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun SessionDone(state: StudyController.State) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(
            modifier = Modifier.padding(26.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Emerald, modifier = Modifier.size(72.dp))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = when {
                        state.noDeck -> "ابدأ بملف أنكي"
                        state.reviewedToday >= state.goal && state.goal > 0 -> "أنجزت هدف اليوم"
                        else -> "اكتملت جلسة التركيز"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (state.noDeck) "استورد ملف APKG واختره لتبدأ المراجعة" else "راجعت ${state.reviewedToday} بطاقة اليوم",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (state.goal > 0) {
                    Spacer(Modifier.height(18.dp))
                    LinearProgressIndicator(
                        progress = { (state.reviewedToday.toFloat() / state.goal).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(6.dp)),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        color = Emerald
                    )
                }
            }
        }
    }
}

@Composable
fun OverlayHeader(appLabel: String, remaining: Int, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(shape = RoundedCornerShape(12.dp), color = IndigoSoft.copy(alpha = 0.16f)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = IndigoSoft, modifier = Modifier.padding(8.dp).size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("anki monter", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            if (appLabel.isBlank()) "جلسة تركيز" else "أثناء استخدام $appLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(16.dp), color = Emerald.copy(alpha = 0.16f)) {
                    Text("$remaining متبقية", modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), color = Emerald, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
