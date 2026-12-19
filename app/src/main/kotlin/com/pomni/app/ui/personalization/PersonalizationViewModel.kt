package com.pomni.app.ui.personalization

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.data.CustomIconError
import com.pomni.app.data.CustomIconResult
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.TopicColorKeys
import com.pomni.app.data.TopicIconKeys
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.TopicSaveResult
import com.pomni.app.data.db.Topic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TopicEditorError {
    EMPTY_NAME,
    NAME_TOO_LONG,
    DUPLICATE_NAME,
    INVALID_ICON,
    INVALID_COLOR,
    NOT_FOUND,
    ICON_FILE_TOO_LARGE,
    ICON_DIMENSIONS_TOO_LARGE,
    ICON_UNSUPPORTED_TYPE,
    ICON_INVALID_IMAGE,
    ICON_SAVE_FAILED,
    SAVE_FAILED,
}

data class TopicEditorState(
    val topicId: Long? = null,
    val name: String = "",
    val iconKey: String = TopicIconKeys.OTHER,
    val colorKey: String = TopicColorKeys.BLUE,
    val customIconPath: String? = null,
    val originalCustomIconPath: String? = null,
    val error: TopicEditorError? = null,
    val isSaving: Boolean = false,
)

class PersonalizationViewModel(
    private val repository: ReminderRepository,
    private val iconStore: TopicIconStorage,
) : ViewModel() {

    val topics: StateFlow<List<Topic>> = repository.observeTopics()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _editor = MutableStateFlow<TopicEditorState?>(null)
    val editor: StateFlow<TopicEditorState?> = _editor.asStateFlow()

    private val _deleteTarget = MutableStateFlow<Topic?>(null)
    val deleteTarget: StateFlow<Topic?> = _deleteTarget.asStateFlow()

    fun openCreate() {
        _editor.value = TopicEditorState()
    }

    fun openEdit(topic: Topic) {
        _editor.value = TopicEditorState(
            topicId = topic.id,
            name = topic.name,
            iconKey = topic.iconKey,
            colorKey = topic.colorKey,
            customIconPath = topic.customIconPath,
            originalCustomIconPath = topic.customIconPath,
        )
    }

    fun closeEditor() {
        _editor.value?.let { cleanupUnsavedIcon(it) }
        _editor.value = null
    }

    fun onNameChange(value: String) {
        _editor.update { it?.copy(name = value, error = null) }
    }

    fun onIconSelect(iconKey: String) {
        if (iconKey !in TopicIconKeys.BUILT_IN) return
        _editor.update { current ->
            if (current == null) return@update null
            if (current.customIconPath != null &&
                current.customIconPath != current.originalCustomIconPath
            ) {
                iconStore.delete(current.customIconPath)
            }
            current.copy(
                iconKey = iconKey,
                customIconPath = null,
                error = null,
            )
        }
    }

    fun onColorSelect(colorKey: String) {
        if (colorKey !in TopicColorKeys.ALL) return
        _editor.update { it?.copy(colorKey = colorKey, error = null) }
    }

    fun onCustomIconPicked(uri: Uri) {
        if (_editor.value == null) return
        viewModelScope.launch {
            val result = try {
                iconStore.saveFromUri(uri)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                CustomIconResult.Rejected(CustomIconError.SAVE_FAILED)
            }
            val current = _editor.value
            if (current == null) {
                if (result is CustomIconResult.Saved) iconStore.delete(result.relativePath)
                return@launch
            }
            when (result) {
                is CustomIconResult.Saved -> {
                    val previous = current.customIconPath
                    if (previous != null && previous != current.originalCustomIconPath) {
                        iconStore.delete(previous)
                    }
                    _editor.update {
                        it?.copy(
                            iconKey = TopicIconKeys.CUSTOM,
                            customIconPath = result.relativePath,
                            error = null,
                        )
                    }
                }
                is CustomIconResult.Rejected -> {
                    _editor.update {
                        it?.copy(error = result.error.toEditorError())
                    }
                }
            }
        }
    }

    fun save() {
        val state = _editor.value ?: return
        if (state.isSaving) return
        _editor.value = state.copy(isSaving = true, error = null)
        viewModelScope.launch {
            val result = if (state.topicId == null) {
                repository.createTopic(
                    name = state.name,
                    iconKey = state.iconKey,
                    colorKey = state.colorKey,
                    customIconPath = state.customIconPath,
                )
            } else {
                repository.updateTopic(
                    id = state.topicId,
                    name = state.name,
                    iconKey = state.iconKey,
                    colorKey = state.colorKey,
                    customIconPath = state.customIconPath,
                )
            }
            when (result) {
                is TopicSaveResult.Saved -> {
                    val original = state.originalCustomIconPath
                    if (original != null && original != state.customIconPath) {
                        iconStore.delete(original)
                    }
                    _editor.value = null
                }
                else -> {
                    _editor.update { it?.copy(isSaving = false, error = result.toEditorError()) }
                }
            }
        }
    }

    fun requestDelete(topic: Topic) {
        _deleteTarget.value = topic
    }

    fun dismissDelete() {
        _deleteTarget.value = null
    }

    fun confirmDelete() {
        val target = _deleteTarget.value ?: return
        _deleteTarget.value = null
        viewModelScope.launch {
            repository.deleteTopic(target.id)
            iconStore.delete(target.customIconPath)
        }
    }

    private fun cleanupUnsavedIcon(state: TopicEditorState) {
        val path = state.customIconPath
        if (path != null && path != state.originalCustomIconPath) {
            iconStore.delete(path)
        }
    }
}

private fun TopicSaveResult.toEditorError(): TopicEditorError = when (this) {
    TopicSaveResult.EmptyName -> TopicEditorError.EMPTY_NAME
    TopicSaveResult.NameTooLong -> TopicEditorError.NAME_TOO_LONG
    TopicSaveResult.DuplicateName -> TopicEditorError.DUPLICATE_NAME
    TopicSaveResult.InvalidIcon -> TopicEditorError.INVALID_ICON
    TopicSaveResult.InvalidColor -> TopicEditorError.INVALID_COLOR
    TopicSaveResult.NotFound -> TopicEditorError.NOT_FOUND
    is TopicSaveResult.Saved -> TopicEditorError.SAVE_FAILED
}

private fun CustomIconError.toEditorError(): TopicEditorError = when (this) {
    CustomIconError.FILE_TOO_LARGE -> TopicEditorError.ICON_FILE_TOO_LARGE
    CustomIconError.DIMENSIONS_TOO_LARGE -> TopicEditorError.ICON_DIMENSIONS_TOO_LARGE
    CustomIconError.UNSUPPORTED_TYPE -> TopicEditorError.ICON_UNSUPPORTED_TYPE
    CustomIconError.INVALID_IMAGE -> TopicEditorError.ICON_INVALID_IMAGE
    CustomIconError.SAVE_FAILED -> TopicEditorError.ICON_SAVE_FAILED
}
