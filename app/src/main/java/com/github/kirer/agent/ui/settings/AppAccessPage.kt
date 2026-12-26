package com.github.kirer.agent.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import com.github.kirer.agent.ui.theme.Glyph
import com.github.kirer.agent.ui.theme.RoundAction
import com.github.kirer.agent.ui.theme.Symbol
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.github.kirer.agent.data.settings.AppRule
import com.github.kirer.agent.data.settings.AppRules
import com.github.kirer.agent.data.settings.AppSettings
import com.github.kirer.agent.execution.SafetyGuard
import com.github.kirer.agent.execution.VirtualDisplaySession
import com.github.kirer.agent.runtime.AppAccess
import com.github.kirer.agent.runtime.BrowserSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AppAccessPage(settings: AppSettings, back: () -> Unit) {
    val context = LocalContext.current
    var grants by remember { mutableStateOf(settings.allowedApps) }
    var rules by remember { mutableStateOf(settings.appRules) }
    var pending by remember { mutableStateOf<Pair<String, AppRules>?>(null) }
    fun save(pkg: String, next: AppRules) {
        settings.appRules = next
        rules = next
        VirtualDisplaySession.active.value?.revoke(pkg)
    }
    pending?.let { (pkg, next) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("放宽应用限制？") },
            text = { Text("$pkg\n放宽后，已授权的应用可按新规则执行虚拟屏操作。") },
            confirmButton = {
                TextButton(onClick = { save(pkg, next); pending = null }) { Text("我知道风险，仍然修改") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("取消") } },
        )
    }
    var query by rememberSaveable { mutableStateOf("") }
    var onlyAllowed by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val browser = remember(refresh) { BrowserSearch.browser(context) }
    val apps by produceState<Map<String,String>?>(null, refresh) {
        value = withContext(Dispatchers.IO) { AppAccess.installed(context) }
    }
    val matches = remember(apps, grants, onlyAllowed, query, browser, rules) {
        val installed = apps.orEmpty()
        val packages = installed.keys + grants + SafetyGuard.DEFAULT_PROTECTED +
            rules.customDenied + rules.confirmEach
        packages.filter { pkg ->
            (!onlyAllowed || pkg in grants) && (pkg.contains(query.trim(), true) ||
                installed[pkg]?.contains(query.trim(), true) == true)
        }.sortedWith(compareBy({ it != browser }, { installed[it] ?: it }))
    }
    val listState = rememberLazyListState()
    LaunchedEffect(query, onlyAllowed) { listState.scrollToItem(0) }
    val c = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    fun endSearch() {
        focus.clearFocus()
        searching = false
        query = ""
    }
    BackHandler(searching) { endSearch() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RoundAction(Symbol.Back, if (searching) "退出搜索" else "返回权限管理") {
            if (searching) endSearch() else back()
        }
        if (searching) {
            OutlinedTextField(query, { query = it }, singleLine = true,
                modifier = Modifier.weight(1f).focusRequester(requester),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                placeholder = { Text(if (onlyAllowed) "搜索已允许的应用" else "搜索应用名或包名", fontSize = 14.sp) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                trailingIcon = {
                    if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("清除") }
                })
            LaunchedEffect(Unit) { requester.requestFocus() }
        } else {
            Text(Destination.ACCESS.title, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        }
        Box {
            RoundAction(Symbol.More, "应用列表菜单") { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.widthIn(min = 184.dp)) {
                DropdownMenuItem(text = { Text("搜索") }, leadingIcon = { Glyph(Symbol.Search) }, onClick = {
                    menu = false
                    if (searching) requester.requestFocus() else searching = true
                })
                HorizontalDivider(color = c.outlineVariant)
                for (allowed in listOf(false, true)) {
                    DropdownMenuItem(
                        text = { Text(if (allowed) "已允许 · ${grants.size}" else "全部") },
                        leadingIcon = {
                            if (onlyAllowed == allowed) Glyph(Symbol.Check, "当前范围", c.primary)
                            else Spacer(Modifier.size(19.dp))
                        },
                        onClick = { onlyAllowed = allowed; menu = false }
                    )
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!searching) Text(
            if (onlyAllowed) "仅显示已允许的应用 · ${grants.size} 个"
            else "开关控制虚拟屏授权。名单限制优先于授权。更改规则会停止该应用的任务。",
            color = c.secondary, fontSize = 13.sp, lineHeight = 20.sp)
        when {
            apps == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            matches.isEmpty() -> Text(if (query.isNotBlank()) "没有匹配的应用" else "尚未允许任何应用", color = c.secondary)
            else -> LazyColumn(Modifier.weight(1f), state = listState) {
                items(matches, key = { it }) { pkg ->
                    val label = apps?.get(pkg)
                    val checked = pkg in grants
                    val icon by produceState<android.graphics.Bitmap?>(null, pkg, refresh) {
                        value = withContext(Dispatchers.IO) {
                            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(112,112) }.getOrNull()
                        }
                    }
                    val protected = pkg in SafetyGuard.DEFAULT_PROTECTED
                    val rule = rules.rule(pkg)
                    var expanded by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch) { allow ->
                        grants = if (allow) grants + pkg else grants - pkg
                        settings.allowedApps = grants
                        if (!allow) VirtualDisplaySession.active.value?.revoke(pkg)
                    }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(38.dp)) {
                            icon?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(label ?: (if (protected) "内置保护应用" else "应用不可用"), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (pkg == browser) Text("默认浏览器", color = c.primary, fontSize = 12.sp)
                            Text(pkg, color = c.secondary, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        Box {
                            TextButton(onClick = { expanded = true }) { Text(rule.label) }
                            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                                AppRule.entries.forEach { choice ->
                                    DropdownMenuItem(text = { Text(choice.label) }, onClick = {
                                        expanded = false
                                        val next = rules.withRule(pkg, choice)
                                        if (choice != rule && (rule == AppRule.DENY || choice == AppRule.NORMAL)) pending = pkg to next
                                        else if (choice != rule) save(pkg, next)
                                    })
                                }
                            }
                        }
                        Switch(checked, null)
                    }
                    if (rule == AppRule.CONFIRM) {
                        Text("每步自动操作前，请在会话中的审批卡片上确认。", color = c.secondary, fontSize = 13.sp)
                    }
                    if (protected) {
                        val exempt = pkg in rules.allowProtected
                        Row(Modifier.fillMaxWidth().toggleable(exempt, role = Role.Switch) { enable ->
                            val exceptions = rules.allowProtected
                            if (enable) pending = pkg to rules.copy(allowProtected = exceptions + pkg)
                            else save(pkg, rules.copy(allowProtected = exceptions - pkg))
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Text("解除内置保护（仍需授权）", Modifier.weight(1f))
                            Switch(exempt, null)
                        }
                    }
                    HorizontalDivider(color = c.outlineVariant)
                }
            }
        }
    }
}
