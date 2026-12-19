package com.pomni.app.ui.description

import com.pomni.app.data.DescriptionBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DescriptionEditorLogicTest {

    private fun editable(id: Long, block: DescriptionBlock) = EditableBlock(id, block)

    @Test
    fun `backspace deletes character before cursor in same line`() {
        val blocks = listOf(editable(1, DescriptionBlock.Paragraph("Привет")))
        val result = deleteBackwardInBlocks(blocks, 1, 6, 6)!!
        assertEquals("Приве", (result.blocks.single().block as DescriptionBlock.Paragraph).text)
        assertEquals(5, result.selection)
        assertEquals(1L, result.blockId)
    }

    @Test
    fun `backspace deletes selected range`() {
        val blocks = listOf(editable(1, DescriptionBlock.Paragraph("Привет мир")))
        val result = deleteBackwardInBlocks(blocks, 1, 6, 10)!!
        assertEquals("Привет", (result.blocks.single().block as DescriptionBlock.Paragraph).text)
        assertEquals(6, result.selection)
    }

    @Test
    fun `backspace on empty line deletes last char of previous line keeping focus field unchanged`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.ChecklistItem("Купить хлеб", checked = true, bold = true)),
            editable(2, DescriptionBlock.Paragraph("")),
        )
        val result = deleteBackwardInBlocks(blocks, 2, 0, 0)!!
        assertEquals(2, result.blocks.size)
        val prev = result.blocks.first().block as DescriptionBlock.ChecklistItem
        assertEquals("Купить хле", prev.text)
        assertTrue(prev.checked)
        assertTrue(prev.bold)
        assertEquals(0, result.selection)
        assertEquals(2L, result.blockId)
        assertEquals("", (result.blocks.last().block as DescriptionBlock.Paragraph).text)
    }

    @Test
    fun `backspace on empty line removes previous single char line`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("А")),
            editable(2, DescriptionBlock.Paragraph("")),
        )
        val result = deleteBackwardInBlocks(blocks, 2, 0, 0)!!
        assertEquals(1, result.blocks.size)
        assertEquals(2L, result.blocks.single().id)
        assertEquals("", (result.blocks.single().block as DescriptionBlock.Paragraph).text)
    }

    @Test
    fun `held backspace on empty line deletes previous line chars and then previous line`() {
        var blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("Привет")),
            editable(2, DescriptionBlock.Paragraph("Аб")),
            editable(3, DescriptionBlock.Paragraph("")),
        )
        val seen = mutableListOf<String>()
        repeat(4) {
            val result = deleteBackwardInBlocks(blocks, 3, 0, 0)!!
            blocks = result.blocks
            seen += blocks.first().block.text
        }
        assertEquals(listOf("Привет", "Привет", "Приве", "Прив"), seen)
        val removed = deleteBackwardInBlocks(blocks, 3, 0, 0)!!
        assertTrue(removed.blocks.none { it.block.text == "Аб" || it.block.text == "А" })
    }

    @Test
    fun `backspace at start of non empty line joins with previous line`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("Первая ")),
            editable(2, DescriptionBlock.Paragraph("вторая")),
        )
        val result = deleteBackwardInBlocks(blocks, 2, 0, 0)!!
        assertEquals("Первая вторая", (result.blocks.single().block as DescriptionBlock.Paragraph).text)
        assertEquals("Первая ".length, result.selection)
    }

    @Test
    fun `backspace on empty line after voice note deletes previous text char skipping voice`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("Выше")),
            editable(2, DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)),
            editable(3, DescriptionBlock.Paragraph("")),
        )
        val result = deleteBackwardInBlocks(blocks, 3, 0, 0)!!
        assertEquals(listOf(1L, 2L, 3L), result.blocks.map { it.id })
        assertEquals("Выш", (result.blocks.first().block as DescriptionBlock.Paragraph).text)
        assertEquals("", (result.blocks.last().block as DescriptionBlock.Paragraph).text)
        assertEquals(3L, result.blockId)
        assertEquals(0, result.selection)
    }

    @Test
    fun `backspace on empty line skips several voice notes to previous text line`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.ChecklistItem("Пункт", checked = true)),
            editable(2, DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)),
            editable(3, DescriptionBlock.VoiceNote("voice_notes/b.m4a", 2000L)),
            editable(4, DescriptionBlock.Paragraph("")),
        )
        val result = deleteBackwardInBlocks(blocks, 4, 0, 0)!!
        assertEquals(listOf(1L, 2L, 3L, 4L), result.blocks.map { it.id })
        assertEquals("Пунк", (result.blocks.first().block as DescriptionBlock.ChecklistItem).text)
        assertEquals(4L, result.blockId)
    }

    @Test
    fun `backspace on empty line removes previous single char line before voice keeping voice`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("А")),
            editable(2, DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)),
            editable(3, DescriptionBlock.Paragraph("")),
        )
        val result = deleteBackwardInBlocks(blocks, 3, 0, 0)!!
        assertEquals(listOf(2L, 3L), result.blocks.map { it.id })
        assertEquals(3L, result.blockId)
    }

    @Test
    fun `backspace at start of non empty line after voice deletes previous text char without merging`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("Выше")),
            editable(2, DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)),
            editable(3, DescriptionBlock.Paragraph("Ниже")),
        )
        val result = deleteBackwardInBlocks(blocks, 3, 0, 0)!!
        assertEquals(listOf(1L, 2L, 3L), result.blocks.map { it.id })
        assertEquals("Выш", (result.blocks.first().block as DescriptionBlock.Paragraph).text)
        assertEquals("Ниже", (result.blocks.last().block as DescriptionBlock.Paragraph).text)
        assertEquals(3L, result.blockId)
        assertEquals(0, result.selection)
    }

    @Test
    fun `backspace returns null when only voice notes are above`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)),
            editable(2, DescriptionBlock.Paragraph("")),
        )
        assertNull(deleteBackwardInBlocks(blocks, 2, 0, 0))
    }

    @Test
    fun `insert paragraph after line above voice inserts before voice blocks`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("Текст")),
            editable(2, DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)),
            editable(3, DescriptionBlock.VoiceNote("voice_notes/b.m4a", 2000L)),
            editable(4, DescriptionBlock.Paragraph("Ниже")),
        )
        val (updated, newId) = insertBlockAfterActive(blocks, activeId = 1, newBlock = DescriptionBlock.Paragraph(""), newId = 5)
        assertEquals(5L, newId)
        assertEquals(listOf(1L, 5L, 2L, 3L, 4L), updated.map { it.id })
    }

    @Test
    fun `insert block with skipVoice inserts after voice group`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("Текст")),
            editable(2, DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)),
        )
        val (updated, _) = insertBlockAfterActive(
            blocks,
            activeId = 1,
            newBlock = DescriptionBlock.ChecklistItem(""),
            newId = 9,
            skipVoice = true,
        )
        assertEquals(listOf(1L, 2L, 9L), updated.map { it.id })
    }

    @Test
    fun `insert after voice places new line right below voice`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("Текст")),
            editable(2, DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)),
        )
        val (updated, _) = insertBlockAfterActive(blocks, activeId = 2, newBlock = DescriptionBlock.Paragraph(""), newId = 6)
        assertEquals(listOf(1L, 2L, 6L), updated.map { it.id })
    }

    @Test
    fun `recording voice on empty line replaces it without blank line above`() {
        val blocks = listOf(editable(1, DescriptionBlock.Paragraph("")))
        val note = DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)
        val result = insertVoiceAfterActive(blocks, activeId = 1, note = note, nextId = 2)
        assertEquals(listOf(2L, 3L), result.blocks.map { it.id })
        assertEquals(note, result.blocks.first().block)
        assertEquals("", (result.blocks.last().block as DescriptionBlock.Paragraph).text)
        assertEquals(3L, result.focusBlockId)
        assertEquals(4L, result.nextId)
    }

    @Test
    fun `recording voice on empty line before text focuses existing line below voice`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("")),
            editable(2, DescriptionBlock.Paragraph("Текст")),
        )
        val note = DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)
        val result = insertVoiceAfterActive(blocks, activeId = 1, note = note, nextId = 3)
        assertEquals(listOf(3L, 2L), result.blocks.map { it.id })
        assertEquals(note, result.blocks.first().block)
        assertEquals(2L, result.focusBlockId)
        assertEquals(4L, result.nextId)
    }

    @Test
    fun `recording voice on non empty line keeps text above and adds line below`() {
        val blocks = listOf(editable(1, DescriptionBlock.Paragraph("Привет")))
        val note = DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)
        val result = insertVoiceAfterActive(blocks, activeId = 1, note = note, nextId = 2)
        assertEquals(listOf(1L, 2L, 3L), result.blocks.map { it.id })
        assertEquals("Привет", (result.blocks.first().block as DescriptionBlock.Paragraph).text)
        assertEquals(note, result.blocks[1].block)
        assertEquals(3L, result.focusBlockId)
    }

    @Test
    fun `recording voice after text before existing voices inserts into voice group`() {
        val blocks = listOf(
            editable(1, DescriptionBlock.Paragraph("Текст")),
            editable(2, DescriptionBlock.VoiceNote("voice_notes/a.m4a", 1000L)),
            editable(3, DescriptionBlock.Paragraph("Ниже")),
        )
        val note = DescriptionBlock.VoiceNote("voice_notes/b.m4a", 2000L)
        val result = insertVoiceAfterActive(blocks, activeId = 1, note = note, nextId = 4)
        assertEquals(listOf(1L, 2L, 4L, 3L), result.blocks.map { it.id })
        assertEquals(3L, result.focusBlockId)
    }
}
