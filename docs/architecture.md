# Pomni — архитектура

- Статус: утверждено человеком 2026-12-19 (T-1); T-2 (редизайн по референсам, календарь-архив, дата/время лентой, голос с главного экрана RU+EN) — утверждено человеком 2026-12-19
- Основа: `docs/adr/0001-stack-and-architecture.md`, `docs/adr/0002-t2-design-calendar-voice.md`, анализы `.agents/tasks/T-1-pomni-reminders/analysis/2026-12-19-design.md` и `.agents/tasks/T-2-redesign-calendar/analysis/2026-12-19-analysis.md` (локальные файлы процесса)

## 1. Границы MVP

Pomni — локальное Android-приложение (Kotlin, Jetpack Compose, Material 3, Room, MVVM; один модуль `app`).

Входит (T-1 и T-2):
- напоминания: создание, редактирование, удаление, отметка «выполнено»; поля — текст, дата и время, срочность, тематика, повтор (включая повтор в выбранные дни недели), флаг «нужно фото-подтверждение»;
- список: активные и выполненные; лента дат на главном экране со счётчиками активных напоминаний по дням; нижняя навигация-pill «Напоминания» / «Календарь» (T-2);
- выбор даты и времени в форме — горизонтальные ленты: даты (сегодня + 14 дней + «Дальше») и времени (слоты по 15 минут, 24-часовой формат), без диалогов `DatePickerDialog`/`TimePicker` (T-2);
- локальные уведомления в срок (допуск ≤ 60 с), повторяющиеся напоминания;
- голосовой ввод с главного экрана: кнопка микрофона на списке; после успешной записи открывается форма нового напоминания с распознанным текстом; на API 34+ — один проход с автоопределением/переключением RU/EN (`ru-RU`, `en-US`), на API 26–33 — деградация до `ru-RU`; офлайн-пакеты запрашиваются заранее (T-2);
- фото-подтверждение выполнения: если отмечен флаг, отметить выполненным можно только со снимком; после съёмки — опциональный комментарий; фото и комментарий видны в «Календаре»-архиве (T-2);
- «Календарь»-архив выполненных (T-2): сетка месяца с маркерами дней, список выполненных за выбранный день (время, текст, тема, миниатюра фото, комментарий); комментарий можно добавить/изменить позже;
- редизайн по референсам (T-2): Material 3 с переопределёнными токенами темы (§8).

Вне MVP: Vosk, бэкап/экспорт, snooze, переименование/удаление тематик, иконки/цвета тематик, «заметки без даты», детальный экран, полноэкранный просмотр фото (в архиве — только миниатюра), удаление/замена фото, фильтр архива по тематикам, ручной переключатель языка RU/EN, тап-фильтр списка по дню в ленте дат, ИИ-разбор текста, пересчёт при смене часового пояса, сеть (право `INTERNET` не объявляется), автоматический бэкап Android (`allowBackup="false"`).

## 2. Слои и пакеты

Пакет `com.pomni.app`:

| Пакет | Содержимое |
|---|---|
| `data.db` | Room: `Reminder`, `Topic`, `Urgency`, `Recurrence`, `Converters`, `ReminderDao`, `TopicDao`, `PomniDatabase` (v2), `Migrations` (`MIGRATION_1_2`) |
| `data` | `ReminderRepository` (интерфейс), `LocalReminderRepository` (реализация над DAO + `Clock`), `DefaultTopics`, `PhotoRequiredException`, `PhotoStore` (файлы фото) |
| `domain` | `RecurrenceCalculator` (чистая функция следующего срабатывания) |
| `ui` | `PomniApp` (навигация состоянием: вкладки + форма), `Formatting.kt`, `DateStrip.kt` (чистые функции ленты дат), `CompletionCommentDialog.kt`, `ui/list` (`ReminderListScreen` + `ReminderListViewModel`, `VoiceInputViewModel`), `ui/edit` (`ReminderEditScreen` + `ReminderEditViewModel` + `ReminderEditUiState`, `DuePicker.kt`), `ui/calendar` (`CalendarScreen` + `CalendarViewModel`, `CalendarData.kt`), `ui/theme/` (токены, `PomniTheme`) |
| `notifications` | `ReminderScheduler`/`AlarmReminderScheduler`, `ReminderNotifier`, `ReminderAlarmHandler`, `ReminderRescheduler`, `SchedulingReminderRepository`, receivers |
| `speech` | `SpeechToText` (интерфейс), `SpeechRecognizerClient`, `SpeechLanguage`, `OfflineModelState`, `SpeechRecognitionException` |
| `PomniApplication` | ручной DI (контейнер: БД с `MIGRATION_1_2`, репозиторий, планировщик, notifier, rescheduler, speechToText); создаёт канал уведомлений, засеивает базовые тематики, запускает перепланирование на старте |

