package com.ctomall.chatdesk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.ctomall.chatdesk.bridge.ChatDeskStatusUpdate

@Composable
fun TabRoot(store: ChatDeskStore, tab: TabId, updateController: UpdateController) {
    val c = dsColors
    Column(Modifier.fillMaxSize().background(c.bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                TabId.Chats -> ChatsTab(store)
                TabId.Calls -> CallsTab(store)
                TabId.Updates -> UpdatesTab(store)
                TabId.Tools -> ToolsTab(store, updateController)
            }
        }
        BottomNav(store, tab, updateController)
    }
}

@Composable
private fun BottomNav(store: ChatDeskStore, current: TabId, updateController: UpdateController) {
    val c = dsColors
    val unread = store.unreadTotal()
    val hasUpdate = updateController.hasUpdate
    Column(Modifier.fillMaxWidth().background(c.navBg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Preserve the original four-slot navigation; label local-only pages honestly rather than deleting them.
            TabId.entries.forEach { tab ->
                val active = tab == current
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .pressClickable(scaleDown = 0.95f, onClick = { store.switchTab(tab) })
                        .padding(top = 1.dp, bottom = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.width(58.dp).height(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .width(58.dp).height(32.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) c.navActive else Color.Transparent)
                        )
                        AppIcon(tab.icon, size = 24.dp, tint = if (active) c.text else c.text2)
                        if (tab == TabId.Chats && unread > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd)
                                    .offset(x = 7.dp, y = (-4).dp)
                                    .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(c.accent)
                                    .border(2.dp, c.navBg, RoundedCornerShape(9.dp))
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (unread > 99) "99+" else unread.toString(),
                                    color = c.onAccent, fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold, lineHeight = 11.sp
                                )
                            }
                        }
                        if (tab == TabId.Tools && hasUpdate && current != TabId.Tools) {
                            Box(
                                Modifier.align(Alignment.TopEnd)
                                    .offset(x = 6.dp, y = (-2).dp)
                                    .size(8.dp)
                                    .background(c.accent, CircleShape)
                                    .border(2.dp, c.navBg, CircleShape)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        when (tab) { TabId.Calls -> "本机通话"; TabId.Updates -> "本机近况"; else -> tab.label }, color = if (active) c.text else c.text2,
                        fontSize = 11.5.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatsTab(store: ChatDeskStore) {
    val c = dsColors
    val query = store.chatSearch.trim().lowercase()
    val context = LocalContext.current
    val bridgeManager = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    val historyProgress = bridgeManager.historyProgress
    var archivedOnly by rememberSaveable { mutableStateOf(false) }
    val cache = bridgeManager.cache
    val bridgeThreads = ChatDeskThreadListPolicy.visibleThreads(cache, query, { bridgeManager.threadName(it) }, archivedOnly)
    val archivedCount = ChatDeskThreadListPolicy.archivedCount(cache)
    val shown = if (archivedOnly) emptyList() else if (query.isEmpty()) store.data.chats else store.data.chats.filter { chat ->
        buildString {
            append(chat.name); append(' '); append(chat.subtitle ?: ""); append(' '); append(chat.phone ?: "")
            append(' '); append(chat.preview); append(' ')
            store.messages(chat.id).forEach { append(it.text); append(' ') }
        }.lowercase().contains(query)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            DsTopBar(
                title = "ChatDesk", large = true,
                actions = {
                    DsIconButton("more", "更多选项", { store.openMenu(MenuKind.ChatList) })
                }
            )
            DsSearchField(
                value = store.chatSearch,
                onValueChange = { store.chatSearch = it },
                modifier = Modifier.padding(horizontal = 18.dp).padding(bottom = 8.dp),
                placeholder = "搜索…"
            )
            if (historyProgress.isNotBlank()) {
                Text(historyProgress, color = c.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 3.dp))
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 104.dp),
                verticalArrangement = Arrangement.Top
            ) {
                if (query.isEmpty() || archivedOnly) {
                    item(key = "archive") {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .pressClickable(scaleDown = 0.992f, onClick = { archivedOnly = !archivedOnly; store.chatSearch = "" })
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.width(50.dp), contentAlignment = Alignment.Center) {
                                AppIcon(if (archivedOnly) "back" else "archive", size = 24.dp, tint = c.text2)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (archivedOnly) "全部会话" else "已归档", color = c.text2, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                if (archivedOnly) Text("返回聊天列表", color = c.text3, fontSize = 11.5.sp)
                            }
                            if (!archivedOnly && archivedCount > 0) Text("$archivedCount", color = c.text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (!archivedOnly && query.isEmpty() && shown.isEmpty() && bridgeThreads.isEmpty()) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                       ) {
                            DsEmptyState("chat", "还没有 WhatsApp 会话", "连接并配对本人账号后，从“＋”选择“发 WhatsApp 消息”；本机记录只保存在这台设备，不会发送。")
                            DsButton("新建会话", { store.openSheet(SheetKind.NewSession) }, kind = ButtonKind.Accent, icon = "plus")
                        }
                    }
                } else if (archivedOnly && query.isEmpty() && bridgeThreads.isEmpty()) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            DsEmptyState("archive", "没有已归档会话", "在 WhatsApp 里归档的会话会显示在这里；本机记录不会出现在归档中。")
                            DsButton("返回全部会话", { archivedOnly = false }, kind = ButtonKind.Soft, icon = "back")
                        }
                    }
                } else if (shown.isEmpty() && bridgeThreads.isEmpty() && query.isNotEmpty()) {
                    if (bridgeThreads.isEmpty()) item { DsEmptyState("search", "没有找到相关会话", if (archivedOnly) "已归档中没有匹配项，清空搜索或返回全部会话。" else "试试联系人姓名、号码或消息中的关键词。") }
                } else {
                    if (bridgeThreads.isNotEmpty()) {
                        items(bridgeThreads, key = { "bridge-thread:${it.jid}" }) { thread ->
                            BridgeThreadRow(bridgeManager, thread, cache.drafts[ChatDeskBridgeCacheOps.canonical(cache, thread.jid)]) { store.navigate(Screen.Conversation(ConversationTarget.WhatsApp(thread.jid))) }
                        }
                    }
                    if (shown.isNotEmpty()) {
                        item(key = "local-heading") {
                            Text(
                                if (query.isEmpty()) "本机记录 · 仅保存在本机，不会发送" else "本机记录搜索结果 · 仅在本机，不会发送",
                                color = c.text3, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 2.dp)
                            )
                        }
                        items(shown, key = { "local-chat:${it.id}" }) { chat -> ChatRow(store, chat) }
                    }
                }
                if (query.isEmpty() && !archivedOnly) {
                    item("footer") {
                        Text(
                            "本机存储 · 本机记录不会发送到网络 · WhatsApp 消息经自有协议桥收发",
                            color = c.text3, fontSize = 11.5.sp, lineHeight = 17.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
        DsFAB(
            "plus", "新建会话", { store.openSheet(SheetKind.NewSession) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 17.dp, bottom = 15.dp)
        )
    }
}

private fun bridgeListTime(timestamp: Long): String =
    if (timestamp <= 0L) "" else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))

