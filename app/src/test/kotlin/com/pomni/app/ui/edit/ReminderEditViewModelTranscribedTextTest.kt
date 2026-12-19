package com.pomni.app.ui.edit

import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderEditViewModelTranscribedTextTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 19, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private lateinit var repository: FakeReminderRepository
    private lateinit var viewModel: ReminderEditViewModel

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
        viewModel = ReminderEditViewModel(repository, clock)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    private fun state() = viewModel.uiState.value

    @Test
    fun `transcribed text fills empty field with trimmed text`() {
        viewModel.start(null)
        advance()

        viewModel.onTranscribedText("  купить хлеб  ")
        advance()

        assertEquals("купить хлеб", state().text)
    }

    @Test
    fun `transcribed text appends to non-blank text separated by space`() {
        viewModel.start(null)
        advance()
        viewModel.onTextChange("Купить")

        viewModel.onTranscribedText(" хлеб ")
        advance()

        assertEquals("Купить хлеб", state().text)
    }

    @Test
    fun `transcribed text of spaces leaves field unchanged`() {
        viewModel.start(null)
        advance()

        viewModel.onTranscribedText("   ")
        advance()
        assertEquals("", state().text)

        viewModel.onTextChange("Купить")
        viewModel.onTranscribedText("   ")
        advance()
        assertEquals("Купить", state().text)
    }

    @Test
    fun `transcribed text clears text validation error`() {
        viewModel.start(null)
        advance()
        viewModel.onTextChange("   ")
        viewModel.save()
        advance()
        assertEquals(FormError.TEXT_EMPTY, state().textError)

        viewModel.onTranscribedText("купить хлеб")
        advance()

        assertEquals("купить хлеб", state().text)
        assertNull(state().textError)
    }
}
