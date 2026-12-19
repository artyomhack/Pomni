package com.pomni.app.ui.personalization

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.TopicIconKeys
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Topic

@Composable
fun PersonalizationScreen(
    viewModel: PersonalizationViewModel,
    iconStore: TopicIconStorage,
    onBack: () -> Unit,
) {
    val topics by viewModel.topics.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val deleteTarget by viewModel.deleteTarget.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("personalization_back"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.personalization_back),
                    )
                }
                Text(
                    text = stringResource(R.string.personalization_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            Text(
                text = stringResource(R.string.topics_section),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
            )
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .testTag("topics_list"),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(topics, key = { it.id }) { topic ->
                    TopicCard(
                        topic = topic,
                        iconStore = iconStore,
                        onEdit = { viewModel.openEdit(topic) },
                        onDelete = { viewModel.requestDelete(topic) },
                    )
                }
                item(key = "add-topic") {
                    Button(
                        onClick = viewModel::openCreate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .testTag("topic_add_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(stringResource(R.string.topic_add), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    editor?.let { state ->
        TopicEditorDialog(
            state = state,
            iconStore = iconStore,
            onNameChange = viewModel::onNameChange,
            onIconSelect = viewModel::onIconSelect,
            onColorSelect = viewModel::onColorSelect,
            onCustomIconPicked = viewModel::onCustomIconPicked,
            onSave = viewModel::save,
            onDismiss = viewModel::closeEditor,
        )
    }

    deleteTarget?.let { topic ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
            title = { Text(stringResource(R.string.topic_delete_title)) },
            text = { Text(stringResource(R.string.topic_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmDelete,
                    modifier = Modifier.testTag("topic_delete_confirm"),
                ) {
                    Text(stringResource(R.string.topic_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissDelete,
                    modifier = Modifier.testTag("topic_delete_cancel"),
                ) {
                    Text(stringResource(R.string.topic_cancel))
                }
            },
        )
    }
}

@Composable
private fun TopicCard(
    topic: Topic,
    iconStore: TopicIconStorage,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("topic_item_${topic.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopicAvatar(
                iconKey = topic.iconKey,
                colorKey = topic.colorKey,
                customIconPath = topic.customIconPath,
                iconStore = iconStore,
            )
            Text(
                text = topic.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                onClick = onEdit,
                modifier = Modifier.testTag("topic_edit_${topic.id}"),
            ) {
                Text(stringResource(R.string.topic_edit))
            }
            TextButton(
                onClick = onDelete,
                modifier = Modifier.testTag("topic_delete_${topic.id}"),
            ) {
                Text(
                    text = stringResource(R.string.topic_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun TopicAvatar(
    iconKey: String,
    colorKey: String,
    customIconPath: String?,
    iconStore: TopicIconStorage,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val container = TopicColors.container(colorKey)
    val accent = TopicColors.accent(colorKey)
    val bitmap by produceState<Bitmap?>(initialValue = null, customIconPath) {
        value = if (!customIconPath.isNullOrBlank()) {
            iconStore.loadBitmap(customIconPath, 128)
        } else {
            null
        }
    }
    val loaded = bitmap
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        if (customIconPath != null && loaded != null) {
            androidx.compose.foundation.Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size * 0.58f),
            )
        } else {
            Icon(
                painter = painterResource(TopicIcons.iconRes(iconKey)),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(size * 0.55f),
            )
        }
    }
}

@Composable
private fun TopicEditorDialog(
    state: TopicEditorState,
    iconStore: TopicIconStorage,
    onNameChange: (String) -> Unit,
    onIconSelect: (String) -> Unit,
    onColorSelect: (String) -> Unit,
    onCustomIconPicked: (Uri) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onCustomIconPicked(uri)
    }
    val nameError = state.error?.takeIf(::isNameError)
    val iconError = state.error?.takeUnless(::isNameError)

    Dialog(onDismissRequest = onDismiss) {
        androidx.compose.material3.Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(
                        if (state.topicId == null) R.string.topic_editor_new else R.string.topic_editor_edit,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                )
                TextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.topic_name_label)) },
                    isError = nameError != null,
                    shape = MaterialTheme.shapes.medium,
                    colors = personalizationTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("topic_name_field"),
                )
                if (nameError != null) {
                    Text(
                        text = stringResource(topicErrorRes(nameError)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("topic_name_error"),
                    )
                }

                Text(
                    text = stringResource(R.string.topic_icons_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TopicIcons.BUILT_IN, key = { it }) { key ->
                        val selected = state.iconKey == key && state.customIconPath == null
                        val container = TopicColors.container(state.colorKey)
                        val accent = TopicColors.accent(state.colorKey)
                        val label = stringResource(topicIconLabelRes(key))
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (selected) container else MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) accent else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape,
                                )
                                .testTag("topic_icon_$key")
                                .semantics { contentDescription = label }
                                .clickable { onIconSelect(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(TopicIcons.iconRes(key)),
                                contentDescription = null,
                                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val customSelected = state.iconKey == TopicIconKeys.CUSTOM
                    if (customSelected && state.customIconPath != null) {
                        TopicAvatar(
                            iconKey = state.iconKey,
                            colorKey = state.colorKey,
                            customIconPath = state.customIconPath,
                            iconStore = iconStore,
                            size = 44.dp,
                            modifier = Modifier.testTag("topic_custom_icon_preview"),
                        )
                    }
                    Button(
                        onClick = {
                            picker.launch(arrayOf("image/png", "image/jpeg", "image/svg+xml"))
                        },
                        modifier = Modifier.testTag("topic_icon_pick_custom"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text(stringResource(R.string.topic_custom_icon))
                    }
                }
                Text(
                    text = stringResource(R.string.topic_custom_icon_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text(
                    text = stringResource(R.string.topic_colors_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(TopicColors.ALL, key = { it }) { key ->
                        val selected = state.colorKey == key
                        val accent = TopicColors.accent(key)
                        val label = stringResource(topicColorLabelRes(key))
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .testTag("topic_color_$key")
                                .semantics { contentDescription = label }
                                .clickable { onColorSelect(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Text(
                                    text = stringResource(R.string.topic_color_check),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }

                if (iconError != null) {
                    Text(
                        text = stringResource(topicErrorRes(iconError)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("topic_icon_error"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("topic_cancel_button"),
                    ) {
                        Text(stringResource(R.string.topic_cancel))
                    }
                    Button(
                        onClick = onSave,
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag("topic_save_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(stringResource(R.string.topic_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun personalizationTextFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    errorContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    errorIndicatorColor = Color.Transparent,
    cursorColor = MaterialTheme.colorScheme.primary,
)

private fun isNameError(error: TopicEditorError): Boolean =
    error == TopicEditorError.EMPTY_NAME ||
        error == TopicEditorError.NAME_TOO_LONG ||
        error == TopicEditorError.DUPLICATE_NAME

@StringRes
private fun topicErrorRes(error: TopicEditorError): Int = when (error) {
    TopicEditorError.EMPTY_NAME -> R.string.topic_error_empty_name
    TopicEditorError.NAME_TOO_LONG -> R.string.topic_error_name_too_long
    TopicEditorError.DUPLICATE_NAME -> R.string.topic_error_duplicate_name
    TopicEditorError.INVALID_ICON -> R.string.topic_error_invalid_icon
    TopicEditorError.INVALID_COLOR -> R.string.topic_error_invalid_color
    TopicEditorError.NOT_FOUND -> R.string.topic_error_not_found
    TopicEditorError.ICON_FILE_TOO_LARGE -> R.string.topic_error_icon_file_too_large
    TopicEditorError.ICON_DIMENSIONS_TOO_LARGE -> R.string.topic_error_icon_dimensions_too_large
    TopicEditorError.ICON_UNSUPPORTED_TYPE -> R.string.topic_error_icon_unsupported
    TopicEditorError.ICON_INVALID_IMAGE -> R.string.topic_error_icon_invalid
    TopicEditorError.ICON_SAVE_FAILED -> R.string.topic_error_icon_save
    TopicEditorError.SAVE_FAILED -> R.string.topic_error_save
}

@StringRes
private fun topicIconLabelRes(key: String): Int = when (key) {
    TopicIconKeys.WORK -> R.string.topic_icon_work
    TopicIconKeys.HOME -> R.string.topic_icon_home
    TopicIconKeys.PERSONAL -> R.string.topic_icon_personal
    TopicIconKeys.SHOPPING -> R.string.topic_icon_shopping
    TopicIconKeys.HEALTH -> R.string.topic_icon_health
    TopicIconKeys.STUDY -> R.string.topic_icon_study
    TopicIconKeys.SPORT -> R.string.topic_icon_sport
    TopicIconKeys.FINANCE -> R.string.topic_icon_finance
    TopicIconKeys.TRAVEL -> R.string.topic_icon_travel
    else -> R.string.topic_icon_other
}

@StringRes
private fun topicColorLabelRes(key: String): Int = when (key) {
    com.pomni.app.data.TopicColorKeys.TEAL -> R.string.topic_color_teal
    com.pomni.app.data.TopicColorKeys.GREEN -> R.string.topic_color_green
    com.pomni.app.data.TopicColorKeys.OLIVE -> R.string.topic_color_olive
    com.pomni.app.data.TopicColorKeys.AMBER -> R.string.topic_color_amber
    com.pomni.app.data.TopicColorKeys.ORANGE -> R.string.topic_color_orange
    com.pomni.app.data.TopicColorKeys.RED -> R.string.topic_color_red
    com.pomni.app.data.TopicColorKeys.TAUPE -> R.string.topic_color_taupe
    else -> R.string.topic_color_blue
}
