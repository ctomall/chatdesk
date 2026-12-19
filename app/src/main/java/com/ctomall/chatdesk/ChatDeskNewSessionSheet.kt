package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * v4.31 new-conversation sheet. Uses the existing bottom-sheet layout, colors, typography and row/button
 * components. It keeps two explicit destinations: an existing/verified WhatsApp chat, and a local-only record.
 */
@Composable
fun ChatDeskNewSessionSheet(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val manager = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    val connected = manager.state.phase == "connected" && manager.state.connected
    val inProgress = manager.state.phase in setOf("starting", "connecting", "requestingCode", "pairing")
    var query by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var requestId by rememberSaveable { mutableStateOf("") }
    var localError by remember { mutableStateOf("") }
    val resolution = manager.contactResolution
    val active = resolution?.takeIf { requestId.isNotBlank() && it.requestId == requestId }
    DisposableEffect(Unit) {
        onDispose { manager.clearContactResolution() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text("新建会话", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.padding(bottom = 3.dp))
        Text("发 WhatsApp 消息，或只在本机记录。两种记录不会混在一起。", color = c.text2, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(bottom = 12.dp))

        Text("发 WhatsApp 消息", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (connected) "搜索已有会话或已同步联系人，也可以输入带国家码的手机号发起私聊。" else "连接你的 WhatsApp 账号后，可搜索已有会话或输入手机号发起私聊。",
            color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
        )
        when {
            connected -> {
                OutlinedTextField(
                    query, {
                        query = it
                    }, Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索已有会话或已同步联系人") }, singleLine = true, shape = RoundedCornerShape(14.dp),
                    leadingIcon = { AppIcon("search", size = 19.dp, tint = c.text3) }
                )
                val candidates = ChatDeskNewChatPolicy.candidates(manager.cache, query)
                if (candidates.isEmpty()) {
                    Text(
                        if (query.isBlank()) "还没有已有 WhatsApp 会话，可在下方用手机号发起私聊。" else "没有匹配的已有会话或已同步联系人。可用下方手机号发起私聊。",
                        color = c.text3, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    Column(Modifier.padding(top = 6.dp)) {
                        candidates.forEach { candidate ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .pressClickable(scaleDown = 0.99f, onClick = {
                                        store.dismissTransientOverlays()
                                        store.navigate(Screen.Conversation(ConversationTarget.WhatsApp(candidate.jid)))
                                    }).padding(horizontal = 2.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DsAvatar("blue", candidate.name.take(2).uppercase(), candidate.name, if (candidate.isGroup) "users" else "person", size = 38.dp)
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(candidate.name, color = c.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(candidate.subtitle, color = c.text2, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                AppIcon("chevron", size = 19.dp, tint = c.text3)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("或用手机号发起私聊", color = c.text2, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Text("请包含国家码，例如 +86。按号码核验后再确认聊天对象。", color = c.text3, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
                OutlinedTextField(
                    phone,
                    {
                        phone = it
                        localError = ""
                        if (requestId.isNotBlank()) {
                            requestId = ""
                            manager.clearContactResolution()
                        }
                    },
                    Modifier.fillMaxWidth(), placeholder = { Text(ChatDeskNewChatPolicy.PHONE_HINT) },
                    singleLine = true, shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                Spacer(Modifier.height(8.dp))
                val verifying = active?.status == "verifying"
                DsButton(
                    "核验号码", {
                        val normalized = ChatDeskNewChatPolicy.normalizePhone(phone)
                        if (normalized == null) {
                            localError = "请输入带国家码的手机号（7–15 位数字，不能以 0 开头），例如 +8613800000000"
                            requestId = ""
                            manager.clearContactResolution()
                        } else {
                            localError = ""
                            val id = "verify-${System.currentTimeMillis()}"
                            requestId = id
                            manager.resolvePhone(id, phone)
                        }
                    }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "search", enabled = phone.isNotBlank() && !verifying
                )
                if (localError.isNotBlank()) {
                    Text(localError, color = c.danger, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 7.dp))
                }
                if (active != null && localError.isBlank()) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(c.field).padding(12.dp)
                    ) {
                        when (active.status) {
                            "verifying" -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(16.dp), color = c.accentInk, strokeWidth = 2.dp)
                                Spacer(Modifier.width(9.dp))
                                Text("正在向 WhatsApp 核验号码…", color = c.text, fontSize = 13.sp)
                            }
                            "registered" -> {
                                Text("已确认的 WhatsApp 用户", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(ChatDeskNewChatPolicy.displayPhone(active.phone), color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                                Text("尚未发送任何消息。进入聊天后可先写草稿，点发送才会发出。", color = c.text3, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 5.dp))
                                Spacer(Modifier.height(8.dp))
                                DsButton("开始聊天", {
                                    val jid = manager.openVerifiedChat(active)
                                    if (jid == null) {
                                        localError = "连接状态已变化，请重新核验号码"
                                    } else {
                                        store.dismissTransientOverlays()
                                        store.navigate(Screen.Conversation(ConversationTarget.WhatsApp(jid)))
                                    }
                                }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "chat")
                            }
                            "offline" -> {
                                Text(active.message.ifBlank { "尚未连接 WhatsApp，请先连接后再核验号码" }, color = c.danger, fontSize = 12.5.sp, lineHeight = 18.sp)
                                Spacer(Modifier.height(7.dp))
                                DsButton("去连接 WhatsApp", {
                                    store.dismissTransientOverlays()
                                    store.navigate(Screen.Link)
                                }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "link")
                            }
                            "not_registered" -> Text(
                                active.message.ifBlank { "未找到该号码的 WhatsApp 账号，请检查国家码和号码" },
                                color = c.danger, fontSize = 12.5.sp, lineHeight = 18.sp
                            )
                            "invalid" -> Text(active.message.ifBlank { "号码格式无效，请检查后重试" }, color = c.danger, fontSize = 12.5.sp, lineHeight = 18.sp)
                            else -> Text(active.message.ifBlank { "号码核验失败，请稍后重试" }, color = c.danger, fontSize = 12.5.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }
            inProgress -> {
                Text(manager.state.message.ifBlank { "正在连接 WhatsApp…" }, color = c.text2, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                DsButton("查看连接状态", {
                    store.dismissTransientOverlays()
                    store.navigate(Screen.Link)
                }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "link")
            }
            else -> {
                Text("尚未连接。连接后才能核验号码或发送消息；本机记录不受影响。", color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(8.dp))
                DsButton("去连接 WhatsApp", {
                    store.dismissTransientOverlays()
                    store.navigate(Screen.Link)
                }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "link")
            }
        }

        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Spacer(Modifier.height(12.dp))
        Text("仅记在本机", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text("新建本机联系人与记录，只保存在这台设备，不会发送给任何人。", color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        DsButton("新建本机记录", {
            store.openSheet(SheetKind.NewChat)
        }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "user-plus")
    }
}
