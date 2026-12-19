package com.pomni.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DescriptionCodecTest {

    @Test
    fun `encode and decode round-trip paragraphs and checklist items`() {
        val blocks = listOf(
            DescriptionBlock.Paragraph("Обычный текст"),
            DescriptionBlock.Paragraph("Жирный и зачёркнутый | со спецсимволами\nи переносом", bold = true, strike = true),
            DescriptionBlock.ChecklistItem("Купить хлеб", checked = true),
            DescriptionBlock.ChecklistItem("Позвонить", checked = false, bold = true),
            DescriptionBlock.ChecklistItem("", checked = false),
            DescriptionBlock.VoiceNote("voice_notes/first.m4a", 1200L, "План на день"),
            DescriptionBlock.Paragraph("После голосового"),
            DescriptionBlock.VoiceNote("voice_notes/second.m4a", 65500L),
        )

        val encoded = DescriptionCodec.encode(blocks)!!

        assertEquals(blocks, DescriptionCodec.decode(encoded))
    }

    @Test
    fun `encode returns null for empty or blank paragraphs`() {
        assertNull(DescriptionCodec.encode(emptyList()))
        assertNull(DescriptionCodec.encode(listOf(DescriptionBlock.Paragraph("   "))))
    }

    @Test
    fun `decode tolerates null blank and malformed input`() {
        assertEquals(emptyList<DescriptionBlock>(), DescriptionCodec.decode(null))
        assertEquals(emptyList<DescriptionBlock>(), DescriptionCodec.decode(""))
        assertEquals(emptyList<DescriptionBlock>(), DescriptionCodec.decode("broken"))
        assertEquals(emptyList<DescriptionBlock>(), DescriptionCodec.decode("P|0|0"))
        assertEquals(emptyList<DescriptionBlock>(), DescriptionCodec.decode("C|1|0|0"))
        assertEquals(emptyList<DescriptionBlock>(), DescriptionCodec.decode("P|0|0|@@@"))
        assertEquals(emptyList<DescriptionBlock>(), DescriptionCodec.decode("V|bad|@@@"))
        assertEquals(emptyList<DescriptionBlock>(), DescriptionCodec.decode("V|100"))
        assertEquals(
            listOf(DescriptionBlock.VoiceNote("voice_notes/old.m4a", 500L, "")),
            DescriptionCodec.decode("V|500|" + java.util.Base64.getEncoder().encodeToString("voice_notes/old.m4a".toByteArray())),
        )
    }
}
