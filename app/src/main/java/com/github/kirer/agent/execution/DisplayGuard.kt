package com.github.kirer.agent.execution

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
