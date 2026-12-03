# قاعدة البيانات وبنية الكود

التخزين موزّع على ثلاثة أماكن، ولكلٍّ منها سبب:

| المكان | ماذا يحفظ | الملف |
|---|---|---|
| **Room (SQLite)** | البطاقات، سجل المراجعات، الإحصاءات اليومية، تطبيقات التنبيه | `data/db/` |
| **DataStore** | الإعدادات وحالة الجلسة المشتركة بين الخدمة والنافذة العائمة | `data/prefs/SettingsRepository.kt` |
| **الملفات** | وسائط البطاقات المستخرَجة من ملف APKG | `filesDir/decks/<id>/media/` |

اسم قاعدة البيانات: `anki_step_by_step.db` — الإصدار `1`.

---

## المخطط (Schema)

هذا هو ما يولّده Room من الكيانات في `data/db/Entities.kt`. الكيانات هي المصدر الرسمي؛
أي تعديل يجب أن يتم فيها لا في هذا الملف، مع رفع رقم الإصدار وإضافة Migration.

### `decks` — ملفات APKG المستوردة

```sql
CREATE TABLE decks (
    id             INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    name           TEXT    NOT NULL,  -- اسم العرض (مأخوذ من اسم الملف)
    sourceFileName TEXT    NOT NULL,  -- اسم ملف APKG الأصلي
    importedAt     INTEGER NOT NULL,  -- epoch millis
    cardCount      INTEGER NOT NULL,
    mediaDir       TEXT    NOT NULL   -- مسار مجلّد الوسائط المستخرجة
);
```

### `cards` — البطاقات بعد تحويلها إلى HTML

الوجهان يُبنيان **وقت الاستيراد** لا وقت العرض، لأن البطاقة تظهر أثناء تصفّح المستخدم
لتطبيق آخر ويجب أن يكون فتحها فورياً.

```sql
CREATE TABLE cards (
    id             INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    deckId         INTEGER NOT NULL,
    ankiCardId     INTEGER NOT NULL,  -- المعرّف الأصلي في أنكي
    ankiNoteId     INTEGER NOT NULL,
    subDeck        TEXT    NOT NULL,  -- "Medicine::Anatomy"
    ordinal        INTEGER NOT NULL,  -- رقم القالب / رقم الحذف في cloze
    questionHtml   TEXT    NOT NULL,
    answerHtml     TEXT    NOT NULL,
    css            TEXT    NOT NULL,  -- تنسيق نوع الملاحظة كما كتبه صاحب المجموعة
    tags           TEXT    NOT NULL,
    preview        TEXT    NOT NULL,  -- نص مجرّد للقوائم والإشعارات
    state          INTEGER NOT NULL,  -- انظر CardState أدناه
    dueAt          INTEGER NOT NULL,  -- epoch millis، صفر للبطاقات الجديدة
    intervalDays   INTEGER NOT NULL,
    easeFactor     INTEGER NOT NULL,  -- 2500 = 2.5، الحد الأدنى 1300
    reps           INTEGER NOT NULL,
    lapses         INTEGER NOT NULL,
    learningStep   INTEGER NOT NULL,
    lastReviewedAt INTEGER NOT NULL,
    isLeech        INTEGER NOT NULL,  -- 0/1، تُرفع بعد 8 مرات نسيان
    FOREIGN KEY (deckId) REFERENCES decks(id) ON DELETE CASCADE
);

CREATE INDEX index_cards_deckId              ON cards (deckId);
CREATE INDEX index_cards_dueAt               ON cards (dueAt);
CREATE INDEX index_cards_deckId_state_dueAt  ON cards (deckId, state, dueAt);
```

الفهرس الثالث هو الذي يجعل استعلام «ما المستحق الآن؟» سريعاً، وهو أكثر استعلام يتكرر.

### `review_log` — كل إجابة على حدة

```sql
CREATE TABLE review_log (
    id              INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    cardId          INTEGER NOT NULL,
    deckId          INTEGER NOT NULL,
    reviewedAt      INTEGER NOT NULL,  -- epoch millis
    dayEpoch        INTEGER NOT NULL,  -- رقم اليوم المحلي، حتى لا يُحسب التوقيت في SQL
    rating          INTEGER NOT NULL,  -- انظر Rating أدناه
    elapsedMs       INTEGER NOT NULL,  -- مسقوف بـ 5 دقائق للبطاقة الواحدة
    source          INTEGER NOT NULL,  -- 0 داخل التطبيق، 1 من النافذة العائمة
    triggerApp      TEXT    NOT NULL,  -- اسم حزمة التطبيق، فارغ للمراجعة داخل التطبيق
    previousState   INTEGER NOT NULL,
    newIntervalDays INTEGER NOT NULL
);

CREATE INDEX index_review_log_cardId     ON review_log (cardId);
CREATE INDEX index_review_log_dayEpoch   ON review_log (dayEpoch);
CREATE INDEX index_review_log_reviewedAt ON review_log (reviewedAt);
```

### `daily_stats` — مجاميع اليوم الواحد

جدول مُجمَّع (rollup) يُحدَّث في نفس المعاملة (transaction) التي تُدرج فيها المراجعة،
حتى لا تختلف أرقام المخطط البياني عن السجل الفعلي أبداً.

```sql
CREATE TABLE daily_stats (
    dayEpoch    INTEGER PRIMARY KEY NOT NULL,
    reviewed    INTEGER NOT NULL,
    correct     INTEGER NOT NULL,  -- كل تقييم عدا "أعد"
    newLearned  INTEGER NOT NULL,
    studyMillis INTEGER NOT NULL,
    skips       INTEGER NOT NULL,  -- مرات التأجيل المستهلكة من الرصيد
    blocks      INTEGER NOT NULL,  -- مرات خروج المستخدم من الوضع الصارم
    goal        INTEGER NOT NULL   -- الهدف وقت التسجيل، حتى تبقى المقارنة عادلة
);
```

