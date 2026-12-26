package com.pomni.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pomni.app.AppContainer
import com.pomni.app.R
import com.pomni.app.speech.OfflineDownloadResult
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.TopicIconBitmapCache
import com.pomni.app.ui.analytics.AnalyticsScreen
import com.pomni.app.ui.analytics.AnalyticsViewModel
import com.pomni.app.ui.archive.ArchiveScreen
import com.pomni.app.ui.calendar.CalendarScreen
import com.pomni.app.ui.calendar.CalendarViewModel
import com.pomni.app.ui.edit.ReminderEditLoadingScreen
import com.pomni.app.ui.edit.ReminderEditScreen
import com.pomni.app.ui.edit.ReminderEditViewModel
import com.pomni.app.ui.edit.defaultDueAtForNewReminder
import com.pomni.app.ui.list.ReminderListScreen
import com.pomni.app.ui.list.ReminderListViewModel
import com.pomni.app.ui.list.VoiceInputViewModel
import com.pomni.app.ui.personalization.PersonalizationScreen
import com.pomni.app.ui.personalization.PersonalizationViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val NO_REMINDER_ID = 0L
private const val PREFS_NAME = "pomni_prefs"
private const val KEY_NOTIFICATION_PERMISSION_ASKED = "notification_permission_asked"

enum class AppTab { REMINDERS, CALENDAR, ANALYTICS, ARCHIVE }

