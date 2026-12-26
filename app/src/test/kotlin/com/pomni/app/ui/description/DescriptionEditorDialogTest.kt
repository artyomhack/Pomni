package com.pomni.app.ui.description

import android.Manifest
import android.app.Application
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.speech.OfflineModelState
import com.pomni.app.speech.SpeechLanguage
import com.pomni.app.speech.SpeechToText
import com.pomni.app.ui.list.VoiceInputViewModel
import com.pomni.app.ui.theme.PomniTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DescriptionEditorDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setEditor(
        blocks: List<DescriptionBlock>,
        onSave: (List<DescriptionBlock>) -> Unit = {},
    ) {
        composeRule.setContent {
            PomniTheme {
                DescriptionEditorDialog(
                    initialBlocks = blocks,
                    onDismiss = {},
                    onSave = onSave,
                )
            }
        }
    }

    private fun advanceDeletionDelay() {
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
    }

    private fun focusField(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(tag).assertIsFocused()
    }

    @Test
    fun `opens with cursor focused on first text line`() {
        setEditor(listOf(DescriptionBlock.Paragraph("Привет"), DescriptionBlock.Paragraph("")))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
    }

    @Test
    fun `opens focused on first text line when description starts with voice note`() {
        setEditor(
            listOf(
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph("Текст"),
            ),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()
    }

    @Test
    fun `voice only description gets focused empty line`() {
        setEditor(listOf(DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_block_1").assertExists()
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()
    }

    @Test
    fun `backspace on empty line after voice note deletes previous line text and returns focus`() {
        setEditor(
            listOf(
                DescriptionBlock.Paragraph("Привет"),
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph(""),
            ),
        )
        focusField("description_block_2")
        composeRule.onNodeWithTag("description_block_2").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Приве")
        composeRule.onNodeWithTag("description_block_2").assertIsFocused()

        advanceDeletionDelay()

        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_block_2").assertDoesNotExist()
        composeRule.onNodeWithTag("description_voice_block_2").assertExists()
        composeRule.onNodeWithTag("description_block_0").performTextInput("!")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Приве!")
    }

    @Test
    fun `arrow up from line below leading voice focuses voice start cursor and enter moves voice down`() {
        var saved: List<DescriptionBlock>? = null
        setEditor(
            listOf(
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph(""),
            ),
            onSave = { saved = it },
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()

        composeRule.onNodeWithTag("description_block_1").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_1").assertIsFocused()

        // Enter на курсоре в начале ГС вставляет строку над ним — ГС сдвигается ниже.
        composeRule.onNodeWithTag("description_voice_cursor_1").performKeyInput { pressKey(Key.Enter) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_voice_block_1").assertExists()

        composeRule.onNodeWithTag("description_block_0").performTextInput("До")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_save").performClick()
        composeRule.waitForIdle()

        val result = saved!!
        assertEquals(2, result.size)
        assertEquals("До", (result[0] as DescriptionBlock.Paragraph).text)
        assertTrue(result[1] is DescriptionBlock.VoiceNote)
    }

    @Test
    fun `tap on voice start cursor and typing inserts text line before leading voice`() {
        var saved: List<DescriptionBlock>? = null
        setEditor(
            listOf(
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph(""),
            ),
            onSave = { saved = it },
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_voice_cursor_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_1").assertIsFocused()

        composeRule.onNodeWithTag("description_voice_cursor_1").performTextInput("До")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertTextEquals("До")
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_voice_block_1").assertExists()

        composeRule.onNodeWithTag("description_save").performClick()
        composeRule.waitForIdle()
        val result = saved!!
        assertEquals("До", (result[0] as DescriptionBlock.Paragraph).text)
        assertTrue(result[1] is DescriptionBlock.VoiceNote)
    }

    @Test
    fun `enter on line above voice inserts line before voice shifting it down`() {
        setEditor(
            listOf(
                DescriptionBlock.Paragraph("Верх"),
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph("Низ"),
            ),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()

        composeRule.onNodeWithTag("description_block_0").performKeyInput { pressKey(Key.Enter) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Верх")
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()
        composeRule.onNodeWithTag("description_voice_block_2").assertExists()
        composeRule.onNodeWithTag("description_block_3").assertTextEquals("Низ")
    }

    @Test
    fun `backspace on voice start cursor moves up and deletes text above`() {
        setEditor(
            listOf(
                DescriptionBlock.Paragraph("Привет"),
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph(""),
            ),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_2").assertIsFocused()

        composeRule.onNodeWithTag("description_voice_cursor_2").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Приве")
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()

        composeRule.onNodeWithTag("description_block_0").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Прив")
    }

    @Test
    fun `backspace on voice start cursor with single char line above keeps empty line focused`() {
        setEditor(
            listOf(
                DescriptionBlock.Paragraph("А"),
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph(""),
            ),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_2").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertTextEquals("")
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_voice_block_2").assertExists()
    }

    @Test
    fun `backspace on voice start cursor with no text above does nothing`() {
        setEditor(
            listOf(
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph(""),
            ),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_1").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_voice_cursor_1").assertIsFocused()
        composeRule.onNodeWithTag("description_voice_block_1").assertExists()
    }

    @Test
    fun `arrow up from voice start cursor focuses text line above`() {
        setEditor(
            listOf(
                DescriptionBlock.Paragraph("Привет"),
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph(""),
            ),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_2").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
    }

    @Test
    fun `backspace on voice start cursor removes empty line above and moves voice up`() {
        setEditor(
            listOf(
                DescriptionBlock.Paragraph(""),
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph("Ниже"),
            ),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_2").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_voice_cursor_2").assertIsFocused()
        composeRule.onNodeWithTag("description_voice_block_2").assertExists()
        composeRule.onNodeWithTag("description_block_1").assertTextEquals("Ниже")
        composeRule.onNodeWithTag("description_block_0").assertDoesNotExist()
    }

    @Test
    fun `enter then backspace with voice cursor moves voice down and back up`() {
        setEditor(
            listOf(
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph("Ниже"),
            ),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_1").performKeyInput { pressKey(Key.Enter) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_voice_block_1").assertExists()

        composeRule.onNodeWithTag("description_voice_cursor_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_voice_cursor_1").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_voice_cursor_1").assertIsFocused()
        composeRule.onNodeWithTag("description_voice_block_1").assertExists()
        composeRule.onNodeWithTag("description_block_1").assertTextEquals("Ниже")
    }

    @Test
    fun `backspace on empty line above leading voice removes line and focuses voice cursor`() {
        setEditor(
            listOf(
                DescriptionBlock.Paragraph(""),
                DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L),
                DescriptionBlock.Paragraph("Ниже"),
            ),
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_block_0").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_voice_cursor_2").assertIsFocused()
        composeRule.onNodeWithTag("description_voice_block_2").assertExists()
        composeRule.onNodeWithTag("description_block_1").assertTextEquals("Ниже")
    }

    @Test
    fun `renders initial paragraph`() {
        setEditor(listOf(DescriptionBlock.Paragraph("Привет")))
        composeRule.onNodeWithTag("description_block_0").assertIsDisplayed()
    }

    @Test
    fun `backspace on empty line keeps target field mounted and focuses it after pause`() {
        setEditor(listOf(DescriptionBlock.Paragraph("Привет"), DescriptionBlock.Paragraph("")))
        focusField("description_block_1")
        composeRule.onNodeWithTag("description_block_1").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        // Строка выше остаётся настоящим полем ввода (а не заменяется на Text),
        // а фокус во время удержания остаётся на пустой строке — она получает повторы Backspace.
        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Приве")
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()

        advanceDeletionDelay()

        // После отпускания пустая строка снизу удаляется, фокус переходит на строку выше,
        // а курсор оказывается в конце текста — ввод продолжает строку.
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_block_1").assertDoesNotExist()
        composeRule.onNodeWithTag("description_block_0").performTextInput("!")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Приве!")
    }

    @Test
    fun `held backspace deletes several chars from previous line then returns focus`() {
        setEditor(listOf(DescriptionBlock.Paragraph("Привет"), DescriptionBlock.Paragraph("")))
        focusField("description_block_1")
        composeRule.onNodeWithTag("description_block_1").performKeyInput {
            pressKey(Key.Backspace)
            pressKey(Key.Backspace)
            pressKey(Key.Backspace)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertTextEquals("При")
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()

        advanceDeletionDelay()
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_block_1").assertDoesNotExist()
    }

    @Test
    fun `backspace deleting last char of previous line keeps single empty line focused`() {
        setEditor(listOf(DescriptionBlock.Paragraph("А"), DescriptionBlock.Paragraph("")))
        focusField("description_block_1")
        composeRule.onNodeWithTag("description_block_1").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        // Строка выше исчезла; пустая строка становится первой и остаётся в фокусе.
        composeRule.onNodeWithTag("description_block_1").assertDoesNotExist()
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()

        advanceDeletionDelay()

        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_block_0").performTextInput("!")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertTextEquals("!")
    }

    @Test
    fun `typing into empty line cancels pending deletion without stealing focus`() {
        setEditor(listOf(DescriptionBlock.Paragraph("Привет"), DescriptionBlock.Paragraph("")))
        focusField("description_block_1")
        composeRule.onNodeWithTag("description_block_1").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_1").performTextInput("!")
        composeRule.waitForIdle()

        advanceDeletionDelay()

        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Приве")
        composeRule.onNodeWithTag("description_block_1").assertTextEquals("!")
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()
    }

    @Test
    fun `backspace at start of non-empty line merges into previous and keeps focus`() {
        setEditor(listOf(DescriptionBlock.Paragraph("Привет"), DescriptionBlock.Paragraph("мир")))
        focusField("description_block_1")
        composeRule.onNodeWithTag("description_block_1")
            .performSemanticsAction(SemanticsActions.SetSelection) { it(0, 0, false) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_1").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Приветмир")
        composeRule.onNodeWithTag("description_block_0")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(6, 6)))
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()
        composeRule.onNodeWithTag("description_block_1").assertDoesNotExist()
    }

    @Test
    fun `enter on first line creates and focuses second line`() {
        setEditor(listOf(DescriptionBlock.Paragraph("Привет")))
        focusField("description_block_0")
        composeRule.onNodeWithTag("description_block_0").performKeyInput { pressKey(Key.Enter) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()
        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Привет")
    }

    @Test
    fun `enter after backspace deletion still creates and focuses new line`() {
        setEditor(listOf(DescriptionBlock.Paragraph("Привет"), DescriptionBlock.Paragraph("")))
        focusField("description_block_1")
        composeRule.onNodeWithTag("description_block_1").performKeyInput { pressKey(Key.Backspace) }
        composeRule.waitForIdle()
        advanceDeletionDelay()
        composeRule.onNodeWithTag("description_block_0").assertIsFocused()

        composeRule.onNodeWithTag("description_block_0").performKeyInput { pressKey(Key.Enter) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Приве")
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()
    }

    @Test
    fun `add paragraph button creates and focuses new line`() {
        setEditor(listOf(DescriptionBlock.Paragraph("Привет")))
        focusField("description_block_0")
        composeRule.onNodeWithTag("description_add_paragraph").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Привет")
        composeRule.onNodeWithTag("description_block_1").assertIsFocused()
    }

    @Test
    fun `voice input button appends recognized text to active notes block`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val speech = object : SpeechToText {
            override suspend fun recognize(languages: List<SpeechLanguage>): Result<String> =
                Result.success("  молоко  ")

            override suspend fun ensureOfflineModel(language: SpeechLanguage): OfflineModelState =
                OfflineModelState.UNSUPPORTED
        }
        val voiceViewModel = VoiceInputViewModel(speech)
        var saved: List<DescriptionBlock> = emptyList()
        composeRule.setContent {
            PomniTheme {
                DescriptionEditorDialog(
                    initialBlocks = listOf(DescriptionBlock.Paragraph("Купить")),
                    onDismiss = {},
                    onSave = { saved = it },
                    voiceViewModel = voiceViewModel,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_voice_input").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            try {
                composeRule.onNodeWithTag("description_block_0").assertTextEquals("Купить молоко")
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("description_block_0").assertTextEquals("Купить молоко")
        composeRule.onNodeWithTag("description_save").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(DescriptionBlock.Paragraph("Купить молоко")), saved)
    }

    @Test
    fun `first letter typed into empty notes block becomes uppercase`() {
        setEditor(listOf(DescriptionBlock.Paragraph("")))
        composeRule.waitForIdle()
        focusField("description_block_0")
        composeRule.onNodeWithTag("description_block_0").performTextInput("п")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("description_block_0").assertTextEquals("П")
    }
}
