package com.pomni.app.ui.calendar
import com.pomni.app.ui.description.VoiceNotePlayer
import com.pomni.app.ui.description.DescriptionContent
import com.pomni.app.data.VoiceNoteStore
import com.pomni.app.data.DescriptionCodec
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.CompletionCommentDialog
import com.pomni.app.ui.TopicChip
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.theme.UrgencyColors
import com.pomni.app.ui.urgencyLabelRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val NO_REMINDER_ID = 0L
private const val THUMBNAIL_MAX_SIDE_PX = 128

@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    photoStore: PhotoStore,
    iconStore: TopicIconStorage,
    topics: List<Topic>,
    bottomBar: @Composable () -> Unit = {},
    zone: ZoneId = ZoneId.systemDefault(),
    onPlannedClick: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val voiceNoteStore = remember(context) { VoiceNoteStore(context) }
    val dayFormatter = remember { DateTimeFormatter.BASIC_ISO_DATE }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT) }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru")) }
    val topicById = remember(topics) { topics.associateBy { it.id } }
    var editingCommentReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var detailReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.calendar_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val prevDescription = stringResource(R.string.calendar_prev_month)
                TextButton(
                    onClick = viewModel::showPreviousMonth,
                    modifier = Modifier
                        .testTag("calendar_prev_month")
                        .semantics { contentDescription = prevDescription },
                ) {
                    Text(
                        text = stringResource(R.string.calendar_prev_symbol),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
                Text(
                    text = state.month.format(monthFormatter)
                        .replaceFirstChar { it.titlecase(Locale.forLanguageTag("ru")) },
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                val nextDescription = stringResource(R.string.calendar_next_month)
                TextButton(
                    onClick = viewModel::showNextMonth,
                    modifier = Modifier
                        .testTag("calendar_next_month")
                        .semantics { contentDescription = nextDescription },
                ) {
                    Text(
                        text = stringResource(R.string.calendar_next_symbol),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
            }
            Column(modifier = Modifier.testTag("calendar_grid")) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    DayOfWeek.values().forEach { day ->
                        Text(
                            text = stringResource(dayLabelRes(day)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 6.dp),
                        )
                    }
                }
                monthGrid(state.month).chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            if (date == null) {
                                Spacer(modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp))
                            } else {
                                val hasCompleted = state.completedByDay.containsKey(date)
                                val hasActive = state.activeByDay.containsKey(date)
                                val selected = date == state.selectedDay
                                val isToday = date == state.today
                                val dayTag = dayFormatter.format(date)
                                val markerColor = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                                val pillShape = RoundedCornerShape(percent = 50)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .testTag("calendar_day_$dayTag")
                                            .clip(pillShape)
                                            .then(
                                                if (isToday && !selected) {
                                                    Modifier.border(
                                                        width = 1.5.dp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        shape = pillShape,
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .background(
                                                if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    Color.Transparent
                                                },
                                            )
                                            .clickable { viewModel.selectDay(date) }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = date.dayOfMonth.toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                        if (hasCompleted || hasActive) {
                                            Row(
                                                modifier = Modifier.padding(top = 2.dp),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (hasCompleted) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(4.dp)
                                                            .clip(pillShape)
                                                            .background(markerColor)
                                                            .testTag("calendar_completed_marker_$dayTag"),
                                                    )
                                                }
                                                if (hasActive) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(5.dp)
                                                            .border(1.dp, markerColor, pillShape)
                                                            .testTag("calendar_active_marker_$dayTag"),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            val selectedDay = state.selectedDay
            val plannedItems = selectedDay?.let { state.activeByDay[it] }.orEmpty()
            val completedItems = selectedDay?.let { state.completedByDay[it] }.orEmpty()
            when {
                state.activeByDay.isEmpty() && state.completedByDay.isEmpty() -> Text(
                    text = stringResource(R.string.calendar_empty_all),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                        .testTag("calendar_empty"),
                )
                plannedItems.isEmpty() && completedItems.isEmpty() -> Text(
                    text = stringResource(R.string.calendar_empty_day),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                        .testTag("calendar_empty"),
                )
                else -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_day_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (plannedItems.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.calendar_section_planned),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        plannedItems.forEach { reminder ->
                            PlannedCalendarItem(
                                reminder = reminder,
                                zone = zone,
                                timeFormatter = timeFormatter,
                                topic = reminder.topicId?.let { topicById[it] },
                                iconStore = iconStore,
                                onClick = { onPlannedClick(reminder.id) },
                            )
                        }
                    }
                    if (completedItems.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.calendar_section_completed),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        completedItems.forEach { reminder ->
                            CalendarItem(
                                reminder = reminder,
                                zone = zone,
                                timeFormatter = timeFormatter,
                                topic = reminder.topicId?.let { topicById[it] },
                                iconStore = iconStore,
                                photoStore = photoStore,
                                onEditComment = { editingCommentReminderId = reminder.id },
                                onClick = { detailReminderId = reminder.id },
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(96.dp))
        }
    }

    if (detailReminderId != NO_REMINDER_ID) {
        val reminderId = detailReminderId
        val reminder = state.completedByDay.values
            .asSequence()
            .flatten()
            .firstOrNull { it.id == reminderId }
        if (reminder == null) {
            LaunchedEffect(reminderId) { detailReminderId = NO_REMINDER_ID }
        } else {
            CalendarDetailDialog(
                reminder = reminder,
                photoStore = photoStore,
                voiceNoteStore = voiceNoteStore,
                onEditComment = {
                    detailReminderId = NO_REMINDER_ID
                    editingCommentReminderId = reminderId
                },
                onClose = { detailReminderId = NO_REMINDER_ID },
            )
        }
    }

    if (editingCommentReminderId != NO_REMINDER_ID) {
        val reminderId = editingCommentReminderId
        val reminder = state.completedByDay.values
            .asSequence()
            .flatten()
            .firstOrNull { it.id == reminderId }
        if (reminder == null) {
            LaunchedEffect(reminderId) { editingCommentReminderId = NO_REMINDER_ID }
        } else {
            CompletionCommentDialog(
                initialText = reminder.completionComment.orEmpty(),
                skipLabel = stringResource(R.string.comment_skip_edit),
                onSkip = { editingCommentReminderId = NO_REMINDER_ID },
                onSave = { text ->
                    viewModel.updateCompletionComment(reminderId, text)
                    editingCommentReminderId = NO_REMINDER_ID
                },
            )
        }
    }
}

@Composable
private fun PlannedCalendarItem(
    reminder: Reminder,
    zone: ZoneId,
    timeFormatter: DateTimeFormatter,
    topic: Topic?,
    iconStore: TopicIconStorage,
    onClick: () -> Unit,
) {
    val urgencyLabel = stringResource(urgencyLabelRes(reminder.urgency))
    val timeText = Instant.ofEpochMilli(reminder.dueAtUtc).atZone(zone).format(timeFormatter)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_planned_item_${reminder.id}")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = reminder.text,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill(
                    text = urgencyLabel,
                    emphasized = reminder.urgency == Urgency.URGENT,
                    containerColor = UrgencyColors.container(reminder.urgency),
                    contentColor = UrgencyColors.content(reminder.urgency),
                )
                if (topic != null) {
                    TopicChip(topic = topic, iconStore = iconStore)
                }
            }
        }
    }
}

