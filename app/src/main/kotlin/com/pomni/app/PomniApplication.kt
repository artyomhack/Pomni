package com.pomni.app

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.room.Room
import com.pomni.app.data.AppSettings
import com.pomni.app.data.BackupManager
import com.pomni.app.data.LocalReminderRepository
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.TopicIconBitmapCache
import com.pomni.app.data.TopicIconStore
import com.pomni.app.data.db.MIGRATION_1_2
import com.pomni.app.data.db.MIGRATION_2_3
import com.pomni.app.data.db.MIGRATION_3_4
import com.pomni.app.data.db.MIGRATION_4_5
import com.pomni.app.data.db.MIGRATION_5_6
import com.pomni.app.data.db.MIGRATION_6_7
import com.pomni.app.data.db.MIGRATION_7_8
import com.pomni.app.data.db.MIGRATION_8_9
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.notifications.AlarmReminderScheduler
import com.pomni.app.notifications.MissedSummaryScheduler
import com.pomni.app.notifications.ReminderAlarmHandler
import com.pomni.app.notifications.ReminderNotifier
import com.pomni.app.notifications.ReminderRescheduler
import com.pomni.app.notifications.ReminderScheduler
import com.pomni.app.notifications.SchedulingReminderRepository
import com.pomni.app.speech.AndroidNetworkMonitor
import com.pomni.app.speech.NetworkMonitor
import com.pomni.app.speech.SpeechRecognizerClient
import com.pomni.app.speech.SpeechToText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

/** Состояние стартовой предзагрузки: прогресс 0..1 и готовность показать приложение. */
data class StartupState(
    val progress: Float = 0f,
    val ready: Boolean = false,
)

class PomniApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifier.ensureChannel()
        applicationScope.launch {
            container.runStartup()
        }
    }
}

class AppContainer(application: Application) {
    val clock: Clock = Clock.systemDefaultZone()
    val zone: ZoneId = ZoneId.systemDefault()

    val database: PomniDatabase = buildPomniDatabase(application)

    val photoStore: PhotoStore = PhotoStore(application, clock)

    val settings: AppSettings = AppSettings(application)

    val scheduler: ReminderScheduler = AlarmReminderScheduler(
        context = application,
        advanceMinutesProvider = { reminder ->
            reminder.advanceReminderMinutes ?: settings.defaultAdvanceReminderMinutes.value
        },
        nowProvider = { clock.millis() },
    )

    val notifier: ReminderNotifier = ReminderNotifier(application) { settings.timeFormat.value }

    val speechToText: SpeechToText = SpeechRecognizerClient(application)

    val networkMonitor: NetworkMonitor = AndroidNetworkMonitor(application)

    val topicIconStore: TopicIconStore = TopicIconStore(application)

    val localRepository: ReminderRepository =
        LocalReminderRepository(
            reminderDao = database.reminderDao(),
            topicDao = database.topicDao(),
            versionDao = database.completionVersionDao(),
            clock = clock,
            onDeletePhotoFiles = { paths -> paths.forEach(photoStore::delete) },
        )

    /** Репозиторий для UI/приёмников: планирует и отменяет будильники при изменениях. */
    val repository: ReminderRepository = SchedulingReminderRepository(localRepository, scheduler, notifier)

    val reminderAlarmHandler: ReminderAlarmHandler =
        ReminderAlarmHandler(localRepository, scheduler, notifier, clock, zone)

    val reminderRescheduler: ReminderRescheduler =
        ReminderRescheduler(localRepository, scheduler, clock, zone)

    val missedSummaryScheduler: MissedSummaryScheduler =
        MissedSummaryScheduler(application, settings, clock, zone)

    val backupManager: BackupManager = BackupManager(
        context = application,
        database = database,
        settings = settings,
        onRestored = { reminderRescheduler.rescheduleAll() },
    )

    private val _startupState = MutableStateFlow(StartupState())
    val startupState: StateFlow<StartupState> = _startupState.asStateFlow()
    private val startupStarted = AtomicBoolean(false)

    /**
     * Предзагрузка перед показом приложения: открывает БД и миграции, досевает недостающие
     * базовые тематики, чистит пустые фото, перепланирует будильники и прогревает иконки тем.
     * Минимальная длительность нужна, чтобы стартовый баннер не мигал на быстрых устройствах.
     */
    suspend fun runStartup() {
        if (!startupStarted.compareAndSet(false, true)) return
        val startedAt = SystemClock.elapsedRealtime()
        fun update(progress: Float) {
            _startupState.value = StartupState(progress = progress, ready = false)
        }
        update(0.2f)
        try {
            localRepository.ensureDefaultTopics()
        } catch (_: Exception) {
            // Приложение всё равно должно открыться; ошибки БД проявятся в обычных экранах.
        }
        update(0.4f)
        try {
            photoStore.deleteEmptyPhotos()
        } catch (_: Exception) {
        }
        try {
            localRepository.purgeExpiredDeleted(settings.trashRetentionDays.value, clock.millis())
        } catch (_: Exception) {
        }
        update(0.55f)
        try {
            reminderRescheduler.rescheduleAll()
        } catch (_: Exception) {
        }
        update(0.75f)
        try {
            val topics = localRepository.observeTopics().first()
            topics.forEach { topic ->
                TopicIconBitmapCache.preload(topicIconStore, topic.customIconPath)
            }
        } catch (_: Exception) {
        }
        update(0.9f)
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        if (elapsed < MIN_STARTUP_MS) delay(MIN_STARTUP_MS - elapsed)
        update(1f)
        delay(180)
        _startupState.value = StartupState(progress = 1f, ready = true)
    }

    private companion object {
        // Баннер держим чуть дольше, чтобы прогресс и подпись успели прочитаться.
        const val MIN_STARTUP_MS = 1200L
    }
}

/** Продуктовая сборка БД (имя параметризовано для теста регистрации миграций). */
internal fun buildPomniDatabase(context: Context, databaseName: String = "pomni.db"): PomniDatabase =
    Room.databaseBuilder(context, PomniDatabase::class.java, databaseName)
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
        .build()
