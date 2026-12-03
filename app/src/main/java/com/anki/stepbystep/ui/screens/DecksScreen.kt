package com.anki.stepbystep.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anki.stepbystep.data.db.DeckEntity
import com.anki.stepbystep.ui.MainViewModel
import com.anki.stepbystep.ui.components.SectionCard
import com.anki.stepbystep.ui.theme.Emerald
import com.anki.stepbystep.ui.theme.Rose
import com.anki.stepbystep.util.TimeUtils

/**
 * Import and choose the deck under review. Only `.apkg` is accepted — the picker filters by
 * MIME type and the importer verifies the contents before anything is stored.
 */
@Composable
fun DecksScreen(viewModel: MainViewModel) {
    val decks by viewModel.decks.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val importState by viewModel.importState.collectAsState()
    var pendingDelete by remember { mutableStateOf<DeckEntity?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let(viewModel::importApkg) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("ملفات أنكي", style = MaterialTheme.typography.headlineMedium)
        }

        item {
            SectionCard(
                title = "استيراد من ملفات الهاتف",
                subtitle = "اختر ملف بصيغة APKG من التنزيلات أو من أي مجلد"
            ) {
                Button(
                    onClick = {
                        viewModel.clearImportState()
                        // Some file providers report .apkg as octet-stream or zip.
                        picker.launch(
                            arrayOf(
                                "application/zip",
                                "application/octet-stream",
                                "application/x-anki",
                                "*/*"
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.FileOpen, contentDescription = null)
                    Text("  اختيار ملف APKG")
                }

                when (val state = importState) {
                    is MainViewModel.ImportState.Running -> {
                        Spacer(Modifier.height(12.dp))
                        Text("جاري الاستيراد… ${state.percent}%")
                        LinearProgressIndicator(
                            progress = { state.percent / 100f },
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        )
                    }

                    is MainViewModel.ImportState.Done -> {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "تم استيراد ${state.cards} بطاقة من «${state.deckName}»" +
                                if (state.skipped > 0) " (تم تخطي ${state.skipped})" else "",
                            color = Emerald
                        )
                        Text(
                            text = if (state.mediaFiles > 0) {
                                "تم استخراج ${state.mediaFiles} ملف صورة أو صوت بنجاح"
                            } else {
                                "لم يعثر التطبيق على أي صور أو أصوات داخل APKG. أعد تصديره من Anki مع تفعيل Include media."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.mediaFiles > 0) Emerald else Rose,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    is MainViewModel.ImportState.Failed -> {
                        Spacer(Modifier.height(12.dp))
                        Text(state.message, color = Rose)
                    }

                    MainViewModel.ImportState.Idle -> Unit
                }
            }
        }

        if (decks.isEmpty()) {
            item {
                Text(
                    "لا توجد ملفات بعد. صدّر مجموعتك من أنكي بصيغة APKG وانقلها إلى الهاتف.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(decks, key = { it.id }) { deck ->
            val selected = deck.id == settings.selectedDeckId
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            deck.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${deck.cardCount} بطاقة — " +
                                TimeUtils.formatDate(TimeUtils.dayOf(deck.importedAt)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(onClick = { viewModel.resetDeckProgress(deck.id) }) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "إعادة ضبط التقدم")
                    }
                    IconButton(onClick = { pendingDelete = deck }) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = Rose)
                    }
                    if (selected) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = "مختار", tint = Emerald)
                    } else {
                        TextButton(onClick = { viewModel.selectDeck(deck.id) }) { Text("اختيار") }
                    }
                }
            }
        }
    }

    pendingDelete?.let { deck ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("حذف «${deck.name}»؟") },
            text = { Text("سيتم حذف البطاقات وسجل التقدم الخاص بهذا الملف.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteDeck(deck)
                    pendingDelete = null
                }) { Text("حذف", color = Rose) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("إلغاء") }
            }
        )
    }
}
