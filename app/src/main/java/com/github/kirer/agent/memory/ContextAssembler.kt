package com.github.kirer.agent.memory

data class ContextTrace(
    val jobId: String,
    val step: Int,
    val kind: String,
    val summary: String,
)

data class ContextMemory(
    val layer: String,
    val domain: String,
    val content: String,
)

data class ContextTaskSummary(
    val jobId: String,
    val title: String,
    val status: String,
)

object ContextAssembler {
    fun buildMainContext(
        recentMessages: List<String>,
        activeTasks: List<ContextTaskSummary>,
        memories: List<ContextMemory>,
    ): String {
        val builder = StringBuilder("系统硬规则\n最近消息:\n")
        recentMessages.forEach { builder.append("- ").append(it).append('\n') }
        builder.append("活跃任务:\n")
        activeTasks.forEach { builder.append("- ").append(it.jobId).append(' ').append(it.title).append(' ').append(it.status).append('\n') }
        builder.append("相关记忆:\n")
        memories.forEach { builder.append("- ").append(it.layer).append('/').append(it.domain).append(' ').append(it.content).append('\n') }
        return builder.toString()
    }

    fun buildRuntimeContext(
        jobId: String,
        goal: String,
        traces: List<ContextTrace>,
        memories: List<ContextMemory>,
    ): String {
        val builder = StringBuilder("任务目标: ").append(goal).append('\n').append("本任务轨迹:\n")
        traces.filter { it.jobId == jobId }.forEach { trace ->
            builder.append("- ").append(trace.step).append(' ').append(trace.kind).append(' ').append(trace.summary).append('\n')
        }
        builder.append("相关记忆:\n")
        memories.forEach { builder.append("- ").append(it.content).append('\n') }
        return builder.toString()
    }
}
