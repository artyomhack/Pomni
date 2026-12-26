package com.pomni.app.ui.edit

import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.MainDispatcherRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderEditViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 19, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)
    private val futureMillis: Long = nowMillis + 3_600_000L

    private lateinit var repository: FakeReminderRepository
    private lateinit var viewModel: ReminderEditViewModel

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
        viewModel = ReminderEditViewModel(repository, clock)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    private fun state() = viewModel.uiState.value

    private fun startNew() {
        viewModel.start(null)
        advance()
    }

    // --- К1. Создание ---

    @Test
    fun `save on new reminder stores trimmed text and all form fields`() {
        startNew()
        viewModel.onTextChange("  Купить хлеб  ")
        viewModel.onDueAtChange(futureMillis)
        viewModel.onUrgencyChange(Urgency.IMPORTANT)
        viewModel.onRecurrenceChange(Recurrence.CUSTOM_DAYS)
        viewModel.onRepeatDayToggle(DayOfWeek.MONDAY)
        viewModel.onRepeatDayToggle(DayOfWeek.FRIDAY)
        viewModel.onTopicSelect(5L)
        viewModel.onRequirePhotoChange(true)
        advance()

        viewModel.save()
        advance()

        val call = repository.createCalls.single()
        assertEquals("Купить хлеб", call.text)
        assertEquals(futureMillis, call.dueAtUtc)
        assertEquals(Urgency.IMPORTANT, call.urgency)
        assertEquals(5L, call.topicId)
        assertEquals(Recurrence.CUSTOM_DAYS, call.recurrence)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), call.repeatDays)
        assertTrue(call.requirePhotoConfirmation)
        assertTrue(state().isSaved)
    }

    // --- К2. Валидация текста ---

    @Test
    fun `save with blank text shows TEXT_EMPTY and does not save`() {
        startNew()
        viewModel.onTextChange("   ")
        viewModel.onDueAtChange(futureMillis)
        advance()

        viewModel.save()
        advance()

        assertEquals(FormError.TEXT_EMPTY, state().textError)
        assertFalse(state().isSaved)
        assertTrue(repository.createCalls.isEmpty())
    }

    @Test
    fun `onTextChange caps title at 30 characters`() {
        startNew()
        viewModel.onTextChange("A".repeat(35))
        advance()

        assertEquals(30, state().text.length)
        assertEquals("A".repeat(30), state().text)
    }

    @Test
    fun `save with loaded title longer than 30 characters shows TEXT_TOO_LONG`() {
        repository.seed(
            Reminder(
                id = 70L,
                text = "a".repeat(31),
                dueAtUtc = futureMillis,
                createdAtUtc = 1L,
            ),
        )
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(70L)
        advance()

        editing.save()
        advance()
        assertEquals(FormError.TEXT_TOO_LONG, editing.uiState.value.textError)
        assertFalse(editing.uiState.value.isSaved)
        assertTrue(repository.updateCalls.isEmpty())

        editing.onTextChange("a".repeat(30))
        editing.save()
        advance()
        assertNull(editing.uiState.value.textError)
        assertTrue(editing.uiState.value.isSaved)
    }

    @Test
    fun `save with exactly 30 characters is allowed`() {
        startNew()
        val text = "A".repeat(30)
        viewModel.onTextChange(text)
        viewModel.onDueAtChange(futureMillis)
        advance()

        viewModel.save()
        advance()

        assertNull(state().textError)
        assertTrue(state().isSaved)
        assertEquals(text, repository.createCalls.single().text)
    }

    // --- К3. Валидация даты ---

    @Test
    fun `new reminder defaults due date to now plus one minute and can be saved immediately`() {
        startNew()
        viewModel.onTextChange("Купить хлеб")
        advance()

        assertEquals(nowMillis + 60_000L, state().dueAtUtc)

        viewModel.save()
        advance()

        assertTrue(state().isSaved)
        assertNull(state().dueAtError)
        assertEquals(nowMillis + 60_000L, repository.createCalls.single().dueAtUtc)
    }

    @Test
    fun `description and voice fields are saved and loaded on edit`() {
        startNew()
        viewModel.onTextChange("С текстом")
        val blocks = listOf(
            com.pomni.app.data.DescriptionBlock.Paragraph("Жирный", bold = true),
            com.pomni.app.data.DescriptionBlock.ChecklistItem("Пункт", checked = true, strike = true),
            com.pomni.app.data.DescriptionBlock.VoiceNote("voice_notes/a.m4a", 4200L, "Подпись"),
            com.pomni.app.data.DescriptionBlock.Paragraph("Второй"),
            com.pomni.app.data.DescriptionBlock.VoiceNote("voice_notes/b.m4a", 1500L),
        )
        viewModel.onDescriptionChange(blocks)
        advance()
        viewModel.save()
        advance()

        val call = repository.createCalls.single()
        assertTrue(call.description!!.isNotEmpty())
        assertEquals(null, call.descriptionVoicePath)
        assertEquals(null, call.descriptionVoiceDurationMs)

        val savedId = repository.currentReminders().single().id
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(savedId)
        advance()
        assertEquals(blocks, editing.uiState.value.description)
    }

    @Test
    fun `save with due date in the past shows DUE_IN_PAST`() {
        startNew()
        viewModel.onTextChange("Купить хлеб")
        viewModel.onDueAtChange(nowMillis - 1)
        advance()

        viewModel.save()
        advance()

        assertEquals(FormError.DUE_IN_PAST, state().dueAtError)
        assertFalse(state().isSaved)
        assertTrue(repository.createCalls.isEmpty())
    }

    @Test
    fun `save with due date equal to now is rejected`() {
        startNew()
        viewModel.onTextChange("Купить хлеб")
        viewModel.onDueAtChange(nowMillis)
        advance()

        viewModel.save()
        advance()

        assertEquals(FormError.DUE_IN_PAST, state().dueAtError)
        assertFalse(state().isSaved)
    }

    @Test
    fun `save with due date in the future is accepted`() {
        startNew()
        viewModel.onTextChange("Купить хлеб")
        viewModel.onDueAtChange(nowMillis + 1)
        advance()

        viewModel.save()
        advance()

        assertNull(state().dueAtError)
        assertTrue(state().isSaved)
        assertEquals(1, repository.createCalls.size)
    }

    @Test
    fun `editing past due reminder without changing due date is allowed`() {
        val pastDue = nowMillis - 86_400_000L
        repository.seed(
            Reminder(id = 10, text = "Старое", dueAtUtc = pastDue, createdAtUtc = nowMillis - 200_000),
        )
        viewModel.start(10)
        advance()
        viewModel.onTextChange("Новое")
        advance()

        viewModel.save()
        advance()

        assertNull(state().dueAtError)
        assertTrue(state().isSaved)
        val updated = repository.updateCalls.single()
        assertEquals(10L, updated.id)
        assertEquals("Новое", updated.text)
        assertEquals(pastDue, updated.dueAtUtc)
    }

    @Test
    fun `editing past due reminder and moving due date to another past moment is rejected`() {
        val pastDue = nowMillis - 86_400_000L
        repository.seed(
            Reminder(id = 10, text = "Старое", dueAtUtc = pastDue, createdAtUtc = nowMillis - 200_000),
        )
        viewModel.start(10)
        advance()
        viewModel.onDueAtChange(pastDue - 1_000)
        advance()

        viewModel.save()
        advance()

        assertEquals(FormError.DUE_IN_PAST, state().dueAtError)
        assertFalse(state().isSaved)
        assertTrue(repository.updateCalls.isEmpty())
    }

    // --- К4. Редактирование ---

    @Test
    fun `start loads existing reminder fields and topics`() {
        repository.seedTopics(Topic(1, "Дом", 1), Topic(2, "Работа", 2))
        repository.seed(
            Reminder(
                id = 3,
                text = "Позвонить",
                dueAtUtc = futureMillis,
                urgency = Urgency.URGENT,
                topicId = 2,
                recurrence = Recurrence.CUSTOM_DAYS,
                repeatDays = setOf(DayOfWeek.TUESDAY),
                requirePhotoConfirmation = true,
                createdAtUtc = 99,
            ),
        )

        viewModel.start(3)
        advance()

        val s = state()
        assertEquals(3L, s.reminderId)
        assertEquals("Позвонить", s.text)
        assertEquals(futureMillis, s.dueAtUtc)
        assertEquals(Urgency.URGENT, s.urgency)
        assertEquals(Recurrence.CUSTOM_DAYS, s.recurrence)
        assertEquals(setOf(DayOfWeek.TUESDAY), s.repeatDays)
        assertEquals(2L, s.topicId)
        assertTrue(s.requirePhotoConfirmation)
        assertEquals(listOf("Дом", "Работа"), s.topics.map { it.name }.sorted())
    }

    @Test
    fun `save on existing reminder updates instead of creating`() {
        repository.seed(Reminder(id = 4, text = "Старое", dueAtUtc = futureMillis, createdAtUtc = 50))
        viewModel.start(4)
        advance()
        viewModel.onTextChange("Новое")
        advance()

        viewModel.save()
        advance()

        assertTrue(repository.createCalls.isEmpty())
        val updated = repository.updateCalls.single()
        assertEquals(4L, updated.id)
        assertEquals("Новое", updated.text)
        assertEquals(50L, updated.createdAtUtc)
        assertTrue(state().isSaved)
    }

    // --- К6. Удаление ---

    @Test
    fun `delete removes existing reminder and sets deleted flag`() {
        repository.seed(Reminder(id = 6, text = "Удалить", dueAtUtc = futureMillis, createdAtUtc = 1))
        viewModel.start(6)
        advance()

        viewModel.delete()
        advance()

        assertEquals(listOf(6L), repository.softDeleteCalls)
        assertTrue(repository.deleteCalls.isEmpty())
        assertTrue(state().isDeleted)
        assertEquals(1, repository.currentReminders().count { it.deletedAtUtc != null })
    }

    @Test
    fun `delete on a new reminder does nothing`() {
        startNew()

        viewModel.delete()
        advance()

        assertTrue(repository.deleteCalls.isEmpty())
        assertTrue(repository.softDeleteCalls.isEmpty())
        assertFalse(state().isDeleted)
    }

    // --- К7. Тематики ---

    @Test
    fun `onTopicSelect saves selected topic id`() {
        startNew()
        viewModel.onTextChange("X")
        viewModel.onDueAtChange(futureMillis)
        viewModel.onTopicSelect(7L)
        advance()

        viewModel.save()
        advance()

        assertEquals(7L, repository.createCalls.single().topicId)
        assertFalse(repository.createCalls.single().requirePhotoConfirmation)
    }

    @Test
    fun `multiple topics are toggled saved and loaded`() {
        startNew()
        viewModel.onTextChange("С темами")
        viewModel.onTopicToggle(3L)
        viewModel.onTopicToggle(7L)
        viewModel.onTopicToggle(9L)
        viewModel.onTopicToggle(7L)
        advance()

        assertEquals(setOf(3L, 9L), state().topicIds)

        viewModel.save()
        advance()

        val call = repository.createCalls.single()
        assertEquals(listOf(3L, 9L), call.topicIds)
        assertEquals(3L, call.topicId)

        val savedId = repository.currentReminders().single().id
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(savedId)
        advance()
        assertEquals(setOf(3L, 9L), editing.uiState.value.topicIds)

        editing.onTopicRemove(3L)
        advance()
        editing.save()
        advance()
        assertEquals(listOf(9L), repository.currentReminders().single().topicIds)
    }

    @Test
    fun `alarm flag is saved on create`() {
        startNew()
        viewModel.onTextChange("X")
        viewModel.onDueAtChange(futureMillis)
        viewModel.onAlarmChange(true)
        advance()

        viewModel.save()
        advance()

        assertTrue(repository.createCalls.single().alarmEnabled)
    }

    @Test
    fun `alarm flag defaults to false and is loaded on edit`() {
        startNew()
        viewModel.onTextChange("X")
        viewModel.onDueAtChange(futureMillis)
        advance()
        viewModel.save()
        advance()
        assertFalse(repository.createCalls.single().alarmEnabled)

        val savedId = repository.currentReminders().single().id
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(savedId)
        advance()
        assertFalse(editing.uiState.value.alarmEnabled)

        editing.onAlarmChange(true)
        advance()
        editing.save()
        advance()
        assertTrue(repository.currentReminders().single().alarmEnabled)
    }

    // --- К10. Валидация дней повтора ---

    @Test
    fun `save with CUSTOM_DAYS and no selected days shows REPEAT_DAYS_REQUIRED`() {
        startNew()
        viewModel.onTextChange("X")
        viewModel.onDueAtChange(futureMillis)
        viewModel.onRecurrenceChange(Recurrence.CUSTOM_DAYS)
        advance()

        viewModel.save()
        advance()

        assertEquals(FormError.REPEAT_DAYS_REQUIRED, state().repeatDaysError)
        assertFalse(state().isSaved)
        assertTrue(repository.createCalls.isEmpty())
    }

    @Test
    fun `onRepeatDayToggle adds and removes selected day`() {
        startNew()
        viewModel.onRecurrenceChange(Recurrence.CUSTOM_DAYS)
        advance()

        viewModel.onRepeatDayToggle(DayOfWeek.WEDNESDAY)
        advance()
        assertEquals(setOf(DayOfWeek.WEDNESDAY), state().repeatDays)

        viewModel.onRepeatDayToggle(DayOfWeek.WEDNESDAY)
        advance()
        assertTrue(state().repeatDays.isEmpty())
    }

    @Test
    fun `switching recurrence away from CUSTOM_DAYS clears repeat days and error`() {
        startNew()
        viewModel.onTextChange("X")
        viewModel.onDueAtChange(futureMillis)
        viewModel.onRecurrenceChange(Recurrence.CUSTOM_DAYS)
        advance()
        viewModel.save()
        advance()
        assertEquals(FormError.REPEAT_DAYS_REQUIRED, state().repeatDaysError)

        viewModel.onRecurrenceChange(Recurrence.DAILY)
        advance()

        assertNull(state().repeatDaysError)
        assertTrue(state().repeatDays.isEmpty())

        viewModel.save()
        advance()

        assertTrue(state().isSaved)
        val call = repository.createCalls.single()
        assertEquals(Recurrence.DAILY, call.recurrence)
        assertTrue(call.repeatDays.isEmpty())
    }

    // --- T-6: редактирование выполненного ---

    @Test
    fun `editing completed reminder updates content photos and comment but keeps completion date`() {
        val oldDue = nowMillis - 86_400_000L
        repository.seed(
            Reminder(
                id = 42L,
                text = "Старое",
                dueAtUtc = oldDue,
                isCompleted = true,
                requirePhotoConfirmation = true,
                completionPhotoPath = "photos/a.jpg",
                completionPhotoPaths = listOf("photos/a.jpg"),
                createdAtUtc = 10L,
                completedAtUtc = 123_456L,
                completionComment = "старый",
            ),
        )
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(42L)
        advance()

        val loaded = editing.uiState.value
        assertTrue(loaded.isCompleted)
        assertEquals(listOf("photos/a.jpg"), loaded.completionPhotos)
        assertEquals("старый", loaded.completionComment)
        assertEquals(123_456L, loaded.calendarDateUtc)

        editing.onTextChange("Новое")
        editing.onCompletionPhotosChange(listOf("photos/a.jpg", "photos/b.jpg"))
        editing.onCompletionCommentChange("  новый  ")
        advance()
        editing.save()
        advance()

        assertTrue(editing.uiState.value.isSaved)
        val stored = repository.currentReminders().single { it.id == 42L }
        assertEquals("Новое", stored.text)
        assertEquals(oldDue, stored.dueAtUtc)
        assertTrue(stored.isCompleted)
        assertEquals(123_456L, stored.completedAtUtc)
        assertEquals(123_456L, editing.uiState.value.calendarDateUtc)
        assertEquals(listOf("photos/a.jpg", "photos/b.jpg"), stored.completionPhotoPaths)
        assertEquals("photos/a.jpg", stored.completionPhotoPath)
        assertEquals("новый", stored.completionComment)
    }

    @Test
    fun `changing due date of completed reminder moves its archive day and calendar date`() {
        repository.seed(
            Reminder(
                id = 44L,
                text = "Старое",
                dueAtUtc = nowMillis - 86_400_000L,
                isCompleted = true,
                createdAtUtc = 10L,
                completedAtUtc = 123_456L,
            ),
        )
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(44L, allowPastDue = true)
        advance()

        val newDue = nowMillis - 2 * 86_400_000L
        editing.onDueAtChange(newDue)
        advance()
        editing.save()
        advance()

        assertTrue(editing.uiState.value.isSaved)
        assertEquals(newDue, editing.uiState.value.calendarDateUtc)
        val stored = repository.currentReminders().single { it.id == 44L }
        assertEquals(newDue, stored.dueAtUtc)
        assertEquals(newDue, stored.completedAtUtc)
        assertTrue(stored.isCompleted)
    }

    @Test
    fun `calendar edit of planned reminder allows past due date and exposes it for navigation`() {
        repository.seed(
            Reminder(id = 45L, text = "План", dueAtUtc = futureMillis, createdAtUtc = 10L),
        )
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(45L, allowPastDue = true)
        advance()

        val pastDue = nowMillis - 2 * 86_400_000L
        editing.onDueAtChange(pastDue)
        advance()
        editing.save()
        advance()

        assertNull(editing.uiState.value.dueAtError)
        assertTrue(editing.uiState.value.isSaved)
        assertEquals(pastDue, editing.uiState.value.calendarDateUtc)
        assertEquals(pastDue, repository.currentReminders().single { it.id == 45L }.dueAtUtc)
    }

    @Test
    fun `editing completed reminder limits photos to five and allows past due date`() {
        repository.seed(
            Reminder(
                id = 43L,
                text = "Старое",
                dueAtUtc = nowMillis - 86_400_000L,
                isCompleted = true,
                createdAtUtc = 10L,
                completedAtUtc = 123_456L,
            ),
        )
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(43L)
        advance()

        val newDue = nowMillis - 10_000L
        editing.onDueAtChange(newDue)
        editing.onCompletionPhotosChange((1..7).map { "photos/$it.jpg" })
        advance()
        assertEquals(5, editing.uiState.value.completionPhotos.size)

        editing.save()
        advance()
        assertTrue(editing.uiState.value.isSaved)
        val stored = repository.currentReminders().single { it.id == 43L }
        assertEquals(5, stored.completionPhotoPaths.size)
        assertEquals(newDue, stored.completedAtUtc)
    }

    @Test
    fun `completed reminder with non past date can be returned to active and clears completion`() = runBlocking {
        val due = nowMillis + 3_600_000L
        repository.seed(
            Reminder(
                id = 50L,
                text = "Готово",
                dueAtUtc = due,
                isCompleted = true,
                requirePhotoConfirmation = true,
                completionPhotoPath = "photos/a.jpg",
                completionPhotoPaths = listOf("photos/a.jpg", "photos/b.jpg"),
                createdAtUtc = 10L,
                completedAtUtc = 123_456L,
                completionComment = "комментарий",
            ),
        )
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(50L)
        advance()
        assertTrue(editing.uiState.value.returnToActiveAllowed)

        val newDue = nowMillis + 7_200_000L
        editing.onDueAtChange(newDue)
        editing.onReturnToActiveChange(true)
        advance()
        assertTrue(editing.uiState.value.returnToActive)

        editing.save()
        advance()

        assertTrue(editing.uiState.value.isSaved)
        assertFalse(editing.uiState.value.isCompleted)
        assertTrue(editing.uiState.value.uncompletedOnSave)
        assertTrue(editing.uiState.value.completionPhotos.isEmpty())
        assertEquals(newDue, editing.uiState.value.calendarDateUtc)
        val stored = repository.currentReminders().single { it.id == 50L }
        assertFalse(stored.isCompleted)
        assertNull(stored.completedAtUtc)
        assertNull(stored.completionPhotoPath)
        assertTrue(stored.completionPhotoPaths.isEmpty())
        assertNull(stored.completionComment)
        assertEquals(newDue, stored.dueAtUtc)
        // Результат не потерян: отредактированные фото и комментарий сохранены версией
        // с прежним днём выполнения.
        val versions = repository.getVersions(50L)
        assertEquals(1, versions.size)
        assertTrue(versions.single().isCurrent)
        assertEquals(listOf("photos/a.jpg", "photos/b.jpg"), versions.single().completionPhotoPaths)
        assertEquals("комментарий", versions.single().completionComment)
        assertEquals(123_456L, versions.single().completedAtUtc)
        assertEquals(due, versions.single().dueAtUtc)

        // Возврат версии снова делает напоминание выполненным с тем же результатом.
        repository.restoreLatestVersion(50L)
        val restored = repository.currentReminders().single { it.id == 50L }
        assertTrue(restored.isCompleted)
        assertEquals(listOf("photos/a.jpg", "photos/b.jpg"), restored.completionPhotoPaths)
        assertEquals("комментарий", restored.completionComment)
    }

    @Test
    fun `completed reminder with past date cannot be returned to active`() {
        repository.seed(
            Reminder(
                id = 51L,
                text = "Старое",
                dueAtUtc = nowMillis - 86_400_000L,
                isCompleted = true,
                createdAtUtc = 10L,
                completedAtUtc = 123_456L,
            ),
        )
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(51L)
        advance()
        assertFalse(editing.uiState.value.returnToActiveAllowed)

        editing.onReturnToActiveChange(true)
        advance()
        assertFalse(editing.uiState.value.returnToActive)

        editing.save()
        advance()
        assertTrue(editing.uiState.value.isSaved)
        val stored = repository.currentReminders().single { it.id == 51L }
        assertTrue(stored.isCompleted)
        assertEquals(123_456L, stored.completedAtUtc)
    }

    @Test
    fun `changing completed date from past to future toggles return to active availability`() {
        repository.seed(
            Reminder(
                id = 52L,
                text = "Старое",
                dueAtUtc = nowMillis - 86_400_000L,
                isCompleted = true,
                createdAtUtc = 10L,
                completedAtUtc = 123_456L,
            ),
        )
        val editing = ReminderEditViewModel(repository, clock)
        editing.start(52L, allowPastDue = true)
        advance()
        assertFalse(editing.uiState.value.returnToActiveAllowed)

        val futureDue = nowMillis + 3_600_000L
        editing.onDueAtChange(futureDue)
        advance()
        assertTrue(editing.uiState.value.returnToActiveAllowed)
        editing.onReturnToActiveChange(true)
        advance()
        assertTrue(editing.uiState.value.returnToActive)

        editing.onDueAtChange(nowMillis - 86_400_000L)
        advance()
        assertFalse(editing.uiState.value.returnToActiveAllowed)
        assertFalse(editing.uiState.value.returnToActive)
    }

    @Test
    fun `new reminder uses provided initial due date`() {
        viewModel.start(null, initialDueAtUtc = futureMillis)
        advance()

        assertEquals(futureMillis, state().dueAtUtc)
    }

    @Test
    fun `first letter typed into empty title becomes uppercase and later edits are kept`() {
        startNew()
        viewModel.onTextChange("к")
        advance()
        assertEquals("К", state().text)

        viewModel.onTextChange("Купить")
        advance()
        assertEquals("Купить", state().text)

        viewModel.onTextChange("")
        viewModel.onTextChange("п")
        advance()
        assertEquals("П", state().text)
    }

    @Test
    fun `hasUnsavedChanges reflects edits relative to opened state`() {
        viewModel.start(null, initialDueAtUtc = futureMillis)
        advance()
        assertFalse(viewModel.hasUnsavedChanges())

        viewModel.onTextChange("Хлеб")
        advance()
        assertTrue(viewModel.hasUnsavedChanges())

        viewModel.onTextChange("")
        advance()
        assertFalse(viewModel.hasUnsavedChanges())
    }
}
