package com.github.kirer.agent.orchestrator

import android.content.Context
import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.domain.TaskBudget
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.runtime.TaobaoPriceSubagent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

class OrchestratorAgent(
    private val context: Context,
    private val repository: AgentRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun dispatch(userText: String): Boolean {
        if (!looksLikeTaobaoPriceQuery(userText)) return false
        val jobId = UUID.randomUUID().toString()
        val title = "淘宝搜索洗碗机价格"
        repository.createTask(jobId, title, userText, TaskBudget(maxSteps = 20))
        repository.appendAssistantMessage("已派发子任务（jobId=${jobId.take(8)}）：在虚拟屏打开淘宝搜索洗碗机价格。")
        repository.appendEvent(jobId, "SUBAGENT_DISPATCHED")
        scope.launch { runSubagent(jobId, title) }
        return true
    }

    private suspend fun runSubagent(jobId: String, title: String) {
        repository.updateTaskStatus(jobId, TaskStatus.RUNNING, "虚拟屏子任务运行中")
        repository.appendEvent(jobId, "SUBAGENT_STARTED")
        val answer = runCatching { TaobaoPriceSubagent.run(context) }.getOrElse { error ->
            repository.updateTaskStatus(jobId, TaskStatus.FAILED, "子任务失败：${error.message}")
            repository.appendEvent(jobId, "SUBAGENT_FAILED")
            repository.upsertTaskCard(jobId, title, TaskStatus.FAILED, "子任务失败：${error.message}", false)
            repository.appendAssistantMessage("子任务失败：${error.message}")
            return
        }
        repository.updateTaskStatus(jobId, TaskStatus.SUCCEEDED, answer)
        repository.appendEvent(jobId, "SUBAGENT_RESULT")
        repository.upsertTaskCard(jobId, title, TaskStatus.SUCCEEDED, answer, false)
        repository.appendAssistantMessage("洗碗机搜索结果（来自虚拟屏淘宝子任务）：\n$answer")
    }

    private fun looksLikeTaobaoPriceQuery(text: String): Boolean {
        val lower = text.lowercase()
        return (lower.contains("洗碗机") || lower.contains("dishwasher")) &&
            (lower.contains("淘宝") || lower.contains("价格") || lower.contains("多少钱"))
    }
}
