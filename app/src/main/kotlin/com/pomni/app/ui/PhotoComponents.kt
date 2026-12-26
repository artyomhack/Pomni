package com.pomni.app.ui

import androidx.compose.material3.Checkbox
import androidx.compose.ui.text.font.FontStyle
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.pomni.app.R
import com.pomni.app.data.MAX_COMPLETION_PHOTOS
import com.pomni.app.data.PhotoDecoder
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Topic
import com.pomni.app.ui.personalization.TopicColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PhotoThumbnailView(
    photoStore: PhotoStore,
    relativePath: String,
    modifier: Modifier = Modifier,
    maxSidePx: Int = 512,
    contentScale: ContentScale = ContentScale.Crop,
) {
    var bitmap by remember(relativePath, maxSidePx) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(relativePath, maxSidePx) {
        bitmap = withContext(Dispatchers.IO) {
            PhotoDecoder.decode(photoStore.fromRelativePath(relativePath), maxSidePx)
        }
    }
    val image = bitmap
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = contentScale,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Ограничивает сдвиг увеличенного фото границами его блока, чтобы его нельзя было утащить наружу. */
internal fun clampZoomOffset(
    candidate: Offset,
    scale: Float,
    baseWidthPx: Float,
    baseHeightPx: Float,
    containerWidthPx: Float,
    containerHeightPx: Float,
): Offset {
    val maxX = maxOf(0f, (baseWidthPx * scale - containerWidthPx) / 2f)
    val maxY = maxOf(0f, (baseHeightPx * scale - containerHeightPx) / 2f)
    val clampedX = candidate.x.coerceIn(-maxX, maxX)
    val clampedY = candidate.y.coerceIn(-maxY, maxY)
    return Offset(
        x = if (clampedX == 0f) 0f else clampedX,
        y = if (clampedY == 0f) 0f else clampedY,
    )
}

@Composable
fun ZoomablePhotoView(
    photoStore: PhotoStore,
    relativePath: String,
    modifier: Modifier = Modifier,
    aspectRatio: Float? = 4f / 3f,
    clipShape: Shape? = null,
    backgroundColor: Color? = null,
    onTap: (() -> Unit)? = null,
) {
    var bitmap by remember(relativePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(relativePath) {
        bitmap = withContext(Dispatchers.IO) {
            PhotoDecoder.decode(photoStore.fromRelativePath(relativePath), maxSidePx = 2560)
        }
    }
    var scale by remember(relativePath) { mutableStateOf(1f) }
    var offset by remember(relativePath) { mutableStateOf(Offset.Zero) }
    val currentOnTap by rememberUpdatedState(onTap)
    val image = bitmap
    val resolvedShape = clipShape ?: MaterialTheme.shapes.medium
    val resolvedBackground = backgroundColor ?: MaterialTheme.colorScheme.surfaceVariant
    BoxWithConstraints(
        modifier = modifier
            .then(
                if (aspectRatio != null) {
                    // Фиксированная рамка 4:3: разные форматы фото (портрет/ландшафт) не меняют
                    // высоту блока и не «прыгают» при листании галереи.
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio)
                } else {
                    Modifier.fillMaxSize()
                },
            )
            .clip(resolvedShape)
            .background(resolvedBackground),
        contentAlignment = Alignment.Center,
    ) {
        if (image == null) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            val density = LocalDensity.current
            val naturalWidth = with(density) { image.width.toDp() }
            val naturalHeight = with(density) { image.height.toDp() }
            val fit = minOf(
                1f,
                maxWidth.value / naturalWidth.value.coerceAtLeast(1f),
                maxHeight.value / naturalHeight.value.coerceAtLeast(1f),
            )
            val baseWidthPx = image.width * fit
            val baseHeightPx = image.height * fit
            val containerWidthPx = constraints.maxWidth.toFloat()
            val containerHeightPx = constraints.maxHeight.toFloat()
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .size(naturalWidth * fit, naturalHeight * fit)
                    .pointerInput(relativePath, baseWidthPx, baseHeightPx, containerWidthPx, containerHeightPx) {
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var travel = 0f
                            var multiTouch = false
                            var lastPosition = down.position
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount > 1) multiTouch = true
                                val tracked = event.changes.firstOrNull { it.id == down.id }
                                if (tracked != null && tracked.pressed) {
                                    travel += (tracked.position - lastPosition).getDistance()
                                    lastPosition = tracked.position
                                }
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (pressedCount >= 2 && (zoom != 1f || pan != Offset.Zero || scale > 1f)) {
                                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                                    scale = newScale
                                    offset = if (newScale > 1f) {
                                        clampZoomOffset(
                                            candidate = offset + pan,
                                            scale = newScale,
                                            baseWidthPx = baseWidthPx,
                                            baseHeightPx = baseHeightPx,
                                            containerWidthPx = containerWidthPx,
                                            containerHeightPx = containerHeightPx,
                                        )
                                    } else {
                                        Offset.Zero
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (scale > 1f && pressedCount == 1 && pan != Offset.Zero) {
                                    // Панорамируем только в увеличенном состоянии; при scale == 1
                                    // не перехватываем жест — вертикальный скролл и pager должны работать.
                                    offset = clampZoomOffset(
                                        candidate = offset + pan,
                                        scale = scale,
                                        baseWidthPx = baseWidthPx,
                                        baseHeightPx = baseHeightPx,
                                        containerWidthPx = containerWidthPx,
                                        containerHeightPx = containerHeightPx,
                                    )
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                            if (!multiTouch && travel <= touchSlop) {
                                currentOnTap?.invoke()
                            }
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
}

/** Полноэкранный просмотр выполненных фото с листанием и зумом. */
@Composable
fun PhotoFullscreenViewer(
    photoPaths: List<String>,
    initialPage: Int,
    photoStore: PhotoStore,
    onDismiss: () -> Unit,
) {
    if (photoPaths.isEmpty()) return
    val startPage = initialPage.coerceIn(0, photoPaths.lastIndex)
    val pagerState = rememberPagerState(initialPage = startPage) { photoPaths.size }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("photo_fullscreen"),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("photo_fullscreen_pager"),
            ) { page ->
                ZoomablePhotoView(
                    photoStore = photoStore,
                    relativePath = photoPaths[page],
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("photo_fullscreen_$page"),
                    aspectRatio = null,
                    clipShape = RectangleShape,
                    backgroundColor = Color.Black,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (photoPaths.size > 1) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${photoPaths.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                            .testTag("photo_fullscreen_counter"),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .testTag("photo_fullscreen_close"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.close),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoSelectionDialog(
    reminderId: Long,
    initialPhotos: List<String>,
    photoStore: PhotoStore,
    onDismiss: () -> Unit,
    onConfirm: (photos: List<String>, comment: String) -> Unit,
    maxPhotos: Int = MAX_COMPLETION_PHOTOS,
    showComment: Boolean = false,
    initialComment: String = "",
    reminderTitle: String = "",
    reminderDueAtUtc: Long? = null,
    topic: Topic? = null,
    iconStore: TopicIconStorage? = null,
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
    allowSkipPhoto: Boolean = false,
) {
    val context = LocalContext.current
    var photos by remember { mutableStateOf(initialPhotos.take(maxPhotos)) }
    var comment by remember { mutableStateOf(initialComment) }
    var skipPhotoConfirmed by remember { mutableStateOf(false) }
    var showSourceChooser by remember { mutableStateOf(false) }
    val createdPaths = remember { mutableSetOf<String>() }
    val confirmed = remember { mutableStateOf(false) }
    var pendingCameraPath by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (!confirmed.value) {
                createdPaths.forEach { photoStore.delete(it) }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val path = pendingCameraPath
        pendingCameraPath = null
        val hasContent = path != null && photoStore.fromRelativePath(path).let { it.exists() && it.length() > 0L }
        if (success && path != null && hasContent && photos.size < maxPhotos) {
            createdPaths.add(path)
            photos = photos + path
            error = false
        } else {
            if (path != null) photoStore.delete(path)
            if (!success) error = false
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxPhotos),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val remaining = (maxPhotos - photos.size).coerceAtLeast(0)
        val added = mutableListOf<String>()
        var failed = false
        uris.take(remaining).forEachIndexed { index, uri ->
            val file = photoStore.importFromUri(reminderId, uri, System.currentTimeMillis() + index)
            if (file != null) {
                val relative = photoStore.toRelativePath(file)
                createdPaths.add(relative)
                added.add(relative)
            } else {
                failed = true
            }
        }
        if (added.isNotEmpty()) photos = photos + added
        error = failed
    }

    val launchCamera: () -> Unit = {
        if (photos.size < maxPhotos) {
            val file = photoStore.newPhotoFile(reminderId, System.currentTimeMillis())
            val relative = photoStore.toRelativePath(file)
            pendingCameraPath = relative
            runCatching {
                takePictureLauncher.launch(
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file),
                )
            }.onFailure {
                photoStore.delete(relative)
                pendingCameraPath = null
                error = true
            }
        }
    }

    val launchGallery: () -> Unit = {
        if (photos.size < maxPhotos) {
            runCatching { galleryLauncher.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                .onFailure { error = true }
        }
    }

    fun removePhoto(path: String) {
        photos = photos.filterNot { it == path }
        if (createdPaths.remove(path)) {
            photoStore.delete(path)
        }
    }

    Dialog(
        onDismissRequest = { if (!confirmed.value) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .testTag("photo_picker"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { if (!confirmed.value) onDismiss() },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("photo_picker_cancel"),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_back),
                                    contentDescription = stringResource(R.string.close),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (showComment) R.string.photo_picker_complete_title else R.string.photo_picker_title,
                                ),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (reminderTitle.isNotBlank()) {
                            ReminderSummaryCard(
                                title = reminderTitle,
                                dueAtUtc = reminderDueAtUtc,
                                topic = topic,
                                iconStore = iconStore,
                                timeFormat = timeFormat,
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.photo_picker_add_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(R.string.photo_picker_counter, photos.size, maxPhotos),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("photo_picker_counter"),
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val gap = 8.dp
                            val tileSize = ((maxWidth - gap * 3) / 4).coerceAtMost(96.dp)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(gap),
                                verticalArrangement = Arrangement.spacedBy(gap),
                            ) {
                                photos.forEachIndexed { index, path ->
                                    Box(
                                        modifier = Modifier
                                            .size(tileSize)
                                            .clip(RoundedCornerShape(18.dp)),
                                    ) {
                                        PhotoThumbnailView(
                                            photoStore = photoStore,
                                            relativePath = path,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .testTag("photo_picker_thumb_$index"),
                                        )
                                        IconButton(
                                            onClick = { removePhoto(path) },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(26.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                                    CircleShape,
                                                )
                                                .testTag("photo_picker_remove_$index"),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_close),
                                                contentDescription = stringResource(R.string.photo_picker_remove),
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                                if (photos.size < maxPhotos) {
                                    Box(
                                        modifier = Modifier
                                            .size(tileSize)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                            .clickable { showSourceChooser = true }
                                            .testTag("photo_picker_add"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.add_symbol),
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        if (photos.isEmpty()) {
                            Text(
                                text = stringResource(R.string.photo_picker_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = 12.dp)
                                    .testTag("photo_picker_empty"),
                            )
                        }
                        if (error) {
                            Text(
                                text = stringResource(R.string.photo_picker_error),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .testTag("photo_picker_error"),
                            )
                        }

                        if (allowSkipPhoto && photos.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { skipPhotoConfirmed = !skipPhotoConfirmed }
                                    .padding(vertical = 4.dp)
                                    .testTag("photo_picker_skip_row"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = skipPhotoConfirmed,
                                    onCheckedChange = { skipPhotoConfirmed = it },
                                    modifier = Modifier.testTag("photo_picker_skip_checkbox"),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.photo_picker_skip_checkbox),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.photo_picker_skip_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (showComment) {
                            Spacer(modifier = Modifier.height(22.dp))
                            Text(
                                text = stringResource(R.string.comment_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                                    .padding(12.dp),
                            ) {
                                TextField(
                                    value = comment,
                                    onValueChange = { if (it.length <= COMMENT_MAX_LENGTH) comment = it },
                                    placeholder = {
                                        Text(
                                            text = stringResource(R.string.comment_field_placeholder),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                            fontStyle = FontStyle.Italic,
                                        )
                                    },
                                    minLines = 3,
                                    maxLines = 5,
                                    textStyle = MaterialTheme.typography.bodyLarge,
                                    colors = photoCommentFieldColors(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("photo_picker_comment"),
                                )
                                Text(
                                    text = stringResource(R.string.comment_counter, comment.length, COMMENT_MAX_LENGTH),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .testTag("photo_picker_comment_counter"),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    Button(
                        onClick = {
                            if (photos.isNotEmpty() || (allowSkipPhoto && skipPhotoConfirmed)) {
                                confirmed.value = true
                                onConfirm(photos.toList(), if (showComment) comment.trim() else "")
                            }
                        },
                        enabled = photos.isNotEmpty() || (allowSkipPhoto && skipPhotoConfirmed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .height(56.dp)
                            .testTag("photo_picker_confirm"),
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                            disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(
                                when {
                                    photos.isEmpty() && allowSkipPhoto && skipPhotoConfirmed ->
                                        R.string.photo_picker_complete_without_photo
                                    showComment -> R.string.photo_picker_complete
                                    else -> R.string.photo_picker_confirm
                                },
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                if (showSourceChooser) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f))
                            .clickable { showSourceChooser = false },
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.photo_picker_add_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Button(
                                onClick = {
                                    showSourceChooser = false
                                    launchCamera()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("photo_picker_camera"),
                                shape = RoundedCornerShape(percent = 50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Text(stringResource(R.string.photo_picker_camera), style = MaterialTheme.typography.labelLarge)
                            }
                            Button(
                                onClick = {
                                    showSourceChooser = false
                                    launchGallery()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("photo_picker_gallery"),
                                shape = RoundedCornerShape(percent = 50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Text(stringResource(R.string.photo_picker_gallery), style = MaterialTheme.typography.labelLarge)
                            }
                            TextButton(
                                onClick = { showSourceChooser = false },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("photo_picker_source_cancel"),
                            ) {
                                Text(stringResource(R.string.cancel))
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val COMMENT_MAX_LENGTH = 500

@Composable
private fun photoCommentFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    cursorColor = MaterialTheme.colorScheme.primary,
)

@Composable
private fun ReminderSummaryCard(
    title: String,
    dueAtUtc: Long?,
    topic: Topic?,
    iconStore: TopicIconStorage?,
    timeFormat: TimeFormat,
) {
    val zone = remember { ZoneId.systemDefault() }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru")) }
    val zoned = dueAtUtc?.let { Instant.ofEpochMilli(it).atZone(zone) }
    val stripe = topic?.let { TopicColors.accent(it.colorKey).copy(alpha = 0.45f) }
        ?: MaterialTheme.colorScheme.primaryContainer
    val iconContainer = topic?.let { TopicColors.container(it.colorKey) }
        ?: MaterialTheme.colorScheme.primaryContainer
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(6.dp)
                .fillMaxHeight()
                .background(stripe),
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(iconContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (topic != null && iconStore != null) {
                    TopicAvatar(
                        iconKey = topic.iconKey,
                        colorKey = topic.colorKey,
                        customIconPath = topic.customIconPath,
                        iconStore = iconStore,
                        size = 40.dp,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_camera),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (zoned != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_calendar),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = zoned.toLocalDate().format(dateFormatter),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_clock),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = formatClockTime(zoned.hour, zoned.minute, timeFormat),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
