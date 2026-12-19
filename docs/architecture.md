# Pomni — архитектура MVP

- Статус: утверждено человеком 2026-12-19 (с правками: повтор по выбранным дням недели, базовые тематики по умолчанию, фото-подтверждение выполнения)
- Основа: `docs/adr/0001-stack-and-architecture.md`, анализ `.agents/tasks/T-1-pomni-reminders/analysis/2026-12-19-design.md` (локальный файл процесса)

## 1. Границы MVP

Pomni — локальное Android-приложение (Kotlin, Jetpack Compose, Material 3, Room, MVVM; один модуль `app`).

В MVP входит:
- напоминания: создание, редактирование, удаление, отметка «выполнено»; поля — текст, дата и время, срочность, тематика, повтор (включая повтор в выбранные дни недели), флаг «нужно фото-подтверждение»;
- список: активные и выполненные;
- локальные уведомления в срок (допуск ≤ 60 с), повторяющиеся напоминания;
- голосовой ввод текста (ru-RU — основной, en-US — база), офлайн-пакеты запрашиваются/скачиваются заранее и по умолчанию;
- фото-подтверждение выполнения: если при создании напоминания отмечен флаг, отметить его выполненным можно только со снимком (фото хранится локально как памятка для будущего архива Pomni).

Вне MVP: Vosk, бэкап/экспорт, snooze, переименование/удаление тематик, иконки/цвета тематик, «заметки без даты», детальный экран, экран архива фото, ИИ-разбор текста, пересчёт при смене часового пояса, сеть (право `INTERNET` не объявляется), автоматический бэкап Android (`allowBackup="false"`).

## 2. Слои и пакеты

Пакет `com.pomni.app`:

| Пакет | Содержимое |
|---|---|
| `data.db` | Room: `Reminder`, `Topic`, `Urgency`, `Recurrence`, `Converters`, `ReminderDao`, `TopicDao`, `PomniDatabase` |
| `data` | `ReminderRepository` (интерфейс), `LocalReminderRepository` (реализация над DAO + `Clock`), `DefaultTopics`, `PhotoRequiredException`, `PhotoStore` (файлы фото) |
| `domain` | `RecurrenceCalculator` (чистая функция следующего срабатывания) |
| `ui` | `PomniApp` (навигация состоянием), `ReminderListScreen` + `ReminderListViewModel`, `ReminderEditScreen` + `ReminderEditViewModel`, `ui/theme/` |
| `notifications` | этап 3: `ReminderScheduler`/`AlarmReminderScheduler`, `ReminderNotifier`, `ReminderAlarmHandler`, `ReminderRescheduler`, `SchedulingReminderRepository`, receivers |
| `speech` | этап 4: `SpeechToText` (интерфейс), `SpeechRecognizerClient`, `SpeechLanguage`, `OfflineModelState` |
| `PomniApplication` | ручной DI (контейнер: БД, репозиторий, планировщик, notifier, rescheduler); создаёт канал уведомлений, засеивает базовые тематики, запускает перепланирование на старте |

Навигация — состояние в `PomniApp`: `sealed interface Screen { data object List; data class Edit(val reminderId: Long?) }`, `BackHandler` на форме → список. Библиотека навигации не используется (Navigation Compose не входит в Compose BOM; на два экрана не нужна).

## 3. Модель данных и правила

### Room (версия схемы 1, `exportSchema = true`, схемы в `app/schemas/`)

`reminders`:

| Поле | Тип | Примечание |
|---|---|---|
| `id` | `Long` PK autoGenerate | |
| `text` | `String` | сохраняется обрезанным по краям (`trim`) |
| `dueAtUtc` | `Long` | epoch millis UTC |
| `urgency` | `Urgency` → TEXT (имя) | `NORMAL` (по умолчанию), `IMPORTANT`, `URGENT` |
| `topicId` | `Long?` FK → `topics.id` | `ON DELETE SET NULL`; индекс |
| `isCompleted` | `Boolean` | по умолчанию `false` |
| `recurrence` | `Recurrence` → TEXT (имя) | `NONE` (по умолчанию), `DAILY`, `WEEKLY`, `MONTHLY`, `CUSTOM_DAYS` |
| `repeatDays` | `Set<DayOfWeek>` → TEXT | ISO-имена через запятую (`MONDAY,WEDNESDAY`), пусто = `""`; значимо только при `CUSTOM_DAYS` |
| `requirePhotoConfirmation` | `Boolean` | по умолчанию `false` — «нужно фото-подтверждение» |
| `completionPhotoPath` | `String?` | относительный путь фото от `filesDir`, `photos/<имя>.jpg`; `null` — нет фото |
| `createdAtUtc` | `Long` | epoch millis UTC |

