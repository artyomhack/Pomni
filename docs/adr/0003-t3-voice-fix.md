# ADR-0003. T-3: исправление голосового ввода на устройстве

- Статус: принято (исправление по итогам проверки на устройстве 2026-12-19)
- Связано: `docs/adr/0002-t2-design-calendar-voice.md`, `docs/architecture.md` §§6, 10

## Контекст

После T-2 на POCO X6 5G (Android 16, сервис распознавания по умолчанию — Google TTS, офлайн-пакеты `ru-RU`/`en-US` отсутствуют) голосовой ввод не работал:
- с `EXTRA_PREFER_OFFLINE = true` (T-2 этап 4) Google TTS запускал офлайн-распознаватель Soda и завершался с `LANGUAGE_PACK_ERROR` (код 13) — пользователь видел «Язык не поддерживается распознаванием»;
- после удаления `EXTRA_PREFER_OFFLINE` онлайн-распознаватель Google TTS присылал текст в `onPartialResults` (финальный partial) и `onSegmentResults`, а в `onResults` в конце сессии — пустой `Bundle`; слушатель, обрабатывавший только `onResults`, возвращал `ERROR_NO_MATCH` («Речь не распознана»), форма не открывалась;
- таймаут тишины `EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS`, переданный как `Long`, Google TTS игнорировал (`expected Integer`);
- повторное нажатие на кнопку микрофона во время записи игнорировалось — отменить запись было нельзя;
- человек попросил заменить кружок загрузки во время записи на анимацию волн.

## Решения

1. **Intent распознавания.** `EXTRA_PARTIAL_RESULTS = true`; `EXTRA_PREFER_OFFLINE` не задаётся; `EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS = SILENCE_TIMEOUT_MS` (2500, `Int`); `EXTRA_LANGUAGE = languages.first().localeTag`; на API 34+ при нескольких языках — extras автоопределения/переключения `ru-RU`/`en-US` (как в T-2). Сигнатура для тестов: `buildRecognizerIntent(languages, sdkInt = Build.VERSION.SDK_INT)`.
2. **Сбор результата.** `RecognitionListener` копит транскрипт: `onPartialResults` заменяет его последним непустым текстом, `onSegmentResults` дописывает сегменты через пробел, `onEndOfSegmentedSession` завершает накопленным текстом; `onResults` берёт первый непустой элемент `RESULTS_RECOGNITION`, иначе накопленный транскрипт; `onError` возвращает ошибку (или накопленный текст, если он уже есть); пустой итог → `ERROR_NO_MATCH`.
3. **Отмена.** Второе нажатие `mic_button` во время записи вызывает `VoiceInputViewModel.cancelRecognition()` → отмена корутины → `SpeechRecognizer.cancel()` и `destroy()`; состояние сбрасывается без Snackbar.
4. **Индикатор записи.** Вместо `CircularProgressIndicator` — `RecordingWaves` (5 анимированных полос, `testTag("mic_progress")` сохранён).
5. **Офлайн-модели.** `ensureOfflineModel`/`prepareOfflineModels` оставлены без изменений. В T-3 добавлен `SpeechToText.downloadOfflineModel(language): OfflineDownloadResult` (`checkRecognitionSupport`, затем `triggerModelDownload` с `ModelDownloadListener` на API 34+, ожидание первого колбэка до 3 с) и кнопка скачивания офлайн-пакетов из Snackbar.
6. **Завершение по стабильному partial.** Офлайн-Soda на втором устройстве (Redmi, Android 16, пакет `ru-RU`) держит continuous-сессию открытой, а текст отдаёт стабильным partial без `android.speech.extra.UNSTABLE_TEXT`; слушатель завершает распознавание сразу при получении такого partial (не дожидаясь `onResults`), нестабильные partial только обновляют транскрипт.
7. **Языковые extras.** `EXTRA_ENABLE_LANGUAGE_SWITCH` передаётся строкой `RecognizerIntent.LANGUAGE_SWITCH_BALANCED` (по SDK это String, boolean Google TTS игнорировал).
8. **Офлайн-сообщение и кнопка.** Добавлено нормальное право `ACCESS_NETWORK_STATE` (не `INTERNET`), `NetworkMonitor`/`AndroidNetworkMonitor` (`NET_CAPABILITY_INTERNET` + `VALIDATED`). При ошибке распознавания без сети `VoiceInputViewModel` ставит `offlinePackagesRequired = true`; `PomniApp` показывает Snackbar «Нет интернета…» с кнопкой «Скачать пакеты» (при отсутствии сети — сообщение «нужен интернет» с той же кнопкой), по нажатию вызывает `downloadOfflineModels()` (RU и EN) и показывает итог.
9. **Иконка приложения.** Из референса `icon_pomni.png` сгенерированы adaptive icon (фон `#E8D9D3`, foreground/monochrome с логотипом на 75% масштаба) и legacy PNG (квадратная и круглая) для всех плотностей; старые стандартные ресурсы удалены.

## Последствия и риски

- Зависимость от формата результатов Google TTS (partial/segment, пустой `onResults`): формат проверен на Android 16 / Google TTS; при смене поведения сервиса слушатель уже покрывает оба пути (`onResults` и накопленный partial/segment), правки не потребуют смены контракта `SpeechToText`.
- Автоопределение/переключение RU+EN на API 34+ оставлено через языковые extras без `EXTRA_PREFER_OFFLINE`; на устройстве проверено: «купить хлеб» и «buy milk» распознаются корректно. На API 26–33 — деградация до `ru-RU`.
- Google TTS логирует отказ включать language detection/switch при `EXTRA_PREFER_OFFLINE = false`, но онлайн-распознавание с этими extras на устройстве дало корректный результат для RU и EN; при регрессии — вернуться к проверке на устройстве.
- UI (волны записи, Snackbar с кнопкой скачивания) не покрыт Compose-тестами — проверяется человеком на устройстве; логика распознавания и офлайн-итогов покрыта Robolectric/JVM-тестами (`SpeechRecognizerClientTest`, `VoiceInputViewModelOfflineTest`).
- На старом POCO X6 офлайн-пакеты `ru-RU`/`en-US` не установлены (кнопка скачивания без интернета показывает подсказку «нужен интернет»; при включённом интернете запускается `triggerModelDownload`), на Redmi доступен офлайн `ru-RU` и голос работает без сети. Английский офлайн заработает после установки пакета `en-US`.
