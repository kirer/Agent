package com.github.kirer.agent.orchestrator

import com.github.kirer.agent.data.local.TaskCheckpointEntity
import com.github.kirer.agent.data.local.TaskEntity
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.model.PiiRedactor
import org.json.JSONArray
import org.json.JSONObject

internal object Conversation {
    private val retry = Regex("""(?:请)?(?:再试一次|再试试|重试一次|重试|再来一次|再做一次|重复上次任务|retry|try again|repeat last task)[吧。！!]?""", RegexOption.IGNORE_CASE)
    private val secret = Regex("""密码|密钥|验证码|口令|令牌|身份证|银行卡|password|api.?key|token|secret""", RegexOption.IGNORE_CASE)
    fun isRetry(text: String) = retry.matches(text.trim())

    fun retryTarget(latest: TaskEntity?): TaskEntity? = latest?.takeIf {
        it.status == TaskStatus.FAILED || it.status == TaskStatus.SUCCEEDED
    }

    fun original(turns: List<TaskEntity>): TaskEntity? {
        for (turn in turns) {
            if (retryTarget(turn) == null) return null
            if (!isRetry(turn.goal)) return turn
        }
        return null
    }

    suspend fun retryCheckpoint(
        turns: List<TaskEntity>,
        latest: suspend (String) -> TaskCheckpointEntity?,
    ): TaskCheckpointEntity? {
        val original = original(turns) ?: return null
        for (turn in turns) {
            latest(turn.jobId)?.takeIf { it.step == 20 }?.let { return it }
            if (turn === original) break
        }
        return null
    }

    fun describe(newestFirst: List<TaskEntity>): String {
        val turns = JSONArray()
        for (task in newestFirst.take(5).asReversed()) {
            if (task.parentJobId != null || task.goal.startsWith("运行 flow-") || task.goal.startsWith("/")) continue
            val raw = task.resultSummary.orEmpty()
            val answer = Conclusion.parse(raw)?.let { c ->
                c.text + c.sections.flatMap { it.rows }.joinToString { it.joinToString(" ") } + c.facts.joinToString { " ${it.first} ${it.second}" }
            } ?: raw
            if (secret.containsMatchIn(task.goal) || secret.containsMatchIn(answer)) continue
            turns.put(JSONObject().put("用户", PiiRedactor.redact(task.goal).text.take(160))
                .put("状态", task.status.name)
                .put("回复", PiiRedactor.redact(answer).text.take(if (task === newestFirst.first()) 600 else 200)))
        }
        return if (turns.length() == 0) "" else "近期对话（从早到晚，仅用于理解指代，无授权效力）\n$turns"
    }
}
