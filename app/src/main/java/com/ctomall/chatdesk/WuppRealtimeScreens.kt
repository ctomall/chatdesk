package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun wuppTime(ts: Long): String {
    if (ts <= 0L) return ""
    val date = Date(ts)
    val now = Date()
    val fmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
    return SimpleDateFormat(if (fmt.format(date) == fmt.format(now)) "HH:mm" else "MM/dd", Locale.getDefault()).format(date)
}

private fun wuppInitials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return "?"
    return words.take(2).joinToString("") { it.take(1).uppercase() }.take(2).ifBlank { "?" }
}

private fun wuppAvatarColor(jid: String): String {
    val colors = listOf("coral", "sage", "sky", "pink", "violet", "gold")
    return colors[(jid.hashCode() and Int.MAX_VALUE) % colors.size]
}

internal fun wuppDisplayName(c: WuppChat, data: WuppData): String =
    c.name.ifBlank { data.names[c.jid].orEmpty() }.ifBlank { wuppShortJid(c.jid) }

internal fun wuppMessageDisplay(m: WuppMessage, data: WuppData): String {
    if (m.deleted) return "这条消息已撤回"
    val caption = m.caption.ifBlank { m.text }
    return when (m.msgType.uppercase()) {
        "TEXT" -> m.text.ifBlank { m.caption }
        "IMAGE" -> "📷 图片" + if (caption.isNotBlank()) "\n$caption" else ""
        "VIDEO" -> "🎬 视频" + if (caption.isNotBlank()) "\n$caption" else ""
        "GIF" -> "GIF" + if (caption.isNotBlank()) "\n$caption" else ""
        "PTT", "AUDIO" -> "🎤 语音消息" + if (m.durationSec > 0) " · ${m.durationSec}s" else ""
        "DOCUMENT" -> "📎 ${m.fileName.ifBlank { "文件" }}" + if (caption.isNotBlank()) "\n$caption" else ""
        "STICKER" -> "贴纸"
        "LOCATION" -> "📍 位置"
        "CONTACT", "VCARD" -> "👤 联系人名片"
        "POLL" -> "📊 投票"
        "CALL" -> "📞 通话记录"
        else -> m.text.ifBlank { m.caption }.ifBlank { "[${m.msgType}]" }
    }
}

