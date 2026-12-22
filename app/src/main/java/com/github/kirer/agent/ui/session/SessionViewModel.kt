package com.github.kirer.agent.ui.session

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.kirer.agent.AgentApplication
import com.github.kirer.agent.data.local.SessionItemEntity
import com.github.kirer.agent.dispatcher.SessionAction
import com.github.kirer.agent.dispatcher.SessionActionDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SessionViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as AgentApplication).container
    private val dispatcher = SessionActionDispatcher(
        application,
        container.repository,
        container.runtimeManager,
    )

    val items: StateFlow<List<SessionItemEntity>> = container.repository.observeSessionItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val busyState = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = busyState

    init {
        viewModelScope.launch {
            container.repository.ensureInitialized()
            container.runtimeManager.recoverInterruptedTasks()
        }
    }

    fun submit(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            busyState.value = true
            try {
                dispatcher.dispatch(SessionAction.SubmitText(text))
            } finally {
                busyState.value = false
            }
        }
    }

    fun continueTask(jobId: String) {
        viewModelScope.launch {
            busyState.value = true
            try {
                dispatcher.dispatch(SessionAction.ContinueTask(jobId))
            } finally {
                busyState.value = false
            }
        }
    }
}