@Composable
fun PomniApp(container: AppContainer) {
    val startupState by container.startupState.collectAsStateWithLifecycle()
    if (!startupState.ready) {
        StartupLoadingBanner(progress = startupState.progress)
        return
    }
    val context = LocalContext.current
    val timeFormat by container.settings.timeFormat.collectAsStateWithLifecycle()
    val permissionsHiddenUntil by container.settings.permissionsHiddenUntil.collectAsStateWithLifecycle()
    val trashRetentionDays by container.settings.trashRetentionDays.collectAsStateWithLifecycle()
    val showAddLongPressHint by container.settings.showAddLongPressHint.collectAsStateWithLifecycle()
    val showCardLongPressHint by container.settings.showCardLongPressHint.collectAsStateWithLifecycle()
    val appVersion = remember(context) { appVersionLabel(context) }
    val scope = rememberCoroutineScope()
    var editOpen by rememberSaveable { mutableStateOf(false) }
    var personalizationOpen by rememberSaveable { mutableStateOf(false) }
    var editReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var editSession by rememberSaveable { mutableLongStateOf(0L) }
    var editFromCalendar by rememberSaveable { mutableStateOf(false) }
    var editFromArchive by rememberSaveable { mutableStateOf(false) }
    var viewReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingVoiceText by rememberSaveable { mutableStateOf("") }
    var pendingNewDueAtUtc by rememberSaveable { mutableLongStateOf(Long.MIN_VALUE) }
    var tab by rememberSaveable { mutableStateOf(AppTab.REMINDERS) }

    val voiceViewModel: VoiceInputViewModel = viewModel(
        factory = viewModelFactory {
            initializer { VoiceInputViewModel(container.speechToText, container.networkMonitor) }
        },
    )
    val calendarViewModel: CalendarViewModel = viewModel(
        factory = viewModelFactory {
            initializer { CalendarViewModel(container.repository, container.clock, container.zone) }
        },
    )
    val analyticsViewModel: AnalyticsViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AnalyticsViewModel(container.repository) }
        },
    )
    val listViewModel: ReminderListViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ReminderListViewModel(container.repository) }
        },
    )
    val personalizationViewModel: PersonalizationViewModel = viewModel(
        factory = viewModelFactory {
            initializer { PersonalizationViewModel(container.repository, container.topicIconStore) }
        },
    )
    val voiceState by voiceViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val voiceErrorMessages = mapOf(
        SpeechRecognizer.ERROR_NO_MATCH to stringResource(R.string.speech_error_no_match),
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT to stringResource(R.string.speech_error_timeout),
        SpeechRecognizer.ERROR_NETWORK to stringResource(R.string.speech_error_network),
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT to stringResource(R.string.speech_error_network),
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS to stringResource(R.string.speech_error_permission),
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED to stringResource(R.string.speech_error_language),
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE to stringResource(R.string.speech_error_language),
        SpeechRecognizer.ERROR_CLIENT to stringResource(R.string.speech_error_unavailable),
    )
    val genericVoiceError = stringResource(R.string.speech_error_generic)
    val offlineVoiceMessage = stringResource(R.string.speech_offline_message)
    val downloadPackagesLabel = stringResource(R.string.speech_download_packages)
    val downloadStartedMessage = stringResource(R.string.speech_download_started)
    val downloadAlreadyMessage = stringResource(R.string.speech_download_already)
    val downloadFailedMessage = stringResource(R.string.speech_download_failed)
    val downloadUnsupportedMessage = stringResource(R.string.speech_download_unsupported)
    val downloadNeedsInternetMessage = stringResource(R.string.speech_download_needs_internet)
    LaunchedEffect(Unit) {
        voiceViewModel.prepareOfflineModels()
        container.missedSummaryScheduler.reschedule()
    }
    // Результат и ошибка голоса обрабатываются здесь, а не в ReminderListScreen: голосовая VM
    // живёт на уровне Activity и переживает открытие формы. Результат, пришедший при уже открытой
    // форме, не должен открывать вторую форму задним числом.
    LaunchedEffect(voiceState.resultText, editOpen) {
        val text = voiceState.resultText
        // Пока открыта форма, результат забирает её собственный микрофон (поле названия/заметок).
        if (text != null && !editOpen) {
            voiceViewModel.consumeResult()
            pendingVoiceText = text
            val today = LocalDate.now(container.zone)
            val selected = listViewModel.uiState.value.filter.selectedDay ?: today
            pendingNewDueAtUtc = defaultDueAtForNewReminder(selected, today, container.clock.millis(), container.zone)
            editReminderId = NO_REMINDER_ID
            editSession += 1
            editFromCalendar = false
            editFromArchive = false
            tab = AppTab.REMINDERS
            editOpen = true
        }
    }
    LaunchedEffect(voiceState.hasError, editOpen) {
        if (voiceState.hasError && !editOpen) {
            val code = voiceState.errorCode
            val offlinePackagesRequired = voiceState.offlinePackagesRequired
            voiceViewModel.consumeError()
            run {
                if (offlinePackagesRequired) {
                    scope.launch {
                        var message = offlineVoiceMessage
                        var actionLabel = downloadPackagesLabel
                        while (true) {
                            val result = snackbarHostState.showSnackbar(
                                message = message,
                                actionLabel = actionLabel,
                                duration = SnackbarDuration.Indefinite,
                            )
                            if (result != SnackbarResult.ActionPerformed) break
                            if (!voiceViewModel.isOnline()) {
                                message = downloadNeedsInternetMessage
                                actionLabel = downloadPackagesLabel
                                continue
                            }
                            val outcome = voiceViewModel.downloadOfflineModels()
                            snackbarHostState.showSnackbar(
                                when (outcome) {
                                    OfflineDownloadResult.SCHEDULED -> downloadStartedMessage
                                    OfflineDownloadResult.ALREADY_AVAILABLE -> downloadAlreadyMessage
                                    OfflineDownloadResult.FAILED -> downloadFailedMessage
                                    OfflineDownloadResult.UNSUPPORTED -> downloadUnsupportedMessage
                                },
                            )
                            break
                        }
                    }
                } else {
                    val message = voiceErrorMessages[code] ?: genericVoiceError
                    scope.launch { snackbarHostState.showSnackbar(message) }
                }
            }
        }
    }

    var canScheduleExact by remember { mutableStateOf(container.scheduler.canScheduleExact()) }
    var notificationsEnabled by remember { mutableStateOf(areNotificationsEnabled(context)) }
    var microphoneGranted by remember { mutableStateOf(hasRecordAudioPermission(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val exactNow = container.scheduler.canScheduleExact()
                if (!canScheduleExact && exactNow) {
                    // Право точных будильников только что выдано — перепланируем уже поставленные неточные alarm.
                    scope.launch { container.reminderRescheduler.rescheduleAll() }
                }
                canScheduleExact = exactNow
                notificationsEnabled = areNotificationsEnabled(context)
                microphoneGranted = hasRecordAudioPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        notificationsEnabled = areNotificationsEnabled(context)
    }

    val requestNotificationPermissionIfNeeded: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!granted && !prefs.getBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, false)) {
                prefs.edit { putBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, true) }
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val openExactAlarmSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                "package:${context.packageName}".toUri(),
            )
            runCatching { context.startActivity(intent) }
        }
    }

    val openNotificationSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        runCatching { context.startActivity(intent) }
    }

    val topicsFlow = remember(container) { container.repository.observeTopics() }
    val topics by topicsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    // Заранее декодируем пользовательские иконки тематик в общий кэш, чтобы при переходах
    // между экранами они рисовались сразу, без промежуточного кадра с дефолтной иконкой.
    LaunchedEffect(topics) {
        topics.forEach { topic ->
            TopicIconBitmapCache.preload(container.topicIconStore, topic.customIconPath)
        }
    }

    if (!editOpen && !personalizationOpen) {
        val bottomNav: @Composable () -> Unit = {
            PomniBottomNav(
                selected = tab,
                onSelect = { target ->
                    voiceViewModel.cancelRecognition()
                    tab = target
                },
            )
        }
        Box(modifier = Modifier.fillMaxSize()) {
        when (tab) {
            AppTab.REMINDERS -> {
                ReminderListScreen(
                    viewModel = listViewModel,
                    voiceViewModel = voiceViewModel,
                    photoStore = container.photoStore,
                    iconStore = container.topicIconStore,
                    topics = topics,
                    canScheduleExact = canScheduleExact,
                    notificationsEnabled = notificationsEnabled,
                    microphoneGranted = microphoneGranted,
                    snackbarHostState = snackbarHostState,
                    timeFormat = timeFormat,
                    permissionsHiddenUntil = permissionsHiddenUntil,
                    onHidePermissionsForDay = { container.settings.hidePermissionsCardForDay() },
                    showAddLongPressHint = showAddLongPressHint,
                    showCardLongPressHint = showCardLongPressHint,
                    onDismissAddLongPressHint = { container.settings.dismissAddLongPressHint() },
                    onDismissCardLongPressHint = { container.settings.dismissCardLongPressHint() },
                    bottomBar = bottomNav,
                    onRequestExactAlarmPermission = openExactAlarmSettings,
                    onOpenNotificationSettings = openNotificationSettings,
                    onOpenMicrophoneSettings = { openAppDetailsSettings(context) },
                    onMicrophonePermissionResult = { granted -> microphoneGranted = granted },
                    onAddClick = { selectedDay ->
                        voiceViewModel.cancelRecognition()
                        pendingVoiceText = ""
                        pendingNewDueAtUtc = defaultDueAtForNewReminder(
                            selectedDay = selectedDay,
                            today = LocalDate.now(container.zone),
                            nowMillis = container.clock.millis(),
                            zone = container.zone,
                        )
                        editReminderId = NO_REMINDER_ID
                        editSession += 1
                        editFromCalendar = false
                        editFromArchive = false
                        editOpen = true
                    },
                    onReminderClick = { id ->
                        voiceViewModel.cancelRecognition()
                        viewReminderId = id
                    },
                    onEditClick = { id ->
                        voiceViewModel.cancelRecognition()
                        viewReminderId = NO_REMINDER_ID
                        pendingVoiceText = ""
                        pendingNewDueAtUtc = Long.MIN_VALUE
                        editReminderId = id
                        editSession += 1
                        editFromCalendar = false
                        editFromArchive = false
                        editOpen = true
                    },
                    onPersonalizationClick = {
                        voiceViewModel.cancelRecognition()
                        personalizationOpen = true
                    },
                )
            }
            AppTab.CALENDAR -> {
                BackHandler { tab = AppTab.REMINDERS }
                CalendarScreen(
                    viewModel = calendarViewModel,
                    photoStore = container.photoStore,
                    iconStore = container.topicIconStore,
                    topics = topics,
                    bottomBar = bottomNav,
                    zone = container.zone,
                    timeFormat = timeFormat,
                    onPlannedClick = { id ->
                        voiceViewModel.cancelRecognition()
                        viewReminderId = id
                    },
                )
            }
            AppTab.ANALYTICS -> {
                BackHandler { tab = AppTab.REMINDERS }
                AnalyticsScreen(
                    viewModel = analyticsViewModel,
                    bottomBar = bottomNav,
                    zone = container.zone,
                    timeFormat = timeFormat,
                )
            }
            AppTab.ARCHIVE -> {
                BackHandler { tab = AppTab.REMINDERS }
                ArchiveScreen(
                    viewModel = listViewModel,
                    iconStore = container.topicIconStore,
                    topics = topics,
                    bottomBar = bottomNav,
                    zone = container.zone,
                    timeFormat = timeFormat,
                    trashRetentionDays = trashRetentionDays,
                    onReminderClick = { id ->
                        voiceViewModel.cancelRecognition()
                        viewReminderId = id
                    },
                )
            }
        }
        if (viewReminderId != NO_REMINDER_ID) {
            ReminderViewHost(
                reminderId = viewReminderId,
                viewModel = listViewModel,
                iconStore = container.topicIconStore,
                photoStore = container.photoStore,
                topics = topics,
                zone = container.zone,
                timeFormat = timeFormat,
                nowMillis = container.clock.millis(),
                onEdit = { id ->
                    voiceViewModel.cancelRecognition()
                    viewReminderId = NO_REMINDER_ID
                    pendingVoiceText = ""
                    pendingNewDueAtUtc = Long.MIN_VALUE
                    editReminderId = id
                    editSession += 1
                    editFromCalendar = tab == AppTab.CALENDAR
                    editFromArchive = tab == AppTab.ARCHIVE
                    editOpen = true
                },
                onClose = { viewReminderId = NO_REMINDER_ID },
            )
        }
        }
    } else if (personalizationOpen) {
        PersonalizationScreen(
            viewModel = personalizationViewModel,
            iconStore = container.topicIconStore,
            settings = container.settings,
            backupManager = container.backupManager,
            appVersion = appVersion,
            onRescheduleSummary = { container.missedSummaryScheduler.reschedule() },
            onAdvanceSettingsChanged = {
                scope.launch { container.reminderRescheduler.rescheduleAll() }
            },
            onBack = { personalizationOpen = false },
        )
    } else {
        BackHandler {
            editOpen = false
            tab = when {
                editFromCalendar -> AppTab.CALENDAR
                editFromArchive -> AppTab.ARCHIVE
                else -> AppTab.REMINDERS
            }
        }
        val session = editSession
        val reminderId = editReminderId.takeIf { it != NO_REMINDER_ID }
        val editingExistingId = reminderId
        key(session) {
            ReminderEditRoute(
                container = container,
                voiceViewModel = voiceViewModel,
                reminderId = reminderId,
                initialText = pendingVoiceText.takeIf { it.isNotEmpty() },
                initialDueAtUtc = pendingNewDueAtUtc.takeIf { it != Long.MIN_VALUE },
                allowPastDates = editFromCalendar || editFromArchive,
                timeFormat = timeFormat,
                onDone = { saved, calendarDateUtc, deleted ->
                    val wasFromCalendar = editFromCalendar
                    val wasFromArchive = editFromArchive
                    editOpen = false
                    pendingVoiceText = ""
                    pendingNewDueAtUtc = Long.MIN_VALUE
                    editFromCalendar = false
                    editFromArchive = false
                    if (wasFromCalendar) {
                        if (saved && calendarDateUtc != null) {
                            calendarViewModel.goToDate(calendarDateUtc)
                        }
                        tab = AppTab.CALENDAR
                    } else if (wasFromArchive) {
                        tab = AppTab.ARCHIVE
                    } else {
                        tab = AppTab.REMINDERS
                    }
                    // Закрытие редактирования существующей задачи возвращает в её просмотр;
                    // после удаления просмотр закрывается и остаётся список.
                    if (editingExistingId != null && !deleted) {
                        viewReminderId = editingExistingId
                    } else {
                        viewReminderId = NO_REMINDER_ID
                    }
                    if (saved) requestNotificationPermissionIfNeeded()
                },
            )
        }
    }
}