@Composable
private fun BridgeThreadRow(manager: ChatDeskBridgeManager, thread: ChatDeskThread, draft: String? = null, onClick: () -> Unit) {
    val c = dsColors
    val name = manager.threadName(thread.jid)
    val draftPreview = ChatDeskThreadListPolicy.draftPreview(draft)
    val avatarColors = listOf("coral", "sage", "sky", "pink", "violet", "gold")
    val avatar = avatarColors[(thread.jid.hashCode() and Int.MAX_VALUE) % avatarColors.size]
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .pressClickable(scaleDown = 0.992f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DsAvatar(avatar, initials = name.take(2).uppercase(), name = name, icon = if (thread.jid.endsWith("@g.us")) "users" else null, size = 50.dp, online = false)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (thread.jid.endsWith("@g.us")) {
                    AppIcon("users", size = 14.dp, tint = c.text3)
                    Spacer(Modifier.width(4.dp))
                }
                if (thread.pinned > 0) {
                    Text("置顶", color = c.accentInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(4.dp))
                }
                if (thread.muted) {
                    AppIcon("bell-off", size = 13.dp, tint = c.text3)
                    Spacer(Modifier.width(4.dp))
                }
                if (thread.blocked) {
                    Text("已拉黑", color = c.danger, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    draftPreview ?: thread.lastText.ifBlank { "等待消息…" },
                    color = if (draftPreview != null) c.accentInk else c.text2,
                    fontSize = 13.5.sp, fontWeight = if (draftPreview != null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
            Text(bridgeListTime(thread.lastTimestamp), color = c.text3, fontSize = 11.5.sp, maxLines = 1)
            if (thread.unread > 0) {
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.defaultMinSize(minWidth = 20.dp, minHeight = 20.dp).clip(RoundedCornerShape(10.dp)).background(c.accent).padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (thread.unread > 99) "99+" else thread.unread.toString(), color = c.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ChatRow(store: ChatDeskStore, chat: Chat) {
    val c = dsColors
    if (chat.kind == "community") {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp)
                .pressClickable(scaleDown = 0.992f, onClick = { store.openChat(chat.id) })
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DsAvatarStack()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(chat.name, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(chat.subtitle ?: "General", color = c.text2, fontSize = 13.5.sp)
                    AppIcon("chevron", size = 14.dp, tint = c.text3)
                    Spacer(Modifier.width(3.dp))
                    Text(chat.preview, color = c.text2, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            AppIcon("chevron", size = 24.dp, tint = c.text)
        }
        return
    }
    val last = store.messages(chat.id).lastOrNull()
    val ownLast = last?.from == "me"
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .pressClickable(scaleDown = 0.992f, onClick = { store.openChat(chat.id) })
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DsAvatar(
            avatar = chat.avatar, initials = chat.initials, name = chat.name, icon = chat.icon,
            size = 50.dp, online = chat.online
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    chat.name, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (chat.risk) {
                    Spacer(Modifier.width(6.dp))
                    DsChip("风险", background = c.dangerSoft, foreground = c.danger, fontSize = 10)
                }
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (chat.muted) {
                    AppIcon("bell-off", size = 14.dp, tint = c.text3)
                    Spacer(Modifier.width(4.dp))
                }
                if (ownLast) {
                    DsChip("本机", fontSize = 9)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    chat.preview, color = if (chat.risk) c.danger else c.text2,
                    fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
            Text(chat.time, color = c.text3, fontSize = 11.5.sp, maxLines = 1)
            if (chat.unread > 0) {
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                        .clip(RoundedCornerShape(10.dp)).background(c.accent)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (chat.unread > 99) "99+" else chat.unread.toString(),
                        color = c.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAction(icon: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = dsColors
    Column(
        modifier.pressClickable(scaleDown = 0.94f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(62.dp).clip(CircleShape).background(c.field),
            contentAlignment = Alignment.Center
        ) { AppIcon(icon, size = 26.dp, tint = c.text) }
        Spacer(Modifier.height(8.dp))
        Text(label, color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun CallsTab(store: ChatDeskStore) {
    val c = dsColors
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            DsTopBar(
                title = "本机通话记录",
                onBack = { store.switchTab(TabId.Tools) },
                actions = {
                    DsIconButton("search", "搜索通话", { store.openSheet(SheetKind.CallSearch) })
                    DsIconButton("more", "通话选项", { store.openMenu(MenuKind.Calls) })
                }
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                QuickAction("call", "通话", Modifier.weight(1f)) { store.openSheet(SheetKind.CallPicker) }
                QuickAction("calendar", "定时", Modifier.weight(1f)) { store.openSheet(SheetKind.Schedule) }
                QuickAction("keypad", "数字键盘", Modifier.weight(1f)) { store.openSheet(SheetKind.Dialer) }
                QuickAction("heart", "特别关注", Modifier.weight(1f)) { store.openSheet(SheetKind.Favorites) }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 105.dp)) {
                item {
                    DsSectionHeading("最近拨号", top = 12.dp, bottom = 4.dp)
                }
                items(store.data.calls, key = { it.id }) { call -> CallRow(store, call) }
                if (store.data.calls.isEmpty()) {
                    item { DsEmptyState("call", "还没有拨号记录", "点击右下角选择联系人，或使用数字键盘打开系统拨号器。这里是系统拨号，不是 WhatsApp 通话。") }
                }
            }
        }
        DsFAB(
            "call", "发起新通话", { store.openSheet(SheetKind.CallPicker) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 17.dp, bottom = 15.dp)
        )
    }
}

@Composable
private fun CallRow(store: ChatDeskStore, call: CallLog) {
    val c = dsColors
    val chat = store.chat(call.chatId)
    val title = chat?.name ?: call.title.ifBlank { call.phone.ifBlank { "未知号码" } }
    val phone = chat?.phone ?: call.phone
    val missed = call.dir == "missed"
    val dirIcon = when (call.dir) {
        "missed" -> "call-miss"
        "incoming" -> "call-in"
        else -> "call-out"
    }
    val titleColor = if (missed) c.danger else c.text
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f).pressClickable(scaleDown = 0.992f, onClick = {
                if (chat != null) store.openContact(chat.id) else store.showToast("该号码尚未保存为联系人")
            }).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (chat != null) DsAvatar(chat.avatar, chat.initials, chat.name, chat.icon, size = 50.dp, online = chat.online)
            else DsAvatar("blue", icon = "person", size = 50.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = titleColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!phone.isNullOrBlank()) Text(phone, color = if (missed) c.danger else c.text2, fontSize = 13.5.sp, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(dirIcon, size = 14.dp, tint = if (missed) c.danger else c.text3)
                    Spacer(Modifier.width(4.dp))
                    Text(call.time, color = if (missed) c.danger else c.text3, fontSize = 11.5.sp)
                }
            }
        }
        DsIconButton("call", "呼叫 $title", {
            val target = chat?.toCallTarget() ?: CallTarget(
                name = title, phone = phone ?: "", avatar = "blue", icon = "person"
            )
            store.startCall(target)
        })
    }
}

@Composable
private fun UpdatesTab(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val manager = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    var openStatusId by remember { mutableStateOf<String?>(null) }
    var showPublishStatus by remember { mutableStateOf(false) }
    var statusDraft by remember { mutableStateOf("") }
    var selectedStatusRecipients by remember { mutableStateOf<Set<String>>(emptySet()) }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(bottom = 38.dp)
    ) {
        DsTopBar("WhatsApp 状态", onBack = { store.switchTab(TabId.Tools) }, actions = {
            DsIconButton("plus", "发布 WhatsApp 状态", { showPublishStatus = true })
        })
        DsSectionHeading("WhatsApp 状态", top = 8.dp, bottom = 4.dp)
        if (!manager.state.connected) {
            Text("尚未连接 WhatsApp，状态未读取。", color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        } else if (manager.statusUpdates.isEmpty()) {
            DsEmptyState("status", "还没有收到 WhatsApp 状态", "连接后 WhatsApp 送达的状态会显示在这里；可点按卡片查看、回应或回复。")
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(manager.statusUpdates, key = { it.id }) { st ->
                    WhatsAppStatusCard(
                        st, viewed = st.id in manager.viewedStatusIds,
                        reaction = manager.statusReactions[st.id]
                    ) { openStatusId = st.id; manager.markStatusViewed(st) }
                }
            }
        }
        Text(
            "这里只显示 WhatsApp 状态：点按卡片查看会发送已看回执，可回应表情或私聊回复作者。本机近况（仅本机）已移到工具页。",
            color = c.text3, fontSize = 12.sp, lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
    }
    val openStatus = openStatusId?.let { id -> manager.statusUpdates.firstOrNull { it.id == id } }
    if (openStatus != null) {
        var replyText by remember(openStatus.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { openStatusId = null },
            title = { Text(openStatus.senderName.ifBlank { openStatus.senderJid }) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(whatsAppStatusLabel(openStatus), color = c.text, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(openStatus.timestamp)), color = c.text3, fontSize = 11.5.sp)
                    if (openStatus.id in manager.pendingStatusViews) {
                        Text("正在向 WhatsApp 发送已看回执…", color = c.text3, fontSize = 11.sp)
                    } else if (openStatus.id in manager.viewedStatusIds) {
                        Text("已向 WhatsApp 发送已看回执", color = c.text3, fontSize = 11.sp)
                    }
                    val statusMediaType = openStatus.msgType.uppercase()
                    if (statusMediaType in setOf("IMAGE", "VIDEO", "AUDIO", "STICKER")) {
                        Spacer(Modifier.height(8.dp))
                        val mediaPath = manager.statusMediaPaths[openStatus.id]
                        if (mediaPath != null && java.io.File(mediaPath).isFile && (statusMediaType == "IMAGE" || statusMediaType == "STICKER")) {
                            val bmp = remember(mediaPath) { android.graphics.BitmapFactory.decodeFile(mediaPath)?.asImageBitmap() }
                            if (bmp != null) {
                                Image(bitmap = bmp, contentDescription = "状态媒体", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(12.dp)))
                            } else {
                                Text("状态媒体已下载，但无法解码为图片", color = c.text3, fontSize = 11.5.sp)
                            }
                        } else if (mediaPath != null && java.io.File(mediaPath).isFile) {
                            Text("${statusMediaType} 状态媒体已下载到本机：${java.io.File(mediaPath).name}", color = c.text2, fontSize = 11.5.sp)
                        } else {
                            val busy = openStatus.id in manager.pendingStatusMedia
                            DsButton(if (busy) "正在下载…" else "下载状态媒体", { manager.downloadStatusMedia(openStatus) }, kind = ButtonKind.Soft, icon = "download", small = true, enabled = !busy && manager.state.connected)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("表情回应（WhatsApp 状态）", color = c.text2, fontSize = 12.5.sp)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        for (emoji in listOf("👍", "❤️", "😂", "😮", "😢", "🙏")) {
                            Text(emoji, fontSize = 24.sp, modifier = Modifier.pressClickable(scaleDown = 0.85f, onClick = {
                                manager.reactStatus(openStatus, emoji)
                            }).padding(4.dp))
                        }
                    }
                    manager.statusReactions[openStatus.id]?.let { Text("已回应：$it", color = c.text2, fontSize = 12.sp) }
                    Spacer(Modifier.height(10.dp))
                    Text("回复状态", color = c.text2, fontSize = 12.5.sp)
                    OutlinedTextField(replyText, { replyText = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("作为私聊发给作者") }, maxLines = 3)
                    Text("回复会作为普通 WhatsApp 私聊发送给作者；不是引用状态。", color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
                }
            },
            confirmButton = {
                TextButton({
                    val text = replyText.trim()
                    if (text.isNotEmpty() && manager.replyToStatus(openStatus, text)) {
                        replyText = ""
                        openStatusId = null
                    }
                }, enabled = replyText.trim().isNotEmpty()) { Text("发送回复") }
            },
            dismissButton = { TextButton({ openStatusId = null }) { Text("关闭") } }
        )
    }
    if (showPublishStatus) {
        val contacts = manager.cache.threads.filter {
            (it.jid.endsWith("@s.whatsapp.net") || it.jid.endsWith("@lid")) && it.jid != manager.cache.ownJid
        }
        AlertDialog(
            onDismissRequest = { if (!manager.pendingStatusPost) showPublishStatus = false },
            title = { Text("发布 WhatsApp 状态") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        statusDraft, { statusDraft = it }, modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("输入状态文字") }, maxLines = 4, enabled = !manager.pendingStatusPost
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("发送给（从本机已同步的会话选择）", color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "WhatsApp 状态发布需要显式受众。这里不会自动选择全部联系人；仅发送给勾选的联系人。服务器若因隐私设置拒绝会如实提示。",
                        color = c.text3, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp)
                    )
                    if (contacts.isEmpty()) {
                        Text("本机还没有可选的私聊联系人；请先同步会话或联系人。", color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    contacts.take(60).forEach { thread ->
                        val selected = thread.jid in selectedStatusRecipients
                        Row(
                            Modifier.fillMaxWidth().pressClickable(enabled = !manager.pendingStatusPost, scaleDown = 0.985f, onClick = {
                                selectedStatusRecipients = if (selected) selectedStatusRecipients - thread.jid else selectedStatusRecipients + thread.jid
                            }).padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (selected) "✓" else "○", color = c.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            Text(thread.name.ifBlank { thread.jid.substringBefore('@') }, color = c.text, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (manager.pendingStatusPost) {
                        Text("正在等待 WhatsApp 确认…", color = c.text2, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            },
            confirmButton = {
                TextButton({
                    if (manager.publishStatusText(statusDraft.trim(), 0xFF1F8B7CL, selectedStatusRecipients.toList())) {
                        statusDraft = ""
                        selectedStatusRecipients = emptySet()
                        showPublishStatus = false
                    }
                }, enabled = !manager.pendingStatusPost && statusDraft.trim().isNotEmpty() && selectedStatusRecipients.isNotEmpty()) { Text("发布") }
            },
            dismissButton = { TextButton({ showPublishStatus = false }, enabled = !manager.pendingStatusPost) { Text("取消") } }
        )
    }
}

private fun whatsAppStatusLabel(st: ChatDeskStatusUpdate): String = st.text.ifBlank {
    when (st.msgType.uppercase()) {
        "IMAGE" -> "[图片状态]"
        "VIDEO" -> "[视频状态]"
        "AUDIO" -> "[语音状态]"
        "TEXT" -> "[文字状态]"
        else -> "[${st.msgType} 状态]"
    }
}

@Composable
private fun WhatsAppStatusCard(st: ChatDeskStatusUpdate, viewed: Boolean, reaction: String?, onClick: () -> Unit) {
    val bg = listOf("ocean", "forest", "lilac", "sunset", "sand", "night")[Math.floorMod(st.id.hashCode(), 6)]
    val palette = storyGradient(bg)
    Box(
        Modifier.width(136.dp).height(214.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(palette))
            .pressClickable(scaleDown = 0.975f, onClick = onClick)
    ) {
        Column(Modifier.fillMaxSize().padding(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DsAvatar("sage", initials = st.senderName.take(2), name = st.senderName, size = 27.dp, borderWidth = 2.dp, borderColor = Color.White.copy(alpha = .9f))
                Spacer(Modifier.width(6.dp))
                Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(st.timestamp)), color = Color.White, fontSize = 10.sp, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Text(whatsAppStatusLabel(st), color = Color.White, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 5, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            Text(st.senderName.ifBlank { st.senderJid.substringBefore('@') }, color = Color.White.copy(alpha = .86f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (viewed) Text("已看", color = Color.White.copy(alpha = .8f), fontSize = 10.sp)
                if (reaction != null) Text(reaction, color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun StatusCard(status: StatusItem, onClick: () -> Unit) {
    val c = dsColors
    val palette = storyGradient(status.bg)
    Box(
        Modifier.width(136.dp).height(214.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(palette))
            .pressClickable(scaleDown = 0.975f, onClick = onClick)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 1.dp.toPx())
            drawCircle(Color.White.copy(alpha = .22f), radius = size.width * .34f, center = Offset(size.width * .84f, size.height * .23f), style = stroke)
            drawCircle(Color.White.copy(alpha = .10f), radius = size.width * .23f, center = Offset(size.width * .10f, size.height * .40f))
            drawCircle(Color.White.copy(alpha = .12f), radius = size.width * .09f, center = Offset(size.width * .78f, size.height * .70f), style = stroke)
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = .22f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .54f)),
                    startY = 0f, endY = 1000f
                )
            )
        )
        Row(
            Modifier.align(Alignment.TopStart).padding(9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DsAvatar(
                status.avatar, initials = status.initials, name = status.name, icon = status.icon,
                size = 27.dp, borderWidth = 2.dp, borderColor = Color.White.copy(alpha = .9f)
            )
            Spacer(Modifier.width(6.dp))
            Text(status.time, color = Color.White, fontSize = 10.sp, maxLines = 1)
        }
        if (!status.seen) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(10.dp).size(8.dp)
                    .background(Color(0xFF62EFAA), CircleShape)
                    .border(2.dp, Color.Black.copy(alpha = .22f), CircleShape)
            )
        }
        Box(Modifier.fillMaxSize().padding(bottom = 22.dp), contentAlignment = Alignment.Center) {
            Text(
                status.glyph, color = Color.White.copy(alpha = .86f),
                fontSize = (if (status.glyph.length > 2) 42 else 48).sp,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Clip
            )
        }
        Text(
            status.caption, color = Color.White, fontSize = 13.sp, lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 11.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun ToolsTab(store: ChatDeskStore, updateController: UpdateController) {
    val c = dsColors
    val hasUpdate = updateController.hasUpdate
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(bottom = 28.dp)
    ) {
        DsTopBar("工具", actions = {
            DsIconButton("more", "工具选项", { store.openMenu(MenuKind.Tools) })
        })
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("本机概览", color = c.text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(2.dp))
            DsIconButton("info", "效果数据说明", { store.openDialog(DialogKind.MetricInfo) }, size = 30.dp, iconSize = 19.dp, tint = c.text2)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricCard("chat", store.data.chats.size.toString(), "本机会话", Modifier.weight(1f)) { store.openDialog(DialogKind.MetricInfo) }
            MetricCard("pencil", store.data.messages.values.sumOf { it.size }.toString(), "已存文字", Modifier.weight(1f)) { store.openDialog(DialogKind.MetricInfo) }
            MetricCard("status", store.data.statuses.size.toString(), "本机近况", Modifier.weight(1f)) { store.openDialog(DialogKind.MetricInfo) }
        }
        if (hasUpdate) {
            Row(
                Modifier.padding(horizontal = 18.dp, vertical = 12.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp)).background(c.accentSoft)
                    .pressClickable(scaleDown = 0.992f, onClick = { store.navigate(Screen.Update) })
                    .padding(vertical = 12.dp, horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(c.accent), contentAlignment = Alignment.Center) {
                    AppIcon("download", size = 21.dp, tint = c.onAccent)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("发现新版本 v${updateController.state.latest?.versionName ?: ""}", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("点击查看更新说明并一键升级", color = c.accentInk, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
                AppIcon("chevron", size = 19.dp, tint = c.accentInk)
            }
        }
        ToolsSection("拓展你的业务") {
            DsSettingsRow("catalog", "目录", "显示产品与服务", { store.navigate(Screen.Feature("catalog")) })
            DsSettingsRow("megaphone", "推广", "编写并保存推广文案", { store.navigate(Screen.Feature("promo")) })
        }
        ToolsSection("整理你的聊天") {
            DsSettingsRow("bolt", "常用语", "在会话中快速插入常用文字", { store.navigate(Screen.Feature("quickReplies")) })
            DsSettingsRow("chat", "问候消息", "保存欢迎文案，手动复制或分享", { store.navigate(Screen.Feature("greeting")) })
            DsSettingsRow("clock", "离开消息", "保存暂时离开时的说明文字", { store.navigate(Screen.Feature("away")) })
            DsSettingsRow("list", "列表", "管理用户和群组", { store.navigate(Screen.SettingsDetail("lists")) })
        }
        ToolsSection("状态与动态") {
            DsSettingsRow("status", "WhatsApp 状态", "查看、回应与回复收到的 WhatsApp 状态（协议直连）", { store.switchTab(TabId.Updates) })
            DsSettingsRow("status", "本机近况（非 WhatsApp）", "发布与查看仅保存在本机的文字近况 · 不会上传", { store.openSheet(SheetKind.StatusComposer) })
            if (store.data.statuses.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(store.data.statuses, key = { _, s -> s.id }) { index, status ->
                        StatusCard(status) { store.openStory(index) }
                    }
                }
            }
        }
        ToolsSection("管理你的账户") {
            Row(
                Modifier.fillMaxWidth().pressClickable(scaleDown = 0.992f, onClick = { store.navigate(Screen.Settings) })
                    .padding(horizontal = 20.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
                    AppIcon("person", size = 20.dp, tint = c.accentInk)
                }
                Spacer(Modifier.width(10.dp))
                Text("账户与设置", color = c.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        UpdateEntryCard(store, updateController)
        Text(
            "ChatDesk v${BuildConfig.VERSION_NAME} · 数据仅保存在本机",
            color = c.text3, fontSize = 11.5.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 24.dp)
        )
    }
}

@Composable
private fun ToolsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    DsSectionHeading(title, top = 22.dp, bottom = 2.dp)
    Column(Modifier.fillMaxWidth(), content = content)
}

@Composable
private fun MetricCard(icon: String, value: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = dsColors
    Column(
        modifier.heightIn(min = 106.dp).clip(RoundedCornerShape(17.dp))
            .border(1.dp, c.lineStrong.copy(alpha = .65f), RoundedCornerShape(17.dp))
            .pressClickable(scaleDown = 0.985f, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        AppIcon(icon, size = 23.dp, tint = c.text)
        Column {
            Text(value, color = c.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, maxLines = 1)
            Text(label, color = c.text2, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2)
        }
    }
}

@Composable
fun UpdateEntryCard(store: ChatDeskStore, updateController: UpdateController) {
    val c = dsColors
    val hasUpdate = updateController.hasUpdate
    Row(
        Modifier.padding(horizontal = 18.dp, vertical = 8.dp).fillMaxWidth()
            .clip(RoundedCornerShape(18.dp)).background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(18.dp))
            .pressClickable(scaleDown = 0.992f, onClick = { store.navigate(Screen.Update) })
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
            AppIcon("refresh", size = 22.dp, tint = c.accentInk)
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text("在线更新", color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (hasUpdate) "发现新版本 v${updateController.state.latest?.versionName.orEmpty()} · 点击查看"
                else "当前 v${BuildConfig.VERSION_NAME} · 从 GitHub Releases 检查",
                color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp), maxLines = 2
            )
        }
        if (hasUpdate) Box(Modifier.size(8.dp).clip(CircleShape).background(c.accent))
        else AppIcon("chevron", size = 22.dp, tint = c.text3)
    }
}
