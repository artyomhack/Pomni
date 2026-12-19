package com.pomni.app.data

sealed interface TopicSaveResult {
    data class Saved(val id: Long) : TopicSaveResult
    data object EmptyName : TopicSaveResult
    data object NameTooLong : TopicSaveResult
    data object DuplicateName : TopicSaveResult
    data object InvalidIcon : TopicSaveResult
    data object InvalidColor : TopicSaveResult
    data object NotFound : TopicSaveResult
}
