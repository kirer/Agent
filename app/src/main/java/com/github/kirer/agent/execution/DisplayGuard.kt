package com.github.kirer.agent.execution

import com.github.kirer.agent.BuildConfig

internal object DisplayGuard {
    private val header = Regex("""^Display #(\d+)\b""")
    private val activity = Regex("""\* Hist #\d+: ActivityRecord\{\S+ u\d+ ([\w.]+)/""")

    fun allows(snapshot: String, pkg: String, id: Int, launched: Boolean): Boolean {
        if (id <= 0) return false
        var display: Int? = null
        var primary = false
        var parsed = false
        var found = false
        for (line in snapshot.lineSequence()) {
            if (line.startsWith("Display #")) {
                display = header.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: return false
                if (display == 0) primary = true
            } else if ("* Hist #" in line) {
                val target = activity.find(line)?.groupValues?.get(1) ?: return false
                parsed = true
                if (target == pkg) {
                    if (display != id) return false
                    found = true
                }
            }
        }
        return primary && parsed && found == launched
    }

    fun checkPlacement(pkg: String, id: Int, launched: Boolean) {
        val result = ShizukuBridge.runShellCommand(listOf("sh", "-c",
            """dumpsys activity activities | grep -E '^Display #|\* Hist #'"""))
        check(result.startsWith("exit=0 ") && allows(result.removePrefix("exit=0 "), pkg, id, launched))
    }
}

internal object SecureWindow {
    // Only request window metadata. A protected surface may have no accessibility root.
    fun onDisplay(id: Int, targetPackage: String? = null): Boolean {
        if (!ShizukuBridge.hasPermission()) {
            if (BuildConfig.DEBUG && targetPackage == BuildConfig.APPLICATION_ID) return false
            error("无法检测安全窗口：Shizuku 未授权或不可用")
        }
        val output = ShizukuBridge.runShellCommand(listOf("sh", "-c",
            """dumpsys window windows | grep -E '^ +(mDisplayId=|fl=|isVisible=)'"""))
        check(output.startsWith("exit=0 "))
        return visible(output.removePrefix("exit=0 "), id)
    }

    fun visible(snapshot: String, id: Int): Boolean {
        var target = false
        var secure = false
        for (raw in snapshot.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("mDisplayId=") -> {
                    target = line.substringBefore(' ') == "mDisplayId=$id"
                    secure = false
                }
                target && line.startsWith("fl=") -> secure = line.drop(3).split(' ').any {
                    it == "SECURE" || it == "FLAG_SECURE"
                }
                target && secure && line == "isVisible=true" -> return true
            }
        }
        return false
    }
}
