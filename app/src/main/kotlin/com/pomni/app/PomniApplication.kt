package com.pomni.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.pomni.app.data.LocalReminderRepository
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.TopicIconStore
import com.pomni.app.data.db.MIGRATION_1_2
import com.pomni.app.data.db.MIGRATION_2_3
import com.pomni.app.data.db.MIGRATION_3_4
import com.pomni.app.data.db.MIGRATION_4_5
import com.pomni.app.data.db.MIGRATION_5_6
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.notifications.AlarmReminderScheduler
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
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.ZoneId

class PomniApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifier.ensureChannel()
        applicationScope.launch {
            container.localRepository.ensureDefaultTopics()
            container.photoStore.deleteEmptyPhotos()
            container.reminderRescheduler.rescheduleAll()
        }
    }
}

class AppContainer(application: Application) {
    val clock: Clock = Clock.systemDefaultZone()
    val zone: ZoneId = ZoneId.systemDefault()

    val database: PomniDatabase = buildPomniDatabase(application)

    val photoStore: PhotoStore = PhotoStore(application, clock)

    val scheduler: ReminderScheduler = AlarmReminderScheduler(application)

    val notifier: ReminderNotifier = ReminderNotifier(application)

    val speechToText: SpeechToText = SpeechRecognizerClient(application)

    val networkMonitor: NetworkMonitor = AndroidNetworkMonitor(application)

    val topicIconStore: TopicIconStore = TopicIconStore(application)

    val localRepository: ReminderRepository =
        LocalReminderRepository(database.reminderDao(), database.topicDao(), clock)

    /** Репозиторий для UI/приёмников: планирует и отменяет будильники при изменениях. */
    val repository: ReminderRepository = SchedulingReminderRepository(localRepository, scheduler)

    val reminderAlarmHandler: ReminderAlarmHandler =
        ReminderAlarmHandler(localRepository, scheduler, notifier, clock, zone)

    val reminderRescheduler: ReminderRescheduler =
        ReminderRescheduler(localRepository, scheduler, clock, zone)
}

/** Продуктовая сборка БД (имя параметризовано для теста регистрации миграций). */
internal fun buildPomniDatabase(context: Context, databaseName: String = "pomni.db"): PomniDatabase =
    Room.databaseBuilder(context, PomniDatabase::class.java, databaseName)
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
        .build()
