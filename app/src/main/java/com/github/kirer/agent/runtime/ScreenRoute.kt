package com.github.kirer.agent.runtime

/** Navigation-only vocabulary. An observed page cannot extend a user's approved route. */
object ScreenRoute {
    private val dangerous = Regex("登录|验证码|密码|付款|支付|转账|删除|确认订单|授权|密码|安全验证|刷脸|(?i:password|sign in|pay now|verification code)")
    private val navigation = setOf("搜索", "查询", "发现", "首页", "推荐", "分类", "更多", "详情",
        "下一页", "上一页", "全部", "附近", "路线", "公交", "步行", "地图", "视频", "文章", "商品",
        "综合", "最新", "价格", "销量", "筛选", "新闻", "图片", "search", "next", "details", "home", "more")

    fun parse(raw: String): List<String> {
        val actions = raw.split('|').map { it.trim() }
        require(actions.size in 1..9 && actions.last() == "READ")
        for (step in actions.dropLast(1)) {
            val arg = step.substringAfter(':', "")
            require(!dangerous.containsMatchIn(step) && !Regex("""[\p{Cc}\p{Cf}]""").containsMatchIn(step))
            when {
                step in setOf("DOWN", "UP") -> Unit
                step.startsWith("TAP:") -> require(arg.lowercase() in navigation)
                step.startsWith("FIND:") -> require(arg.isNotBlank() && arg.length <= 80)
                step.startsWith("WAIT:") -> require(arg.isNotBlank() && arg.length <= 60)
                else -> throw IllegalArgumentException("unsupported screen action")
            }
        }
        return actions
    }

    fun safe(labels: List<String>) = labels.none { dangerous.containsMatchIn(it) }
}
