package com.anki.stepbystep.ui.screens

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.anki.stepbystep.ai.SecureAiKeyStore
import com.anki.stepbystep.data.prefs.Settings
import com.anki.stepbystep.service.AppWatchService
import com.anki.stepbystep.ui.MainViewModel
import com.anki.stepbystep.ui.components.NumberStepper
import com.anki.stepbystep.ui.components.SectionCard
import com.anki.stepbystep.ui.components.SettingSwitch
import com.anki.stepbystep.ui.components.SliderSetting
import com.anki.stepbystep.ui.theme.Emerald
import com.anki.stepbystep.ui.theme.Rose
import com.anki.stepbystep.util.TimeUtils

@Composable
fun SettingsScreen(viewModel: MainViewModel, onOpenTriggers: () -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val decks by viewModel.decks.collectAsState()
    var aiKey by remember { mutableStateOf("") }
    var hasAiKey by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        hasAiKey = SecureAiKeyStore(context).hasKey()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Text("الإعدادات", style = MaterialTheme.typography.headlineMedium) }

        item {
            SectionCard(
                title = "الأذونات المطلوبة",
                subtitle = "بدونها لن تظهر البطاقات فوق التطبيقات الأخرى"
            ) {
                PermissionRow(
                    title = "الظهور فوق التطبيقات",
                    granted = AndroidSettings.canDrawOverlays(context),
                    onClick = { openOverlaySettings(context) }
                )
                PermissionRow(
                    title = "خدمة معرفة التطبيق المفتوح",
                    granted = AppWatchService.isEnabledInSystem(context),
                    onClick = {
                        context.startActivity(
                            Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                )
                Text(
                    "لا يقرأ التطبيق محتوى الشاشة، ويكتفي بمعرفة اسم التطبيق الذي فتحته.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        item {
            SectionCard(
                title = "الملف قيد المراجعة",
                subtitle = decks.firstOrNull { it.id == settings.selectedDeckId }?.name
                    ?: "لم يتم الاختيار"
            ) {
                Column {
                    decks.forEach { deck ->
                        FilterChip(
                            selected = deck.id == settings.selectedDeckId,
                            onClick = { viewModel.selectDeck(deck.id) },
                            label = { Text("${deck.name} (${deck.cardCount})") },
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    if (decks.isEmpty()) {
                        Text(
                            "استورد ملف APKG من تبويب الملفات أولاً",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "وقت نشاط التطبيق",
                subtitle = "لن تظهر أي بطاقة خارج هذه الفترة"
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AssistChip(
                        onClick = {
                            pickTime(context, settings.activeStartMinute) { minute ->
                                viewModel.updateSettings {
                                    setActiveWindow(minute, settings.activeEndMinute)
                                }
                            }
                        },
                        label = { Text("من ${TimeUtils.formatMinuteOfDay(settings.activeStartMinute)}") }
                    )
                    AssistChip(
                        onClick = {
                            pickTime(context, settings.activeEndMinute) { minute ->
                                viewModel.updateSettings {
                                    setActiveWindow(settings.activeStartMinute, minute)
                                }
                            }
                        },
                        label = { Text("إلى ${TimeUtils.formatMinuteOfDay(settings.activeEndMinute)}") }
                    )
                }
                Text(
                    "يمكن أن تمتد الفترة بعد منتصف الليل، مثل 22:00 إلى 02:00.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        item {
            SectionCard(title = "الحصة اليومية") {
                NumberStepper(
                    title = "عدد البطاقات يومياً",
                    value = settings.dailyGoal,
                    range = 1..300,
                    step = 1,
                    suffix = "بطاقة",
                    description = "عند بلوغ العدد يتوقف التطبيق لبقية اليوم؛ يمكنك اختيار 8 بدقة",
                    onChange = { value -> viewModel.updateSettings { setDailyGoal(value) } }
                )
                val pacingHours = TimeUtils.windowHours(settings.activeStartMinute, settings.activeEndMinute)
                SettingSwitch(
                    title = "توزيع البطاقات على الساعات",
                    description = "تظهر البطاقات موزعة على ساعات النشاط ($pacingHours ساعات): حوالي " +
                        "${"%.1f".format(java.util.Locale.US, settings.dailyGoal.toFloat() / pacingHours)} بطاقة كل ساعة بدل ظهورها كلها مرة واحدة. ما يفوتك في ساعة ينتقل إلى التي بعدها.",
                    checked = settings.evenPacing,
                    onCheckedChange = { value -> viewModel.updateSettings { setEvenPacing(value) } }
                )
                Text(
                    "نمط الدوران مفعّل: لا تتكرر أي بطاقة حتى يمر التطبيق على جميع بطاقات الملف، ولا تعاد بطاقة في اليوم نفسه.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }

        item {
            SectionCard(
                title = "الظهور فوق التطبيقات",
                subtitle = "حدد التطبيقات والمدة بين كل ظهور"
            ) {
                SettingSwitch(
                    title = "تفعيل الظهور التلقائي",
                    description = "إظهار البطاقات فوق التطبيقات المحددة",
                    checked = settings.overlayEnabled,
                    onCheckedChange = { value -> viewModel.updateSettings { setOverlayEnabled(value) } }
                )
                TextButton(onClick = onOpenTriggers) { Text("إدارة التطبيقات والمدد") }
            }
        }

        item {
            SectionCard(
                title = "مدرب ChatGPT",
                subtitle = "شرح البطاقات الصعبة، أمثلة إضافية، واختبار قصير أثناء المراجعة"
            ) {
                SettingSwitch(
                    title = "تفعيل المدرب الذكي",
                    description = "يعمل عند طلبك فقط، ولا يرسل أي بطاقة تلقائياً",
                    checked = settings.aiCoachEnabled,
                    onCheckedChange = { value -> viewModel.updateSettings { setAiCoachEnabled(value) } }
                )
                OutlinedTextField(
                    value = aiKey,
                    onValueChange = { aiKey = it },
                    label = { Text("مفتاح OpenAI API") },
                    placeholder = { Text("sk-…") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            SecureAiKeyStore(context).saveApiKey(aiKey)
                            aiKey = ""
                            hasAiKey = SecureAiKeyStore(context).hasKey()
                            viewModel.updateSettings { setAiCoachEnabled(true) }
                        },
                        enabled = aiKey.isNotBlank()
                    ) { Text("حفظ المفتاح") }
                    if (hasAiKey) {
                        TextButton(onClick = {
                            SecureAiKeyStore(context).clear()
                            hasAiKey = false
                            viewModel.updateSettings { setAiCoachEnabled(false) }
                        }) { Text("حذف المفتاح", color = Rose) }
                    }
                }
                Text(
                    if (hasAiKey) "المفتاح محفوظ مشفراً على هذا الجهاز."
                    else "أضف مفتاحك من لوحة OpenAI لتفعيل الميزة.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (hasAiKey) Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Text(
                    "تُرسل البطاقة فقط عند الضغط على زر المدرب. لا تضع مفتاحاً مشتركاً داخل نسخة التطبيق.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        item {
            SectionCard(
                title = "القيود ومنع التهرّب",
                subtitle = "تمنع تجاوز البطاقة دون إجابة"
            ) {
                SettingSwitch(
                    title = "الوضع الصارم",
                    description = "إخفاء زر الإغلاق وتعطيل زر الرجوع، والخروج يتطلب ضغطاً مطولاً 3 ثوانٍ",
                    checked = settings.strictMode,
                    onCheckedChange = { value -> viewModel.updateSettings { setStrictMode(value) } }
                )
                SettingSwitch(
                    title = "قفل التطبيق حتى الإجابة",
                    description = "عند العودة إلى التطبيق قبل إنهاء البطاقات تظهر البطاقة من جديد",
                    checked = settings.lockAppUntilAnswered,
                    onCheckedChange = { value ->
                        viewModel.updateSettings { setLockAppUntilAnswered(value) }
                    }
                )
                SettingSwitch(
                    title = "كتابة الإجابة قبل الكشف",
                    description = "يمنع الكشف السريع عن الإجابة دون تفكير",
                    checked = settings.requireTyping,
                    onCheckedChange = { value -> viewModel.updateSettings { setRequireTyping(value) } }
                )
                SliderSetting(
                    title = "مدة قراءة السؤال",
                    value = settings.minReadSeconds,
                    range = 0..15,
                    valueLabel = "${settings.minReadSeconds} ث",
                    description = "لا يمكن إظهار الإجابة قبل مرور هذه المدة",
                    onChange = { value -> viewModel.updateSettings { setMinReadSeconds(value) } }
                )
                NumberStepper(
                    title = "رصيد التأجيل اليومي",
                    value = settings.dailySkipBudget,
                    range = 0..20,
                    suffix = "مرة",
                    description = "أقصى عدد مرات يمكن فيها تأجيل بطاقة خلال اليوم، صفر يعني المنع التام",
                    onChange = { value -> viewModel.updateSettings { setSkipBudget(value) } }
                )
                NumberStepper(
                    title = "مدة التأجيل",
                    value = settings.snoozeMinutes,
                    range = 1..60,
                    step = 5,
                    suffix = "دقيقة",
                    onChange = { value -> viewModel.updateSettings { setSnoozeMinutes(value) } }
                )
            }
        }

        item {
            SectionCard(
                title = "مظهر التطبيق والجلسة",
                subtitle = "يتحكم في الشاشة والبطاقات والنافذة التي تظهر فوق التطبيقات"
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Settings.THEME_SYSTEM to "حسب النظام",
                        Settings.THEME_DARK to "داكن",
                        Settings.THEME_LIGHT to "فاتح"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.updateSettings { setTheme(mode) } },
                            label = { Text(label) }
                        )
                    }
                }
                Text(
                    "اختر فاتحًا للحصول على خلفية بيضاء، أو حسب النظام للتبديل تلقائيًا.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        item {
            SectionCard(title = "إضافات") {
                SettingSwitch(
                    title = "قراءة البطاقة صوتياً",
                    description = "زر لقراءة السؤال أو الإجابة بالعربية أو الإنجليزية",
                    checked = settings.ttsEnabled,
                    onCheckedChange = { value -> viewModel.updateSettings { setTts(value) } }
                )
                SettingSwitch(
                    title = "اهتزاز عند ظهور البطاقة",
                    checked = settings.vibrate,
                    onCheckedChange = { value -> viewModel.updateSettings { setVibrate(value) } }
                )
                SettingSwitch(
                    title = "التقرير الأسبوعي",
                    description = "إشعار أسبوعي يقارن تقدمك بالأسبوع الماضي",
                    checked = settings.weeklyReportEnabled,
                    onCheckedChange = { value -> viewModel.updateSettings { setWeeklyReport(value) } }
                )
            }
        }

        item {
            SectionCard(title = "عن التطبيق") {
                Text(
                    "anki monter — يقرأ ملفات APKG فقط، ويعمل بالكامل داخل جهازك " +
                        "بدون أي اتصال بالإنترنت أو إرسال بيانات.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (granted) "مفعّل" else "غير مفعّل",
                style = MaterialTheme.typography.bodyMedium,
                color = if (granted) Emerald else Rose
            )
        }
        TextButton(onClick = onClick, enabled = !granted) {
            Text(if (granted) "تم" else "تفعيل")
        }
    }
}

private fun openOverlaySettings(context: Context) {
    context.startActivity(
        Intent(
            AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

private fun pickTime(context: Context, currentMinute: Int, onPicked: (Int) -> Unit) {
    TimePickerDialog(
        context,
        { _, hour, minute -> onPicked(hour * 60 + minute) },
        currentMinute / 60,
        currentMinute % 60,
        true
    ).show()
}
