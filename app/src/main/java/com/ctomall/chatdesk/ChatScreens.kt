package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
private fun Modifier.chatDots(c: DsColors): Modifier = this.drawBehind {
    val step = 28.dp.toPx()
    val dot = 1.dp.toPx()
    val color = if (c.isDark) c.text.copy(alpha = .055f) else Color(0xFF786F59).copy(alpha = .11f)
    var y = 10.dp.toPx()
    var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) 8.dp.toPx() else 26.dp.toPx()
        while (x < size.width) {
            drawCircle(color = color, radius = dot, center = Offset(x, y))
            x += 46.dp.toPx()
        }
        y += step
        row++
    }
}

@Composable
fun ChatDetailScreen(store: ChatDeskStore, chatId: String) {
    val chat = store.chat(chatId)
    val c = dsColors
    if (chat == null) {
        Column(Modifier.fillMaxSize().background(c.bg)) {
            DsTopBar("会话不存在", onBack = { store.goBack() })
            DsEmptyState("chat", "找不到这个会话", "它可能在重置演示数据时被移除了。")
        }
        return
    }
    val messages = store.messages(chatId)
    val listState = rememberLazyListState()
    val totalItems = 1 + (if (chat.risk) 1 else 0) + messages.size
    LaunchedEffect(chatId, messages.size) {
        delay(60)
        if (totalItems > 0) listState.animateScrollToItem(totalItems - 1)
    }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        ChatHeader(store, chat)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().background(c.chatBg).chatDots(c),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp)
        ) {
            item(key = "day") {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(c.dayChip).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(store.dayLabel(chatId), color = c.text2, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (chat.risk) item(key = "safety") { SafetyCard(store, chat) }
            items(messages, key = { it.id }) { message -> MessageBubble(store, chat, message) }
            if (messages.isEmpty()) {
                item { DsEmptyState("chat", "发条消息打个招呼吧", "这是本地演示版，不会发送到真实网络。") }
            }
        }
        if (chat.blocked) {
            BlockedBar(store, chat)
        } else {
            Composer(store, chat)
        }
    }
}

