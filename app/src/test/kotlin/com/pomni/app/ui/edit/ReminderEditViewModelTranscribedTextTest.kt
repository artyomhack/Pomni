package com.pomni.app.ui.edit

import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.DescriptionCodec
import com.pomni.app.data.descriptionNotes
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

        assertEquals("Купить хлеб", state().text)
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

        assertEquals("Купить хлеб", state().text)
        assertNull(state().textError)
    }

    @Test
    fun `transcribed text of exactly 30 characters stays in title without description`() {
        viewModel.start(null)
        advance()
        val text = "A".repeat(30)

        viewModel.onTranscribedText(text)
        advance()

        assertEquals(text, state().text)
        assertTrue(state().description.isEmpty())
    }

    @Test
    fun `transcribed text over 30 characters truncates title with ellipsis and copies full text to description`() {
        viewModel.start(null)
        advance()
        val voice = "Купить подарок маме на день рождения и открытку"

        viewModel.onTranscribedText(voice)
        advance()

        val title = state().text
        assertTrue(title.length <= ReminderEditViewModel.MAX_TEXT_LENGTH)
        assertTrue(title.endsWith("..."))
        assertEquals(voice.take(27).trimEnd() + "...", title)
        assertEquals(listOf<DescriptionBlock>(DescriptionBlock.Paragraph(voice)), state().description)
        assertNull(state().textError)

        viewModel.save()
        advance()
        val call = repository.createCalls.single()
        assertEquals(title, call.text)
        assertEquals(voice, DescriptionCodec.decode(call.description).filterIsInstance<DescriptionBlock.Paragraph>().single().text)
    }

    @Test
    fun `transcribed overflow keeps existing description blocks and appends full voice text`() {
        viewModel.start(null)
        advance()
        val existing = DescriptionBlock.ChecklistItem("Хлеб", checked = false)
        viewModel.onDescriptionChange(listOf(existing))
        val voice = "Позвонить врачу и уточнить время приёма после обеда"

        viewModel.onTranscribedText(voice)
        advance()

        assertEquals(
            listOf(existing, DescriptionBlock.Paragraph(voice)),
            state().description,
        )
    }

    @Test
    fun `transcribed text overflowing combined title puts full voice text into description`() {
        viewModel.start(null)
        advance()
        viewModel.onTextChange("Купить подарок маме")
        val voice = "после работы"

        viewModel.onTranscribedText(voice)
        advance()

        assertEquals("Купить подарок маме после...", state().text)
        assertEquals(listOf<DescriptionBlock>(DescriptionBlock.Paragraph(voice)), state().description)
    }

    @Test
    fun `voice overflow text is visible in notes field`() {
        viewModel.start(null)
        advance()
        val voice = "Купить подарок маме на день рождения и открытку"

        viewModel.onTranscribedText(voice)
        advance()

        assertEquals(voice, descriptionNotes(state().description))
    }

    @Test
    fun `notes change replaces paragraphs keeping subtasks and voice notes`() {
        viewModel.start(null)
        advance()
        val subtask = DescriptionBlock.ChecklistItem("Хлеб", checked = true)
        val voiceNote = DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1200L)
        viewModel.onDescriptionChange(
            listOf(subtask, DescriptionBlock.Paragraph("Старая заметка"), voiceNote),
        )

        viewModel.onNotesChange("  Новая заметка  ")
        advance()

        assertEquals(
            listOf(subtask, DescriptionBlock.Paragraph("  Новая заметка  "), voiceNote),
            state().description,
        )
        assertEquals("  Новая заметка  ", descriptionNotes(state().description))
    }

    @Test
    fun `notes transcribed text appends to existing notes`() {
        viewModel.start(null)
        advance()
        viewModel.onNotesChange("Позвонить врачу")

        viewModel.onNotesTranscribedText("  уточнить время приёма  ")
        advance()

        assertEquals("Позвонить врачу уточнить время приёма", descriptionNotes(state().description))
    }

    @Test
    fun `first letter typed into empty notes becomes uppercase`() {
        viewModel.start(null)
        advance()

        viewModel.onNotesChange("п")
        advance()
        assertEquals("П", descriptionNotes(state().description))

        viewModel.onNotesChange("Привет")
        advance()
        assertEquals("Привет", descriptionNotes(state().description))

        viewModel.onNotesChange("")
        viewModel.onNotesChange("м")
        advance()
        assertEquals("М", descriptionNotes(state().description))
    }

    @Test
    fun `empty notes voice transcription starts with uppercase`() {
        viewModel.start(null)
        advance()

        viewModel.onNotesTranscribedText("  позвонить врачу  ")
        advance()

        assertEquals("Позвонить врачу", descriptionNotes(state().description))
    }
}
