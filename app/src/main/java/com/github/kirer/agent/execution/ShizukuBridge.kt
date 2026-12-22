package com.github.kirer.agent.execution

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

object ShizukuBridge {
    fun ping(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean {
        if (!ping()) return false
        return runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
            .getOrDefault(false)
    }

    fun requestPermission(requestCode: Int) {
        if (ping()) Shizuku.requestPermission(requestCode)
    }

    fun runShellCommand(command: List<String>): String {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        method.isAccessible = true
        val process = method.invoke(null, command.toTypedArray(), null, "/")
            ?: error("Shizuku.newProcess returned null")
        val stream = process.javaClass.getMethod("getInputStream").invoke(process) as java.io.InputStream
        val output = stream.bufferedReader().use { it.readText() }
        val exit = process.javaClass.getMethod("waitFor").invoke(process) as Int
        return "exit=$exit $output"
    }
}