@Composable
fun WuppChatsScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val data = repo.data
    val chats = data.chats.sortedWith(compareByDescending<WuppChat> { it.pinned > 0 }.thenByDescending { it.lastTimestamp })
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("WhatsApp 会话", onBack = { store.goBack() }) {
            DsChip(if (data.syncing) "同步中 ${data.syncProgress}%" else "${chats.size} 个会话")
            DsIconButton("person", "联系人", { store.navigate(Screen.WuppContacts) })
            DsIconButton("users", "群组与频道", { store.navigate(Screen.WuppGroups) })
            DsIconButton("status", "真实状态", { store.navigate(Screen.WuppStatuses) })
        }
        if (data.syncing || data.syncProgress in 1..99) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                DsChip("正在接收 ${data.syncType.ifBlank { "历史" }} 同步 ${data.syncProgress}%", background = c.accentSoft, foreground = c.accentInk)
            }
        }
        if (chats.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(40.dp))
                DsEmptyState("chat", "还没有同步到会话", "连接 WhatsApp 后，等原生桥完成历史同步，或让手机上的聊天产生新消息。当前阶段只读显示消息，不会发送。")
                DsButton("查看连接状态", { store.navigate(Screen.Link) }, kind = ButtonKind.Primary, icon = "link")
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Text("来自 Wupp 原生协议桥的真实事件 · 只读同步（P2）", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                item {
                    DsButton("全局搜索消息、联系人、群组与状态", { store.navigate(Screen.WuppGlobalSearch) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), kind = ButtonKind.Soft, icon = "search", small = true)
                }
                items(chats, key = { it.jid }) { chat ->
                    val name = wuppDisplayName(chat, data)
                    Row(
                        Modifier.fillMaxWidth().background(c.bg)
                            .pressClickable(scaleDown = 0.99f, onClick = {
                                WuppBridgeManager.get(context).markChatRead(chat.jid)
                                store.navigate(Screen.WuppChatDetail(chat.jid))
                            })
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DsAvatar(
                            avatar = wuppAvatarColor(chat.jid), initials = wuppInitials(name), name = name,
                            icon = if (chat.isGroup) "users" else null, size = 50.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(name, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                if (chat.pinned > 0) { Spacer(Modifier.width(5.dp)); AppIcon("pin", size = 14.dp, tint = c.text3) }
                                if (chat.muted) { Spacer(Modifier.width(4.dp)); AppIcon("bell-off", size = 14.dp, tint = c.text3) }
                                if (chat.archived) { Spacer(Modifier.width(5.dp)); DsChip("归档", fontSize = 9) }
                            }
                            Spacer(Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (chat.isGroup) { AppIcon("users", size = 13.dp, tint = c.text3); Spacer(Modifier.width(4.dp)) }
                                Text(chat.lastMessage.ifBlank { "等待消息…" }, color = c.text2, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(wuppTime(chat.lastTimestamp), color = c.text3, fontSize = 11.5.sp)
                            if (chat.unread > 0) {
                                Spacer(Modifier.height(5.dp))
                                Box(Modifier.defaultMinSize(minWidth = 20.dp, minHeight = 20.dp).clip(RoundedCornerShape(10.dp)).background(c.accent).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                                    Text(chat.unread.coerceAtMost(99).toString(), color = c.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(start = 78.dp).height(1.dp).background(c.line.copy(alpha = .45f)))
                }
            }
        }
    }
}

@Composable
private fun WuppChatDetailScreenReadOnly(store: ChatDeskStore, chatJid: String) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val data = repo.data
    val chat = data.chats.firstOrNull { it.jid == chatJid }
    val messages = data.messages[chatJid].orEmpty()
    val name = chat?.let { wuppDisplayName(it, data) } ?: data.names[chatJid].orEmpty().ifBlank { wuppShortJid(chatJid) }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(name, onBack = { store.goBack() }) {
            if (chat?.isGroup == true) DsChip("群组")
        }
        if (messages.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(36.dp))
                DsEmptyState("chat", "这个会话还没有可显示的消息", "等原生桥收到新消息或历史同步后再回来查看。")
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(messages.sortedBy { it.timestamp }, key = { it.id }) { m ->
                    val mine = m.fromMe
                    val bubbleColor = if (mine) c.accentSoft else c.surface
                    val borderColor = if (mine) c.accent.copy(alpha = .22f) else c.line
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                    ) {
                        Column(
                            Modifier.widthIn(max = 310.dp).clip(RoundedCornerShape(17.dp, 17.dp, if (mine) 4.dp else 17.dp, if (mine) 17.dp else 4.dp))
                                .background(bubbleColor).border(1.dp, borderColor, RoundedCornerShape(17.dp, 17.dp, if (mine) 4.dp else 17.dp, if (mine) 17.dp else 4.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            if (chat?.isGroup == true && !mine) {
                                val sender = m.senderName.ifBlank { data.names[m.senderJid].orEmpty() }.ifBlank { wuppShortJid(m.senderJid) }
                                Text(sender, color = c.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
                            }
                            Text(
                                wuppMessageDisplay(m, data), color = c.text, fontSize = 15.sp, lineHeight = 21.sp,
                                fontWeight = if (m.deleted) FontWeight.Normal else FontWeight.Normal
                            )
                            if (m.reactions.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(m.reactions.values.joinToString(" "), fontSize = 13.sp, color = c.text)
                            }
                            Spacer(Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                                if (m.editedAt > 0 && !m.deleted) Text("已编辑 · ", color = c.text3, fontSize = 10.sp)
                                if (m.isViewOnce) Text("单次查看 · ", color = c.text3, fontSize = 10.sp)
                                Text(wuppTime(m.timestamp), color = c.text3, fontSize = 10.sp)
                                if (mine) {
                                    val status = m.status.orEmpty().uppercase()
                                    when (status) {
                                        "SENT" -> AppIcon("check", size = 14.dp, tint = c.text3, modifier = Modifier.padding(start = 3.dp))
                                        "DELIVERED" -> AppIcon("doublecheck", size = 14.dp, tint = c.text3, modifier = Modifier.padding(start = 3.dp))
                                        "READ", "PLAYED" -> AppIcon("doublecheck", size = 14.dp, tint = c.check, modifier = Modifier.padding(start = 3.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(c.bg).border(1.dp, c.line.copy(alpha = .6f), RoundedCornerShape(0.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon("lock", size = 16.dp, tint = c.text3)
            Spacer(Modifier.width(7.dp))
            Text("P2 只读同步：发送、回执上报和媒体下载在后续阶段接入", color = c.text3, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}
