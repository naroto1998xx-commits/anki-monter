package com.anki.stepbystep.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anki.stepbystep.data.db.AppTriggerEntity
import com.anki.stepbystep.ui.MainViewModel
import com.anki.stepbystep.ui.components.NumberStepper
import com.anki.stepbystep.ui.components.SectionCard
import com.anki.stepbystep.ui.theme.Rose
import com.anki.stepbystep.util.AppInfo

/**
 * "Every 60 minutes while Instagram is open, show 3 cards" — configured here, one row per
 * watched app.
 */
@Composable
fun TriggersScreen(viewModel: MainViewModel) {
    val triggers by viewModel.triggers.collectAsState()
    var showPicker by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AppTriggerEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("التطبيقات المراقَبة", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "عند فتح أحد هذه التطبيقات تظهر بطاقات أنكي بعد انقضاء المدة المحددة",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Button(
                onClick = {
                    viewModel.loadInstalledApps()
                    showPicker = true
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("  إضافة تطبيق")
            }
        }

        if (triggers.isEmpty()) {
            item {
                Text(
                    "لم تضف أي تطبيق بعد. جرّب إضافة انستغرام أو تيك توك أو يوتيوب.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(triggers, key = { it.packageName }) { trigger ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth().clickable { editing = trigger }
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(trigger.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "كل ${trigger.intervalMinutes} دقيقة — ${trigger.cardsPerTrigger} بطاقة",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (trigger.totalTriggers > 0) {
                            Text(
                                "ظهرت ${trigger.totalTriggers} مرة",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = trigger.enabled,
                        onCheckedChange = { viewModel.updateTrigger(trigger.copy(enabled = it)) }
                    )
                    IconButton(onClick = { viewModel.deleteTrigger(trigger.packageName) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = Rose)
                    }
                }
            }
        }
    }

    if (showPicker) {
        AppPickerDialog(
            viewModel = viewModel,
            onDismiss = { showPicker = false },
            onPicked = { entry ->
                viewModel.addTrigger(entry.packageName, entry.label, 60, 3)
                showPicker = false
            }
        )
    }

    editing?.let { trigger ->
        TriggerEditDialog(
            trigger = trigger,
            onDismiss = { editing = null },
            onSave = {
                viewModel.updateTrigger(it)
                editing = null
            }
        )
    }
}

@Composable
private fun AppPickerDialog(
    viewModel: MainViewModel,
    onDismiss: () -> Unit,
    onPicked: (AppInfo.Entry) -> Unit
) {
    val apps by viewModel.installedApps.collectAsState()
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.loadInstalledApps() }

    val suggested = remember(apps) {
        apps.filter { AppInfo.SUGGESTED.contains(it.packageName) }
    }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اختر تطبيقاً") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("بحث") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (query.isBlank() && suggested.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("مقترحة", style = MaterialTheme.typography.titleMedium)
                }
                LazyColumn(Modifier.height(340.dp)) {
                    val list = if (query.isBlank() && suggested.isNotEmpty()) suggested + filtered else filtered
                    items(list.distinctBy { it.packageName }, key = { it.packageName }) { entry ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPicked(entry) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(entry.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
private fun TriggerEditDialog(
    trigger: AppTriggerEntity,
    onDismiss: () -> Unit,
    onSave: (AppTriggerEntity) -> Unit
) {
    var interval by remember { mutableStateOf(trigger.intervalMinutes) }
    var cards by remember { mutableStateOf(trigger.cardsPerTrigger) }
    var strict by remember { mutableStateOf(trigger.strict) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(trigger.label) },
        text = {
            Column {
                NumberStepper(
                    title = "المدة بين كل ظهور",
                    value = interval,
                    range = 5..480,
                    step = 5,
                    suffix = "دقيقة",
                    onChange = { interval = it }
                )
                NumberStepper(
                    title = "عدد البطاقات في كل ظهور",
                    value = cards,
                    range = 1..20,
                    suffix = "بطاقة",
                    onChange = { cards = it }
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("قفل هذا التطبيق حتى الإجابة", Modifier.weight(1f))
                    Switch(checked = strict, onCheckedChange = { strict = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    trigger.copy(
                        intervalMinutes = interval,
                        cardsPerTrigger = cards,
                        strict = strict
                    )
                )
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
