package com.github.kirer.agent.ui.session

import android.app.Application
import com.github.kirer.agent.policy.ApprovalSource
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
        container.notificationDriver,
        container.approvalManager,
        container.accessibilityDriver,
        container.skillStore,
    )

    val items: StateFlow<List<SessionItemEntity>> = container.repository.observeSessionItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tasks = container.repository.observeTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val children = kotlinx.coroutines.flow.combine(items, tasks) { cards, tasks ->
        val parents = tasks.associate { it.jobId to it.parentJobId }
        cards.filter { it.jobId != null && parents[it.jobId] != null && it.type == com.github.kirer.agent.data.local.SessionItemType.TASK_CARD }
            .groupBy { parents[it.jobId] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val busyState = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = busyState

    init {
        viewModelScope.launch {
            container.repository.ensureInitialized()
            container.runtimeManager.recoverInterruptedTasks()
            container.repository.restoreUnconfirmed()
        }
    }

    fun submit(text: String) {
        if (text.isBlank()) return
        runAction(SessionAction.SubmitText(text))
    }

    fun continueTask(jobId: String) {
        runAction(SessionAction.ContinueTask(jobId))
    }

    fun approve(approvalId: String) {
        if (approvalId.startsWith("step:")) return decideStep(approvalId, true)
        runAction(SessionAction.ApproveAction(approvalId))
    }

    fun reject(approvalId: String) {
        if (approvalId.startsWith("step:")) return decideStep(approvalId, false)
        runAction(SessionAction.RejectAction(approvalId))
    }

    private fun decideStep(approvalId: String, approved: Boolean) {
        if (!container.approvalManager.decideDisplayStep(approvalId, approved, ApprovalSource.UI_CARD)) {
            viewModelScope.launch { container.repository.appendAssistantMessage("本步审批已失效") }
        }
    }

    fun resolveReconciliation(actionId: String, sent: Boolean) {
        runAction(SessionAction.ResolveReconciliation(actionId, sent))
    }

    fun selectOption(jobId: String) {
        runAction(SessionAction.SelectOption(jobId))
    }

    fun approveSkill(skillId: String, version: Int) {
        runAction(SessionAction.ApproveSkill(skillId, version))
    }

    fun rejectSkill(skillId: String, version: Int) {
        runAction(SessionAction.RejectSkill(skillId, version))
    }

    private fun runAction(action: SessionAction) {
        viewModelScope.launch {
            busyState.value = true
            try {
                dispatcher.dispatch(action)
            } finally {
                busyState.value = false
            }
        }
    }
}