Навигация — состояние в `PomniApp`: вкладка (`REMINDERS` / `CALENDAR`, переключается нижней навигацией-pill) и форма поверх (редактирование/создание); `BackHandler` на форме закрывает форму, на вкладке «Календарь» возвращает на «Напоминания». Библиотека навигации не используется (Navigation Compose не входит в Compose BOM и не нужна).

## 3. Модель данных и правила

### Room (версия схемы 2, `exportSchema = true`, схемы в `app/schemas/`)

T-2 (v1 → v2): добавлены колонки `completedAtUtc` и `completionComment`; миграция `MIGRATION_1_2` (`ALTER TABLE reminders ADD COLUMN completedAtUtc INTEGER`, `ALTER TABLE reminders ADD COLUMN completionComment TEXT`) зарегистрирована в `PomniApplication` (`addMigrations(MIGRATION_1_2)`); схема `2.json` экспортируется. Существующие строки после миграции получают `NULL` в новых колонках.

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
| `completedAtUtc` | `Long?` | T-2: epoch millis UTC момента отметки «выполнено»; `null` — не выполнено или старые выполненные (T-1) |
| `completionComment` | `String?` | T-2: комментарий к выполнению (опционален); `null` — нет |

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
- Валидация формы: текст после `trim` не пуст и длина ≤ 500 символов; дата/время обязательны и строго в будущем (`dueAtUtc > clock.millis()`); при редактировании существующего напоминания с **неизменённой** датой просроченная дата допускается; при `CUSTOM_DAYS` должен быть выбран хотя бы один день недели (`REPEAT_DAYS_REQUIRED`); при смене повтора на другой `repeatDays` очищаются. (Правила даты/времени в T-2 не меняются.)
- Список: активные (`isCompleted = false`) — по `dueAtUtc` по возрастанию; выполненные — отдельной секцией внизу (по `dueAtUtc` по возрастанию), показываются при включённом переключателе «Показывать выполненные» (по умолчанию выключен). «Просрочено» — вычисляемое (`!isCompleted && dueAtUtc < now`), не хранится.
- Тематика необязательна. Новая тема создаётся в форме: имя обрезается, пустое имя тему не создаёт (напоминание сохраняется без темы), существующая тема с тем же именем не дублируется — используется она.
- «Выполнено» у повторяющегося напоминания останавливает серию (одна запись; повторные срабатывания не планируются).
- **Фото-подтверждение:** если у напоминания `requirePhotoConfirmation = true`, отметить его выполненным можно только с фото: `completeReminder(id, photoPath)` с непустым путём; попытка `completeReminder` без фото или `setCompleted(id, true)` для такого напоминания → `PhotoRequiredException` (ViewModel не меняет статус). «Вернуть в активные» (`setCompleted(id, false)`) разрешено всегда. Фото — JPEG, снимается системной камерой (`ActivityResultContracts.TakePicture`, FileProvider), хранится в `filesDir/photos/reminder_<id>_<nowUtc>.jpg`; право `CAMERA` не объявляется; архив — «Календарь» (T-2), полноэкранный просмотр — вне MVP.
- **Отметка выполнения (T-2):** `completeReminder(id, photoPath)` (и `setCompleted(id, true)`) ставит `isCompleted = true`, `completionPhotoPath = photoPath`, `completedAtUtc = clock.millis()`, `completionComment = null`. `setCompleted(id, false)` ставит `isCompleted = false` и очищает `completionPhotoPath = null`, `completedAtUtc = null`, `completionComment = null`. Повторное выполнение после возврата в активные — новая метка `completedAtUtc`.
- **Комментарий (T-2):** `ReminderRepository.updateCompletionComment(id: Long, comment: String?)`: напоминание не найдено → no-op; иначе `completionComment = comment?.trim()?.takeIf { it.isNotEmpty() }` (пустая строка/пробелы → `null`); другие поля не меняются, alarm не перепланируется (`SchedulingReminderRepository` делегирует). Опционален: после фото можно «Пропустить»; позже можно добавить/изменить в архиве.
- **Архив (T-2):** выполненные группируются по локальной дате (`zone`) от `completedAtUtc ?: dueAtUtc` (старые выполненные без `completedAtUtc` показываются по `dueAtUtc`); внутри дня — по возрастанию того же эффективного времени (`completedAtUtc ?: dueAtUtc`). Фильтра по тематикам нет.
- Автоматический бэкап Android отключён: `android:allowBackup="false"`; неиспользуемые `res/xml/backup_rules.xml` и `res/xml/data_extraction_rules.xml` удалены.

