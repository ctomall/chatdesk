package com.ctomall.chatdesk

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun GlobalResultRow(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    val c = dsColors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(c.surface).border(1.dp, c.line, RoundedCornerShape(13.dp))
            .pressClickable(scaleDown = 0.99f, onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) { AppIcon(icon, size = 18.dp, tint = c.accentInk) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = c.text2, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        AppIcon("chevron", size = 18.dp, tint = c.text3)
    }
}

@Composable
private fun SearchSection(title: String) {
    Text(title, color = dsColors.text3, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
}

@Composable
fun WuppGlobalSearchScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val data = repo.data
    var query by rememberSaveable { mutableStateOf("") }
    val result = remember(data, query) { WuppLocalTools.searchEverything(data, query) }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("全局搜索", onBack = { store.goBack() }) { DsChip("本机已同步数据") }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            DsSearchField(query, { query = it }, placeholder = "搜索消息、会话、联系人或状态")
        }
        if (query.isBlank()) {
            DsEmptyState("search", "搜索真实协议桥缓存", "可以搜索消息正文/文件名、会话名、联系人姓名/关于、群组、频道和真实状态。搜索只读取本机已同步数据，不联网、不改动消息。")
        } else if (result.total == 0) {
            DsEmptyState("search", "没有匹配项", "换一个关键词试试；只同步到本机的数据才能被搜索。")
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (result.messages.isNotEmpty()) {
                    item { SearchSection("消息 · ${result.messages.size}") }
                    items(result.messages, key = { "msg:${it.chatJid}:${it.message.id}" }) { hit ->
                        val m = hit.message
                        val chatName = data.chats.firstOrNull { it.jid == hit.chatJid }?.let { wuppDisplayName(it, data) } ?: data.names[hit.chatJid].orEmpty().ifBlank { wuppShortJid(hit.chatJid) }
                        val sender = if (m.fromMe) "我" else m.senderName.ifBlank { data.names[m.senderJid].orEmpty() }.ifBlank { wuppShortJid(m.senderJid) }
                        GlobalResultRow("chat", "$chatName · $sender · ${wuppTime(m.timestamp)}", wuppMessageDisplay(m, data)) { store.navigate(Screen.WuppChatDetail(hit.chatJid)) }
                    }
                }
                if (result.chats.isNotEmpty()) {
                    item { SearchSection("会话 · ${result.chats.size}") }
                    items(result.chats, key = { "chat:${it.jid}" }) { ch ->
                        GlobalResultRow(if (ch.isGroup) "users" else "chat", wuppDisplayName(ch, data), ch.lastMessage.ifBlank { ch.jid }) { store.navigate(Screen.WuppChatDetail(ch.jid)) }
                    }
                }
                if (result.contacts.isNotEmpty()) {
                    item { SearchSection("联系人 · ${result.contacts.size}") }
                    items(result.contacts, key = { "contact:${it.jid}" }) { ct ->
                        GlobalResultRow("person", ct.name.ifBlank { wuppShortJid(ct.jid) }, ct.about.ifBlank { ct.jid }) { store.navigate(Screen.WuppContactDetail(ct.jid)) }
                    }
                }
                if (result.groups.isNotEmpty()) {
                    item { SearchSection("群组与社区 · ${result.groups.size}") }
                    items(result.groups, key = { "group:${it.jid}" }) { g ->
                        GlobalResultRow(if (g.isCommunityParent) "users" else "chat", g.name.ifBlank { wuppShortJid(g.jid) }, g.description.ifBlank { g.jid }) { store.navigate(Screen.WuppGroupDetail(g.jid)) }
                    }
                }
                if (result.channels.isNotEmpty()) {
                    item { SearchSection("频道 · ${result.channels.size}") }
                    items(result.channels, key = { "channel:${it.jid}" }) { ch ->
                        GlobalResultRow("megaphone", ch.name.ifBlank { wuppShortJid(ch.jid) }, ch.description.ifBlank { ch.jid }) { store.navigate(Screen.WuppGroupDetail(ch.jid)) }
                    }
                }
                if (result.statuses.isNotEmpty()) {
                    item { SearchSection("状态 · ${result.statuses.size}") }
                    items(result.statuses, key = { "status:${it.id}" }) { st ->
                        GlobalResultRow("status", st.senderName + " · " + wuppTime(st.timestamp), st.text.ifBlank { st.caption }.ifBlank { "[${st.msgType}]" }) { store.navigate(Screen.WuppStatusView(st.id)) }
                    }
                }
            }
        }
    }
}

