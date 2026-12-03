package com.anki.stepbystep.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anki.stepbystep.ai.OpenAiCoachClient
import com.anki.stepbystep.data.db.CardEntity
import com.anki.stepbystep.ui.components.CardHtml
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiCoachSheet(
    card: CardEntity,
    apiKey: String,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val client = remember { OpenAiCoachClient() }
    var selectedMode by remember { mutableStateOf(OpenAiCoachClient.Mode.EXPLAIN) }
    var response by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("مدرب أنكي", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "مساعدة قصيرة مرتبطة بهذه البطاقة فقط",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                androidx.compose.material3.Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OpenAiCoachClient.Mode.entries.forEach { mode ->
                    AssistChip(
                        onClick = { selectedMode = mode; response = null; error = null },
                        label = { Text(mode.title) },
                        leadingIcon = if (selectedMode == mode) {
                            { androidx.compose.material3.Icon(Icons.Filled.AutoAwesome, null) }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (response == null && error == null) {
                Text(
                    when (selectedMode) {
                        OpenAiCoachClient.Mode.EXPLAIN -> "سأبسط الفكرة وأوضح العلاقة بين السؤال والإجابة."
                        OpenAiCoachClient.Mode.EXAMPLE -> "سأعطيك مثالاً عملياً قريباً من معنى البطاقة."
                        OpenAiCoachClient.Mode.QUIZ -> "سأطرح سؤالاً واحداً لتتأكد من فهمك قبل رؤية الحل."
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            response?.let { text ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            }

            error?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error)
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        loading = true
                        response = null
                        error = null
                        scope.launch {
                            client.ask(
                                apiKey = apiKey,
                                questionHtml = card.questionHtml,
                                answerHtml = card.answerHtml,
                                mode = selectedMode
                            ).fold(
                                onSuccess = { response = it },
                                onFailure = { error = it.message ?: "تعذر الحصول على رد" }
                            )
                            loading = false
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.weight(1f)
                ) {
                    if (loading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(if (loading) "جارٍ التفكير…" else "اسأل المدرب")
                }
                TextButton(onClick = onDismiss, enabled = !loading) { Text("إغلاق") }
            }
        }
    }
}
