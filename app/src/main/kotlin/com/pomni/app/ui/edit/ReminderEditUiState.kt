package com.pomni.app.ui.edit

import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import java.time.DayOfWeek

enum class FormError { TEXT_EMPTY, TEXT_TOO_LONG, DUE_REQUIRED, DUE_IN_PAST, REPEAT_DAYS_REQUIRED }

data class ReminderEditUiState(
    val reminderId: Long? = null,
    val text: String = "",
    val dueAtUtc: Long? = null,
    val urgency: Urgency = Urgency.NORMAL,
    val recurrence: Recurrence = Recurrence.NONE,
    val repeatDays: Set<DayOfWeek> = emptySet(),
    val topicIds: Set<Long> = emptySet(),
    val requirePhotoConfirmation: Boolean = false,
    val alarmEnabled: Boolean = false,
    /** Интервалы предупреждений заранее; null — наследовать значение из настроек. */
    val advanceReminderMinutes: List<Int>? = null,
    val description: List<DescriptionBlock> = emptyList(),
    val isCompleted: Boolean = false,
    val completionPhotos: List<String> = emptyList(),
    val originalCompletionPhotos: List<String> = emptyList(),
    val completionComment: String = "",
    val returnToActive: Boolean = false,
    val returnToActiveAllowed: Boolean = false,
    val uncompletedOnSave: Boolean = false,
    val calendarDateUtc: Long? = null,
    val topics: List<Topic> = emptyList(),
    val textError: FormError? = null,
    val dueAtError: FormError? = null,
    val repeatDaysError: FormError? = null,
    val isSaved: Boolean = false,
    val isDeleted: Boolean = false,
    val isLoading: Boolean = false,
) {
    val topicId: Long? get() = topicIds.firstOrNull()
}
