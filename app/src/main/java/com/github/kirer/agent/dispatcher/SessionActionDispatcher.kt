package com.github.kirer.agent.dispatcher

import android.content.Context
import com.github.kirer.agent.BuildConfig
import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.data.SelectionOption
import com.github.kirer.agent.data.local.MemoryEntity
import com.github.kirer.agent.diagnostics.DoctorChecker
import com.github.kirer.agent.diagnostics.RedactedBundleExporter
import com.github.kirer.agent.domain.MemoryLayer
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.memory.MemoryCrypto
import com.github.kirer.agent.execution.AccessibilityDriver
import com.github.kirer.agent.execution.VirtualDisplaySession
import com.github.kirer.agent.execution.VirtualDisplayProbe
import com.github.kirer.agent.execution.ActionExpectation
import com.github.kirer.agent.execution.CapabilityProbe
import com.github.kirer.agent.execution.InspectRequest
import com.github.kirer.agent.notification.NotificationDriver
import com.github.kirer.agent.orchestrator.SlashCommand
import com.github.kirer.agent.orchestrator.SlashCommandParser
import com.github.kirer.agent.policy.ApprovalManager
import com.github.kirer.agent.policy.ApprovalOutcome
import com.github.kirer.agent.policy.ApprovalRequestOutcome
import com.github.kirer.agent.policy.ApprovalSource
import com.github.kirer.agent.runtime.RuntimeManager
import com.github.kirer.agent.orchestrator.OrchestratorAgent
import com.github.kirer.agent.skill.SkillDemo
import com.github.kirer.agent.skill.SkillLifecycleState
import com.github.kirer.agent.skill.SkillRunner
import com.github.kirer.agent.skill.SkillStore
import com.github.kirer.agent.skill.SkillValidator
import java.util.UUID

sealed interface SessionAction {
    data class SubmitText(val text: String) : SessionAction
    data class ContinueTask(val jobId: String) : SessionAction
    data class ApproveAction(val approvalId: String) : SessionAction
    data class RejectAction(val approvalId: String) : SessionAction
    data class ResolveReconciliation(val actionId: String, val sent: Boolean) : SessionAction
    data class SelectOption(val jobId: String) : SessionAction
    data class ApproveSkill(val skillId: String, val version: Int) : SessionAction
    data class RejectSkill(val skillId: String, val version: Int) : SessionAction
}

