package com.github.kirer.agent.orchestrator

import com.github.kirer.agent.runtime.Capability
import com.github.kirer.agent.skill.SkillDefinition
import com.github.kirer.agent.skill.SkillLifecyclePolicy
import com.github.kirer.agent.skill.SkillLifecycleState
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

data class Step(
    val title: String,
    val kind: String,
    val input: String,
    val tool: String,
    val args: JSONObject,
    val app: String,
    val after: List<Int>,
    val toolIdentity: String = "",
) {
    fun json() = JSONObject().put("title", title).put("kind", kind).put("input", input)
        .put("tool", tool).put("args", args).put("app", app).put("after", JSONArray(after))
}

data class Outcome(val text: String, val ok: Boolean)

class Plan(val steps: List<Step>, val skill: SkillDefinition? = null) {
    fun checkpoint() = JSONObject().put("steps", JSONArray(encode())).apply {
        if (skill == null) put("standalone", true)
        else put("skillId", skill.skillId).put("skillVersion", skill.version)
    }

    val external get() = steps.any { it.kind != "THINK" }
    fun encode() = JSONArray(steps.map { it.json() }).toString()
    fun describe(tools: List<Capability>) = steps.mapIndexed { i, s ->
        val target = tools.find { it.id == s.tool }
        val route = if (s.kind == "REMIND") "会话提醒 · ${java.util.Date(s.args.getLong("at"))} · ${s.input}" else listOfNotNull(target?.let { "${if (it.write) "写入" else "读取"} · ${it.endpoint} · ${it.name} ${s.args}" },
            s.app.takeIf { it.isNotEmpty() }?.let { if (s.kind == "SCREEN") "虚拟屏 $it：${s.input}" else "虚拟屏 $it 搜索「${s.input}」" }).joinToString(" → ")
        "${i + 1}. ${s.title} " + route.ifBlank { s.input.take(160) }
    }

    companion object {
        internal suspend fun restore(
            saved: JSONObject, tools: List<Capability>, apps: Set<String>, appVersion: Int,
            latest: suspend (String) -> SkillDefinition?,
        ): Plan? {
            // Legacy checkpoints omitted identity even for skills. Only explicit standalone plans can skip validation.
            if (saved.opt("standalone") == true && !saved.has("skillId") && !saved.has("skillVersion"))
                return parse(saved.getJSONArray("steps"), tools, apps)
            if (!saved.has("skillId") || !saved.has("skillVersion")) return null
            val skill = latest(saved.getString("skillId"))?.takeIf {
                it.version == saved.getInt("skillVersion") &&
                    SkillLifecyclePolicy.stateAfterUpgrade(it, appVersion) == SkillLifecycleState.ACTIVE
            } ?: return null
            return parse(saved.getJSONArray("steps"), tools, apps, skill)
        }

        fun parse(array: JSONArray, tools: List<Capability>, apps: Set<String>, skill: SkillDefinition? = null): Plan {
            require(array.length() in 1..6)
            return Plan((0 until array.length()).map { i ->
                val v = array.getJSONObject(i)
                require(v.opt("title") is String && v.opt("input") is String && v.opt("kind") is String)
                require(!v.has("args") || v.opt("args") is JSONObject)
                require(!v.has("after") || v.opt("after") is JSONArray)
                require(listOf("tool", "app").all { !v.has(it) || v.opt(it) is String })
                val deps = v.optJSONArray("after") ?: JSONArray()
                val after = (0 until deps.length()).map {
                    val index = deps.get(it)
                    require(index is Int || index is Long || index is String)
                    index.toString().toIntOrNull() ?: throw IllegalArgumentException("after")
                }.distinct()
                require(after.all { it in 0 until i }) { "after" }
                val step = Step(v.getString("title").take(48), v.getString("kind"), v.optString("input").trim(),
                    v.optString("tool"), v.optJSONObject("args") ?: JSONObject(), v.optString("app"), after)
                require(step.title.isNotBlank() && step.input.length in 1..1000)
                when (step.kind) {
                    "THINK" -> require(step.tool.isEmpty() && step.app.isEmpty() && step.args.length() == 0)
                    "REMIND" -> {
                        require(step.app.isEmpty() && step.tool.isEmpty() && step.args.length() == 1 && step.input.length <= 200)
                        require(step.args.getLong("at") > 0)
                    }
                    "SCREEN" -> {
                        require(step.app != com.github.kirer.agent.runtime.BrowserSearch.name && step.app in apps && step.tool.isBlank() && step.args.length() == 0)
                        com.github.kirer.agent.runtime.ScreenRoute.parse(step.input)
                    }
                    "WRITE" -> {
                        require(array.length() == 1 && step.app.isEmpty() && step.args.length() > 0)
                        require(tools.singleOrNull { it.id == step.tool && it.write }?.accepts(step.args) == true)
                    }
                    "LOOKUP" -> {
                        require(step.tool.isNotEmpty() || step.app.isNotEmpty())
                        if (step.app.isNotEmpty()) require(step.app in apps && step.input.length <= (if (step.app == com.github.kirer.agent.runtime.WebPage.name) 600 else 96) &&
                            !Regex("""[\p{Cc}\p{Cf}]""").containsMatchIn(step.input))
                        if (step.tool.isNotEmpty()) require(tools.singleOrNull { it.id == step.tool && !it.write }?.accepts(step.args) == true)
                        else require(step.args.length() == 0)
                    }
                    else -> throw IllegalArgumentException("unknown capability")
                }
                step.copy(toolIdentity = tools.firstOrNull { it.id == step.tool }?.identity.orEmpty())
            }, skill)
        }
    }
}

class GraphRunner(limit: Int = 3) {
    private val permits = Semaphore(limit)

    suspend fun run(plan: Plan, execute: suspend (Int, Step, List<Outcome>) -> Outcome): List<Outcome> = coroutineScope {
        val jobs = mutableListOf<Deferred<Outcome>>()
        for ((i, step) in plan.steps.withIndex()) {
            val inputs = step.after.map { jobs[it] }
            jobs += async {
                val upstream = inputs.awaitAll()
                permits.withPermit { execute(i, step, upstream) }
            }
        }
        jobs.awaitAll()
    }
}

object WritePolicy {
    fun explicit(goal: String): Boolean =
        !Regex("不要|不用|禁止|别|取消|删除|付款|转账|发送|邀请|共享|密码|验证码|(?i:don't|do not|delete|send|share|pay)").containsMatchIn(goal) &&
            Regex("创建|新建|添加|新增|修改|更新|保存|写入|追加|完成待办|(?i:remember to|create|add|update|save|append|complete)").containsMatchIn(goal) &&
            Regex("笔记|便签|任务|日程|待办|日历|事件|(?i:note|task|todo|event|calendar)").containsMatchIn(goal)
}
