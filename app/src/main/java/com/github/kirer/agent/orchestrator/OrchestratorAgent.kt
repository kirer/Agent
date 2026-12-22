package com.github.kirer.agent.orchestrator

import android.content.Context
import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.data.local.ModelCallEntity
import com.github.kirer.agent.data.settings.AppSettings
import com.github.kirer.agent.model.*
import com.github.kirer.agent.runtime.ProductMcp
import com.github.kirer.agent.runtime.TaobaoPriceSubagent
import com.github.kirer.agent.skill.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.UUID

data class AssistantResult(val text: String, val success: Boolean, val searched: Boolean = false)

object SearchPlan {
    private val blocked = Regex("不要|不用|取消|别搜|停止|付款|下单|发送|删除|密码|验证码|转账|京东|拼多多|不想")
    fun permits(goal: String, query: String): Boolean =
        !blocked.containsMatchIn(goal) && Regex("价格|多少钱|查价|搜|比价|报价").containsMatchIn(goal) &&
            query in goal && query.matches(Regex("[\\p{L}0-9 +.-]{1,40}")) &&
            query.any { it.isLetter() } && !Regex("\\d{7}").containsMatchIn(query) &&
            !PiiRedactor.redact(goal).redacted
}

class OrchestratorAgent(
    private val context: Context,
    private val repository: AgentRepository,
    private val settings: AppSettings,
    private val gateway: ModelGateway,
) {
    private val skills = SkillStore(repository)

    suspend fun execute(jobId: String, goal: String): AssistantResult {
        repository.latestCheckpoint(jobId)?.let {
            val query = JSONObject(it.stateJson).optString("query")
            if (query.isNotBlank()) return search(jobId, goal, query)
        }
        val shortcut = goal.removePrefix("查价 ").trim()
        if (goal.startsWith("查价 ") && skills.getLatest("product-search")?.lifecycleState == SkillLifecycleState.ACTIVE) {
            return search(jobId, goal, shortcut)
        }
        val config = settings.modelConfig()
        if (!config.useRealProvider || config.apiKey.isBlank()) return AssistantResult("请在设置中填写模型密钥并启用真实模型。", false)
        if (goal.length > 3000) return AssistantResult("指令过长，请缩短至 3000 字以内。", false)
        val redaction = PiiRedactor.redact(goal)
        val start = System.currentTimeMillis()
        val response = gateway.complete(ModelRequest(
            jobId, ModelTier.PLANNER,
            """你是手机个人助理。仅返回一个 JSON 对象，不要 Markdown。明确查询商品价格时返回 {"action":"SEARCH","query":"用户原文中的商品名"}。普通聊天和知识问答返回 {"action":"ANSWER","text":"简洁回答"}。否定搜索、要求其他平台、实时信息或其他操作返回 {"action":"UNSUPPORTED","text":"简述能力限制"}。禁止声称已执行操作，禁止虚构实时价格。""",
            redaction.text, emptyList(), emptyList(), null,
            TokenBudget(4096, 800, 1), PiiRedactionPolicy(true),
        ))
        repository.recordModelCall(ModelCallEntity(
            UUID.randomUUID().toString(), jobId, ModelTier.PLANNER, response.modelId,
            response.inputTokens, response.outputTokens, System.currentTimeMillis() - start,
            0.0, redaction.redacted, System.currentTimeMillis(),
        ))
        val plan = JSONObject(response.content)
        val answer = plan.optString("text").trim()
        return when (plan.getString("action")) {
            "SEARCH" -> search(jobId, goal, plan.optString("query").trim())
            "ANSWER" -> AssistantResult(answer.ifBlank { "模型未给出回答" }, answer.isNotEmpty())
            else -> AssistantResult(answer.ifBlank { "暂不支持这项操作" }, false)
        }
    }

    private suspend fun search(jobId: String, goal: String, query: String): AssistantResult {
        if (!SearchPlan.permits(goal, query)) return AssistantResult("未执行搜索，请明确要查价的商品。", false)
        repository.saveCheckpoint(jobId, 1, JSONObject().put("query", query).toString())
        repository.appendEvent(jobId, "SUBAGENT_DISPATCHED")
        for (server in settings.mcpServers().filter { it.enabled }.take(3)) {
            val text = try {
                ProductMcp(server.url).search(query)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (text != null) return AssistantResult("商品查询 · MCP · ${server.name}\n$text", true, true)
        }
        currentCoroutineContext().ensureActive()
        repository.appendEvent(jobId, "VIRTUAL_DISPLAY_FALLBACK")
        val prices = TaobaoPriceSubagent.search(context, query)
            ?: return AssistantResult("没有可用的商品 MCP 结果。淘宝虚拟屏未取得价格，请检查淘宝、无障碍及 Shizuku 授权。", false)
        return AssistantResult("淘宝 · $query · 页面可见价格\n$prices", true, true)
    }

    suspend fun suggestSkill() {
        if (skills.getLatest("product-search") != null) return
        if (repository.productResults() < 2) return
        val draft = SkillDefinition("product-search", 1, "商品查价", "1-1",
            listOf(SkillInput("query")), listOf("prices"), listOf(SkillStep(0, "PRODUCT_SEARCH", paramName = "query")),
            1, SkillLifecycleState.USER_APPROVAL, true)
        if (!SkillRunner.runDryRun(draft, mapOf("query" to "示例")).passed) return
        skills.save(draft)
        repository.appendControlCard("SKILL_CARD", "保存常用操作 · 商品查价",
            listOf("批准后输入「查价 商品名」可直接查询，优先使用 MCP，必要时在淘宝虚拟屏搜索。"),
            skillId = draft.skillId, skillVersion = draft.version)
    }
}
