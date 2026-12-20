package com.pomni.app.ui.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.resolvedTopicIds
import com.pomni.app.ui.list.ReminderListItem
import com.pomni.app.ui.list.ReminderListViewModel
import com.pomni.app.ui.list.groupCompletedByDay
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ArchiveScreen(
    viewModel: ReminderListViewModel,
    iconStore: TopicIconStorage,
    topics: List<Topic>,
    bottomBar: @Composable () -> Unit = {},
    zone: ZoneId = ZoneId.systemDefault(),
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
    onReminderClick: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val topicById = remember(topics) { topics.associateBy { it.id } }
    val today = remember(zone) { LocalDate.now(zone) }
    val groups = remember(state.completed, zone) { groupCompletedByDay(state.completed, zone) }
    val dayFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .testTag("archive_list"),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            item(key = "archive_header") {
                Text(
                    text = stringResource(R.string.archive_title),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 8.dp)
                        .testTag("archive_title"),
                )
            }
            if (groups.isEmpty()) {
                item(key = "archive_empty") {
                    Text(
                        text = stringResource(R.string.archive_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 24.dp)
                            .testTag("archive_empty"),
                    )
                }
            } else {
                groups.forEach { group ->
                    val dayTag = DateTimeFormatter.BASIC_ISO_DATE.format(group.day)
                    item(key = "archive_header_$dayTag") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                .testTag("archive_day_header_$dayTag"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val label = when (group.day) {
                                today -> stringResource(R.string.completed_today)
                                today.minusDays(1) -> stringResource(R.string.completed_yesterday)
                                else -> dayFormatter.format(group.day)
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = group.reminders.size.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(group.reminders, key = { "archive-${it.id}" }) { reminder ->
                        ReminderListItem(
                            reminder = reminder,
                            topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                            iconStore = iconStore,
                            busy = false,
                            onCompleteClick = { viewModel.setCompleted(reminder.id, false) },
                            onClick = { onReminderClick(reminder.id) },
                            timeFormat = timeFormat,
                        )
                    }
                }
            }
        }
    }
}