@Composable
private fun ChatHeader(store: ChatDeskStore, chat: Chat) {
    val c = dsColors
    val statusLine = when (chat.kind) {
        "community" -> "社群 · ${chat.subtitle ?: "General"}"
        "group" -> "群组 · 点击查看资料"
        "business" -> "业务账户 · 点击查看资料"
        "self" -> "你 · 灵感与备忘"
        else -> if (chat.online) "在线" else "点击查看资料"
    }
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(start = 4.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DsIconButton("back", "返回", { store.goBack() })
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .pressClickable(scaleDown = 0.992f, onClick = { store.openContact(chat.id) })
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DsAvatar(chat.avatar, chat.initials, chat.name, chat.icon, size = 38.dp, online = chat.online)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(chat.name, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (chat.muted) {
                            Spacer(Modifier.width(4.dp))
                            AppIcon("bell-off", size = 14.dp, tint = c.text2)
                        }
                    }
                    Text(statusLine, color = c.text2, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (chat.kind != "self") {
                DsIconButton("video", "呼叫 ${chat.name}", { store.startCall(chat.toCallTarget()) }, size = 40.dp, iconSize = 24.dp)
                DsIconButton("more", "会话选项", { store.openMenu(MenuKind.Chat, chat.id) }, size = 40.dp, iconSize = 24.dp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}

@Composable
private fun SafetyCard(store: ChatDeskStore, chat: Chat) {
    val c = dsColors
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp))
            .background(c.surface).border(1.dp, c.warnLine, RoundedCornerShape(16.dp)).padding(12.dp)
    ) {
        Box(Modifier.size(31.dp).clip(RoundedCornerShape(10.dp)).background(c.warnBg), contentAlignment = Alignment.Center) {
            AppIcon("warning", size = 19.dp, tint = c.warnInk)
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text("留意可疑的账号验证消息", color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                "商业账户并不等于官方认证。平台不会通过普通聊天要求你点击外链验证账号，请勿提供验证码或密码。",
                color = c.text2, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                DsTextButton(if (chat.reported) "已举报" else "举报", { store.openDialog(DialogKind.Report, chat.id) }, fontSize = 12)
                DsTextButton(
                    if (chat.blocked) "已拉黑" else "拉黑",
                    { store.openDialog(DialogKind.Block, chat.id) },
                    color = c.danger, fontSize = 12
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(store: ChatDeskStore, chat: Chat, message: Message) {
    val c = dsColors
    val mine = message.from == "me"
    Row(
        Modifier.fillMaxWidth().padding(vertical = 1.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
    ) {
        if (message.type == "image") {
            val shape = RoundedCornerShape(17.dp, 17.dp, if (mine) 4.dp else 17.dp, if (mine) 17.dp else 4.dp)
            Column(
                Modifier.widthIn(max = 248.dp).shadow(1.dp, shape, clip = false).clip(shape)
                    .background(if (mine) c.bubbleMe else c.bubbleThem).padding(4.dp).padding(bottom = 2.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(photoGradient(message.variant ?: "g1"))),
                    contentAlignment = Alignment.Center
                ) { AppIcon("image", size = 40.dp, tint = Color.White.copy(alpha = .92f)) }
                Row(
                    Modifier.fillMaxWidth().padding(start = 7.dp, end = 4.dp, top = 7.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(message.text.ifBlank { "图片" }, color = if (mine) c.bubbleMeInk else c.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    MessageMeta(message, mine)
                }
            }
        } else if (message.type == "location") {
            val shape = RoundedCornerShape(17.dp, 17.dp, if (mine) 4.dp else 17.dp, if (mine) 17.dp else 4.dp)
            Column(
                Modifier.width(270.dp).shadow(1.dp, shape, clip = false).clip(shape)
                    .background(if (mine) c.bubbleMe else c.bubbleThem).padding(4.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFDBE6D5), Color(0xFFAFC5AE), Color(0xFF7E9C86)))),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val road = Color.White.copy(alpha = .65f)
                        drawLine(road, Offset(0f, size.height * .30f), Offset(size.width, size.height * .05f), strokeWidth = 7.dp.toPx())
                        drawLine(road, Offset(size.width * .22f, 0f), Offset(size.width * .55f, size.height), strokeWidth = 5.dp.toPx())
                        drawLine(Color.Black.copy(alpha = .05f), Offset(0f, size.height * .60f), Offset(size.width, size.height * .82f), strokeWidth = 1.dp.toPx())
                    }
                    Box(
                        Modifier.size(36.dp).background(c.accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { AppIcon("pin", size = 20.dp, tint = c.onAccent) }
                }
                Text(message.title ?: "共享位置", color = if (mine) c.bubbleMeInk else c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 7.dp, end = 7.dp, top = 8.dp))
                Text(message.subtitle.orEmpty(), color = if (mine) c.bubbleMeInk.copy(alpha = .72f) else c.text2, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                Row(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 2.dp, top = 2.dp), horizontalArrangement = Arrangement.End) {
                    MessageMeta(message, mine)
                }
            }
        } else {
            val shape = RoundedCornerShape(17.dp, 17.dp, if (mine) 4.dp else 17.dp, if (mine) 17.dp else 4.dp)
            val bubbleBg = if (mine) c.bubbleMe else c.bubbleThem
            val textColor = if (mine) c.bubbleMeInk else c.text
            Column(
                Modifier.widthIn(max = 300.dp).shadow(1.dp, shape, clip = false).clip(shape)
                    .background(bubbleBg)
            ) {
                Column(Modifier.padding(start = 11.dp, end = 11.dp, top = 8.dp)) {
                    if (!mine && (chat.kind == "group" || chat.kind == "community") && message.sender != null) {
                        Text(message.sender, color = c.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
                    }
                    Text(message.text, color = textColor, fontSize = if (message.riskAction != null) 14.sp else 15.sp, lineHeight = if (message.riskAction != null) 22.2.sp else 21.9.sp)
                    if (message.riskAction != null) {
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
                                .pressClickable(scaleDown = 0.97f, onClick = { store.openDialog(DialogKind.Risk) })
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon("external", size = 17.dp, tint = c.accentInk)
                            Spacer(Modifier.width(6.dp))
                            Text(message.riskAction, color = c.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 11.dp, end = 8.dp, bottom = 5.dp, top = 2.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) { MessageMeta(message, mine) }
            }
        }
    }
}

@Composable
private fun MessageMeta(message: Message, mine: Boolean) {
    val c = dsColors
    val metaColor = if (mine) c.bubbleMeInk.copy(alpha = .58f) else c.text3
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(message.time, color = metaColor, fontSize = 10.sp, maxLines = 1, modifier = Modifier.padding(end = 3.dp))
        if (mine) {
            val status = message.status ?: "sent"
            AppIcon(
                if (status == "sent") "check" else "doublecheck",
                size = 15.dp,
                tint = if (status == "read") c.check else metaColor
            )
        }
    }
}

@Composable
private fun BlockedBar(store: ChatDeskStore, chat: Chat) {
    val c = dsColors
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            AppIcon("block", size = 18.dp, tint = c.text2)
            Spacer(Modifier.width(8.dp))
            Text("你已拉黑 ${chat.name}", color = c.text2, fontSize = 13.sp)
            DsTextButton("解除拉黑", { store.unblockChat(chat.id) }, color = c.danger, fontSize = 13)
        }
    }
}

@Composable
private fun Composer(store: ChatDeskStore, chat: Chat) {
    val c = dsColors
    val draft = store.draft(chat.id)
    val focus = LocalFocusManager.current
    val send = {
        if (draft.isNotBlank()) {
            store.sendText(chat.id, draft)
            focus.clearFocus()
        } else {
            store.showToast("语音消息在演示版中未启用，可直接输入文字")
        }
    }
    Row(
        Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 8.dp, vertical = 6.dp).padding(bottom = 2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(24.dp))
                .background(c.surface).border(1.dp, c.line, RoundedCornerShape(24.dp))
                .padding(start = 3.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            DsIconButton("smile", "表情", { store.openSheet(SheetKind.Emoji, chat.id) }, size = 38.dp, iconSize = 23.dp, tint = c.text2)
            Box(Modifier.weight(1f).heightIn(min = 36.dp, max = 112.dp).padding(vertical = 5.dp)) {
                if (draft.isEmpty()) {
                    Text(if (chat.kind == "self") "给自己发消息" else "消息", color = c.text3, fontSize = 15.5.sp, modifier = Modifier.padding(top = 2.dp))
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { store.setDraft(chat.id, it) },
                    textStyle = TextStyle(color = c.text, fontSize = 15.5.sp, lineHeight = 21.sp),
                    cursorBrush = SolidColor(c.accentInk),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = if (draft.contains('\n')) ImeAction.Default else ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            DsIconButton("paperclip", "添加附件", { store.openSheet(SheetKind.Attach, chat.id) }, size = 38.dp, iconSize = 23.dp, tint = c.text2)
            DsIconButton("camera", "相机", { store.showToast("相机入口为占位") }, size = 38.dp, iconSize = 23.dp, tint = c.text2)
        }
        Spacer(Modifier.width(5.dp))
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(c.fab)
                .pressClickable(scaleDown = 0.9f, onClick = send)
                .semantics { contentDescription = if (draft.isNotBlank()) "发送消息" else "语音消息" },
            contentAlignment = Alignment.Center
        ) {
            AppIcon(if (draft.isNotBlank()) "send" else "mic", size = 23.dp, tint = c.fabInk)
        }
    }
}

@Composable
fun ContactScreen(store: ChatDeskStore, chatId: String) {
    val chat = store.chat(chatId)
    val c = dsColors
    val clipboard = LocalClipboardManager.current
    if (chat == null) {
        Column(Modifier.fillMaxSize().background(c.bg)) {
            DsTopBar("资料", onBack = { store.goBack() })
            DsEmptyState("person", "找不到联系人资料", "只有示例中的联系人才可查看资料。")
        }
        return
    }
    val isBiz = chat.kind == "business"
    val role = when (chat.kind) {
        "business" -> "业务账户"
        "group" -> "群组"
        "community" -> "社群"
        "self" -> "你自己"
        else -> "联系人"
    }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(
            title = "", onBack = { store.goBack() },
            actions = {
                if (chat.kind != "self") DsIconButton("more", "资料选项", { store.openMenu(MenuKind.Contact, chat.id) })
            }
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                DsAvatar(chat.avatar, chat.initials, chat.name, chat.icon, size = 104.dp, online = chat.online)
                Spacer(Modifier.height(12.dp))
                Text(chat.name, color = c.text, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp, textAlign = TextAlign.Center)
                Text(chat.phone ?: if (chat.kind == "group" || chat.kind == "community") "本地演示群组" else "演示联系人", color = c.text2, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    DsChip(role)
                    if (chat.risk) DsChip("风险示例", background = c.dangerSoft, foreground = c.danger)
                    if (chat.inContacts) DsChip("已添加为联系人", background = c.accentSoft, foreground = c.accentInk)
                }
                Row(Modifier.padding(top = 17.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    RoundAction("share", "分享") {
                        val summary = chat.name + (chat.phone?.let { " · $it" } ?: "") + "（ChatDesk 演示）"
                        clipboard.setText(AnnotatedString(summary))
                        store.showToast("名片摘要已复制（演示）")
                    }
                    RoundAction("search", "搜索") { store.openSheet(SheetKind.ChatSearch, chat.id) }
                }
            }
            if (isBiz || chat.risk) {
                Row(
                    Modifier.padding(horizontal = 18.dp).fillMaxWidth().clip(RoundedCornerShape(17.dp))
                        .background(c.surface).border(1.dp, if (chat.risk) c.warnLine else c.line, RoundedCornerShape(17.dp)).padding(12.dp)
                ) {
                    AppIcon(if (chat.risk) "warning" else "info", size = 23.dp, tint = if (chat.risk) c.warnInk else c.text2)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(if (chat.risk) "可疑的验证请求" else "业务账户", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (chat.risk) "这条消息以“账号异常”为由要求完成验证。真实产品应明确警示并阻止点击外链；本演示中点击“开始验证”只会显示风险说明。"
                            else "此账户使用 ChatDesk Business。商业账户并不等同于官方认证，请留意可疑的验证请求。",
                            color = c.text2, fontSize = 12.5.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            ContactActionRow("list", "添加到列表") { store.showToast("列表与备注编辑在完整版中提供") }
            ContactActionRow("pencil", "添加备注") { store.showToast("备注编辑在完整版中提供") }
            ContactActionRow(if (chat.inContacts) "check" else "user-plus", if (chat.inContacts) "从联系人中移除" else "添加到联系人") { store.toggleContact(chat.id) }
            ContactActionRow("bell", "通知") { store.showToast("通知设置仅作演示") }
            ContactActionRow("image", "影音内容可见度") { store.showToast("影音内容可见度仅作演示") }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon("lock", size = 23.dp, tint = c.text2)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("聊天锁定", color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
                    Text("在这台设备上锁定并隐藏此聊天。", color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
                }
                DsSwitch(chat.locked, { store.toggleLock(chat.id) }, label = "聊天锁定")
            }
            Text("没有共同群组", color = c.text3, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 9.dp))
            ContactActionRow("users", "与 ${chat.name} 建立群组") { store.showToast("群组创建在完整版中提供") }
            ContactActionRow("user-plus", "添加到群组") { store.showToast("群组管理在完整版中提供") }
            Spacer(Modifier.height(4.dp))
            ContactActionRow("block", if (isBiz) "拉黑商家" else "拉黑联系人", danger = true) { store.openDialog(DialogKind.Block, chat.id) }
            ContactActionRow("flag", if (isBiz) "举报商家" else "举报", danger = true) { store.openDialog(DialogKind.Report, chat.id) }
            if (chat.blocked) {
                DsButton("解除拉黑", { store.unblockChat(chat.id) }, Modifier.fillMaxWidth().padding(horizontal = 18.dp), kind = ButtonKind.Soft)
            }
            Text("以上操作只会修改本地演示状态", color = c.text3, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}

@Composable
private fun RoundAction(icon: String, label: String, onClick: () -> Unit) {
    val c = dsColors
    Column(
        Modifier.width(76.dp).pressClickable(scaleDown = 0.94f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
            AppIcon(icon, size = 22.dp, tint = c.text)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = c.text2, fontSize = 12.sp)
    }
}

@Composable
private fun ContactActionRow(icon: String, label: String, danger: Boolean = false, onClick: () -> Unit) {
    DsActionRow(icon, label, onClick = onClick, danger = danger)
}

@Composable
fun DsTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minHeight: Int = 84
) {
    val c = dsColors
    Box(
        modifier = modifier.fillMaxWidth().heightIn(min = minHeight.dp).clip(RoundedCornerShape(14.dp))
            .background(c.field).border(1.dp, c.lineStrong, RoundedCornerShape(14.dp)).padding(horizontal = 13.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) Text(placeholder, color = c.text2, fontSize = 15.sp)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(color = c.text, fontSize = 15.sp, lineHeight = 22.sp),
            cursorBrush = SolidColor(c.accentInk),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
