package com.pomni.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pomni.app.AppContainer
import com.pomni.app.ui.edit.ReminderEditScreen
import com.pomni.app.ui.edit.ReminderEditViewModel
import com.pomni.app.ui.list.ReminderListScreen
import com.pomni.app.ui.list.ReminderListViewModel

private const val NO_REMINDER_ID = 0L

@Composable
fun PomniApp(container: AppContainer) {
    var editOpen by rememberSaveable { mutableStateOf(false) }
    var editReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var editSession by rememberSaveable { mutableLongStateOf(0L) }

    if (!editOpen) {
        val listViewModel: ReminderListViewModel = viewModel(
            factory = viewModelFactory {
                initializer { ReminderListViewModel(container.repository) }
            },
        )
        val topicsFlow = remember(container) { container.repository.observeTopics() }
        val topics by topicsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        ReminderListScreen(
            viewModel = listViewModel,
            photoStore = container.photoStore,
            topics = topics,
            onAddClick = {
                editReminderId = NO_REMINDER_ID
                editSession += 1
                editOpen = true
            },
            onReminderClick = { id ->
                editReminderId = id
                editSession += 1
                editOpen = true
            },
        )
    } else {
        BackHandler { editOpen = false }
        val session = editSession
        val reminderId = editReminderId.takeIf { it != NO_REMINDER_ID }
        key(session) {
            ReminderEditRoute(
                container = container,
                reminderId = reminderId,
                onDone = { editOpen = false },
            )
        }
    }
}

@Composable
private fun ReminderEditRoute(
    container: AppContainer,
    reminderId: Long?,
    onDone: () -> Unit,
) {
    val viewModelStoreOwner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(viewModelStoreOwner) {
        onDispose { viewModelStoreOwner.viewModelStore.clear() }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides viewModelStoreOwner) {
        val editViewModel: ReminderEditViewModel = viewModel(
            factory = viewModelFactory {
                initializer { ReminderEditViewModel(container.repository, container.clock) }
            },
        )
        LaunchedEffect(reminderId) {
            editViewModel.start(reminderId)
        }
        ReminderEditScreen(
            viewModel = editViewModel,
            onDone = onDone,
        )
    }
}
