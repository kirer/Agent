package com.github.kirer.agent.ui.settings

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
import com.github.kirer.agent.data.settings.AppSettings
import com.github.kirer.agent.execution.VirtualDisplaySession
import com.github.kirer.agent.runtime.AppAccess
import com.github.kirer.agent.runtime.BrowserSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AppAccessPage(settings: AppSettings) {
    val context = LocalContext.current
    var grants by remember { mutableStateOf(settings.allowedApps) }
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
    val matches = remember(apps, grants, onlyAllowed, query, browser) {
        val installed = apps.orEmpty()
        (installed.keys + grants).filter { pkg ->
            (!onlyAllowed || pkg in grants) && (pkg.contains(query.trim(), true) ||
                installed[pkg]?.contains(query.trim(), true) == true)
        }.sortedWith(compareBy({ it != browser }, { installed[it] ?: it }))
    }
    val listState = rememberLazyListState()
    LaunchedEffect(query, onlyAllowed) { listState.scrollToItem(0) }
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("仅允许助理在虚拟屏中操作所选应用。关闭后立即停止该应用的虚拟屏任务。高风险操作仍需确认。",
            color = c.secondary, fontSize = 13.sp, lineHeight = 20.sp)
        OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
            placeholder = { Text("搜索应用名或包名") }, trailingIcon = {
                if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("清除") }
            })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(!onlyAllowed, { onlyAllowed = false }, label = { Text("全部") })
            FilterChip(onlyAllowed, { onlyAllowed = true }, label = { Text("已允许 · ${grants.size}") })
        }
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
                            Text(label ?: "应用不可用", maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (pkg == browser) Text("默认浏览器", color = c.primary, fontSize = 12.sp)
                            Text(pkg, color = c.secondary, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        Switch(checked, null)
                    }
                    HorizontalDivider(color = c.outlineVariant)
                }
            }
        }
    }
}
