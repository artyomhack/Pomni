package com.pomni.app.ui.edit

import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Замечания ревью этапа 2: защита от повторного save() и сохранение полей, изменённых вне формы. */
class ReminderEditViewModelSaveGuardTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 19, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)
    private val futureMillis: Long = nowMillis + 3_600_000L

    private lateinit var repository: FakeReminderRepository

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    /** Репозиторий, у которого createReminder «висит» до открытия gate. */
    private class GatedReminderRepository(
        private val delegate: FakeReminderRepository,
        val gate: CompletableDeferred<Unit> = CompletableDeferred(),
    ) : ReminderRepository by delegate {
        override suspend fun createReminder(
            text: String,
            dueAtUtc: Long,
            urgency: Urgency,
            topicId: Long?,
            topicIds: List<Long>,
            recurrence: Recurrence,
            repeatDays: Set<DayOfWeek>,
            requirePhotoConfirmation: Boolean,
            alarmEnabled: Boolean,
            description: String?,
            descriptionVoicePath: String?,
            descriptionVoiceDurationMs: Long?,
            advanceReminderMinutes: List<Int>?,
        ): Long {
            gate.await()
            return delegate.createReminder(
                text = text,
                dueAtUtc = dueAtUtc,
                urgency = urgency,
                topicId = topicId,
                topicIds = topicIds,
                recurrence = recurrence,
                repeatDays = repeatDays,
                requirePhotoConfirmation = requirePhotoConfirmation,
                alarmEnabled = alarmEnabled,
                description = description,
                descriptionVoicePath = descriptionVoicePath,
                descriptionVoiceDurationMs = descriptionVoiceDurationMs,
                advanceReminderMinutes = advanceReminderMinutes,
            )
        }
    }

    @Test
    fun `second save while first is still running creates only one reminder`() {
        val gated = GatedReminderRepository(repository)
        val viewModel = ReminderEditViewModel(gated, clock)
        viewModel.start(null)
        advance()
        viewModel.onTextChange("Купить хлеб")
        viewModel.onDueAtChange(futureMillis)
        advance()

        viewModel.save()
        advance()
        viewModel.save()
        advance()
        gated.gate.complete(Unit)
        advance()

        assertEquals(1, repository.createCalls.size)
        assertTrue(viewModel.uiState.value.isSaved)

        viewModel.save()
        advance()
        assertEquals(2, repository.createCalls.size)
    }

    @Test
    fun `save on existing reminder keeps status and photo changed outside the form`() {
        repository.seed(
            Reminder(
                id = 20L,
                text = "Старое",
                dueAtUtc = futureMillis,
                requirePhotoConfirmation = true,
                createdAtUtc = 10L,
            ),
        )
        val viewModel = ReminderEditViewModel(repository, clock)
        viewModel.start(20L)
        advance()
        // Напоминание выполнили с фото вне формы (например, действие из уведомления).
        runBlocking { repository.completeReminder(20L, "photos/reminder_20_1.jpg") }
        viewModel.onTextChange("Новое")
        advance()

        viewModel.save()
        advance()

        val stored = repository.currentReminders().single { it.id == 20L }
        assertEquals("Новое", stored.text)
        assertTrue(stored.isCompleted)
        assertEquals("photos/reminder_20_1.jpg", stored.completionPhotoPath)
    }
}
