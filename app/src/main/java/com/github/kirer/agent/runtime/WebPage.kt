package com.github.kirer.agent.runtime

import java.net.URI

object WebPage {
    const val name = "浏览器网页"
    private val domain = Regex("""(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,24}""")
    private val unsafe = Regex("(?i)logout|signout|unsubscribe|confirm|delete|checkout|purchase|token|password|payment|login|oauth|account|reset|verify|download|admin|\\.apk|\\.exe")
    private val request = Regex("""^(?:请)?(?:打开|浏览|阅读|读取|总结|提取|访问|分析|比较|对比|open|read|summarize|compare|visit)""", RegexOption.IGNORE_CASE)

    fun accepts(url: String) = runCatching {
        val uri = URI(url)
        val host = uri.host?.lowercase() ?: return false
        url.length <= 600 && uri.scheme == "https" && uri.userInfo == null && uri.port == -1 &&
            uri.rawQuery == null && uri.rawFragment == null && domain.matches(host) &&
            host.substringAfterLast('.') !in setOf("local", "internal", "lan", "localhost", "home", "arpa") &&
            !unsafe.containsMatchIn(uri.path) && !uri.path.contains('%') && !uri.path.contains('\\') &&
            uri.path.none { it.isISOControl() }
    }.getOrDefault(false)

    fun links(goal: String): List<String> {
        val text = goal.trim().replace(Regex("^(?:请)?(?:帮我)?(?:用|使用|通过)(?:手机|小米|虚拟屏(?:幕)?(?:的)?)?浏览器(?:来)?"), "")
            .replace(Regex("""^(?:please\s+)?(?:use|using)\s+(?:the\s+)?(?:virtual[ -]screen\s+)?browser\s+(?:to\s+)?""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(?:请)?帮我"), "")
        if ((!text.startsWith("https://") && !request.containsMatchIn(text)) || Regex("不要|禁止|取消|别打开|不用|无需|do not|don't|never|without opening", RegexOption.IGNORE_CASE).containsMatchIn(text)) return emptyList()
        val urls = Regex("""https://[^\s，。！？、；）]+""").findAll(text)
            .map { it.value.trimEnd('.', ',', ')') }.distinct().toList()
        return urls.takeIf { it.size in 1..4 && it.all(::accepts) }.orEmpty()
    }

    fun clean(labels: List<String>): List<String> = labels.asSequence()
        .map { it.replace(Regex("\\s+"), " ").trim() }
        .filter { it.length >= 2 && it !in setOf("返回", "下一页", "首页", "登录", "注册", "菜单", "刷新", "搜索", "Menu", "Sign in", "Accept all") }
        .map { it.take(650) }.distinct().take(80).toList()

    fun article(rows: List<String>): String? {
        val body = clean(rows).joinToString("\n").take(3200)
        return body.takeIf { it.length >= 45 && !Regex("无法访问此网站|网络连接失败|网页无法打开|ERR_[A-Z_]+|404 Not Found|Access Denied|This site can.t be reached", RegexOption.IGNORE_CASE).containsMatchIn(it) }
    }
}
