package com.github.kirer.agent.runtime

import android.content.Context
import android.content.Intent
import com.github.kirer.agent.BuildConfig

object AppAccess {
    private val legacy = mapOf(
        "淘宝" to "com.taobao.taobao", "京东" to "com.jingdong.app.mall",
        "哔哩哔哩" to "tv.danmaku.bili", "知乎" to "com.zhihu.android",
        "高德地图" to "com.autonavi.minimap", "百度地图" to "com.baidu.BaiduMap",
        "小红书" to "com.xingin.xhs", "百度" to "com.baidu.searchbox",
        "网易云音乐" to "com.netease.cloudmusic", "美团" to "com.sankuai.meituan",
    )
    fun eligible(pkg: String) = pkg !in setOf(BuildConfig.APPLICATION_ID, "moe.shizuku.privileged.api",
        "com.android.settings", "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.android.packageinstaller", "com.google.android.packageinstaller") &&
        pkg.matches(Regex("""[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+"""))

    fun installed(context: Context): Map<String,String> {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0).filter { it.activityInfo.exported && eligible(it.activityInfo.packageName) }
            .associate { it.activityInfo.packageName to it.loadLabel(pm).toString().take(80) }
    }

    fun targets(grants: Set<String>): Map<String,String> = buildMap {
        for (pkg in grants.filter(::eligible).sorted()) {
            put(legacy.entries.firstOrNull { it.value == pkg }?.key ?: pkg, pkg)
        }
        if (BuildConfig.DEBUG) put("测试应用", BuildConfig.APPLICATION_ID)
    }

    fun describe(context: Context, grants: Set<String>, goal: String): String {
        val pm = context.packageManager
        return targets(grants).mapNotNull { (id,pkg) ->
            if (pkg == context.packageName) return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString() }
                .getOrNull()?.filter { it.isLetterOrDigit() || it == ' ' }?.take(32).orEmpty()
            id to label
        }.sortedByDescending { (id,label) -> goal.contains(id,true) || label.isNotBlank() && goal.contains(label,true) }
            .joinToString("，") { (id,label) -> if (id == label || label.isBlank()) id else "$id（$label）" }.take(1600)
    }
}