@Composable
private fun CalendarItem(
    reminder: Reminder,
    zone: ZoneId,
    timeFormatter: DateTimeFormatter,
    topic: Topic?,
    iconStore: TopicIconStorage,
    photoStore: PhotoStore,
    onEditComment: () -> Unit,
    onClick: () -> Unit,
) {
    val urgencyLabel = stringResource(urgencyLabelRes(reminder.urgency))
    val timeText = Instant.ofEpochMilli(completionTime(reminder)).atZone(zone).format(timeFormatter)
    val commentDescription = stringResource(R.string.comment_edit)
    val photoPath = reminder.completionPhotoPath

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_item_${reminder.id}")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = reminder.text,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill(
                    text = urgencyLabel,
                    emphasized = reminder.urgency == Urgency.URGENT,
                    containerColor = UrgencyColors.container(reminder.urgency),
                    contentColor = UrgencyColors.content(reminder.urgency),
                )
                if (topic != null) {
                    TopicChip(topic = topic, iconStore = iconStore)
                }
            }
            if (!photoPath.isNullOrBlank()) {
                PhotoThumbnail(
                    photoStore = photoStore,
                    reminderId = reminder.id,
                    relativePath = photoPath,
                )
            }
            val comment = reminder.completionComment
            if (!comment.isNullOrBlank()) {
                Text(
                    text = comment,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("comment_text_${reminder.id}"),
                )
            }
            TextButton(
                onClick = onEditComment,
                modifier = Modifier
                    .testTag("comment_edit_button_${reminder.id}")
                    .semantics { contentDescription = commentDescription },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        if (comment.isNullOrBlank()) R.string.comment_add else R.string.comment_edit,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    emphasized: Boolean,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    val container = containerColor ?: if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val content = contentColor ?: if (emphasized) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = content,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun PhotoThumbnail(photoStore: PhotoStore, reminderId: Long, relativePath: String) {
    var bitmap by remember(relativePath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(relativePath) {
        bitmap = withContext(Dispatchers.IO) {
            loadThumbnail(photoStore.fromRelativePath(relativePath))
        }
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(96.dp)
                .clip(MaterialTheme.shapes.small)
                .testTag("photo_thumbnail_$reminderId"),
        )
    }
}

private fun loadThumbnail(file: File): ImageBitmap? {
    if (!file.exists() || file.length() == 0L) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide / sampleSize > THUMBNAIL_MAX_SIDE_PX) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeFile(file.absolutePath, options)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}


