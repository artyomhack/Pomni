package com.pomni.app.data

import java.nio.charset.StandardCharsets
import java.util.Base64

sealed interface DescriptionBlock {
    val text: String
    val bold: Boolean
    val strike: Boolean

    data class Paragraph(
        override val text: String,
        override val bold: Boolean = false,
        override val strike: Boolean = false,
    ) : DescriptionBlock

    data class ChecklistItem(
        override val text: String,
        val checked: Boolean = false,
        override val bold: Boolean = false,
        override val strike: Boolean = false,
    ) : DescriptionBlock
}

/** Сериализация описания в компактную строку для хранения в Room (без внешних зависимостей). */
object DescriptionCodec {
    fun encode(blocks: List<DescriptionBlock>): String? {
        val lines = blocks.mapNotNull { block ->
            if (block.text.isBlank() && block !is DescriptionBlock.ChecklistItem) return@mapNotNull null
            val encodedText = Base64.getEncoder().encodeToString(block.text.toByteArray(StandardCharsets.UTF_8))
            val b = if (block.bold) "1" else "0"
            val s = if (block.strike) "1" else "0"
            when (block) {
                is DescriptionBlock.Paragraph -> "P|$b|$s|$encodedText"
                is DescriptionBlock.ChecklistItem -> "C|${if (block.checked) "1" else "0"}|$b|$s|$encodedText"
            }
        }
        return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    fun decode(raw: String?): List<DescriptionBlock> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('\n').mapNotNull { line ->
            val parts = line.split('|')
            try {
                when (parts.firstOrNull()) {
                    "P" -> if (parts.size >= 4) {
                        DescriptionBlock.Paragraph(
                            text = decodeText(parts[3]),
                            bold = parts[1] == "1",
                            strike = parts[2] == "1",
                        )
                    } else {
                        null
                    }
                    "C" -> if (parts.size >= 5) {
                        DescriptionBlock.ChecklistItem(
                            text = decodeText(parts[4]),
                            checked = parts[1] == "1",
                            bold = parts[2] == "1",
                            strike = parts[3] == "1",
                        )
                    } else {
                        null
                    }
                    else -> null
                }
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    private fun decodeText(encoded: String): String =
        String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8)
}