Индексы: `dueAtUtc`, `topicId`.

`topics`: `id` Long PK autoGenerate, `name` String UNIQUE (trim), `createdAtUtc` Long. Тематика — текстовый тег (чип); иконок/цветов в MVP нет.

Базовые тематики (`DefaultTopics.NAMES`): «Работа», «Дом», «Личное» — создаются идемпотентно при первом запуске (`LocalReminderRepository.ensureDefaultTopics()` из `PomniApplication.onCreate`); существующие темы с теми же именами не дублируются. Пользователь добавляет свои темы в форме напоминания.

Подписи (`strings.xml`): срочность — «Обычное», «Важное», «Срочное»; повтор — «Не повторять», «Каждый день», «Каждую неделю», «Каждый месяц», «В выбранные дни»; дни недели — «Пн», «Вт», «Ср», «Чт», «Пт», «Сб», «Вс».

### Правила

- Время — всегда через внедряемый `java.time.Clock`; в коде не вызывать `System.currentTimeMillis()` (кроме UI-форматирования при необходимости).
- Следующее срабатывание повтора: `RecurrenceCalculator.next(previousDueAtUtc: Long, recurrence: Recurrence, selectedDays: Set<DayOfWeek>, zone: ZoneId): Long` — от **запланированного** времени `previousDueAtUtc` (не от фактического срабатывания — без дрейфа), в календарных единицах `zone`:
  - `NONE` → `previousDueAtUtc`;
  - `DAILY` → `plusDays(1)`; `WEEKLY` → `plusWeeks(1)`; `MONTHLY` → `plusMonths(1)` (клампинг конца месяца — `plusMonths` сам);
  - `CUSTOM_DAYS` → следующий день в `zone` строго после `previousDueAtUtc` (перебор `plusDays(k)`, k = 1..7), чей `dayOfWeek` в `selectedDays`; локальное время сохраняется; пустой `selectedDays` → `IllegalArgumentException`.
- Валидация формы: текст после `trim` не пуст и длина ≤ 500 символов; дата/время обязательны и строго в будущем (`dueAtUtc > clock.millis()`); при редактировании существующего напоминания с **неизменённой** датой просроченная дата допускается; при `CUSTOM_DAYS` должен быть выбран хотя бы один день недели (`REPEAT_DAYS_REQUIRED`); при смене повтора на другой `repeatDays` очищаются.
- Список: активные (`isCompleted = false`) — по `dueAtUtc` по возрастанию; выполненные — отдельной секцией внизу (по `dueAtUtc` по возрастанию), показываются при включённом переключателе «Показывать выполненные» (по умолчанию выключен). «Просрочено» — вычисляемое (`!isCompleted && dueAtUtc < now`), не хранится.
- Тематика необязательна. Новая тема создаётся в форме: имя обрезается, пустое имя тему не создаёт (напоминание сохраняется без темы), существующая тема с тем же именем не дублируется — используется она.
- «Выполнено» у повторяющегося напоминания останавливает серию (одна запись; повторные срабатывания не планируются).
- **Фото-подтверждение:** если у напоминания `requirePhotoConfirmation = true`, отметить его выполненным можно только с фото: `completeReminder(id, photoPath)` с непустым путём; попытка `completeReminder` без фото или `setCompleted(id, true)` для такого напоминания → `PhotoRequiredException` (ViewModel не меняет статус). «Вернуть в активные» (`setCompleted(id, false)`) разрешено всегда, `completionPhotoPath` при этом очищается. Фото — JPEG, снимается системной камерой (`ActivityResultContracts.TakePicture`, FileProvider), хранится в `filesDir/photos/reminder_<id>_<nowUtc>.jpg`; право `CAMERA` не объявляется; экран архива/просмотра фото — позже.
- Автоматический бэкап Android отключён: `android:allowBackup="false"`; неиспользуемые `res/xml/backup_rules.xml` и `res/xml/data_extraction_rules.xml` удаляются.

## 4. Экраны и UI (этап 2, расширение этапа 4)

