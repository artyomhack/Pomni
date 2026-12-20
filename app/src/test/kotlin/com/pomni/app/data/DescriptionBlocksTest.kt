package com.pomni.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DescriptionBlocksTest {

    private val blocks = listOf(
        DescriptionBlock.Paragraph("Заголовок"),
        DescriptionBlock.ChecklistItem("Цветы", checked = false),
        DescriptionBlock.ChecklistItem("Сертификат", checked = true),
        DescriptionBlock.VoiceNote(relativePath = "voice/a.m4a", durationMs = 12_000L),
    )

    @Test
    fun `toggleChecklistItem flips only matching checklist block`() {
        val updated = toggleChecklistItem(blocks, 1, true)
        assertEquals(
            listOf(true, true),
            updated.filterIsInstance<DescriptionBlock.ChecklistItem>().map { it.checked },
        )
        assertEquals(blocks[0], updated[0])
        assertEquals(blocks[3], updated[3])
    }

    @Test
    fun `addChecklistItem appends trimmed text and ignores blank`() {
        val added = addChecklistItem(blocks, "  Лента  ")
        assertEquals(
            DescriptionBlock.ChecklistItem("Лента", checked = false),
            added.last(),
        )
        assertEquals(blocks, addChecklistItem(blocks, "   "))
    }

    @Test
    fun `setChecklistItemText updates only matching block`() {
        val updated = setChecklistItemText(blocks, 2, "Подарочная карта")
        assertEquals(
            listOf("Цветы", "Подарочная карта"),
            updated.filterIsInstance<DescriptionBlock.ChecklistItem>().map { it.text },
        )
        assertEquals(true, updated.filterIsInstance<DescriptionBlock.ChecklistItem>()[1].checked)
    }

    @Test
    fun `removeDescriptionBlock removes block at index`() {
        val updated = removeDescriptionBlock(blocks, 1)
        assertEquals(3, updated.size)
        assertEquals(
            listOf("Сертификат"),
            updated.filterIsInstance<DescriptionBlock.ChecklistItem>().map { it.text },
        )
    }

    @Test
    fun `markAllChecklistItems checks every checklist item and keeps other blocks`() {
        val updated = markAllChecklistItems(blocks)
        assertEquals(
            listOf(true, true),
            updated.filterIsInstance<DescriptionBlock.ChecklistItem>().map { it.checked },
        )
        assertEquals(blocks[0], updated[0])
        assertEquals(blocks[3], updated[3])
    }

    @Test
    fun `descriptionNotes joins paragraphs with newline and ignores other blocks`() {
        val list = blocks + DescriptionBlock.Paragraph("Второй абзац")
        assertEquals("Заголовок\nВторой абзац", descriptionNotes(list))
        assertEquals("", descriptionNotes(blocks.drop(1)))
    }

    @Test
    fun `setDescriptionNotes replaces paragraphs keeping subtasks and voice notes`() {
        val updated = setDescriptionNotes(blocks, "Новый текст заметок")
        assertEquals(
            listOf(
                DescriptionBlock.Paragraph("Новый текст заметок"),
                blocks[1],
                blocks[2],
                blocks[3],
            ),
            updated,
        )
        assertEquals("Новый текст заметок", descriptionNotes(updated))
    }

    @Test
    fun `setDescriptionNotes keeps single paragraph formatting and inserts before other blocks when none`() {
        val bold = listOf(
            DescriptionBlock.Paragraph("Старое", bold = true, strike = true),
            DescriptionBlock.ChecklistItem("Пункт"),
        )
        val edited = setDescriptionNotes(bold, "Новое")
        assertEquals(DescriptionBlock.Paragraph("Новое", bold = true, strike = true), edited.first())
        assertEquals(bold[1], edited[1])

        val inserted = setDescriptionNotes(listOf(DescriptionBlock.ChecklistItem("Пункт")), "Заметка")
        assertEquals(
            listOf(DescriptionBlock.Paragraph("Заметка"), DescriptionBlock.ChecklistItem("Пункт")),
            inserted,
        )
    }

    @Test
    fun `setDescriptionNotes blank removes paragraphs only`() {
        val updated = setDescriptionNotes(blocks, "   ")
        assertEquals(blocks.drop(1), updated)
        assertEquals(blocks, setDescriptionNotes(blocks, descriptionNotes(blocks)))
    }
}
