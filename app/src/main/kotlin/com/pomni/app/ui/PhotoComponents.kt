package com.pomni.app.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

@Composable
fun ZoomablePhotoView(
    photoStore: PhotoStore,
    relativePath: String,
    modifier: Modifier = Modifier,
    maxContainerHeight: Dp = 420.dp,
) {
    var bitmap by remember(relativePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(relativePath) {
        bitmap = withContext(Dispatchers.IO) {
            PhotoDecoder.decode(photoStore.fromRelativePath(relativePath), maxSidePx = 2560)
        }
    }
    var scale by remember(relativePath) { mutableStateOf(1f) }
    var offset by remember(relativePath) { mutableStateOf(Offset.Zero) }
    val image = bitmap
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 140.dp, max = maxContainerHeight)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (image == null) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            val density = LocalDensity.current
            val naturalWidth = with(density) { image.width.toDp() }
            val naturalHeight = with(density) { image.height.toDp() }
            val maxWidthDp = maxWidth
            val maxHeightDp = minOf(this.maxHeight, maxContainerHeight)
            val fit = minOf(
                1f,
                maxWidthDp.value / naturalWidth.value.coerceAtLeast(1f),
                maxHeightDp.value / naturalHeight.value.coerceAtLeast(1f),
            )
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .size(naturalWidth * fit, naturalHeight * fit)
                    .pointerInput(relativePath) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (pressedCount >= 2 && (zoom != 1f || pan != Offset.Zero || scale > 1f)) {
                                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                                    scale = newScale
                                    offset = if (newScale > 1f) offset + pan else Offset.Zero
                                    event.changes.forEach { it.consume() }
                                } else if (scale > 1f && pressedCount == 1 && pan != Offset.Zero) {
                                    // Панорамируем только в увеличенном состоянии; при scale == 1
                                    // не перехватываем жест — вертикальный скролл и pager должны работать.
                                    offset += pan
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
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

@Composable
fun PhotoSelectionDialog(
    reminderId: Long,
    initialPhotos: List<String>,
    photoStore: PhotoStore,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
    maxPhotos: Int = MAX_COMPLETION_PHOTOS,
) {
    val context = LocalContext.current
    var photos by remember { mutableStateOf(initialPhotos.take(maxPhotos)) }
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
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(16.dp)
                    .testTag("photo_picker"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.photo_picker_title),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(
                            text = stringResource(R.string.photo_picker_counter, photos.size, maxPhotos),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("photo_picker_counter"),
                        )
                    }
                    TextButton(
                        onClick = { if (!confirmed.value) onDismiss() },
                        modifier = Modifier.testTag("photo_picker_cancel"),
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (photos.isEmpty()) {
                        Text(
                            text = stringResource(R.string.photo_picker_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp).testTag("photo_picker_empty"),
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize().testTag("photo_picker_grid"),
                        ) {
                            itemsIndexed(photos, key = { _, path -> path }) { index, path ->
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(MaterialTheme.shapes.medium),
                                ) {
                                    PhotoThumbnailView(
                                        photoStore = photoStore,
                                        relativePath = path,
                                        modifier = Modifier.fillMaxSize().testTag("photo_picker_thumb_$index"),
                                    )
                                    IconButton(
                                        onClick = { removePhoto(path) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(32.dp)
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), CircleShape)
                                            .testTag("photo_picker_remove_$index"),
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = stringResource(R.string.photo_picker_remove),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (error) {
                    Text(
                        text = stringResource(R.string.photo_picker_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("photo_picker_error"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = launchCamera,
                        enabled = photos.size < maxPhotos,
                        modifier = Modifier.weight(1f).testTag("photo_picker_camera"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        Text(stringResource(R.string.photo_picker_camera), style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = launchGallery,
                        enabled = photos.size < maxPhotos,
                        modifier = Modifier.weight(1f).testTag("photo_picker_gallery"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        Text(stringResource(R.string.photo_picker_gallery), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Button(
                    onClick = {
                        if (photos.isNotEmpty()) {
                            confirmed.value = true
                            onConfirm(photos.toList())
                        }
                    },
                    enabled = photos.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag("photo_picker_confirm"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(
                        text = "${stringResource(R.string.photo_picker_confirm)} (${photos.size})",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
