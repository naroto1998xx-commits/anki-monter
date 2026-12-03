package com.anki.stepbystep.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anki.stepbystep.data.repo.WeeklyComparison
import com.anki.stepbystep.ui.MainViewModel
import com.anki.stepbystep.ui.components.ActivityHeatmap
import com.anki.stepbystep.ui.components.SectionCard
import com.anki.stepbystep.ui.components.StatChip
import com.anki.stepbystep.ui.components.WeekComparisonChart
import com.anki.stepbystep.ui.theme.Amber
import com.anki.stepbystep.ui.theme.Emerald
import com.anki.stepbystep.ui.theme.IndigoSoft
import com.anki.stepbystep.ui.theme.Rose
import com.anki.stepbystep.util.AppInfo
import com.anki.stepbystep.util.TimeUtils
import kotlin.math.abs

/** The weekly progress report: this week's bars against last week's, plus the details. */
@Composable
fun StatsScreen(viewModel: MainViewModel) {
    val state by viewModel.stats.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(Unit) { viewModel.refreshStats() }

    if (state.loading && state.comparison == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val comparison = state.comparison ?: return

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Text("التقدم", style = MaterialTheme.typography.headlineMedium) }

        item {
            SectionCard(
                title = "هذا الأسبوع مقابل الأسبوع الماضي",
                subtitle = verdict(comparison)
            ) {
                WeekComparisonChart(
                    current = comparison.current.days.map { it.reviewed },
                    previous = comparison.previous.days.map { it.reviewed },
                    labels = comparison.current.days.map { TimeUtils.formatDayShort(it.dayEpoch) },
                    goal = comparison.current.days.maxOfOrNull { it.goal } ?: 0
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatChip(
                    label = "بطاقات",
                    value = "${comparison.current.reviewed}",
                    color = IndigoSoft,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "دقة",
                    value = "${(comparison.current.accuracy * 100).toInt()}%",
                    color = Emerald,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "أيام نشطة",
                    value = "${comparison.current.activeDays}/7",
                    color = Amber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SectionCard(title = "المقارنة بالتفصيل") {
                ComparisonRow(
                    "عدد البطاقات",
                    "${comparison.previous.reviewed}",
                    "${comparison.current.reviewed}",
                    comparison.reviewedDelta,
                    "${signed(comparison.reviewedDeltaPercent)}%"
                )
                ComparisonRow(
                    "الدقة",
                    "${(comparison.previous.accuracy * 100).toInt()}%",
                    "${(comparison.current.accuracy * 100).toInt()}%",
                    comparison.accuracyDeltaPoints,
                    "${signed(comparison.accuracyDeltaPoints)} نقطة"
                )
                ComparisonRow(
                    "وقت الدراسة",
                    TimeUtils.formatDuration(comparison.previous.studyMillis),
                    TimeUtils.formatDuration(comparison.current.studyMillis),
                    comparison.minutesDelta,
                    "${signed(comparison.minutesDelta)} دقيقة"
                )
                ComparisonRow(
                    "أيام تحقيق الهدف",
                    "${comparison.previous.goalDays}",
                    "${comparison.current.goalDays}",
                    comparison.current.goalDays - comparison.previous.goalDays,
                    "${signed(comparison.current.goalDays - comparison.previous.goalDays)} يوم"
                )
                ComparisonRow(
                    "بطاقات مؤجلة",
                    "${comparison.previous.skips}",
                    "${comparison.current.skips}",
                    // Fewer postponements is an improvement, so the sign is inverted.
                    -(comparison.current.skips - comparison.previous.skips),
                    "${signed(comparison.current.skips - comparison.previous.skips)}"
                )
            }
        }

        if (comparison.topApps.isNotEmpty()) {
            item {
                SectionCard(
                    title = "أين ذاكرت هذا الأسبوع",
                    subtitle = "التطبيقات التي أطلقت البطاقات"
                ) {
                    comparison.topApps.forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(AppInfo.labelFor(context, row.app))
                            Text("${row.total} بطاقة", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "آخر 12 أسبوعاً") {
                ActivityHeatmap(values = state.history.map { it.reviewed })
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatChip("السلسلة الحالية", "${state.streak}", Emerald, Modifier.weight(1f))
                    StatChip("أطول سلسلة", "${state.longestStreak}", IndigoSoft, Modifier.weight(1f))
                    StatChip("إجمالي المراجعات", "${state.lifetime}", Amber, Modifier.weight(1f))
                }
            }
        }

        item {
            SectionCard(title = "الأوسمة") {
                Column {
                    state.badges.chunked(2).forEach { pair ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { badge ->
                                AssistChip(
                                    onClick = {},
                                    enabled = badge.earned,
                                    label = { Text(badge.title) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = if (badge.earned) {
                                            Emerald.copy(alpha = 0.18f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonRow(
    label: String,
    previous: String,
    current: String,
    delta: Int,
    deltaLabel: String
) {
    val color = when {
        delta > 0 -> Emerald
        delta < 0 -> Rose
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
            previous,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("  ←  ", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(current, style = MaterialTheme.typography.titleMedium)
        Box(
            Modifier
                .padding(start = 8.dp)
                .height(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(deltaLabel, color = color, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun signed(value: Int): String = if (value >= 0) "+$value" else "$value"

private fun verdict(comparison: WeeklyComparison): String = when {
    comparison.previous.reviewed == 0 && comparison.current.reviewed > 0 ->
        "أول أسبوع لك — استمر"
    comparison.reviewedDelta > 0 ->
        "تقدّم بمقدار ${comparison.reviewedDelta} بطاقة عن الأسبوع الماضي"
    comparison.reviewedDelta < 0 ->
        "أقل بـ ${abs(comparison.reviewedDelta)} بطاقة عن الأسبوع الماضي"
    else -> "نفس مستوى الأسبوع الماضي"
}
