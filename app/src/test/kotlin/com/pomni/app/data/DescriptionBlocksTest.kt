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
}
