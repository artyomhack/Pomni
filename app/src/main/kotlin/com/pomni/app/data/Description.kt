package com.pomni.app.data

import com.pomni.app.data.db.Reminder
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

    data class VoiceNote(
        val relativePath: String,
        val durationMs: Long,
        val title: String = "",
    ) : DescriptionBlock {
        override val text: String = ""
        override val bold: Boolean = false
        override val strike: Boolean = false
    }
}

/** Сериализация описания в компактную строку для хранения в Room (без внешних зависимостей). */
object DescriptionCodec {
    fun encode(blocks: List<DescriptionBlock>): String? {
        val lines = blocks.mapNotNull { block ->
            when (block) {
                is DescriptionBlock.VoiceNote -> {
                    val encodedPath = encodeText(block.relativePath)
                    val encodedTitle = encodeText(block.title)
                    "V|${block.durationMs}|$encodedPath|$encodedTitle"
                }
                is DescriptionBlock.Paragraph -> {
                    if (block.text.isBlank()) return@mapNotNull null
                    val encodedText = encodeText(block.text)
                    val b = if (block.bold) "1" else "0"
                    val s = if (block.strike) "1" else "0"
                    "P|$b|$s|$encodedText"
                }
                is DescriptionBlock.ChecklistItem -> {
                    val encodedText = encodeText(block.text)
                    val b = if (block.bold) "1" else "0"
                    val s = if (block.strike) "1" else "0"
                    "C|${if (block.checked) "1" else "0"}|$b|$s|$encodedText"
                }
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
                    "V" -> if (parts.size >= 3) {
                        DescriptionBlock.VoiceNote(
                            relativePath = decodeText(parts[2]),
                            durationMs = parts[1].toLongOrNull() ?: return@mapNotNull null,
                            title = if (parts.size >= 4) decodeText(parts[3]) else "",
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

    private fun encodeText(text: String): String =
        Base64.getEncoder().encodeToString(text.toByteArray(StandardCharsets.UTF_8))

    private fun decodeText(encoded: String): String =
        String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8)
}

/** Декодирует описание с поддержкой старого одиночного поля голосовой записи (T-5 до блочных голосовых). */
fun decodeReminderDescription(reminder: Reminder): List<DescriptionBlock> {
    val blocks = DescriptionCodec.decode(reminder.description).toMutableList()
    val legacyPath = reminder.descriptionVoicePath
    if (!legacyPath.isNullOrBlank() && blocks.none { it is DescriptionBlock.VoiceNote }) {
        blocks += DescriptionBlock.VoiceNote(
            relativePath = legacyPath,
            durationMs = reminder.descriptionVoiceDurationMs ?: 0L,
        )
    }
    return blocks
}

/** Текст заметок: все абзацы описания, склеенные через перевод строки. */
fun descriptionNotes(blocks: List<DescriptionBlock>): String =
    blocks.filterIsInstance<DescriptionBlock.Paragraph>().joinToString("\n") { it.text }

/**
 * Заменяет абзацы-заметки новым текстом, сохраняя подзадачи, голосовые заметки
 * и (если абзац один) его начертание/зачёркивание.
 */
fun setDescriptionNotes(blocks: List<DescriptionBlock>, notes: String): List<DescriptionBlock> {
    if (notes == descriptionNotes(blocks)) return blocks
    if (notes.isBlank()) return blocks.filterNot { it is DescriptionBlock.Paragraph }
    val paragraphs = blocks.filterIsInstance<DescriptionBlock.Paragraph>()
    val template = paragraphs.singleOrNull()
    val newParagraph = DescriptionBlock.Paragraph(
        text = notes,
        bold = template?.bold ?: false,
        strike = template?.strike ?: false,
    )
    val firstParagraphIndex = blocks.indexOfFirst { it is DescriptionBlock.Paragraph }
    if (firstParagraphIndex < 0) return listOf(newParagraph) + blocks
    val result = mutableListOf<DescriptionBlock>()
    var inserted = false
    blocks.forEach { block ->
        if (block is DescriptionBlock.Paragraph) {
            if (!inserted) {
                result += newParagraph
                inserted = true
            }
        } else {
            result += block
        }
    }
    return result
}

/** Переключает чекпоинт с указанным индексом среди всех блоков описания. */
fun toggleChecklistItem(blocks: List<DescriptionBlock>, index: Int, checked: Boolean): List<DescriptionBlock> =
    blocks.mapIndexed { i, block ->
        if (i == index && block is DescriptionBlock.ChecklistItem) block.copy(checked = checked) else block
    }

/** Добавляет новый чекпоинт-подзадачу в конец описания (пустой текст игнорируется). */
fun addChecklistItem(blocks: List<DescriptionBlock>, text: String): List<DescriptionBlock> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return blocks
    return blocks + DescriptionBlock.ChecklistItem(trimmed)
}

/** Меняет текст чекпоинта с указанным индексом среди всех блоков описания. */
fun setChecklistItemText(blocks: List<DescriptionBlock>, index: Int, text: String): List<DescriptionBlock> =
    blocks.mapIndexed { i, block ->
        if (i == index && block is DescriptionBlock.ChecklistItem) block.copy(text = text) else block
    }

/** Удаляет блок описания по индексу (используется для удаления подзадачи). */
fun removeDescriptionBlock(blocks: List<DescriptionBlock>, index: Int): List<DescriptionBlock> =
    blocks.filterIndexed { i, _ -> i != index }

/** Отмечает все чекпоинты-подзадачи одним значением, не трогая остальные блоки. */
fun markAllChecklistItems(blocks: List<DescriptionBlock>, checked: Boolean = true): List<DescriptionBlock> =
    blocks.map { block ->
        if (block is DescriptionBlock.ChecklistItem) block.copy(checked = checked) else block
    }
