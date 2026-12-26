package com.pomni.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pomni.app.R
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.theme.UrgencyColors

@Composable
fun urgencyLevelDescriptionRes(urgency: Urgency): Int = when (urgency) {
    Urgency.NORMAL -> R.string.urgency_level_normal
    Urgency.IMPORTANT -> R.string.urgency_level_medium
    Urgency.URGENT -> R.string.urgency_level_high
}

/**
 * Столбики срочности: активные окрашены цветом уровня из токенов,
 * неактивные — серым outline. Цвет дублируется подписью для TalkBack.
 */
@Composable
fun UrgencyLevelBars(
    urgency: Urgency,
    modifier: Modifier = Modifier,
) {
    val filledCount = when (urgency) {
        Urgency.NORMAL -> 1
        Urgency.IMPORTANT -> 2
        Urgency.URGENT -> 3
    }
    val filledColor = UrgencyColors.content(urgency)
    val emptyColor = MaterialTheme.colorScheme.outline
    val levelLabel = stringResource(urgencyLevelDescriptionRes(urgency))
    val description = stringResource(R.string.urgency_level_content_description, levelLabel)
    Row(
        modifier = modifier
            .height(18.dp)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
    ) {
        listOf(7.dp, 12.dp, 17.dp).forEachIndexed { index, barHeight ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (index < filledCount) filledColor else emptyColor),
            )
        }
    }
}
