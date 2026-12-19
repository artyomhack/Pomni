package com.pomni.app.ui.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.VoiceNoteStore
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import com.pomni.app.data.db.resolvedTopicIds
import com.pomni.app.data.decodeReminderDescription
import com.pomni.app.ui.CompletionCommentDialog
import com.pomni.app.ui.PhotoThumbnailView
import com.pomni.app.ui.TopicChip
import com.pomni.app.ui.ZoomablePhotoView
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.description.DescriptionContent
import com.pomni.app.ui.theme.UrgencyColors
import com.pomni.app.ui.urgencyLabelRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val NO_REMINDER_ID = 0L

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.calendar_title),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f),
                )
                if (state.month != java.time.YearMonth.from(state.today) || state.selectedDay != state.today) {
                    TextButton(
                        onClick = viewModel::goToToday,
                        modifier = Modifier.testTag("calendar_today_button"),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.calendar_today),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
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
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                )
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
                                topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                                iconStore = iconStore,
                                onClick = { detailReminderId = reminder.id },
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
                                topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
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
            ?: state.activeByDay.values
                .asSequence()
                .flatten()
                .firstOrNull { it.id == reminderId }
        if (reminder == null) {
            LaunchedEffect(reminderId) { detailReminderId = NO_REMINDER_ID }
        } else {
            CalendarDetailSheet(
                reminder = reminder,
                isCompleted = reminder.isCompleted,
                photoStore = photoStore,
                voiceNoteStore = voiceNoteStore,
                zone = zone,
                timeFormatter = timeFormatter,
                topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                iconStore = iconStore,
                onEditComment = {
                    detailReminderId = NO_REMINDER_ID
                    editingCommentReminderId = reminderId
                },
                onEdit = {
                    detailReminderId = NO_REMINDER_ID
                    onPlannedClick(reminderId)
                },
                onDelete = {
                    decodeReminderDescription(reminder)
                        .filterIsInstance<DescriptionBlock.VoiceNote>()
                        .forEach { voiceNoteStore.delete(it.relativePath) }
                    reminder.resolvedCompletionPhotoPaths.forEach { photoStore.delete(it) }
                    viewModel.deleteReminder(reminderId)
                    detailReminderId = NO_REMINDER_ID
                },
                onSavePhoto = { path ->
                    withContext(Dispatchers.IO) { photoStore.saveToGallery(path) }
                },
                onDismiss = { detailReminderId = NO_REMINDER_ID },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannedCalendarItem(
    reminder: Reminder,
    zone: ZoneId,
    timeFormatter: DateTimeFormatter,
    topics: List<Topic>,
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
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusPill(
                    text = urgencyLabel,
                    emphasized = reminder.urgency == Urgency.URGENT,
                    containerColor = UrgencyColors.container(reminder.urgency),
                    contentColor = UrgencyColors.content(reminder.urgency),
                )
                topics.forEach { topic ->
                    TopicChip(topic = topic, iconStore = iconStore)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarItem(
    reminder: Reminder,
    zone: ZoneId,
    timeFormatter: DateTimeFormatter,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    photoStore: PhotoStore,
    onEditComment: () -> Unit,
    onClick: () -> Unit,
) {
    val urgencyLabel = stringResource(urgencyLabelRes(reminder.urgency))
    val timeText = Instant.ofEpochMilli(completionTime(reminder)).atZone(zone).format(timeFormatter)
    val commentDescription = stringResource(R.string.comment_edit)
    val photoPaths = reminder.resolvedCompletionPhotoPaths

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
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusPill(
                    text = urgencyLabel,
                    emphasized = reminder.urgency == Urgency.URGENT,
                    containerColor = UrgencyColors.container(reminder.urgency),
                    contentColor = UrgencyColors.content(reminder.urgency),
                )
                topics.forEach { topic ->
                    TopicChip(topic = topic, iconStore = iconStore)
                }
            }
            if (photoPaths.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("calendar_item_photos_${reminder.id}"),
                ) {
                    photoPaths.forEachIndexed { index, path ->
                        PhotoThumbnailView(
                            photoStore = photoStore,
                            relativePath = path,
                            maxSidePx = 384,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(MaterialTheme.shapes.small)
                                .testTag(
                                    if (index == 0) {
                                        "photo_thumbnail_${reminder.id}"
                                    } else {
                                        "photo_thumbnail_${reminder.id}_$index"
                                    },
                                ),
                        )
                    }
                }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CalendarDetailSheet(
    reminder: Reminder,
    isCompleted: Boolean,
    photoStore: PhotoStore,
    voiceNoteStore: VoiceNoteStore,
    zone: ZoneId,
    timeFormatter: DateTimeFormatter,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    onEditComment: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSavePhoto: suspend (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val photoPaths = reminder.resolvedCompletionPhotoPaths
    val timeMillis = if (isCompleted) completionTime(reminder) else reminder.dueAtUtc
    val timeText = Instant.ofEpochMilli(timeMillis).atZone(zone).format(timeFormatter)
    val timeLabel = stringResource(
        if (isCompleted) R.string.calendar_detail_completed_at else R.string.calendar_detail_planned_for,
    )
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val closeScope = rememberCoroutineScope()
    fun requestClose() {
        if (closing) return
        closing = true
        visible = false
        closeScope.launch {
            delay(230)
            onDismiss()
        }
    }
    LaunchedEffect(Unit) { visible = true }
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val scrimAlpha by animateFloatAsState(
                targetValue = if (visible) 0.42f else 0f,
                animationSpec = tween(durationMillis = 240),
                label = "calendar_detail_scrim",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .pointerInput(Unit) { detectTapGestures { requestClose() } },
            )
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    initialOffsetY = { fullHeight -> fullHeight },
                ) + fadeIn(animationSpec = tween(durationMillis = 220)),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = 230, easing = FastOutLinearInEasing),
                    targetOffsetY = { fullHeight -> fullHeight },
                ) + fadeOut(animationSpec = tween(durationMillis = 180)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 24.dp)
                            .testTag("calendar_detail_sheet"),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = reminder.text,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calendar_detail_title"),
                )
                TextButton(
                    onClick = { requestClose() },
                    modifier = Modifier.testTag("calendar_detail_close"),
                ) {
                    Text(stringResource(R.string.close))
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill(
                    text = "$timeLabel · $timeText",
                    emphasized = false,
                )
                StatusPill(
                    text = stringResource(urgencyLabelRes(reminder.urgency)),
                    emphasized = reminder.urgency == Urgency.URGENT,
                    containerColor = UrgencyColors.container(reminder.urgency),
                    contentColor = UrgencyColors.content(reminder.urgency),
                )
                topics.forEach { topic ->
                    TopicChip(topic = topic, iconStore = iconStore)
                }
            }

            if (isCompleted && photoPaths.isNotEmpty()) {
                DetailSectionCard(title = stringResource(R.string.completion_photos_title)) {
                    DetailPhotoGallery(
                        photoPaths = photoPaths,
                        photoStore = photoStore,
                        onSavePhoto = onSavePhoto,
                    )
                }
            }

            val descBlocks = remember(reminder.description, reminder.descriptionVoicePath) {
                decodeReminderDescription(reminder)
            }
            if (descBlocks.isNotEmpty()) {
                DetailSectionCard(title = stringResource(R.string.description_title)) {
                    DescriptionContent(
                        blocks = descBlocks,
                        voiceNoteStore = voiceNoteStore,
                        modifier = Modifier.testTag("calendar_detail_description"),
                    )
                }
            }

            if (isCompleted) {
                DetailSectionCard(title = stringResource(R.string.comment_title)) {
                    val comment = reminder.completionComment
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onEdit,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calendar_detail_edit"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.calendar_detail_edit), style = MaterialTheme.typography.labelLarge)
                }
                if (isCompleted) {
                    Button(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calendar_detail_delete"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(stringResource(R.string.calendar_detail_delete), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("calendar_detail_delete_confirm"),
                ) {
                    Text(stringResource(R.string.confirm_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.testTag("calendar_detail_delete_cancel"),
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surface)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun DetailPhotoGallery(
    photoPaths: List<String>,
    photoStore: PhotoStore,
    onSavePhoto: suspend (String) -> Boolean,
) {
    val pagerState = rememberPagerState(initialPage = 0) { photoPaths.size }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var saveResult by remember { mutableStateOf<Boolean?>(null) }
    val savingLabel = stringResource(R.string.calendar_saving_photo)
    val savedLabel = stringResource(R.string.calendar_photo_saved)
    val saveErrorLabel = stringResource(R.string.calendar_photo_save_error)
    HorizontalPager(
        state = pagerState,
        pageSpacing = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_detail_photos"),
    ) { page ->
        val path = photoPaths[page]
        ZoomablePhotoView(
            photoStore = photoStore,
            relativePath = path,
            modifier = Modifier.testTag(
                if (page == 0) "calendar_detail_photo" else "calendar_detail_photo_$page",
            ),
        )
    }
    val currentPath = photoPaths.getOrElse(pagerState.currentPage) { photoPaths.first() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${pagerState.currentPage + 1} / ${photoPaths.size}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .testTag("calendar_detail_photo_counter"),
        )
        Button(
            onClick = {
                if (!saving) {
                    val pathToSave = currentPath
                    scope.launch {
                        saving = true
                        saveResult = null
                        val ok = runCatching { onSavePhoto(pathToSave) }.getOrDefault(false)
                        saving = false
                        saveResult = ok
                    }
                }
            },
            enabled = !saving,
            modifier = Modifier.testTag("calendar_detail_save_photo"),
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                disabledContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            if (saving) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(16.dp)
                        .testTag("calendar_save_photo_progress"),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(savingLabel, style = MaterialTheme.typography.labelMedium)
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.calendar_detail_save_photo),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
    val result = saveResult
    if (result != null) {
        Text(
            text = if (result) "✓ $savedLabel" else saveErrorLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (result) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("calendar_photo_save_result"),
        )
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
