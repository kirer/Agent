package com.github.kirer.agent.orchestrator

import com.github.kirer.agent.model.PiiRedactor
import com.github.kirer.agent.runtime.BrowserSearch
import com.github.kirer.agent.runtime.Capability
import com.github.kirer.agent.runtime.WebPage

object ExecutionRisk {
    private val publicTools = setOf("search_web", "web_search", "search_products", "get_weather", "weather", "search_news", "search_places")
    private val publicApps = setOf(com.github.kirer.agent.runtime.AppQuery.PDD, BrowserSearch.name, "百度", "淘宝", "京东", "哔哩哔哩", "知乎", "小红书", "网易云音乐")
    private val intent = Regex("搜|查|找|天气|新闻|检索|search|look up|weather|find", RegexOption.IGNORE_CASE)
    private val sensitive = Regex("密码|验证码|身份证|电话|账号|地址|住址|定位|病历|私信|邮件|短信|联系人|银行卡|订单|支付|转账|密钥|登录|上传|删除|不要|禁止|别搜|token|password|private|secret|do not|don't|https?://|@|[0-9]{7}", RegexOption.IGNORE_CASE)

    fun needsApproval(plan: Plan, goal: String, tools: List<Capability>): Boolean {
        fun explicit(value: String) = value.isNotBlank() && goal.contains(value, true) &&
            !sensitive.containsMatchIn(value) && !PiiRedactor.redact(value).redacted
        return plan.steps.any { step ->
            when (step.kind) {
                "THINK", "REMIND" -> false
                "LOOKUP" -> {
                    if (step.app == WebPage.name) return@any step.tool.isNotEmpty() ||
                        step.input !in WebPage.links(goal) || PiiRedactor.redact(goal).redacted
                    val tool = tools.singleOrNull { it.id == step.tool }
                    val safeTool = step.tool.isEmpty() || (tool != null && !tool.write && tool.name in publicTools &&
                        step.args.length() > 0 && step.args.keys().asSequence().all { key ->
                            key in setOf("query", "q", "keyword", "city", "location", "place") &&
                                step.args.opt(key) is String && explicit(step.args.getString(key))
                        })
                    val safeApp = step.app.isEmpty() || (step.app in publicApps && explicit(step.input))
                    !intent.containsMatchIn(goal) || sensitive.containsMatchIn(goal) ||
                        PiiRedactor.redact(goal).redacted || !safeTool || !safeApp
                }
                else -> true
            }
        }
    }
}
