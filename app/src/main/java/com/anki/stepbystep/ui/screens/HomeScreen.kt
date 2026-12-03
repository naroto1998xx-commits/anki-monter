package com.anki.stepbystep.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.service.AppWatchService
import com.anki.stepbystep.ui.MainViewModel
import com.anki.stepbystep.ui.components.ActivityHeatmap
import com.anki.stepbystep.ui.components.GoalRing
import com.anki.stepbystep.ui.components.StatChip
import com.anki.stepbystep.ui.theme.Amber
import com.anki.stepbystep.ui.theme.Emerald
import com.anki.stepbystep.ui.theme.IndigoSoft
import com.anki.stepbystep.ui.theme.Rose
import com.anki.stepbystep.util.TimeUtils

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onStudy: () -> Unit,
    onOpenDecks: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val home by viewModel.home.collectAsState()
    val decks by viewModel.decks.collectAsState()

    LaunchedEffect(settings.selectedDeckId) { viewModel.refreshHome() }

    val deck = decks.firstOrNull { it.id == settings.selectedDeckId }
    val windowOpen = TimeUtils.isWithinWindow(settings.activeStartMinute, settings.activeEndMinute)
    val reviewed = home.progress?.reviewed ?: 0
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("مساء التركيز", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                    Text("جاهز لجلسة صغيرة؟", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = deck?.name ?: "اختر ملفًا لتبدأ رحلتك",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.clickable { onOpenSettings() }
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = "الإعدادات", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp).size(22.dp))
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(30.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("هدف اليوم", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(
                                    if (settings.selectedDeckId == Settings.NO_DECK) "ابدأ باستيراد ملف APKG" else "$reviewed من ${settings.dailyGoal} بطاقة",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    when {
                                        home.neverShown > 0 -> "بقيت ${home.neverShown} بطاقة قبل اكتمال المرور الأول"
                                        home.total > 0 -> "اكتمل المرور الأول؛ ستبدأ أقدم البطاقات في الدورة التالية"
                                        else -> "لا توجد بطاقات في الملف المحدد"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                )
                            }
                            GoalRing(reviewed = reviewed, goal = settings.dailyGoal, modifier = Modifier.size(102.dp))
                        }
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = onStudy,
                            enabled = settings.selectedDeckId != Settings.NO_DECK,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                contentColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Text("ابدأ جلسة المراجعة", modifier = Modifier.padding(horizontal = 8.dp), fontWeight = FontWeight.Bold)
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatChip("لم تظهر", home.neverShown.toString(), IndigoSoft, Modifier.weight(1f))
                StatChip("إجمالي", home.total.toString(), Emerald, Modifier.weight(1f))
                StatChip("سلسلة", "${home.streak}", Amber, Modifier.weight(1f))
            }
        }

        if (settings.selectedDeckId == Settings.NO_DECK) {
            item {
                ActionCard(
                    icon = Icons.Filled.FolderOpen,
                    title = "أضف أول ملف أنكي",
                    subtitle = "استورد APKG ثم اختر المجموعة التي تريد دراستها",
                    actionLabel = "فتح الملفات",
                    onClick = onOpenDecks
                )
            }
        }

        item {
            val warnings = missingPermissions(context, settings)
            if (warnings.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Rose.copy(alpha = 0.11f))
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Rose, modifier = Modifier.size(20.dp))
                            Text(" يحتاج إعدادًا سريعًا", style = MaterialTheme.typography.titleMedium, color = Rose)
                        }
                        warnings.take(2).forEach { warning ->
                            Text("• $warning", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 5.dp))
                        }
                        TextButton(onClick = onOpenSettings) { Text("إكمال الإعداد") }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("حالة التركيز", style = MaterialTheme.typography.titleMedium)
                            Text("${TimeUtils.formatMinuteOfDay(settings.activeStartMinute)} — ${TimeUtils.formatMinuteOfDay(settings.activeEndMinute)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = RoundedCornerShape(12.dp), color = if (windowOpen) Emerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant) {
                            Text(if (windowOpen) "نشط الآن" else "متوقف", modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), color = if (windowOpen) Emerald else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("إيقاعك خلال الأسبوع", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    ActivityHeatmap(values = home.week.map { it.reviewed })
                    Spacer(Modifier.height(7.dp))
                    Text("${home.total} بطاقة مكتملة • ${home.leeches} بطاقات تحتاج انتباهًا", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp).size(24.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onClick) { Text(actionLabel) }
        }
    }
}

private fun missingPermissions(context: Context, settings: Settings): List<String> {
    val out = mutableListOf<String>()
    if (!android.provider.Settings.canDrawOverlays(context)) out += "إذن الظهور فوق التطبيقات غير مفعّل"
    if (!AppWatchService.isEnabledInSystem(context)) out += "خدمة مراقبة التطبيقات غير مفعّلة"
    if (settings.selectedDeckId == Settings.NO_DECK) out += "لم تختر ملف أنكي للمراجعة"
    return out
}
