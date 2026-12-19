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
    // Голосовые блоки не текстовые: Backspace «проскакивает» их и удаляет
    // последний символ ближайшей текстовой строки выше.
    var previousIndex = index - 1
    while (previousIndex >= 0 && blocks[previousIndex].block is DescriptionBlock.VoiceNote) {
        previousIndex--
    }
    val previous = blocks.getOrNull(previousIndex) ?: return null
    val previousBlock = previous.block
    if (!isTextBlock(previousBlock)) return null
    val separatedByVoice = previousIndex < index - 1
    if (text.isEmpty() || separatedByVoice) {
        // Пустая строка (или строка за голосовым блоком) остаётся в фокусе и не меняет
        // своё значение — IME продолжает присылать повторы Backspace; удаляем последний
        // символ строки выше. Строку через голосовой блок не сливаем, чтобы не менять порядок.
        val remainingPrevious = previousBlock.text.dropLast(1)
        val updated = if (remainingPrevious.isEmpty()) {
            blocks.filterNot { it.id == previous.id }
        } else {
            blocks.map {
                if (it.id == previous.id) it.copy(block = previousBlock.withText(remainingPrevious)) else it
            }
        }
        return BackspaceResult(blocks = updated, blockId = blockId, selection = 0)
    }
    // Курсор в начале непустой строки — присоединяем её к предыдущей.
    val caret = previousBlock.text.length
    val merged = block.withText(previousBlock.text + text)
    val updated = blocks
        .filterNot { it.id == previous.id }
        .map { if (it.id == blockId) it.copy(block = merged) else it }
    return BackspaceResult(blocks = updated, blockId = blockId, selection = caret)
}

/**
 * Вставка нового блока после активного. По умолчанию строка вставляется сразу под активной
 * (перед голосовыми блоками) — так курсор над голосовым позволяет сдвигать его ниже.
 * При skipVoice=true новые строки «проскакивают» идущие подряд голосовые блоки.
 */
fun insertBlockAfterActive(
    blocks: List<EditableBlock>,
    activeId: Long,
    newBlock: DescriptionBlock,
    newId: Long,
    skipVoice: Boolean = false,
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

data class VoiceInsertResult(
    val blocks: List<EditableBlock>,
    val focusBlockId: Long,
    val nextId: Long,
)

/**
 * Вставка только что записанного голосового после активного блока.
 * Пустая строка на месте активной заменяется голосовым, чтобы над записью
 * не оставалось лишней пустой строки. Фокус переходит на ближайшую текстовую
 * строку ниже голосовых (или создаётся новая).
 */
fun insertVoiceAfterActive(
    blocks: List<EditableBlock>,
    activeId: Long,
    note: DescriptionBlock.VoiceNote,
    nextId: Long,
): VoiceInsertResult {
    val activeIndex = blocks.indexOfFirst { it.id == activeId }
    val activeBlock = blocks.getOrNull(activeIndex)?.block
    val mutable = blocks.toMutableList()
    val voice = EditableBlock(nextId, note)
    var updatedNextId = nextId + 1
    val insertedIndex = if (activeIndex >= 0 &&
        activeBlock is DescriptionBlock.Paragraph &&
        activeBlock.text.isEmpty()
    ) {
        mutable[activeIndex] = voice
        activeIndex
    } else {
        var insertAt = if (activeIndex >= 0) activeIndex + 1 else mutable.size
        while (insertAt < mutable.size && mutable[insertAt].block is DescriptionBlock.VoiceNote) {
            insertAt++
        }
        mutable.add(insertAt, voice)
        insertAt
    }
    var scan = insertedIndex + 1
    while (scan < mutable.size && mutable[scan].block is DescriptionBlock.VoiceNote) {
        scan++
    }
    val nextBlock = mutable.getOrNull(scan)
    val focusId = if (nextBlock != null && isTextBlock(nextBlock.block)) {
        nextBlock.id
    } else {
        val paragraph = EditableBlock(updatedNextId, DescriptionBlock.Paragraph(""))
        updatedNextId++
        mutable.add(scan, paragraph)
        paragraph.id
    }
    return VoiceInsertResult(blocks = mutable, focusBlockId = focusId, nextId = updatedNextId)
}
