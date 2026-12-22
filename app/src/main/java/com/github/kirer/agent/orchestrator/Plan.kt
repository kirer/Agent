package com.github.kirer.agent.orchestrator

import com.github.kirer.agent.runtime.Capability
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
) {
    fun json() = JSONObject().put("title", title).put("kind", kind).put("input", input)
        .put("tool", tool).put("args", args).put("app", app).put("after", JSONArray(after))
}

data class Outcome(val text: String, val ok: Boolean)

class Plan(val steps: List<Step>) {
    val external get() = steps.any { it.kind != "THINK" }
    fun encode() = JSONArray(steps.map { it.json() }).toString()
    fun describe(tools: List<Capability>) = steps.mapIndexed { i, s ->
        val target = tools.find { it.id == s.tool }
        val route = if (s.kind == "REMIND") "会话提醒 · ${java.util.Date(s.args.getLong("at"))} · ${s.input}" else listOfNotNull(target?.let { "${it.endpoint} · ${it.name} ${s.args}" },
            s.app.takeIf { it.isNotEmpty() }?.let { "虚拟屏 $it 搜索「${s.input}」" }).joinToString(" → ")
        "${i + 1}. ${s.title} " + route.ifBlank { s.input.take(160) }
    }

    companion object {
        fun parse(array: JSONArray, tools: List<Capability>, apps: Set<String>): Plan {
            require(array.length() in 1..6)
            return Plan((0 until array.length()).map { i ->
                val v = array.getJSONObject(i)
                val deps = v.optJSONArray("after") ?: JSONArray()
                val after = (0 until deps.length()).map { deps.getInt(it) }.distinct()
                require(after.all { it in 0 until i })
                val step = Step(v.getString("title").take(48), v.getString("kind"), v.optString("input").trim(),
                    v.optString("tool"), v.optJSONObject("args") ?: JSONObject(), v.optString("app"), after)
                require(step.title.isNotBlank() && step.input.length in 1..1000)
                when (step.kind) {
                    "THINK" -> require(step.tool.isEmpty() && step.app.isEmpty() && step.args.length() == 0)
                    "REMIND" -> {
                        require(step.app.isEmpty() && step.tool.isEmpty() && step.args.length() == 1 && step.input.length <= 200)
                        require(step.args.getLong("at") > 0)
                    }
                    "LOOKUP" -> {
                        require(step.tool.isNotEmpty() || step.app.isNotEmpty())
                        if (step.app.isNotEmpty()) require(step.app in apps && step.input.length <= 96 &&
                            !Regex("""[\p{Cc}\p{Cf}]""").containsMatchIn(step.input))
                        if (step.tool.isNotEmpty()) require(tools.singleOrNull { it.id == step.tool }?.accepts(step.args) == true)
                        else require(step.args.length() == 0)
                    }
                    else -> throw IllegalArgumentException("unknown capability")
                }
                step
            })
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
