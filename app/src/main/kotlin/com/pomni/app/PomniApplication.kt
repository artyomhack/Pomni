package com.pomni.app

import android.app.Application
import androidx.room.Room
import com.pomni.app.data.LocalReminderRepository
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.PomniDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Clock

class PomniApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        applicationScope.launch {
            container.repository.ensureDefaultTopics()
            container.photoStore.deleteEmptyPhotos()
        }
    }
}

class AppContainer(application: Application) {
    val clock: Clock = Clock.systemDefaultZone()

    val database: PomniDatabase =
        Room.databaseBuilder(application, PomniDatabase::class.java, "pomni.db").build()

    val repository: ReminderRepository =
        LocalReminderRepository(database.reminderDao(), database.topicDao(), clock)

    val photoStore: PhotoStore = PhotoStore(application)
}
