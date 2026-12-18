package com.ctomall.chatdesk

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

private fun statusAvatarColor(jid: String): String {
    val colors = listOf("coral", "sage", "sky", "pink", "violet", "gold")
    return colors[(jid.hashCode() and Int.MAX_VALUE) % colors.size]
}

private fun statusKindLabel(type: String): String = when (type.uppercase()) {
    "IMAGE" -> "图片状态"
    "VIDEO" -> "视频状态"
    "PTT", "AUDIO" -> "语音状态"
    else -> "文字状态"
}

@Composable
private fun StatusAvatar(jid: String, name: String, size: androidx.compose.ui.unit.Dp) {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    DsAvatar(statusAvatarColor(jid), initials = words.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" }, size = size)
}

@Composable
fun WuppStatusesScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val data = repo.data
    val statuses = data.statuses.values.sortedByDescending { it.timestamp }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("真实状态", onBack = { store.goBack() })
        if (statuses.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(40.dp))
                DsEmptyState("status", "还没有收到真实状态", "连接 WhatsApp 后，其他人发布的状态会通过 STATUS_UPSERT 事件到达。当前版本只同步和查看状态，不通过协议桥代发状态。")
                DsButton("查看连接", { store.navigate(Screen.Link) }, kind = ButtonKind.Soft, icon = "link")
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("真实状态 · ${statuses.size} 条 · 点按查看并回复", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 4.dp)) }
                items(statuses, key = { it.id }) { s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(c.surface)
                            .border(1.dp, c.line, RoundedCornerShape(15.dp))
                            .pressClickable(scaleDown = 0.99f, onClick = { store.navigate(Screen.WuppStatusView(s.id)) })
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusAvatar(if (s.isFromMe) data.selfJid.ifBlank { s.senderJid } else s.senderJid, s.senderName, 46.dp)
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (s.isFromMe) "我（${s.senderName}）" else s.senderName, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                if (!s.viewed && !s.isFromMe) { Spacer(Modifier.width(6.dp)); Box(Modifier.size(8.dp).clip(CircleShape).background(c.accent)) }
                            }
                            Text(
                                s.text.ifBlank { s.caption }.ifBlank { "[${statusKindLabel(s.msgType)}]" },
                                color = c.text2, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                            Text("${wuppTime(s.timestamp)} · ${statusKindLabel(s.msgType)}" + if (s.mediaStatus == "READY" || s.mediaPath.isNotBlank()) " · 已缓存" else "", color = c.text3, fontSize = 10.5.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                        AppIcon("chevron", size = 20.dp, tint = c.text3)
                    }
                }
            }
        }
    }
}

@Composable
fun WuppStatusViewerScreen(store: ChatDeskStore, statusId: String) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val manager = remember(context) { WuppBridgeManager.get(context) }
    val data = repo.data
    val status = data.statuses[statusId]
    var reply by rememberSaveable(statusId) { mutableStateOf("") }
    LaunchedEffect(statusId) { if (status != null) manager.markStatusViewed(status) }
    if (status == null) {
        Column(Modifier.fillMaxSize().background(c.bg)) {
            DsTopBar("状态", onBack = { store.goBack() })
            DsEmptyState("status", "找不到这条状态", "它可能已被删除或清理。")
        }
        return
    }
    val file = status.mediaPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isFile }
    val bitmap = remember(status.mediaPath, file?.length()) {
        if (status.msgType.uppercase() == "IMAGE" && file != null) runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull() else null
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF07110D))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 18.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusAvatar(if (status.isFromMe) data.selfJid.ifBlank { status.senderJid } else status.senderJid, status.senderName, 42.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (status.isFromMe) "我（${status.senderName}）" else status.senderName, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${wuppTime(status.timestamp)} · ${statusKindLabel(status.msgType)}", color = Color.White.copy(alpha = .62f), fontSize = 11.5.sp)
                }
                TextButton({ store.goBack() }) { Text("关闭", color = Color.White.copy(alpha = .86f), fontSize = 13.sp) }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                when {
                    bitmap != null -> Image(bitmap, contentDescription = "状态图片", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp).clip(RoundedCornerShape(16.dp)))
                    file != null -> Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .10f)).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon(if (status.msgType.uppercase() in setOf("VIDEO")) "camera" else "doc", size = 28.dp, tint = Color.White)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(status.fileName.ifBlank { statusKindLabel(status.msgType) }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("${formatStatusBytes(file.length())} · 已下载到本机", color = Color.White.copy(alpha = .64f), fontSize = 12.sp)
                        }
                    }
                    status.msgType.uppercase() != "TEXT" -> {
                        AppIcon("download", size = 46.dp, tint = Color.White.copy(alpha = .72f))
                        Spacer(Modifier.height(10.dp))
                        Text(status.caption.ifBlank { status.text }.ifBlank { "[${statusKindLabel(status.msgType)}]" }, color = Color.White, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        when (status.mediaStatus.uppercase()) {
                            "DOWNLOADING" -> Text("正在下载媒体…", color = Color.White.copy(alpha = .72f), fontSize = 13.sp)
                            "FAILED" -> {
                                Text("下载失败：${status.mediaError.take(140)}", color = Color(0xFFFFB4AB), fontSize = 12.sp, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(6.dp))
                                DsButton("重试下载", { manager.requestStatusDownload(status) }, kind = ButtonKind.Soft, icon = "download", small = true)
                            }
                            else -> DsButton("下载状态媒体", { manager.requestStatusDownload(status) }, kind = ButtonKind.Soft, icon = "download", small = true)
                        }
                    }
                    else -> Text(status.text.ifBlank { status.caption }, color = Color.White, fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                if (status.msgType.uppercase() != "TEXT" && (bitmap != null || file != null) && status.caption.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(status.caption, color = Color.White, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
                if (status.reactions.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(status.reactions.values.joinToString(" "), fontSize = 22.sp, color = Color.White)
                }
            }
            if (!status.isFromMe) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("回应", color = Color.White.copy(alpha = .62f), fontSize = 12.sp)
                    for (emoji in listOf("👍", "❤️", "😂", "😮", "😢", "🙏")) {
                        Box(Modifier.size(40.dp).pressClickable(scaleDown = 0.86f, onClick = { manager.reactToStatus(status, emoji) }), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 23.sp) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    OutlinedTextField(
                        value = reply, onValueChange = { reply = it }, modifier = Modifier.weight(1f),
                        placeholder = { Text("回复这条状态…") }, maxLines = 3, shape = RoundedCornerShape(22.dp),
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp)
                    )
                    Spacer(Modifier.width(6.dp))
                    DsButton("回复", {
                        val text = reply.trim()
                        if (text.isNotEmpty()) { manager.replyToStatus(status, text); reply = "" }
                    }, kind = ButtonKind.Primary, icon = "send", small = true, enabled = reply.isNotBlank() && manager.state.phase == "connected")
                }
                if (manager.state.phase != "connected") Text("尚未连接 WhatsApp，不能回复或发送状态反应。", color = Color.White.copy(alpha = .58f), fontSize = 11.5.sp, modifier = Modifier.padding(top = 5.dp))
            } else {
                Text("这是本账号发出的状态；回复与反应由其他人发起。", color = Color.White.copy(alpha = .58f), fontSize = 12.sp)
            }
        }
    }
}

private fun formatStatusBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(java.util.Locale.ROOT, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
