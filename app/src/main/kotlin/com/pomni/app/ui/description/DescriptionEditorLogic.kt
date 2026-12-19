package com.pomni.app.ui.description

import com.pomni.app.data.DescriptionBlock

data class EditableBlock(val id: Long, val block: DescriptionBlock)

data class BackspaceResult(
    val blocks: List<EditableBlock>,
    val blockId: Long,
    val selection: Int,
)

private fun isTextBlock(block: DescriptionBlock): Boolean =
    block is DescriptionBlock.Paragraph || block is DescriptionBlock.ChecklistItem

private fun DescriptionBlock.withText(text: String): DescriptionBlock = when (this) {
    is DescriptionBlock.Paragraph -> copy(text = text)
    is DescriptionBlock.ChecklistItem -> copy(text = text)
    is DescriptionBlock.VoiceNote -> this
}

/**
 * Удаление назад (Backspace) в блочной модели описания.
 * Возвращает новое состояние и позицию курсора в том же поле (blockId), либо null, если удалять нечего.
 */
fun deleteBackwardInBlocks(
    blocks: List<EditableBlock>,
    blockId: Long,
    selectionStart: Int,
    selectionEnd: Int,
): BackspaceResult? {
    val current = blocks.firstOrNull { it.id == blockId } ?: return null
    val block = current.block
    if (!isTextBlock(block)) return null
    val text = block.text
    val start = selectionStart.coerceIn(0, text.length)
    val end = selectionEnd.coerceIn(0, text.length)
    val from = minOf(start, end)
    val to = maxOf(start, end)
    if (from != to) {
        val newText = text.removeRange(from, to)
        return BackspaceResult(
            blocks = blocks.map { if (it.id == blockId) it.copy(block = block.withText(newText)) else it },
            blockId = blockId,
            selection = from,
        )
    }
    if (from > 0) {
        val newText = text.removeRange(from - 1, from)
        return BackspaceResult(
            blocks = blocks.map { if (it.id == blockId) it.copy(block = block.withText(newText)) else it },
            blockId = blockId,
            selection = from - 1,
        )
    }
    val index = blocks.indexOfFirst { it.id == blockId }
    val previous = blocks.getOrNull(index - 1) ?: return null
    val previousBlock = previous.block
    if (!isTextBlock(previousBlock)) return null
    val caret = previousBlock.text.length
    // Пустая строка сливается с предыдущей (сохраняя её тип/стиль); непустая — присоединяется.
    val replacement = if (text.isEmpty()) {
        previousBlock
    } else {
        block.withText(previousBlock.text + text)
    }
    val updated = blocks
        .filterNot { it.id == previous.id }
        .map { if (it.id == blockId) it.copy(block = replacement) else it }
    return BackspaceResult(blocks = updated, blockId = blockId, selection = caret)
}

/**
 * Вставка нового блока после активного. При skipVoice=true новые текстовые строки
 * «проскакивают» идущие подряд голосовые блоки.
 */
fun insertBlockAfterActive(
    blocks: List<EditableBlock>,
    activeId: Long,
    newBlock: DescriptionBlock,
    newId: Long,
    skipVoice: Boolean = true,
): Pair<List<EditableBlock>, Long> {
    val activeIndex = blocks.indexOfFirst { it.id == activeId }
    var insertAt = if (activeIndex >= 0) activeIndex + 1 else blocks.size
    if (skipVoice) {
        while (insertAt < blocks.size && blocks[insertAt].block is DescriptionBlock.VoiceNote) {
            insertAt++
        }
    }
    val editable = EditableBlock(newId, newBlock)
    val updated = blocks.toMutableList().also { it.add(insertAt, editable) }
    return updated to newId
}
