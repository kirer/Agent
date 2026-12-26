package com.github.kirer.agent.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.github.kirer.agent.AgentApplication
import com.github.kirer.agent.execution.ShizukuBridge
import com.github.kirer.agent.runtime.VirtualSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private const val MANAGER = "moe.shizuku.privileged.api"
private const val REQUEST = 1001

@Composable
internal fun ScreenPermissions(context: Context, refresh: Int) {
    val settings = (context.applicationContext as AgentApplication).container.settings
    var version by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(settings.allowedApps) }
    var choosing by remember { mutableStateOf(false) }
    fun notice(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    DisposableEffect(context) {
        val listener = Shizuku.OnRequestPermissionResultListener { code, result ->
            if (code == REQUEST) {
                version++
                notice(if (result == PackageManager.PERMISSION_GRANTED) "已授权 Shizuku" else "未授权，请在 Shizuku 中管理")
            }
        }
        val connected = Shizuku.OnBinderReceivedListener { version++ }
        val disconnected = Shizuku.OnBinderDeadListener { version++ }
        Shizuku.addRequestPermissionResultListener(listener)
        Shizuku.addBinderReceivedListener(connected)
        Shizuku.addBinderDeadListener(disconnected)
        onDispose {
            Shizuku.removeRequestPermissionResultListener(listener)
            Shizuku.removeBinderReceivedListener(connected)
            Shizuku.removeBinderDeadListener(disconnected)
        }
    }
    val online = remember(refresh, version) { ShizukuBridge.ping() }
    val granted = remember(refresh, version) { ShizukuBridge.hasPermission() }
    val request = online && !granted && !runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(true)
    PermissionLink("Shizuku", when {
        granted -> "已授权，可在虚拟屏启动第三方应用"
        !online -> "未连接，请先启动 Shizuku 服务"
        else -> "需要授权才能在虚拟屏启动第三方应用"
    }, granted, when {
        granted -> "管理"
        !online -> "去启动"
        request -> "去授权"
        else -> "去管理"
    }) {
        if (request) {
            runCatching { ShizukuBridge.requestPermission(REQUEST) }
                .onFailure { notice("无法发起授权，请在 Shizuku 中允许 Agent") }
        } else {
            runCatching { context.startActivity(requireNotNull(context.packageManager.getLaunchIntentForPackage(MANAGER))) }
                .onFailure { notice("无法打开 Shizuku，请检查是否已安装") }
        }
    }
    PermissionLink("额外应用", "为虚拟屏添加内置列表以外的应用", false,
        if (selected.isEmpty()) "选择" else "已选 ${selected.size} 个") { choosing = true }
    if (choosing) AppPicker(context, selected, { choosing = false }) {
        settings.allowedApps = it
        selected = settings.allowedApps
        choosing = false
        notice("已保存，额外允许 ${selected.size} 个应用")
    }
}

@Composable
private fun AppPicker(context: Context, initial: Set<String>, dismiss: () -> Unit, save: (Set<String>) -> Unit) {
    var choice by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    val apps by produceState<Map<String,String>?>(null, context) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val installed = pm.queryIntentActivities(launcher, 0).associate {
                it.activityInfo.packageName to it.loadLabel(pm).toString().take(80)
            }
            val allowed = VirtualSearch.targets(installed.keys).keys
            val builtIn = VirtualSearch.apps.values
            initial.associateWith { it } + installed.filterKeys {
                it in allowed && it !in builtIn && it != MANAGER && it != context.packageName
            }
        }
    }
    val matches = remember(apps, query) {
        apps.orEmpty().entries.filter { it.key.contains(query.trim(), true) || it.value.contains(query.trim(), true) }
            .sortedWith(compareBy({ it.key !in initial }, { it.value }))
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("额外应用 · ${choice.size}/16") }, text = {
        Column {
            OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("搜索应用名或包名") })
            if (apps == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (matches.isEmpty()) Text("没有匹配的应用", Modifier.padding(vertical = 16.dp))
            LazyColumn(Modifier.heightIn(max = 340.dp)) {
                items(matches, key = { it.key }) { (pkg, label) ->
                    val checked = pkg in choice
                    val enabled = checked || choice.size < 16
                    Row(Modifier.fillMaxWidth().toggleable(checked, enabled, Role.Checkbox) {
                        choice = if (it) choice + pkg else choice - pkg
                    }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, null, enabled = enabled)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(label)
                            if (pkg != label) Text(pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
    }, confirmButton = {
        TextButton(onClick = { save(choice) }, enabled = choice != initial && choice.size <= 16) { Text("保存") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}