- `ReminderListScreen`: Scaffold, TopAppBar «Pomni», FAB «+» (создать), LazyColumn активных, переключатель «Показывать выполненные», секция выполненных, пустое состояние «Пока нет напоминаний». Элемент: текст, дата/время, срочность (цвет/иконка), тема (если есть), чекбокс «выполнено»; тап — редактирование. Чекбокс: для обычного напоминания — `setCompleted`; для напоминания с `requirePhotoConfirmation` и ещё не выполненного — запуск системной камеры (`TakePicture`), после успешной съёмки — `completeWithPhoto(id, "photos/<файл>")`; при отмене — ничего.
- `ReminderEditScreen`: OutlinedTextField текста; выбор даты и времени (DatePickerDialog + TimePickerDialog Material 3); срочность (SegmentedButton/FilterChip); повтор (выпадающий список; при «В выбранные дни» — 7 чипов дней недели Пн..Вс, testTags `repeat_day_1`..`repeat_day_7` по ISO-номеру); тематика (выбор из списка + поле «Новая тема»); чекбокс «Нужно фото-подтверждение»; «Сохранить»; в режиме редактирования — «Удалить» с AlertDialog-подтверждением; ошибки валидации у полей. На этапе 4 — кнопка микрофона и переключатель языка RU/EN.
- Все строки — в `res/values/strings.xml`; testTags на ключевых узлах: `reminder_list`, `reminder_item_<id>`, `fab_add`, `reminder_text_field`, `reminder_due_field`, `urgency_option_normal`, `urgency_option_important`, `urgency_option_urgent`, `recurrence_selector`, `repeat_day_1`…`repeat_day_7`, `topic_selector`, `topic_new_field`, `require_photo_checkbox`, `save_button`, `delete_button`, `delete_confirm_button`, `complete_checkbox_<id>`, `show_completed_switch`, `empty_state`, `mic_button`, `language_selector`.
- Файлы фото: `<provider>` `androidx.core.content.FileProvider` (authorities `${applicationId}.fileprovider`, exported=false, grantUriPermissions=true) + `res/xml/file_paths.xml` (`<files-path name="photos" path="photos/" />`).

## 5. Уведомления (этап 3)

- Планирование: `AlarmManager.setExactAndAllowWhileIdle(RTC_WAKEUP, dueAtUtc, pendingIntent)`; при `canScheduleExactAlarms() == false` (Android 14+) — неточный fallback `setAndAllowWhileIdle` и предупреждение в UI с кнопкой на `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`. `USE_EXACT_ALARM` не используется (ограничен политикой Play).
- `PendingIntent`: `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`, requestCode — от `reminder.id`, явный `ReminderAlarmReceiver`, action `com.pomni.app.action.ALARM`, extra `reminderId` (`Long`).
- Права и манифест: `POST_NOTIFICATIONS` (runtime, API 33+; запрашивается после первого сохранения напоминания), `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`; receivers: `ReminderAlarmReceiver` (не exported), `ReminderActionReceiver` (не exported), `BootCompletedReceiver` (`BOOT_COMPLETED`).
- Канал: id `reminders`, название «Напоминания», `IMPORTANCE_HIGH`, звук по умолчанию; создаётся в `PomniApplication`.
- Уведомление: small icon `ic_notification` (вектор), `contentTitle` = текст напоминания, `contentText` = дата и время в локальном формате `dd.MM.yyyy HH:mm`; тап — `MainActivity`; действие «Выполнено» (`ReminderActionReceiver`, action `com.pomni.app.action.COMPLETE`, extra `reminderId`) — для обычного напоминания отметить выполненным, отменить alarm, убрать уведомление; для напоминания с `requirePhotoConfirmation` — не отмечать, а открыть `MainActivity` (пользователь завершает с фото); приоритет по срочности (`URGENT`/`IMPORTANT` → `PRIORITY_HIGH`, иначе `PRIORITY_DEFAULT`). При отозванном `POST_NOTIFICATIONS` показ пропускается без исключения.
- Срабатывание (`ReminderAlarmHandler.onAlarm(reminderId)`): загрузить напоминание; нет или выполнено → отменить alarm; иначе показать уведомление; если `recurrence != NONE` — `next = nextAfterNow(...)` (повторять `RecurrenceCalculator.next` с `reminder.repeatDays`, пока ≤ now), сохранить `dueAtUtc = next`, запланировать alarm на `next`; для `NONE` — не перепланировать.
- Перепланирование (`ReminderRescheduler.rescheduleAll()`), идемпотентно, вызывается из `PomniApplication.onCreate` и `BootCompletedReceiver`: активные с `dueAtUtc > now` — запланировать; повторяющиеся с `dueAtUtc <= now` — догнать до ближайшего будущего срабатывания (сохранить) и запланировать; просроченные неповторяющиеся — отменить alarm (остаются «просрочено» в списке).
- Связывание с данными — декоратор `SchedulingReminderRepository(delegate, scheduler) : ReminderRepository`: `createReminder`/`updateReminder`/`completeReminder` → запланировать (если не completed); `setCompleted(id, true)`/`deleteReminder` → отменить; `setCompleted(id, false)` → запланировать; остальные методы делегируются. Сигнатуры ViewModel и репозитория этапа 2 не меняются; `PhotoRequiredException` пробрасывается как есть (alarm не меняется).