@Composable
private fun CalendarDetailDialog(
    reminder: Reminder,
    photoStore: PhotoStore,
    voiceNoteStore: VoiceNoteStore,
    onEditComment: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose) {
        androidx.compose.material3.Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
                    .testTag("calendar_detail_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = reminder.text,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("calendar_detail_close"),
                    ) {
                        Text(stringResource(R.string.close))
                    }
                }
                val photoPath = reminder.completionPhotoPath
                if (!photoPath.isNullOrBlank()) {
                    ZoomablePhoto(
                        photoStore = photoStore,
                        relativePath = photoPath,
                        modifier = Modifier.testTag("calendar_detail_photo"),
                    )
                }
                val descBlocks = remember(reminder.description) {
                    DescriptionCodec.decode(reminder.description)
                }
                if (descBlocks.isNotEmpty() || !reminder.descriptionVoicePath.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.description_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (descBlocks.isNotEmpty()) {
                        DescriptionContent(
                            blocks = descBlocks,
                            modifier = Modifier.testTag("calendar_detail_description"),
                        )
                    }
                    if (!reminder.descriptionVoicePath.isNullOrBlank()) {
                        VoiceNotePlayer(
                            relativePath = reminder.descriptionVoicePath,
                            durationMs = reminder.descriptionVoiceDurationMs,
                            voiceNoteStore = voiceNoteStore,
                            modifier = Modifier.testTag("calendar_detail_voice"),
                        )
                    }
                }
                val comment = reminder.completionComment
                Text(
                    text = stringResource(R.string.comment_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = if (comment.isNullOrBlank()) {
                        stringResource(R.string.comment_empty_hint)
                    } else {
                        comment
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (comment.isNullOrBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.testTag("calendar_detail_comment"),
                )
                Button(
                    onClick = onEditComment,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_detail_edit_comment"),
                    shape = MaterialTheme.shapes.medium,
                    colors = if (comment.isNullOrBlank()) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (comment.isNullOrBlank()) R.string.comment_add else R.string.comment_edit,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhoto(
    photoStore: PhotoStore,
    relativePath: String,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(relativePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(relativePath) {
        bitmap = withContext(Dispatchers.IO) {
            decodeFullPhoto(photoStore.fromRelativePath(relativePath))
        }
    }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .clip(MaterialTheme.shapes.medium)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale > 1f) offset + pan else Offset.Zero
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

private fun decodeFullPhoto(file: File): Bitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
    while (maxSide / sample > 1600) sample *= 2
    return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
}
