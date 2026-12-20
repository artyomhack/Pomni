package com.pomni.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pomni.app.data.TopicIconBitmapCache
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Topic
import com.pomni.app.ui.personalization.TopicColors
import com.pomni.app.ui.personalization.TopicIcons

@Composable
fun TopicAvatar(
    iconKey: String,
    colorKey: String,
    customIconPath: String?,
    iconStore: TopicIconStorage,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    showBackground: Boolean = true,
) {
    val container = TopicColors.container(colorKey)
    val accent = TopicColors.accent(colorKey)
    val customPath = customIconPath?.takeIf { it.isNotBlank() }
    val bitmap by produceState<Bitmap?>(
        initialValue = TopicIconBitmapCache.get(customPath),
        customPath,
    ) {
        if (customPath != null) {
            val cached = TopicIconBitmapCache.get(customPath)
            if (cached != null) {
                value = cached
            } else {
                val loaded = iconStore.loadBitmap(customPath, TopicIconBitmapCache.TARGET_PX)
                if (loaded != null) TopicIconBitmapCache.put(customPath, loaded)
                value = loaded
            }
        } else {
            value = null
        }
    }
    val loaded = bitmap
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (showBackground) container else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        when {
            customPath != null && loaded != null -> {
                Image(
                    bitmap = loaded.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(size * 0.58f),
                )
            }
            // Пока пользовательская иконка грузится, не показываем дефолтную — иначе
            // на переходе между экранами она «мигает» чужой иконкой/цветом.
            customPath != null -> Unit
            else -> {
                Icon(
                    painter = painterResource(TopicIcons.iconRes(iconKey)),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(size * 0.55f),
                )
            }
        }
    }
}


@Composable
fun TopicChip(
    topic: Topic,
    iconStore: TopicIconStorage,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(TopicColors.container(topic.colorKey))
            .padding(start = 4.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
    ) {
        TopicAvatar(
            iconKey = topic.iconKey,
            colorKey = topic.colorKey,
            customIconPath = topic.customIconPath,
            iconStore = iconStore,
            size = 22.dp,
        )
        Text(
            text = topic.name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