@Composable
fun WuppBackupScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val data = repo.data
    val scope = rememberCoroutineScope()
    var pendingImport by remember { mutableStateOf<WuppData?>(null) }
    var pendingSummary by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = WuppBackup.encode(repo.data)
                        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error("无法写入")
                    }.isSuccess
                }
                store.showToast(if (ok) "备份已写入所选文件（明文 JSON）" else "备份写入失败")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("无法读取")
                        WuppBackup.decode(text).getOrThrow()
                    }
                }
                decoded.onSuccess { d ->
                    pendingImport = d
                    pendingSummary = WuppBackup.summary(d)
                }.onFailure { store.showToast("读取备份失败：${it.message ?: "格式无效"}") }
            }
        }
    }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("备份与恢复", onBack = { store.goBack() }) { DsChip("本机缓存") }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            DsCard(Modifier.fillMaxWidth()) {
                Column {
                    Text("当前真实协议桥缓存", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    Text(WuppBackup.summary(data), color = c.text2, fontSize = 13.sp, lineHeight = 19.sp)
                    Text("事件累计 ${data.eventCount} · 最近事件 ${wuppTime(data.lastEventAt)}", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(top = 3.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            DsCard(Modifier.fillMaxWidth()) {
                Column {
                    Text("导出备份", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("导出一个明文 JSON 文件（含会话、消息、联系人、群组/频道、状态等本机缓存）。通过系统文件选择器选择保存位置，不会上传网络。请妥善保管备份文件。", color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                    DsButton("导出到文件", {
                        val stamp = System.currentTimeMillis()
                        runCatching { exportLauncher.launch("chatdesk-wupp-backup-$stamp.json") }.onFailure { store.showToast("无法打开保存位置选择器") }
                    }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "storage")
                }
            }
            Spacer(Modifier.height(12.dp))
            DsCard(Modifier.fillMaxWidth()) {
                Column {
                    Text("从备份恢复", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("选择 ChatDesk 导出的 JSON 备份。恢复会用备份内容替换当前本机真实协议桥 UI 缓存（聊天/消息/联系人/群组/频道/状态）；需要你确认后才会写入。不会恢复登录凭据、原生数据库、AV 或本机工作台数据。", color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                    DsButton("选择备份文件", {
                        runCatching { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }.onFailure { store.showToast("无法打开文件选择器") }
                    }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "folder")
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("隐私提示：备份文件是明文，不包含 PIN、二维码配对信息或原生认证数据库；任何拿到文件的人都能读取其中聊天内容。恢复后原生协议桥的连接与历史同步仍按真实账号进行，界面缓存以恢复内容为起点继续接收事件。此功能不替代 WhatsApp 官方聊天备份。", color = c.text3, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
    if (pendingImport != null) {
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("用备份替换本机缓存？") },
            text = { Text("备份内容：$pendingSummary\n\n恢复后会立即替换当前会话/消息/联系人/群组/频道/状态缓存。草稿、常用语、隐私开关和本机工作台不会改变。") },
            confirmButton = {
                TextButton({
                    val next = pendingImport
                    pendingImport = null
                    if (next != null) {
                        repo.replaceData(next)
                        store.showToast("已从备份恢复真实缓存")
                    }
                }) { Text("恢复并替换", color = c.danger) }
            },
            dismissButton = { TextButton({ pendingImport = null }) { Text("取消") } }
        )
    }
}
