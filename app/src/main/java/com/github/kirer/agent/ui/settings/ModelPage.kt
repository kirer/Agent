package com.github.kirer.agent.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.github.kirer.agent.BuildConfig
import com.github.kirer.agent.data.settings.ModelProviderConfig
import com.github.kirer.agent.model.ModelCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ModelPage(saved: ModelProviderConfig, save: (ModelProviderConfig) -> Unit) {
    var address by remember { mutableStateOf(saved.baseUrl) }
    val devAddress = BuildConfig.DEBUG && address.startsWith("http://") &&
        ModelCatalog.base(address, allowDevHttp = true) != null
    var allowDevHttp by remember(address) { mutableStateOf(address == saved.baseUrl && saved.allowDevHttp && devAddress) }
    val base = ModelCatalog.base(address, allowDevHttp)
    var key by remember { mutableStateOf(saved.apiKey) }
    var id by remember { mutableStateOf(saved.model) }
    var vision by remember { mutableStateOf(saved.visionEnabled) }
    var enabled by remember { mutableStateOf(saved.useRealProvider) }
    var options by remember(base, key) { mutableStateOf(emptyList<String>()) }
    var picker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val valid = base != null && ModelCatalog.valid(id)
    val keepDisabled = !enabled && address == saved.baseUrl && address.startsWith("http://") && base == null
    val config = ModelProviderConfig(base ?: address, key, id, vision, enabled, allowDevHttp)
    fun run(block: suspend () -> String) {
        busy = true
        status = ""
        scope.launch {
            try { status = block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val code = e.message?.takeIf { it.matches(Regex("HTTP [0-9]{3}")) }.orEmpty()
                status = "请求失败 $code，请检查地址和密钥，也可手动填写模型 ID。"
            } finally { busy = false }
        }
    }
    Panel("OpenAI 兼容服务") {
        OutlinedTextField(address, {
            val next = it.trim()
            if (next != address && (base == null || ModelCatalog.base(next) != base)) key = ""
            address = next
            status = ""
        }, enabled = !busy, singleLine = true, isError = base == null, label = { Text("服务地址") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
        if (devAddress) {
            Toggle("开发调试 · 允许此地址使用 HTTP", "密钥和会话将以明文发送，仅限可信测试环境", allowDevHttp) {
                allowDevHttp = it
                if (!it) enabled = false
            }
        } else if (base == null) {
            Text("请填写有效的 HTTPS 服务地址。")
        }
        OutlinedTextField(key, { key = it.filterNot(Char::isWhitespace); status = "" },
            label = { Text("API 密钥") }, singleLine = true, enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        if (base != ModelCatalog.base(saved.baseUrl, saved.allowDevHttp) && key.isEmpty()) Text("地址变更，请重新填写密钥。")
    }
    Panel("使用的模型") {
        OutlinedTextField(id, { id = it.trim(); status = "" }, singleLine = true, enabled = !busy,
            label = { Text("模型 ID") }, placeholder = { Text("手动输入或从列表选择") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(modifier = Modifier.weight(1f), enabled = base != null && !busy, onClick = {
                run {
                    options = ModelCatalog.fetch(config.baseUrl, config.apiKey, config.allowDevHttp)
                    picker = options.isNotEmpty()
                    if (picker) "获取到 ${options.size} 个模型" else "服务未返回模型，请手动填写 ID。"
                }
            }) { Text(if (options.isEmpty()) "获取模型" else "刷新列表") }
            if (options.isNotEmpty()) TextButton(enabled = !busy, onClick = { picker = true }) { Text("选择模型") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
        Toggle("视觉输入", "仅在模型支持图片时开启", vision) { vision = it }
        Toggle("启用模型服务", "控制助理的模型调用", enabled) { enabled = it }
        Button(modifier = Modifier.fillMaxWidth(), enabled = !busy && (keepDisabled || valid && (!enabled || key.isNotBlank())),
            onClick = { save(config); address = config.baseUrl; status = "已保存 · $id" }) { Text("保存配置") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (image in listOf(false,true)) OutlinedButton(onClick = { run { runProviderTest(config.copy(useRealProvider = true), image) } },
                modifier = Modifier.weight(1f), enabled = valid && key.isNotBlank() && !busy && (!image || vision)) {
                Text(if (image) "视觉测试" else "文本测试")
            }
        }
    }
    if (picker) {
        var query by remember { mutableStateOf("") }
        val filtered = remember(query, options) { options.filter { it.contains(query.trim(), true) } }
        AlertDialog(onDismissRequest = { picker = false }, title = { Text("选择模型 · ${filtered.size}") },
            text = {
                Column {
                    OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("搜索模型 ID") })
                    LazyColumn(Modifier.heightIn(max = 340.dp)) {
                        items(filtered, key = { it }) { item ->
                            Row(Modifier.fillMaxWidth().clickable { id = item; picker = false; status = "已选择，请保存配置" }
                                .padding(vertical = 14.dp)) {
                                RadioButton(item == id, null)
                                Text(item, Modifier.padding(start = 10.dp))
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { picker = false }) { Text("关闭") } })
    }
}