## 4. Экраны и UI (T-1 этапы 2/4, редизайн T-2)

- **Нижняя навигация (T-2):** плавающая pill-панель `bottom_nav` с вкладками «Напоминания» (`tab_reminders`) и «Календарь» (`tab_calendar`); показывается на главных экранах, скрыта на форме; активная вкладка — инвертированная pill.
- **`ReminderListScreen`** (главный экран, вкладка «Напоминания»): крупный жирный заголовок «Pomni»; круглая кнопка микрофона (`mic_button`, индикатор записи `mic_progress`) и FAB «+» (`fab_add`); лента дат `date_strip` — 14 дней от сегодня, карточки `date_strip_day_<yyyyMMdd>` (сегодня — чёрная pill), счётчик активных напоминаний на день `date_strip_count_<yyyyMMdd>` (показывается, только если > 0), лента визуальная (тап не фильтрует); переключатель «Показывать выполненные» (`show_completed_switch`), предупреждения exact-alarm (`exact_alarm_warning`, `exact_alarm_grant_button`) и уведомлений (`notifications_disabled_hint`, `notifications_settings_button`); список `reminder_list`; пустое состояние `empty_state`; секция «Выполненные». Карточка напоминания `reminder_item_<id>`: белая, скругление 24 dp, чекбокс (`complete_checkbox_<id>`) или индикатор занятости (`complete_progress_<id>`), текст (выполненное — зачёркнуто), мета-строка (дата/время, тема) и pill-статусы (просрочено, срочность); тап — редактирование. Чекбокс: обычное — `setCompleted`; с `requirePhotoConfirmation` — запуск системной камеры (`TakePicture`), после успешной съёмки — `completeWithPhoto(id, "photos/<файл>")` и диалог комментария (см. ниже); при отмене — файл удаляется, ничего не меняется.
- **`ReminderEditScreen`** (форма поверх вкладок): белая карточка-форма в стиле `form_task_example` — поля на `surfaceVariant` (#F8F8F8) со скруглением, `*` у обязательных полей, chips с × (выбранная тематика — `topic_clear_button`); поле текста `reminder_text_field`; дата и время — две ленты: дат (`date_strip`, карточка «Дальше» `date_strip_more` расширяет окно на 14 дней) и времени (`time_strip`, слоты шагом 15 минут 00:00–23:45, 24-часовой формат, snapping по центру; слот `time_slot_<HHmm>`); выбор даты/слота вызывает `viewModel.onDueAtChange(dueAtMillis(date, time, zone))`; ошибки даты — существующие `DUE_REQUIRED` / `DUE_IN_PAST`; срочность (`urgency_option_normal/important/urgent`), повтор (`recurrence_selector`, дни `repeat_day_1`…`repeat_day_7`), тематика (`topic_selector`, `topic_new_field`), чекбокс «Нужно фото-подтверждение» (`require_photo_checkbox`); primary-кнопка «Сохранить» (`save_button`, #101010), «Отмена» (`cancel_button`) и в режиме редактирования «Удалить» (`delete_button`, подтверждение `delete_confirm_button`); загрузка `edit_loading`. Кнопки микрофона и переключателя языка в форме нет (T-2).
- **`CalendarScreen`** (вкладка «Календарь», T-2): заголовок, месяц со стрелками `calendar_prev_month` / `calendar_next_month`, сетка месяца `calendar_grid` (42 ячейки, неделя с понедельника; день `calendar_day_<yyyyMMdd>`, у дней с выполненными — маркер, выбранный — чёрная pill), список выбранного дня `calendar_day_list` (элемент `calendar_item_<id>`: время, текст, тема, срочность, миниатюра `photo_thumbnail_<id>` при наличии фото, комментарий и кнопка `comment_edit_button_<id>`), пустые состояния `calendar_empty` («Пока нет выполненных» / «В этот день ничего не выполнено»). Миниатюры: `BitmapFactory.decodeFile` с `inSampleSize` (~96–128 px) на `Dispatchers.IO`, кэш по id; новых зависимостей (coil) нет.
- **Комментарий (T-2):** общий диалог `CompletionCommentDialog`: поле `comment_field`, «Пропустить»/«Отмена» `comment_skip`, «Сохранить» `comment_save`. После фото — «Пропустить» оставляет комментарий пустым; в архиве — редактирование существующего (`comment_edit_button_<id>`). Сохранение вызывает `updateCompletionComment(id, text)`; пустой/пробельный текст сохраняется как `null`.
- Все строки — в `res/values/strings.xml`; testTags на ключевых узлах: `reminder_list`, `reminder_item_<id>`, `fab_add`, `mic_button`, `mic_progress`, `date_strip`, `date_strip_day_<yyyyMMdd>`, `date_strip_count_<yyyyMMdd>`, `date_strip_more`, `time_strip`, `time_slot_<HHmm>`, `reminder_text_field`, `urgency_option_normal`, `urgency_option_important`, `urgency_option_urgent`, `recurrence_selector`, `repeat_day_1`…`repeat_day_7`, `topic_selector`, `topic_clear_button`, `topic_new_field`, `require_photo_checkbox`, `save_button`, `cancel_button`, `delete_button`, `delete_confirm_button`, `complete_checkbox_<id>`, `complete_progress_<id>`, `show_completed_switch`, `empty_state`, `bottom_nav`, `tab_reminders`, `tab_calendar`, `calendar_grid`, `calendar_day_<yyyyMMdd>`, `calendar_day_list`, `calendar_item_<id>`, `calendar_empty`, `calendar_prev_month`, `calendar_next_month`, `photo_thumbnail_<id>`, `comment_field`, `comment_skip`, `comment_save`, `comment_edit_button_<id>`, `edit_loading`, `exact_alarm_warning`, `exact_alarm_grant_button`, `notifications_disabled_hint`, `notifications_settings_button`. Удалены из T-1: `reminder_due_field`, `language_selector`, `language_ru`, `language_en`.
- Файлы фото: `<provider>` `androidx.core.content.FileProvider` (authorities `${applicationId}.fileprovider`, exported=false, grantUriPermissions=true) + `res/xml/file_paths.xml` (`<files-path name="photos" path="photos/" />`).

## 5. Уведомления (T-1 этап 3)

- Планирование: `AlarmManager.setExactAndAllowWhileIdle(RTC_WAKEUP, dueAtUtc, pendingIntent)`; при `canScheduleExactAlarms() == false` (Android 14+) — неточный fallback `setAndAllowWhileIdle` и предупреждение в UI с кнопкой на `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`. `USE_EXACT_ALARM` не используется (ограничен политикой Play).
- `PendingIntent`: `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`, requestCode — от `reminder.id`, явный `ReminderAlarmReceiver`, action `com.pomni.app.action.ALARM`, extra `reminderId` (`Long`).
- Права и манифест: `POST_NOTIFICATIONS` (runtime, API 33+; запрашивается после первого сохранения напоминания), `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`; receivers: `ReminderAlarmReceiver` (не exported), `ReminderActionReceiver` (не exported), `BootCompletedReceiver` (`BOOT_COMPLETED`).
- Канал: id `reminders`, название «Напоминания», `IMPORTANCE_HIGH`, звук по умолчанию; создаётся в `PomniApplication`.
- Уведомление: small icon `ic_notification` (вектор), `contentTitle` = текст напоминания, `contentText` = дата и время в локальном формате `dd.MM.yyyy HH:mm`; тап — `MainActivity`; действие «Выполнено» (`ReminderActionReceiver`, action `com.pomni.app.action.COMPLETE`, extra `reminderId`) — для обычного напоминания отметить выполненным, отменить alarm, убрать уведомление; для напоминания с `requirePhotoConfirmation` — не отмечать, а открыть `MainActivity` (пользователь завершает с фото); приоритет по срочности (`URGENT`/`IMPORTANT` → `PRIORITY_HIGH`, иначе `PRIORITY_DEFAULT`). При отозванном `POST_NOTIFICATIONS` показ пропускается без исключения.
- Срабатывание (`ReminderAlarmHandler.onAlarm(reminderId)`): загрузить напоминание; нет или выполнено → отменить alarm; иначе показать уведомление; если `recurrence != NONE` — `next = nextAfterNow(...)` (повторять `RecurrenceCalculator.next` с `reminder.repeatDays`, пока ≤ now), сохранить `dueAtUtc = next`, запланировать alarm на `next`; для `NONE` — не перепланировать.
- Перепланирование (`ReminderRescheduler.rescheduleAll()`), идемпотентно, вызывается из `PomniApplication.onCreate` и `BootCompletedReceiver`: активные с `dueAtUtc > now` — запланировать; повторяющиеся с `dueAtUtc <= now` — догнать до ближайшего будущего срабатывания (сохранить) и запланировать; просроченные неповторяющиеся — отменить alarm (остаются «просрочено» в списке).
- Связывание с данными — декоратор `SchedulingReminderRepository(delegate, scheduler) : ReminderRepository`: `createReminder`/`updateReminder`/`completeReminder` → запланировать (если не completed); `setCompleted(id, true)`/`deleteReminder` → отменить; `setCompleted(id, false)` → запланировать; `updateCompletionComment` — делегируется без планировщика; остальные методы делегируются. `PhotoRequiredException` пробрасывается как есть (alarm не меняется).

## 6. Голос (T-1 этап 4; T-2: главный экран и RU+EN)

- `enum class SpeechLanguage(val localeTag: String) { RU("ru-RU"), EN("en-US") }`.
- `interface SpeechToText { suspend fun recognize(languages: List<SpeechLanguage>): Result<String>; suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState }`; `enum class OfflineModelState { AVAILABLE, DOWNLOAD_REQUESTED, UNSUPPORTED }`. `recognize` требует непустой список (`require(languages.isNotEmpty())`); вызывающий код передаёт `SpeechLanguage.entries` = `[RU, EN]`.
- Реализация `SpeechRecognizerClient(context)` (вызовы только с main thread; `suspendCancellableCoroutine` + `RecognitionListener`): `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, `EXTRA_LANGUAGE_MODEL = LANGUAGE_MODEL_FREE_FORM`, `EXTRA_LANGUAGE = languages.first().localeTag`, `EXTRA_PARTIAL_RESULTS = false`; на API 34+ (`Build.VERSION_CODES.UPSIDE_DOWN_CAKE`), если языков больше одного: `EXTRA_ENABLE_LANGUAGE_DETECTION = true`, `EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES = ArrayList(tags)`, `EXTRA_ENABLE_LANGUAGE_SWITCH = true`, `EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES = ArrayList(tags)`, `EXTRA_LANGUAGE_SWITCH_MAX_SWITCHES = 1`; на API < 34 — без этих extras, только `EXTRA_LANGUAGE = languages.first().localeTag` (деградация: `ru-RU` для `[RU, EN]`). Построение intent — `internal fun buildRecognizerIntent(languages: List<SpeechLanguage>, sdkInt: Int): Intent` (тестируется без смены SDK Robolectric). T-2 этап 4 добавляет в intent `EXTRA_PREFER_OFFLINE = true` и `EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS = 2500L` (см. §9).
- `onResults` → первый элемент `RESULTS_RECOGNITION` → `Result.success`; `onError` → `Result.failure(SpeechRecognitionException(code))`; отмена корутины → `cancel()` и `destroy()`; после результата/ошибки — `destroy()`.
- Офлайн-пакет: API 33+ — `checkRecognitionSupport(intent, executor, callback)`; `installedOnDeviceLanguages` содержит тег языка (равенство без учёта регистра или совпадение префикса до «-») → `AVAILABLE`; иначе `triggerModelDownload(intent)` → `DOWNLOAD_REQUESTED`; `UnsupportedOperationException` / `ERROR_CANNOT_CHECK_SUPPORT` → `UNSUPPORTED`; API < 33 → `UNSUPPORTED` (обычное распознавание). При старте приложения в фоне — `VoiceInputViewModel.prepareOfflineModels()`: `ensureOfflineModel` для RU и EN; ошибки игнорируются, `CancellationException` пробрасывается.
- **Главный экран (T-2):** `VoiceInputViewModel(speechToText)` — `uiState: StateFlow<VoiceInputUiState>` (`isRecognizing`, `resultText`, `hasError`, `errorCode`), методы `recognize(languages = SpeechLanguage.entries)` (no-op, пока идёт запись; успех с пустым/пробельным текстом → ошибка; `CancellationException` пробрасывается, а не превращается в ошибку; на отмене `resultText = null`), `cancelRecognition()` (отменяет текущую запись и сбрасывает состояние), `consumeResult()`, `consumeError()`, `prepareOfflineModels()`. `ReminderListScreen` по нажатию `mic_button`: если запись уже идёт — игнорировать; проверить `RECORD_AUDIO`, при отсутствии — запросить `RequestPermission`; при разрешении — `recognize()`. Обработка `resultText`/`hasError` — в `PomniApp` (всегда в композиции): `consumeResult()`/`consumeError()` вызываются сразу; успех при закрытой форме открывает форму **нового** напоминания с распознанным текстом (`start(null)` + `onTranscribedText(text)`), результат/ошибка при уже открытой форме сбрасываются и не открывают форму задним числом; ошибка → Snackbar на главном экране (тексты по коду `SpeechRecognitionException.code`, иначе общий; `SnackbarHostState` поднят в `PomniApp`, показ — в `rememberCoroutineScope`), форма не открывается. При ручном открытии формы (`onAddClick`/`onReminderClick`) — `cancelRecognition()`. В форме `ReminderEditScreen` голосового ввода и переключателя языка нет.
- `onTranscribedText(text)`: обрезать по краям; пустое — ничего; если поле пустое — установить, иначе дописать через пробел.
- Манифест: `<uses-permission android:name="android.permission.RECORD_AUDIO" />`, `<queries><intent><action android:name="android.speech.RecognitionService" /></intent></queries>`.

## 7. Тестируемость

- JVM-юнит-тесты (JUnit4, `kotlinx-coroutines-test`, Turbine): `RecurrenceCalculator` (включая `CUSTOM_DAYS`), `ReminderEditViewModel`/`ReminderListViewModel` с fake‑`ReminderRepository` и фиксированным `Clock`; T-2: токены темы (`PomniLightColorScheme`/`PomniDarkColorScheme`, `PomniShapes`, `PomniTypography`), `dateStripDays`/`extendDateStrip`/`timeSlots`/`dueAtMillis`/`firstAllowedSlot`/`activeCountByDay`, `VoiceInputViewModel`, `groupByDay`/`monthGrid`, `CalendarViewModel`.
- Robolectric (`@Config(sdk = [34])` / `robolectric.properties`; toolchain 17): DAO/БД in-memory, `AlarmReminderScheduler` (ShadowAlarmManager), `ReminderNotifier`, `ReminderAlarmHandler`, `ReminderRescheduler`, `SchedulingReminderRepository` (с fake scheduler); T-2: `SpeechRecognizerClient`/`buildRecognizerIntent` (языковые extras API 34+ и fallback API < 34), `MigrationTestHelper` v1→v2 (`1.json` → `MIGRATION_1_2` → `2.json`).
- На устройстве (человек): реальная доставка ≤ 60 с (в т.ч. после перезагрузки и убийства приложения), энергосбережение HyperOS, реальный SpeechRecognizer и офлайн-пакеты (RU+EN автоопределение на Android 16), диалоги разрешений, фото с камеры, редизайн и ленты, календарь-архив, миграция БД поверх установленной v1.
- Тестовые зависимости (добавляет тест-дизайнер; testImplementation): JUnit 4.13.2, kotlinx-coroutines-test 1.10.2, Turbine 1.2.1, Robolectric 4.18.1, room-testing 2.8.5, androidx.test:core 1.7.0, androidx.test.ext:junit 1.3.0. Версии продукта: Room 2.8.5, KSP 2.3.16; AGP/Kotlin/Compose/Gradle — из шаблона Android Studio, не меняются. T-2 новых зависимостей не добавляет.

## 8. Дизайн-система T-2 (утверждено человеком 2026-12-19)

Источник — референсы `.agents/tasks/T-2-redesign-calendar/references/` (выбор: `main_frame.png` — основа, `form_task_example.png` — форма, `calendar_archive_alt.png` — календарь; `calendar_archive.png` отклонён) и измеренная по пикселям палитра. Реализация — Material 3 с переопределёнными токенами (`ColorScheme` + `Shapes` + `Typography`).

Токены (`ui/theme/Color.kt`, `ui/theme/Theme.kt`, `ui/theme/Type.kt`):
- Светлая схема: фон `PomniBackground = #E5E2DB`, поверхность `PomniSurface = #FFFFFF`, текст `PomniInk = #111111`, поля `PomniField = #F8F8F8`, primary `PomniPrimary = #101010`, вторичный текст `PomniMuted = #8A8A8A`, контур `PomniOutline = #D9D6CF`.
- Тёмная схема (производная): фон `PomniBackgroundDark = #1B1A18`, поверхность `PomniSurfaceDark = #242320`, текст `PomniInkDark = #F2EFE9`, поля `PomniFieldDark = #2C2B28`, primary `PomniPrimaryDark = #F2EFE9` (onPrimary `#111111`), вторичный `PomniMutedDark = #A8A59F`, контур `PomniOutlineDark = #3A3936`.
- `PomniLightColorScheme: ColorScheme` / `PomniDarkColorScheme: ColorScheme` — M3 `lightColorScheme`/`darkColorScheme` с токенами: `background`, `surface`, `onBackground`, `onSurface`, `onSurfaceVariant`, `surfaceVariant`, `primary`, `onPrimary`, `outline` (остальные — из базовой M3-схемы); `PomniTheme(darkTheme = isSystemInDarkTheme(), dynamicColor = false, content)` использует их, dynamic color выключен.
- `PomniShapes: Shapes`: `small = 12.dp`, `medium = 16.dp`, `large = 24.dp`, `extraLarge = 32.dp`.
- `PomniTypography: Typography`: `headlineLarge` 32sp/38sp Bold, `headlineMedium` 28sp/34sp Bold, `titleLarge` 22sp/28sp Bold, `titleMedium` 17sp/24sp Bold, `bodyLarge` 16sp/24sp Normal, `bodyMedium` 14sp/20sp Normal, `bodySmall` 12sp/16sp Normal, `labelLarge` 15sp/20sp Bold, `labelMedium` 13sp/18sp Medium, `labelSmall` 11sp/14sp Medium.
- Компоненты: белые карточки (`surface`) со скруглением `large` (24 dp); pill-статусы (полностью скруглённые: просрочено/срочное — инвертированные `primary`/`onPrimary`, важное/обычное — `surfaceVariant`/`onSurfaceVariant`); поля формы — `surfaceVariant` (#F8F8F8) со скруглением `medium`; primary-кнопки — `primary` (#101010) с текстом `onPrimary`; нижняя навигация — плавающая pill; выбранные чипы — `primary`/`onPrimary`, невыбранные — `surfaceVariant`/`onSurfaceVariant`.
- Полная палитра M3 без дефолтных фиолетовых ролей (T-2 этап 2, решение человека 2026-12-19): все роли `ColorScheme` явно переопределены тёплой нейтральной палитрой — светлая/тёмная: `primaryContainer`, `secondaryContainer`, `tertiaryContainer` `#EFECE5` / `#35342F`; `onPrimaryContainer`, `onSecondaryContainer`, `onTertiaryContainer` `#111111` / `#F2EFE9`; `secondary` `#5A564F` / `#C9C5BE`; `tertiary` `#6B665E` / `#C9C5BE`; `onSecondary`, `onTertiary` `#FFFFFF` / `#111111`; `error` `#B3261E` / `#F2B8B5`; `onError` `#FFFFFF` / `#601410`; `errorContainer` `#F9DEDC` / `#8C1D18`; `onErrorContainer` `#410E0B` / `#F9DEDC`; `inverseSurface` `#111111` / `#F2EFE9`; `inverseOnSurface` `#F2EFE9` / `#1B1A18`; `inversePrimary` `#D9D6CF` / `#111111`; `outlineVariant` `#EAE7E0` / `#33322F`; `scrim` `#000000`; `surfaceTint` = `primary` (`#101010` / `#F2EFE9`); `surfaceBright` `#FFFFFF` / `#2E2D2A`; `surfaceDim` `#D9D6CF` / `#161514`; `surfaceContainerLowest` `#FFFFFF` / `#161514`; `surfaceContainerLow` `#FAF8F4` / `#1F1E1C`; `surfaceContainer` `#F2EFE9` / `#242320`; `surfaceContainerHigh` `#EAE7E0` / `#2C2B28`; `surfaceContainerHighest` `#E5E2DB` / `#34332F`.

## 9. Полировка T-2 (этап 4)

- 4.1 `CancellationException`: старые `runCatching` вокруг `ensureOfflineModel` в `ReminderEditScreen` удалены в этапе 2 вместе с голосовой частью формы; новый код (`VoiceInputViewModel`, `PomniApp`, `ReminderListScreen`) не глотает отмену: `CancellationException` пробрасывается, в состоянии ошибки не отражается. Аудит остальных `runCatching` в `app/src/main` — в этапе 4.
- 4.2 Тесты `SpeechRecognizerClientTest`: тест отмены различает `cancel()` и `destroy()` (мутация «убрать `cancel()`» роняет тест); покрыты ветка `UnsupportedOperationException → UNSUPPORTED` и префиксное сопоставление языка (`installed` `"ru"`/`"ru-RU"`).
- 4.3 Гонка `rescheduleAll`: код не меняется (в проде безопасно — перечитывание `getReminder(id)` перед действием); при возврате флейка — чинить тест.
- 4.4 `recognize`: в intent добавляются `EXTRA_PREFER_OFFLINE = true` и таймаут тишины `EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS = 2500L` (оба для любых языков/API).