class SessionActionDispatcher(
    private val context: Context,
    private val repository: AgentRepository,
    private val runtimeManager: RuntimeManager,
    private val notificationDriver: NotificationDriver,
    private val approvalManager: ApprovalManager,
    private val accessibilityDriver: AccessibilityDriver,
    private val skillStore: SkillStore,
) {
    private val replyPattern = Regex("^/reply\\s+(\\d+)\\s+(.+)$", RegexOption.IGNORE_CASE)

    suspend fun dispatch(action: SessionAction) {
        when (action) {
            is SessionAction.SubmitText -> handleText(action.text)
            is SessionAction.ContinueTask -> handleContinue(action.jobId)
            is SessionAction.ApproveAction -> handleApprove(action.approvalId)
            is SessionAction.RejectAction -> handleReject(action.approvalId)
            is SessionAction.ResolveReconciliation -> handleReconcile(action.actionId, action.sent)
            is SessionAction.SelectOption -> handleSelectOption(action.jobId)
            is SessionAction.ApproveSkill -> handleApproveSkill(action.skillId, action.version)
            is SessionAction.RejectSkill -> handleRejectSkill(action.skillId, action.version)
        }
    }

    private suspend fun handleText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val memoryInput = text.startsWith("记住") || text.startsWith("/memory ", true)
        repository.appendUserMessage(if (memoryInput) "保存一条记忆" else text)
        if (text.startsWith("回忆 ") && text.trim().length > 2) {
            val keyword = text.drop(3).trim()
            val matches = repository.getMemories().map { MemoryCrypto.decrypt(it.content) }
                .filter { keyword in it }.take(5)
            repository.appendControlCard("MEMORY", "相关记忆", matches.ifEmpty { listOf("没有找到相关内容。") })
            return
        }
        if ((text.startsWith("记住偏好") || text.startsWith("记住习惯")) && text.length > 4) {
            handleMemoryCommand("/memory prefer " + text.drop(4).trimStart(' ', '：', '，'))
            return
        }
        if (text.startsWith("记住") && text.length > 2) {
            handleMemoryCommand("/memory add " + text.drop(2).trimStart(' ', '：', '，'))
            return
        }
        if (text in listOf("我的记忆", "你记住了什么", "你记住了什么？")) {
            handleMemoryCommand("/memory")
            return
        }
        if (BuildConfig.DEBUG && text.equals("/m4probe", ignoreCase = true)) {
            handleM4Probe()
            return
        }
        if (BuildConfig.DEBUG && (text.equals("/vprobe", ignoreCase = true) || text.equals("vprobe", ignoreCase = true))) {
            handleVirtualDisplayProbe()
            return
        }
        if (BuildConfig.DEBUG && text.startsWith("/parallel ", ignoreCase = true)) {
            val goals = text.removePrefix("/parallel").trim()
                .split(Regex("\\s*--\\s*|\\||,"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (goals.size >= 2) {
                goals.forEach { runtimeManager.startNewTask(it) }
                repository.appendAssistantMessage("已提交 ${goals.size} 个并行任务")
            } else {
                repository.appendAssistantMessage("用法：/parallel 目标1 | 目标2")
            }
            return
        }
        val lower = text.lowercase()
        if (lower == "取消" || lower == "cancel" || lower == "停止" || lower == "stop") {
            handleCancelIntent()
            return
        }
        if (lower == "继续" || lower == "continue") {
            handleContinueIntent()
            return
        }
        if (text.startsWith("/")) {
            val command = SlashCommandParser.parse(text)
            if (command == null) {
                repository.appendAssistantMessage(
                    "未知指令：${text.substringBefore(' ')}。可用：/tasks /approvals /skills /memory /profiles /doctor /export /cancel /notifications /reply",
                )
            } else if (command == SlashCommand.REPLY) {
                handleReplyCommand(text)
            } else if (command == SlashCommand.MEMORY) {
                handleMemoryCommand(text)
            } else if (command == SlashCommand.SKILLS) {
                handleSkillCommand(text)
            } else if (command == SlashCommand.EXPORT) {
                handleExportCommand()
            } else {
                handleSlash(command)
            }
            return
        }
        if ((context.applicationContext as com.github.kirer.agent.AgentApplication).container.settings.autoRecall) {
            com.github.kirer.agent.memory.PreferenceLearner.observe(repository, text)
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
                val tasks = repository.getTasks().filter { it.parentJobId == null }.takeLast(20)
                val lines = if (tasks.isEmpty()) {
                    listOf("暂无任务")
                } else {
                    tasks.map { task ->
                        "${task.title} · ${task.status.name} · ${task.resultSummary?.take(100) ?: ""}".trim()
                    }
                }
                repository.appendControlCard("TASKS", "任务列表", lines)
            }

            SlashCommand.CANCEL -> {
                handleCancelIntent()
            }

            SlashCommand.DOCTOR -> {
                repository.appendControlCard("DOCTOR", "设备体检", DoctorChecker.check(context).lines)
            }

            SlashCommand.NOTIFICATIONS -> handleNotificationsCommand()
            SlashCommand.APPROVALS -> handleApprovalsCommand()
            SlashCommand.SKILLS -> handleSkillCommand("/skills")
            SlashCommand.MEMORY -> handleMemoryCommand("/memory")
            SlashCommand.PROFILES -> repository.appendControlCard(
                "PROFILES",
                "Profile",
                listOf("默认 Profile · ACTIVE", "当前使用全局模型和 MCP 配置；Profile 热更新与回滚未启用。"),
            )
            SlashCommand.EXPORT -> handleExportCommand()
            SlashCommand.REPLY -> Unit
        }
    }

    private suspend fun handleNotificationsCommand() {
        val candidates = notificationDriver.listCandidates()
        val lines = if (candidates.isEmpty()) {
            listOf("没有带 RemoteInput 的活动通知。请确认通知监听已授权。")
        } else {
            candidates.mapIndexed { index, candidate ->
                val candidateRemoteInput = candidate.remoteInputAction
                val remoteInput = if (candidateRemoteInput != null) {
                    "RemoteInput ${candidateRemoteInput.title}"
                } else {
                    "无 RemoteInput"
                }
                "$index. ${candidate.packageName} · ${candidate.title} · 动作 ${candidate.actions.size} · $remoteInput"
            }
        }
        repository.appendControlCard("NOTIFICATIONS", "可回复通知", lines)
    }

    private suspend fun handleReplyCommand(raw: String) {
        val match = replyPattern.matchEntire(raw.trim())
        if (match == null) {
            repository.appendAssistantMessage("用法：/reply <候选索引> <回复文本>")
            return
        }
        val index = match.groupValues[1].toIntOrNull()
        val replyText = match.groupValues[2].trim()
        if (index == null || replyText.isEmpty()) {
            repository.appendAssistantMessage("用法：/reply <候选索引> <回复文本>")
            return
        }
        val candidates = notificationDriver.listCandidates()
        val candidate = candidates.getOrNull(index)
        if (candidate == null) {
            repository.appendAssistantMessage("候选索引无效：$index，共有 ${candidates.size} 个可回复通知。请先发送 /notifications。")
            return
        }
        if (candidate.remoteInputAction == null) {
            repository.appendControlCard(
                "DRAFT_CARD",
                "通知回复草稿",
                listOf("该通知没有 RemoteInput。", "草稿：$replyText", "请打开目标 App 手动发送。"),
                packageName = candidate.packageName,
            )
            return
        }
        when (val outcome = approvalManager.requestNotificationReply(candidate, replyText)) {
            is ApprovalRequestOutcome.Created -> repository.appendControlCard(
                "APPROVAL_CARD",
                "审批通知回复",
                listOf(
                    "包名: ${candidate.packageName}",
                    "通知: ${outcome.title}",
                    "回复: ${outcome.replyText}",
                    "风险: ${outcome.riskLevel}",
                    "有效期至: ${outcome.expiresAt}",
                ),
                approvalId = outcome.approvalId,
                packageName = candidate.packageName,
            )
            is ApprovalRequestOutcome.DraftRequired -> repository.appendControlCard(
                "DRAFT_CARD",
                "通知回复草稿",
                listOf(outcome.reason, "草稿：$replyText"),
                packageName = candidate.packageName,
            )
            is ApprovalRequestOutcome.Rejected -> repository.appendAssistantMessage("无法创建审批：${outcome.reason}")
        }
    }

    private suspend fun handleApprove(approvalId: String) {
        if (approvalId.startsWith("plan:")) return runtimeManager.decide(approvalId, true)
        when (val outcome = approvalManager.approve(approvalId, ApprovalSource.UI_CARD)) {
            is ApprovalOutcome.Dispatched -> {
                repository.appendAssistantMessage("已批准并派发，状态 DISPATCHED_UNKNOWN，等待核对。")
                repository.appendControlCard(
                    "RECONCILE_CARD",
                    "待核对",
                    listOf("回复已提交，但无法自动确认是否送达。", "请确认已发送或未发送。"),
                    reconcileId = outcome.actionId,
                )
            }
            is ApprovalOutcome.NeedsReconciliation -> {
                repository.appendAssistantMessage("派发前复核未通过，已中止：${outcome.reason}")
                repository.appendControlCard(
                    "RECONCILE_CARD",
                    "需要核对",
                    listOf("派发前复核未通过，动作未执行。", outcome.reason),
                    reconcileId = outcome.actionId,
                )
            }
            is ApprovalOutcome.Rejected -> repository.appendAssistantMessage("审批未通过：${outcome.reason}")
            is ApprovalOutcome.Failed -> repository.appendAssistantMessage("发送失败：${outcome.reason}")
        }
    }

    private suspend fun handleReject(approvalId: String) {
        if (approvalId.startsWith("plan:")) return runtimeManager.decide(approvalId, false)
        val outcome = approvalManager.reject(approvalId, ApprovalSource.UI_CARD)
        repository.appendAssistantMessage((outcome as? ApprovalOutcome.Rejected)?.reason ?: "未能拒绝")
    }

    private suspend fun handleReconcile(actionId: String, sent: Boolean) {
        if (actionId.startsWith("mcp-")) {
            repository.resolveWrite(actionId, sent)
            return
        }
        val result = approvalManager.resolveReconciliation(actionId, sent)
        if (result is ApprovalOutcome.Failed) {
            repository.appendAssistantMessage(result.reason)
            return
        }
        repository.appendAssistantMessage(if (sent) "已确认已发送。" else "已确认未发送，动作不会重放。")
    }

    private suspend fun handleCancelIntent() {
        val active = repository.getActiveTasks()
        when {
            active.isEmpty() -> repository.appendControlCard("CANCEL", "取消任务", listOf("当前没有活动任务"))
            active.size == 1 -> {
                runtimeManager.cancelTask(active.first().jobId)
            }
            else -> {
                repository.appendControlCard(
                    "SELECTION_CARD",
                    "请选择要取消的任务",
                    listOf("有 ${active.size} 个活动任务，未执行任何操作。"),
                    options = active.map { task -> SelectionOption("取消：${task.title}", task.jobId) },
                )
            }
        }
    }

    private suspend fun handleContinueIntent() {
        val resumable = repository.getActiveTasks()
            .filter { it.status == TaskStatus.PAUSED_BY_USER || it.status == TaskStatus.CHECKPOINTED || it.status == TaskStatus.RECOVERING }
        when {
            resumable.isEmpty() -> repository.appendAssistantMessage("当前没有可继续的任务。")
            resumable.size == 1 -> runtimeManager.continueTask(resumable.first().jobId)
            else -> repository.appendControlCard(
                "CONTINUE_HINT",
                "有多个可继续任务",
                listOf("请点击对应任务卡上的“继续任务”，或先用 /tasks 确认。"),
            )
        }
    }

    private suspend fun handleApprovalsCommand() {
        val approvals = repository.getAllApprovals().filter { it.consumedAt == null }
        if (approvals.isEmpty()) {
            repository.appendControlCard("APPROVALS", "待审批", listOf("暂无待审批。"))
        } else {
            repository.appendControlCard(
                "APPROVALS",
                "待审批",
                approvals.map { "${it.approvalId} · ${it.actionType} · ${it.packageName ?: "-"} · expiresAt=${it.expiresAt}" },
            )
        }
    }

    private suspend fun handleSelectOption(jobId: String) {
        if (!runtimeManager.cancelTask(jobId)) {
            repository.appendAssistantMessage("选择的任务当前不能取消。")
        }
    }

    private suspend fun handleMemoryCommand(raw: String) {
        val args = raw.trim().removePrefix("/memory").trim()
        when {
            args.isEmpty() -> {
                val memories = repository.getMemories()
                val lines = if (memories.isEmpty()) {
                    listOf("暂无记忆。用法：/memory add <内容> | /memory forget <记忆ID>")
                } else {
                    memories.map { memory ->
                        "${memory.memoryId.take(8)} · ${memory.layer} · ${memory.domain} · ${MemoryCrypto.decrypt(memory.content)}"
                    }
                }
                repository.appendControlCard("MEMORY", "记忆", lines)
            }

            args.startsWith("add ", ignoreCase = true) || args.startsWith("prefer ") -> {
                val preference = args.startsWith("prefer ")
                val content = if (preference) "偏好：" + args.drop(7).trim() else args.substring(4).trim()
                if (content.isEmpty()) {
                    repository.appendAssistantMessage("用法：/memory add <内容>")
                } else {
                    val now = System.currentTimeMillis()
                    val previous = repository.getMemories().firstOrNull { MemoryCrypto.decrypt(it.content) == content && it.sensitive == !preference }
                    val encrypted = MemoryCrypto.encrypt(content)
                    if (encrypted == "enc:") {
                        repository.appendAssistantMessage("本机加密失败，未保存记忆。")
                        return
                    }
                    repository.upsertMemory(
                        MemoryEntity(
                            memoryId = previous?.memoryId ?: UUID.randomUUID().toString(),
                            layer = MemoryLayer.SEMANTIC,
                            domain = "user",
                            source = "user",
                            content = encrypted,
                            confidence = 1.0,
                            evidenceCount = (previous?.evidenceCount ?: 0) + 1,
                            sensitive = !preference,
                            createdAt = previous?.createdAt ?: now,
                            updatedAt = now,
                        ),
                    )
                    repository.appendControlCard("MEMORY", "记忆", listOf("已加密保存，可用「回忆 关键词」查找。偏好会用于模型回答，普通记忆仅在本机查询。"))
                }
            }

            args.startsWith("forget ", ignoreCase = true) -> {
                val prefix = args.substring(7).trim()
                val matches = repository.getMemories().filter { it.memoryId.startsWith(prefix) }
                if (prefix.isNotEmpty() && matches.size == 1) {
                    repository.deleteMemory(matches.first().memoryId)
                    repository.appendAssistantMessage("已遗忘记忆：${matches.first().memoryId.take(8)}")
                } else {
                    repository.appendAssistantMessage("未找到唯一匹配的记忆，请先查看 /memory 确认 ID。")
                }
            }

            else -> repository.appendAssistantMessage("用法：/memory | /memory add <内容> | /memory forget <记忆ID>")
        }
    }

    private suspend fun placeholder(kind: String, title: String, line: String) {
        repository.appendControlCard(kind, title, listOf(line))
    }

    private suspend fun handleM4Probe() {
        val capability = accessibilityDriver.probe(CapabilityProbe())
        val snapshot = accessibilityDriver.inspect(InspectRequest(expectedText = "Agent"))
        val verified = accessibilityDriver.verify(ActionExpectation(expectedText = "Agent"))
        repository.appendControlCard(
            "M4_PROBE",
            "无障碍 Driver 探头",
            listOf(
                "driver=${accessibilityDriver.id} available=${capability.available}",
                "connected=${snapshot.serviceConnected} root=${snapshot.rootAvailable}",
                "nodes=${snapshot.nodeCount} clickable=${snapshot.clickableCount}",
                "package=${snapshot.packageName} expectedTextFound=${snapshot.expectedTextFound}",
                "verify=${verified.verified} (${verified.detail})",
            ),
        )
    }

    private suspend fun handleVirtualDisplayProbe() {
        repository.appendControlCard("VPROBE", "VirtualDisplay 探针", VirtualDisplayProbe.run(context))
    }

    private suspend fun handleSkillCommand(raw: String) {
        val args = raw.trim().removePrefix("/skills").trim()
        if (args.startsWith("run flow-")) {
            runtimeManager.startNewTask("运行 " + args.removePrefix("run "))
            return
        }
        if (args.startsWith("disable flow-")) {
            val skill = skillStore.getLatest(args.substringAfter("disable "))
                ?.takeIf { it.lifecycleState == SkillLifecycleState.ACTIVE }
            if (skill != null) {
                skillStore.save(skill.copy(lifecycleState = SkillLifecycleState.SUSPENDED))
                repository.closeSkillCard(skill.skillId, skill.version, "已停用 · ${skill.name}")
            }
            repository.appendAssistantMessage(if (skill != null) "技能已停用。" else "没有找到已启用的技能。")
            return
        }
        when {
            args.isEmpty() -> {
                val skills = skillStore.list()
                val lines = if (skills.isEmpty()) {
                    listOf("多次成功执行相似任务后，可在这里管理常用流程。")
                } else {
                    skills.map { skill ->
                        "${skill.name} · ${skill.lifecycleState}\n运行 ${skill.skillId} ${skill.inputs.joinToString(" | ") { it.name }}"
                    }
                }
                repository.appendControlCard("SKILLS", "Skill 列表", lines + "使用 /skills disable 技能ID 停用。")
            }

            args.equals("demo", ignoreCase = true) -> {
                val base = SkillDemo.messageReply()
                val validation = SkillValidator.validate(base)
                if (!validation.valid) {
                    repository.appendAssistantMessage("演示 Skill 校验失败：${validation.errors.joinToString("; ")}")
                    return
                }
                val dryRun = SkillRunner.runDryRun(base, mapOf("message" to "hello m6"))
                if (!dryRun.passed) {
                    repository.appendAssistantMessage("演示 Skill DRY_RUN 未通过：${dryRun.message}")
                    return
                }
                val waiting = base.copy(
                    lifecycleState = SkillLifecycleState.USER_APPROVAL,
                    dryRunPassed = true,
                )
                skillStore.save(waiting)
                repository.appendControlCard(
                    "SKILL_CARD",
                    "审批 Skill：${waiting.name}",
                    listOf(
                        "skill: ${waiting.skillId} v${waiting.version}",
                        "inputSchema: message:String required",
                        "outputBindings: ${waiting.outputs.joinToString(",")}",
                        "dryRun: ${dryRun.message}; executed=${dryRun.executedSteps}; blockedAt=${dryRun.blockedAt}",
                        "lifecycle: ${waiting.lifecycleState}",
                    ),
                    skillId = waiting.skillId,
                    skillVersion = waiting.version,
                )
            }

            else -> repository.appendAssistantMessage("用法：/skills | /skills demo")
        }
    }

    private suspend fun handleApproveSkill(skillId: String, version: Int) {
        val updated = skillStore.approve(skillId, version)
        if (updated == null) {
            repository.appendAssistantMessage("Skill 当前不可批准：$skillId v$version")
        } else {
            repository.appendAssistantMessage("Skill 已批准并激活：${updated.skillId} v${updated.version} ${updated.lifecycleState}")
        }
    }

    private suspend fun handleRejectSkill(skillId: String, version: Int) {
        val updated = skillStore.reject(skillId, version)
        if (updated == null) {
            repository.appendAssistantMessage("Skill 未找到：$skillId v$version")
        } else {
            repository.appendAssistantMessage("Skill 已拒绝：${updated.skillId} v${updated.version}")
        }
    }

    private suspend fun handleExportCommand() {
        val result = RedactedBundleExporter.export(context, repository)
        repository.appendControlCard(
            "EXPORT",
            "诊断导出",
            listOf("文件: ${result.fileName}", "大小: ${result.bytes} 字节", "已脱敏，不含消息正文、回复文本、token 或凭据"),
        )
    }
}
