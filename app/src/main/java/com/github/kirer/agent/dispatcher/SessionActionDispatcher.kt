package com.github.kirer.agent.dispatcher

import android.content.Context
import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.diagnostics.DoctorChecker
import com.github.kirer.agent.orchestrator.SlashCommand
import com.github.kirer.agent.orchestrator.SlashCommandParser
import com.github.kirer.agent.runtime.RuntimeManager

sealed interface SessionAction {
    data class SubmitText(val text: String) : SessionAction
    data class ContinueTask(val jobId: String) : SessionAction
}

class SessionActionDispatcher(
    private val context: Context,
    private val repository: AgentRepository,
    private val runtimeManager: RuntimeManager,
) {
    suspend fun dispatch(action: SessionAction) {
        when (action) {
            is SessionAction.SubmitText -> handleText(action.text)
            is SessionAction.ContinueTask -> handleContinue(action.jobId)
        }
    }

    private suspend fun handleText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        repository.appendUserMessage(text)
        if (text.startsWith("/")) {
            val command = SlashCommandParser.parse(text)
            if (command == null) {
                repository.appendAssistantMessage(
                    "未知指令：${text.substringBefore(' ')}。可用：/tasks /approvals /skills /memory /profiles /doctor /export /cancel",
                )
            } else {
                handleSlash(command)
            }
            return
        }
        runtimeManager.startNewTask(text)
    }

    private suspend fun handleContinue(jobId: String) {
        if (!runtimeManager.continueTask(jobId)) {
            repository.appendAssistantMessage("该任务当前不能继续。")
        }
    }

    private suspend fun handleSlash(command: SlashCommand) {
        when (command) {
            SlashCommand.TASKS -> {
                val tasks = repository.getTasks()
                val lines = if (tasks.isEmpty()) {
                    listOf("暂无任务")
                } else {
                    tasks.map { task ->
                        "${task.title} · ${task.status.name} · ${task.resultSummary ?: ""}".trim()
                    }
                }
                repository.appendControlCard("TASKS", "任务列表", lines)
            }

            SlashCommand.CANCEL -> {
                if (!runtimeManager.cancelActiveTask()) {
                    repository.appendControlCard("CANCEL", "取消任务", listOf("当前没有活动任务"))
                }
            }

            SlashCommand.DOCTOR -> {
                repository.appendControlCard("DOCTOR", "设备体检", DoctorChecker.check(context).lines)
            }

            SlashCommand.APPROVALS -> placeholder("APPROVALS", "待审批", "暂无待审批。审批流在 M3 实现。")
            SlashCommand.SKILLS -> placeholder("SKILLS", "Skill", "Skill 引擎在 M6 实现。")
            SlashCommand.MEMORY -> placeholder("MEMORY", "记忆", "记忆管理在 M5 实现。")
            SlashCommand.PROFILES -> placeholder("PROFILES", "Profile", "Profile 管理在后续阶段实现。")
            SlashCommand.EXPORT -> placeholder("EXPORT", "诊断导出", "脱敏诊断包在 M6 实现。")
        }
    }

    private suspend fun placeholder(kind: String, title: String, line: String) {
        repository.appendControlCard(kind, title, listOf(line))
    }
}