### `app_triggers` — قواعد الظهور لكل تطبيق

```sql
CREATE TABLE app_triggers (
    packageName     TEXT PRIMARY KEY NOT NULL,  -- "com.instagram.android"
    label           TEXT    NOT NULL,
    intervalMinutes INTEGER NOT NULL,  -- 60 = كل ساعة
    cardsPerTrigger INTEGER NOT NULL,  -- 3 = ثلاث بطاقات في كل ظهور
    enabled         INTEGER NOT NULL,
    lastTriggeredAt INTEGER NOT NULL,  -- يُقارن بالمدة لمعرفة هل حان الوقت
    strict          INTEGER NOT NULL,  -- قفل هذا التطبيق حتى الإجابة
    totalTriggers   INTEGER NOT NULL
);
```

---

## الثوابت

```kotlin
object CardState {      // cards.state
    const val NEW        = 0   // لم تُدرس بعد
    const val LEARNING   = 1   // في خطوات التعلّم (دقيقة، ثم 10 دقائق)
    const val REVIEW     = 2   // مجدولة بالأيام
    const val RELEARNING = 3   // نُسيت وعادت إلى خطوة قصيرة
    const val SUSPENDED  = 4   // موقوفة، لا تظهر
}

object Rating {         // review_log.rating
    const val AGAIN = 1
    const val HARD  = 2
    const val GOOD  = 3
    const val EASY  = 4
}

object ReviewSource {   // review_log.source
    const val IN_APP  = 0
    const val OVERLAY = 1
}
```

---

## الإعدادات (DataStore لا SQL)

كلها في `SettingsRepository.kt` ضمن ملف `settings`:

| المفتاح | النوع | الافتراضي | المعنى |
|---|---|---|---|
| `selected_deck_id` | Long | ‎-1 | الملف قيد المراجعة |
| `daily_goal` | Int | 30 | عدد البطاقات المطلوب يومياً |
| `new_cards_per_day` | Int | 15 | حد البطاقات الجديدة |
| `active_start_minute` | Int | 900 | بداية وقت النشاط (15:00) |
| `active_end_minute` | Int | 1320 | نهايته (22:00) |
| `overlay_enabled` | Bool | true | تفعيل الظهور التلقائي |
| `strict_mode` | Bool | true | إخفاء زر الإغلاق وتعطيل الرجوع |
| `lock_app_until_answered` | Bool | true | قفل التطبيق المُراقَب |
| `min_read_seconds` | Int | 2 | مدة قراءة السؤال قبل الكشف |
| `daily_skip_budget` | Int | 3 | رصيد التأجيل، صفر = منع تام |
| `snooze_minutes` | Int | 5 | مدة التأجيل |
| `require_typing` | Bool | false | كتابة الإجابة قبل الكشف |
| `tts_enabled` | Bool | false | القراءة الصوتية |
| `weekly_report` | Bool | true | التقرير الأسبوعي |
| `theme_mode` | Int | 0 | 0 نظام، 1 داكن، 2 فاتح |

بالإضافة إلى حالة الجلسة المشتركة: `pending_cards`، `pending_trigger_app`،
`locked_package`، `locked_until`. هذه تعيش هنا لا في الذاكرة لأن الخدمة تبدأ الجلسة
والنافذة العائمة تنهيها، وهما في سياقين مختلفين.

---

## خريطة الكود

```
apkg/
  ApkgImporter.kt      فك ZIP، Zstandard، استخراج الوسائط، الإدراج في Room
  AnkiDbReader.kt      قراءة SQLite الخاص بأنكي (المخطط 11 و 18+)
  MiniProto.kt         قارئ protobuf مصغّر لحقول القوالب في المخطط الحديث
  TemplateRenderer.kt  لغة قوالب أنكي: الاستبدال، الشروط، cloze، الوسائط

data/db/               Room: الكيانات، الـ DAOs، قاعدة البيانات
data/prefs/            الإعدادات وحالة الجلسة
data/repo/             حساب الأسبوع والمقارنة والسلاسل والأوسمة

sched/
  Scheduler.kt         خوارزمية SM-2 (دالة خالصة، سهلة الاختبار)
  StudyEngine.kt       المكان الوحيد الذي يقرر البطاقة التالية ويطبّق الحدود

service/
  AppWatchService.kt   خدمة إمكانية الوصول: أي تطبيق فُتح؟ وهل حان وقت البطاقة؟
  OverlayWindow.kt     استضافة Compose في نافذة فوق التطبيقات
  OverlayService.kt    دورة حياة الجلسة الواحدة
  OverlayContent.kt    واجهة النافذة وزر الخروج بالضغط المطوّل

ui/                    شاشات Compose، الرسوم البيانية، متحكّم المراجعة المشترك
work/                  المهمة الساعية: التقرير الأسبوعي، التنبيه، الويدجت
```

### نقاط البداية للتعديل

| تريد تغيير… | ابدأ من |
|---|---|
| خوارزمية الجدولة | `sched/Scheduler.kt` |
| متى تظهر البطاقة | `service/AppWatchService.kt` → `evaluate()` |
| شكل البطاقة | `ui/components/CardHtml.kt` و `ui/study/StudyPane.kt` |
| القيود ومنع التهرّب | `ui/study/StudyController.kt` و `service/OverlayContent.kt` |
| المخطط البياني | `ui/components/Charts.kt` |
| إضافة عمود لقاعدة البيانات | `data/db/Entities.kt` + رفع `version` + Migration |