@Composable
private fun PomniBottomNav(selected: AppTab, onSelect: (AppTab) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .testTag("bottom_nav")
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PomniNavTab(
                label = stringResource(R.string.tab_reminders),
                iconRes = R.drawable.ic_home,
                selected = selected == AppTab.REMINDERS,
                onClick = { onSelect(AppTab.REMINDERS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_reminders"),
            )
            PomniNavTab(
                label = stringResource(R.string.tab_calendar),
                iconRes = R.drawable.ic_calendar,
                selected = selected == AppTab.CALENDAR,
                onClick = { onSelect(AppTab.CALENDAR) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_calendar"),
            )
            PomniNavTab(
                label = stringResource(R.string.tab_analytics),
                iconRes = R.drawable.ic_analytics,
                selected = selected == AppTab.ANALYTICS,
                onClick = { onSelect(AppTab.ANALYTICS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_analytics"),
            )
            PomniNavTab(
                label = stringResource(R.string.tab_archive),
                iconRes = R.drawable.ic_archive,
                selected = selected == AppTab.ARCHIVE,
                onClick = { onSelect(AppTab.ARCHIVE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_archive"),
            )
        }
    }
}

@Composable
private fun PomniNavTab(
    label: String,
    @DrawableRes iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val foreground = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(19.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            ),
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun areNotificationsEnabled(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled()

@Composable
private fun ReminderEditRoute(
    container: AppContainer,
    voiceViewModel: VoiceInputViewModel,
    reminderId: Long?,
    initialText: String?,
    initialDueAtUtc: Long?,
    allowPastDates: Boolean,
    timeFormat: TimeFormat,
    onDone: (Boolean, Long?, Boolean) -> Unit,
) {
    val viewModelStoreOwner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(viewModelStoreOwner) {
        onDispose { viewModelStoreOwner.viewModelStore.clear() }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides viewModelStoreOwner) {
        val editViewModel: ReminderEditViewModel = viewModel(
            factory = viewModelFactory {
                initializer { ReminderEditViewModel(container.repository, container.clock) }
            },
        )
        var started by remember { mutableStateOf(false) }
        LaunchedEffect(reminderId, initialText, initialDueAtUtc, allowPastDates) {
            editViewModel.start(reminderId, allowPastDue = allowPastDates, initialDueAtUtc = initialDueAtUtc)
            if (!initialText.isNullOrBlank()) {
                editViewModel.onTranscribedText(initialText)
            }
            started = true
        }
        val defaultAdvanceMinutes by container.settings.defaultAdvanceReminderMinutes
            .collectAsStateWithLifecycle()
        if (started) {
            ReminderEditScreen(
                viewModel = editViewModel,
                iconStore = container.topicIconStore,
                allowPastDates = allowPastDates,
                timeFormat = timeFormat,
                defaultAdvanceReminderMinutes = defaultAdvanceMinutes,
                voiceViewModel = voiceViewModel,
                onDone = { saved ->
                    onDone(
                        saved,
                        editViewModel.uiState.value.calendarDateUtc,
                        editViewModel.uiState.value.isDeleted,
                    )
                },
            )
        } else {
            ReminderEditLoadingScreen(
                onCancel = { onDone(false, null, false) },
                title = stringResource(
                    if (reminderId == null) R.string.edit_title_new else R.string.edit_title_existing,
                ),
            )
        }
    }
}
