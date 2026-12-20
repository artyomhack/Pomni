package com.pomni.app.ui.calendar

import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.DescriptionCodec
import com.pomni.app.data.db.Reminder
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class CalendarViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    // 2030-07-15T22:30Z = 2030-07-16 01:30 в Москве: зона сдвигает дату «сегодня»
    // относительно UTC (2030-07-15), а дата далека от реальной даты запуска тестов.
    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long = Instant.parse("2030-07-15T22:30:00Z").toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private lateinit var repository: FakeReminderRepository
    private lateinit var viewModel: CalendarViewModel

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
        viewModel = CalendarViewModel(repository, clock, zone)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    private fun state() = viewModel.uiState.value

    private fun epoch(iso: String): Long = Instant.parse(iso).toEpochMilli()

    @Test
    fun `initial state uses today from clock before any emission`() {
        val initial = state()
        assertEquals(LocalDate.of(2030, 7, 16), initial.today)
        assertEquals(YearMonth.of(2030, 7), initial.month)
        assertEquals(LocalDate.of(2030, 7, 16), initial.selectedDay)
        assertTrue(initial.completedByDay.isEmpty())
        assertTrue(initial.activeByDay.isEmpty())

        advance()

        assertEquals(LocalDate.of(2030, 7, 16), state().today)
        assertEquals(YearMonth.of(2030, 7), state().month)
        assertEquals(LocalDate.of(2030, 7, 16), state().selectedDay)
    }

    @Test
    fun `completed reminders are grouped by local day in the view model zone`() {
        repository.seed(
            // 2030-07-15T23:30Z = 02:30 16.07 в Москве (в UTC это ещё 15.07)
            Reminder(id = 1, text = "A", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2030-07-15T23:30:00Z")),
            Reminder(id = 2, text = "B", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2030-07-16T18:00:00Z")),
            Reminder(id = 3, text = "C", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2030-07-14T09:00:00Z")),
            Reminder(id = 4, text = "D", dueAtUtc = epoch("2030-07-16T09:00:00Z"), isCompleted = false, createdAtUtc = 1),
        )
        advance()

        val grouped = state().completedByDay.mapValues { entry -> entry.value.map { it.id } }
        assertEquals(
            mapOf(
                LocalDate.of(2030, 7, 14) to listOf(3L),
                LocalDate.of(2030, 7, 16) to listOf(1L, 2L),
            ),
            grouped,
        )
    }

    @Test
    fun `active reminders are grouped by local due day in the view model zone`() {
        repository.seed(
            // 2030-07-15T23:30Z = 02:30 16.07 в Москве (в UTC это ещё 15.07)
            Reminder(id = 1, text = "A", dueAtUtc = epoch("2030-07-15T23:30:00Z"), isCompleted = false, createdAtUtc = 1),
            Reminder(id = 2, text = "B", dueAtUtc = epoch("2030-07-18T09:00:00Z"), isCompleted = false, createdAtUtc = 1),
            Reminder(id = 3, text = "C", dueAtUtc = epoch("2030-07-16T09:00:00Z"), isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2030-07-16T10:00:00Z")),
        )
        advance()

        val grouped = state().activeByDay.mapValues { entry -> entry.value.map { it.id } }
        assertEquals(
            mapOf(
                LocalDate.of(2030, 7, 16) to listOf(1L),
                LocalDate.of(2030, 7, 18) to listOf(2L),
            ),
            grouped,
        )
    }

    @Test
    fun `completedByDay reacts to repository changes`() {
        advance()
        assertTrue(state().completedByDay.isEmpty())

        repository.seed(
            Reminder(id = 1, text = "A", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2030-07-16T08:00:00Z")),
        )
        advance()

        assertEquals(
            mapOf(LocalDate.of(2030, 7, 16) to listOf(1L)),
            state().completedByDay.mapValues { entry -> entry.value.map { it.id } },
        )
    }

    @Test
    fun `activeByDay reacts to repository changes`() {
        advance()
        assertTrue(state().activeByDay.isEmpty())

        repository.seed(
            Reminder(id = 1, text = "A", dueAtUtc = epoch("2030-07-17T08:00:00Z"), isCompleted = false, createdAtUtc = 1),
        )
        advance()

        assertEquals(
            mapOf(LocalDate.of(2030, 7, 17) to listOf(1L)),
            state().activeByDay.mapValues { entry -> entry.value.map { it.id } },
        )
    }

    @Test
    fun `selectDay changes selected day`() {
        advance()

        viewModel.selectDay(LocalDate.of(2030, 7, 10))
        advance()

        assertEquals(LocalDate.of(2030, 7, 10), state().selectedDay)
    }

    @Test
    fun `showNextMonth selects first day when selected and today are outside`() {
        advance()

        viewModel.showNextMonth()
        advance()
        assertEquals(YearMonth.of(2030, 8), state().month)
        assertEquals(LocalDate.of(2030, 8, 1), state().selectedDay)
    }

    @Test
    fun `showPreviousMonth selects first day when selected and today are outside`() {
        advance()

        viewModel.showPreviousMonth()
        advance()

        assertEquals(YearMonth.of(2030, 6), state().month)
        assertEquals(LocalDate.of(2030, 6, 1), state().selectedDay)
    }

    @Test
    fun `month navigation selects today when it belongs to new month`() {
        advance()
        viewModel.showNextMonth()
        advance()
        assertEquals(LocalDate.of(2030, 8, 1), state().selectedDay)

        viewModel.showPreviousMonth()
        advance()

        assertEquals(YearMonth.of(2030, 7), state().month)
        assertEquals(LocalDate.of(2030, 7, 16), state().selectedDay)
    }

    @Test
    fun `showNextMonth keeps selected day that belongs to new month`() {
        advance()
        viewModel.selectDay(LocalDate.of(2030, 8, 15))
        advance()

        viewModel.showNextMonth()
        advance()

        assertEquals(YearMonth.of(2030, 8), state().month)
        assertEquals(LocalDate.of(2030, 8, 15), state().selectedDay)
    }

    @Test
    fun `showPreviousMonth keeps selected day that belongs to new month`() {
        advance()
        viewModel.selectDay(LocalDate.of(2030, 6, 15))
        advance()

        viewModel.showPreviousMonth()
        advance()

        assertEquals(YearMonth.of(2030, 6), state().month)
        assertEquals(LocalDate.of(2030, 6, 15), state().selectedDay)
    }

    @Test
    fun `month navigation keeps cursor across year boundary`() {
        advance()
        repeat(6) {
            viewModel.showNextMonth()
            advance()
        }
        assertEquals(YearMonth.of(2031, 1), state().month)
        assertEquals(LocalDate.of(2031, 1, 1), state().selectedDay)

        viewModel.showPreviousMonth()
        advance()
        assertEquals(YearMonth.of(2030, 12), state().month)
        assertEquals(LocalDate.of(2030, 12, 1), state().selectedDay)
    }

    @Test
    fun `updateCompletionComment updates repository and clears blank`() {
        repository.seed(
            Reminder(id = 1, text = "A", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2030-07-16T08:00:00Z")),
        )
        advance()

        viewModel.updateCompletionComment(1, "  готово  ")
        advance()
        assertEquals("готово", repository.currentReminders().single { it.id == 1L }.completionComment)

        viewModel.updateCompletionComment(1, "   ")
        advance()
        assertNull(repository.currentReminders().single { it.id == 1L }.completionComment)
    }

    @Test
    fun `deleteReminder removes completed reminder from repository`() {
        repository.seed(
            Reminder(
                id = 7,
                text = "Удалить",
                dueAtUtc = 1,
                isCompleted = true,
                createdAtUtc = 1,
                completedAtUtc = epoch("2030-07-16T08:00:00Z"),
            ),
        )
        advance()

        viewModel.deleteReminder(7)
        advance()

        assertTrue(repository.currentReminders().none { it.id == 7L })
        assertTrue(state().completedByDay.isEmpty())
    }

    @Test
    fun `goToToday returns from another month to current date`() {
        advance()
        viewModel.showNextMonth()
        viewModel.showNextMonth()
        advance()
        assertEquals(YearMonth.of(2030, 9), state().month)

        viewModel.goToToday()
        advance()

        assertEquals(YearMonth.of(2030, 7), state().month)
        assertEquals(LocalDate.of(2030, 7, 16), state().selectedDay)
    }

    @Test
    fun `goToDate selects local day and switches month`() {
        advance()
        val target = epoch("2030-10-05T10:00:00Z")

        viewModel.goToDate(target)
        advance()

        assertEquals(YearMonth.of(2030, 10), state().month)
        assertEquals(LocalDate.of(2030, 10, 5), state().selectedDay)
    }

    @Test
    fun `setCompleted marks active reminder completed`() {
        repository.seed(
            Reminder(id = 1, text = "A", dueAtUtc = epoch("2030-07-16T09:00:00Z"), isCompleted = false, createdAtUtc = 1),
        )
        advance()

        viewModel.setCompleted(1, true)
        advance()

        assertTrue(repository.currentReminders().single { it.id == 1L }.isCompleted)
    }

    @Test
    fun `updateDescription updates reminder description in repository`() {
        repository.seed(
            Reminder(
                id = 1,
                text = "A",
                dueAtUtc = epoch("2030-07-16T09:00:00Z"),
                isCompleted = false,
                description = "old",
                createdAtUtc = 1,
            ),
        )
        advance()

        viewModel.updateDescription(1, "new")
        advance()

        assertEquals("new", repository.currentReminders().single { it.id == 1L }.description)
    }

    @Test
    fun `completeReminder with markSubtasksDone checks all subtasks and completes`() {
        repository.seed(
            Reminder(
                id = 2,
                text = "S",
                dueAtUtc = epoch("2030-07-16T09:00:00Z"),
                isCompleted = false,
                description = DescriptionCodec.encode(
                    listOf(
                        DescriptionBlock.ChecklistItem("A", checked = false),
                        DescriptionBlock.Paragraph("P"),
                        DescriptionBlock.ChecklistItem("B", checked = false),
                    ),
                ),
                createdAtUtc = 1,
            ),
        )
        advance()

        viewModel.completeReminder(2, markSubtasksDone = true)
        advance()

        val updated = repository.currentReminders().single { it.id == 2L }
        assertTrue(updated.isCompleted)
        val blocks = DescriptionCodec.decode(updated.description)
        assertEquals(
            listOf(true, true),
            blocks.filterIsInstance<DescriptionBlock.ChecklistItem>().map { it.checked },
        )
        assertEquals(1, blocks.count { it is DescriptionBlock.Paragraph })
    }

    @Test
    fun `completeReminder without marking keeps subtasks unchecked`() {
        repository.seed(
            Reminder(
                id = 2,
                text = "S",
                dueAtUtc = epoch("2030-07-16T09:00:00Z"),
                isCompleted = false,
                description = DescriptionCodec.encode(
                    listOf(DescriptionBlock.ChecklistItem("A", checked = false)),
                ),
                createdAtUtc = 1,
            ),
        )
        advance()

        viewModel.completeReminder(2, markSubtasksDone = false)
        advance()

        val updated = repository.currentReminders().single { it.id == 2L }
        assertTrue(updated.isCompleted)
        assertEquals(
            listOf(false),
            DescriptionCodec.decode(updated.description)
                .filterIsInstance<DescriptionBlock.ChecklistItem>()
                .map { it.checked },
        )
    }

    @Test
    fun `completeReminder saves optional completion comment`() {
        repository.seed(
            Reminder(
                id = 3,
                text = "Обычное",
                dueAtUtc = epoch("2030-07-16T09:00:00Z"),
                isCompleted = false,
                createdAtUtc = 1,
            ),
        )
        advance()

        viewModel.completeReminder(3, markSubtasksDone = false, comment = "  Сделано  ")
        advance()

        val updated = repository.currentReminders().single { it.id == 3L }
        assertTrue(updated.isCompleted)
        assertEquals("Сделано", updated.completionComment)
    }

    @Test
    fun `completeWithPhoto passes photos to repository and completes reminder`() {
        repository.seed(
            Reminder(
                id = 1,
                text = "A",
                dueAtUtc = epoch("2030-07-16T09:00:00Z"),
                isCompleted = false,
                requirePhotoConfirmation = true,
                createdAtUtc = 1,
            ),
        )
        advance()

        val result = viewModel.completeWithPhoto(1, listOf("photo1.jpg", "photo2.jpg"))
        advance()

        assertTrue(result)
        assertEquals(listOf(1L to listOf("photo1.jpg", "photo2.jpg")), repository.completeCalls)
        assertTrue(repository.currentReminders().single { it.id == 1L }.isCompleted)
    }
}