## 6. Голос (этап 4)

- `enum class SpeechLanguage(val localeTag: String) { RU("ru-RU"), EN("en-US") }`.
- `interface SpeechToText { suspend fun recognize(language: SpeechLanguage): Result<String>; suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState }`; `enum class OfflineModelState { AVAILABLE, DOWNLOAD_REQUESTED, UNSUPPORTED }`.
- Реализация `SpeechRecognizerClient(context: Context)` на `android.speech.SpeechRecognizer` (вызовы только с main thread; `suspendCancellableCoroutine` + `RecognitionListener`): `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, `EXTRA_LANGUAGE_MODEL = LANGUAGE_MODEL_FREE_FORM`, `EXTRA_LANGUAGE = language.localeTag`; `onResults` → первый элемент `RESULTS_RECOGNITION`; `onError` → `Result.failure`; `destroy()` после завершения/отмены.
- Офлайн-пакет: API 33+ — `checkRecognitionSupport(intent, executor, callback)`; языка нет в `installedOnDeviceLanguages` → `triggerModelDownload(intent)` → `DOWNLOAD_REQUESTED`; язык установлен → `AVAILABLE`; сервис не умеет проверять → `UNSUPPORTED`; API < 33 → `UNSUPPORTED` (обычное распознавание). `EXTRA_PREFER_OFFLINE` — по возможности.
- Манифест: `<uses-permission android:name="android.permission.RECORD_AUDIO" />`, `<queries><intent><action android:name="android.speech.RecognitionService" /></intent></queries>`.
- Форма: кнопка микрофона (`mic_button`) и переключатель языка (`language_selector`, по умолчанию RU, в рамках сессии); при первом открытии формы — `ensureOfflineModel(RU)` в фоне (заранее запросить скачивание пакета), при переключении языка — для выбранного; по нажатию микрофона — запрос `RECORD_AUDIO` (если не выдан), `ensureOfflineModel(язык)`, `recognize(язык)`; успех → `ReminderEditViewModel.onTranscribedText(text)`; ошибка → Snackbar, текст поля не меняется.
- `onTranscribedText(text)`: обрезать по краям; пустое — ничего; если поле пустое — установить, иначе дописать через пробел.

## 7. Тестируемость

- JVM-юнит-тесты (JUnit4, `kotlinx-coroutines-test`, Turbine): `RecurrenceCalculator` (включая `CUSTOM_DAYS`), `ReminderEditViewModel`/`ReminderListViewModel` с fake‑`ReminderRepository` и фиксированным `Clock`.
- Robolectric (`@Config(sdk = [34])` / `robolectric.properties`; toolchain 17): DAO/БД in-memory, `AlarmReminderScheduler` (ShadowAlarmManager), `ReminderNotifier`, `ReminderAlarmHandler`, `ReminderRescheduler`, `SchedulingReminderRepository` (с fake scheduler).
- На устройстве (человек): реальная доставка ≤ 60 с (в т.ч. после перезагрузки и убийства приложения), энергосбережение HyperOS, реальный SpeechRecognizer и офлайн-пакеты, диалоги разрешений, фото с камеры.
- Тестовые зависимости (добавляет тест-дизайнер; testImplementation): JUnit 4.13.2, kotlinx-coroutines-test 1.10.2, Turbine 1.2.1, Robolectric 4.18.1, room-testing 2.8.5, androidx.test:core 1.7.0, androidx.test.ext:junit 1.3.0. Версии продукта: Room 2.8.5, KSP 2.3.16 (утверждены спецификацией этапа 2); AGP/Kotlin/Compose/Gradle — из шаблона Android Studio, не меняются.
