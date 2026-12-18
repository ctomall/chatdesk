package com.ctomall.chatdesk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetLayer(store: ChatDeskStore, updateController: UpdateController) {
    val sheet = store.sheet ?: return
    val c = dsColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { store.dismissTransientOverlays() },
        sheetState = sheetState,
        containerColor = c.surfaceElev,
        contentColor = c.text,
        shape = RoundedCornerShape(topStart = 27.dp, topEnd = 27.dp),
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = if (c.isDark) .62f else .30f),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 7.dp).width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong))
        }
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
                .padding(horizontal = 20.dp).padding(bottom = 26.dp)
        ) {
            when (sheet.kind) {
                SheetKind.NewChat -> ContactPickerSheet(store, forCall = false)
                SheetKind.CallPicker -> ContactPickerSheet(store, forCall = true)
                SheetKind.Attach -> AttachSheet(store, sheet.chatId)
                SheetKind.QuickReplies -> QuickRepliesSheet(store, sheet.chatId)
                SheetKind.PhotoPicker -> PhotoPickerSheet(store, sheet.chatId)
                SheetKind.Emoji -> EmojiSheet(store, sheet.chatId)
                SheetKind.Dialer -> DialerSheet(store)
                SheetKind.Schedule -> ScheduleSheet(store)
                SheetKind.Favorites -> FavoritesSheet(store)
                SheetKind.CallSearch -> CallSearchSheet(store)
                SheetKind.SettingsSearch -> SettingsSearchSheet(store)
                SheetKind.ChatSearch -> ChatSearchSheet(store, sheet.chatId)
                SheetKind.StatusComposer -> StatusComposerSheet(store)
                SheetKind.Profile -> ProfileSheet(store)
                SheetKind.Qr -> QrSheet(store)
                SheetKind.Link -> SimpleSheet("链接", "没有需要在本地打开的链接。所有演示都在 ChatDesk 内完成。")
            }
        }
    }
}

@Composable
private fun SheetHeader(title: String, subtitle: String? = null) {
    Text(
        title, color = dsColors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp, modifier = Modifier.padding(bottom = 3.dp)
    )
    if (subtitle != null) {
        Text(subtitle, color = dsColors.text2, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(bottom = 13.dp))
    } else {
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SimpleSheet(title: String, body: String) {
    SheetHeader(title)
    Text(body, color = dsColors.text2, fontSize = 14.sp, lineHeight = 22.sp)
}

@Composable
private fun ContactPickerSheet(store: ChatDeskStore, forCall: Boolean) {
    val c = dsColors
    val contacts = store.data.chats.filter { it.kind == "contact" }
    Column {
        SheetHeader(
            if (forCall) "发起新通话" else "新建会话",
            if (forCall) "选择联系人开始一次本地模拟通话。" else "选择一个操作，或直接打开联系人开始聊天。"
        )
        if (!forCall) {
            StarterRow("users", "新建群组", "最多添加 1,024 位成员") {
                store.dismissTransientOverlays()
                store.showToast("群组创建在完整版中提供")
            }
            StarterRow("megaphone", "新建推广", "向顾客介绍你的业务") { store.navigate(Screen.Feature("promo")) }
            StarterRow("list", "新建列表", "按业务场景整理联系人与群组") { store.navigate(Screen.SettingsDetail("lists")) }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Spacer(Modifier.height(8.dp))
        }
        Text("联系人", color = c.text2, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 5.dp))
        if (contacts.isEmpty()) {
            DsEmptyState("person", "还没有联系人", "在联系人资料中点击“添加到联系人”。")
        } else {
            contacts.forEach { chat ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .pressClickable(scaleDown = 0.99f, onClick = {
                            store.dismissTransientOverlays()
                            if (forCall) store.startCall(chat.toCallTarget()) else store.openChat(chat.id)
                        }).padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DsAvatar(chat.avatar, chat.initials, chat.name, chat.icon, size = 44.dp, online = chat.online)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(chat.name, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(chat.phone ?: "示例联系人", color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 1.dp))
                    }
                    if (forCall) AppIcon("call", size = 22.dp, tint = c.accentInk) else AppIcon("chevron", size = 21.dp, tint = c.text3)
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        DsButton("添加新联系人", { store.dismissTransientOverlays(); store.showToast("联系人编辑在完整版中提供") }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "user-plus")
    }
}

@Composable
private fun StarterRow(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    val c = dsColors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).pressClickable(scaleDown = 0.985f, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
            AppIcon(icon, size = 22.dp, tint = c.accentInk)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 1.dp))
        }
        AppIcon("chevron", size = 21.dp, tint = c.text3)
    }
}

@Composable
private fun AttachSheet(store: ChatDeskStore, chatId: String?) {
    val c = dsColors
    SheetHeader("添加附件", "图片、位置与表情使用本地示例，不会访问设备相册或麦克风。")
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SheetOption("photo", "照片和视频", "选择一张示例图片") {
            if (chatId != null) store.openSheet(SheetKind.PhotoPicker, chatId)
        }
        SheetOption("camera", "相机", "此演示不请求相机权限") { store.dismissTransientOverlays(); store.showToast("相机入口为占位") }
        SheetOption("doc", "文档", "发送本地演示文档") { store.dismissTransientOverlays(); store.showToast("文档发送在完整版中提供") }
        SheetOption("pin", "位置", "发送示例位置") {
            if (chatId != null) { store.dismissTransientOverlays(); store.sendLocation(chatId) }
        }
    }
}

@Composable
private fun SheetOption(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    val c = dsColors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressClickable(scaleDown = 0.99f, onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(c.field), contentAlignment = Alignment.Center) {
            AppIcon(icon, size = 22.dp, tint = c.text)
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

@Composable
private fun QuickRepliesSheet(store: ChatDeskStore, chatId: String?) {
    val c = dsColors
    SheetHeader("快速回复", "点击一条快速回复，将其填入当前输入框。")
    store.data.settings.quickReplies.forEach { reply ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(15.dp))
                .background(c.surface).border(1.dp, c.line, RoundedCornerShape(15.dp))
                .pressClickable(scaleDown = 0.987f, onClick = {
                    store.dismissTransientOverlays()
                    if (chatId != null) store.setDraft(chatId, reply) else store.showToast("请先打开一个会话")
                }).padding(horizontal = 13.dp, vertical = 12.dp)
        ) {
            AppIcon("bolt", size = 17.dp, tint = c.accentInk)
            Spacer(Modifier.width(9.dp))
            Text(reply, color = c.text, fontSize = 14.5.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
        }
    }
    if (store.data.settings.quickReplies.isEmpty()) {
        DsEmptyState("bolt", "还没有快速回复", "到工具 → 快速回复中添加常用消息。")
    }
    Spacer(Modifier.height(13.dp))
    DsButton("管理快速回复", { store.navigate(Screen.Feature("quickReplies")) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "settings")
}

@Composable
private fun PhotoPickerSheet(store: ChatDeskStore, chatId: String?) {
    val c = dsColors
    SheetHeader("选择照片", "四张本地渐变示例图，不读取设备相册，也不会上传。")
    val variants = listOf("g1" to "晨雾蓝", "g2" to "日落橘", "g3" to "松林绿", "g4" to "紫藤灰")
    variants.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (variant, label) ->
                Column(
                    Modifier.weight(1f).padding(vertical = 5.dp).clip(RoundedCornerShape(17.dp))
                        .background(c.surface).border(1.dp, c.line, RoundedCornerShape(17.dp))
                        .pressClickable(scaleDown = 0.98f, onClick = {
                            if (chatId != null) { store.dismissTransientOverlays(); store.sendImage(chatId, variant) }
                        }).padding(6.dp)
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(photoGradient(variant))),
                        contentAlignment = Alignment.Center
                    ) { AppIcon("image", size = 30.dp, tint = Color.White.copy(alpha = .9f)) }
                    Text(label, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, top = 7.dp, bottom = 3.dp))
                }
            }
        }
    }
    Text("发送后会先显示“已发送”，随后演示送达/已读状态。", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun EmojiSheet(store: ChatDeskStore, chatId: String?) {
    val c = dsColors
    SheetHeader("表情", "点一下即可追加到输入框。")
    val emojis = listOf(
        "😊", "😂", "🥰", "😍", "😘", "😎", "🤝", "👏",
        "🙏", "👍", "👌", "💯", "🔥", "✨", "🎉", "🌿",
        "☕", "🍰", "🌅", "🌙", "📍", "📷", "📦", "💬",
        "❤️", "💚", "💙", "💜", "🤔", "🙌", "👀", "🌟"
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        emojis.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { emoji ->
                    Box(
                        Modifier.size(50.dp).clip(CircleShape)
                            .pressClickable(scaleDown = 0.88f, onClick = {
                                store.dismissTransientOverlays()
                                if (chatId != null) store.appendDraft(chatId, emoji)
                            }),
                        contentAlignment = Alignment.Center
                    ) { Text(emoji, fontSize = 26.sp) }
                }
            }
        }
    }
}

@Composable
private fun DialerSheet(store: ChatDeskStore) {
    val c = dsColors
    var number by rememberSaveable { mutableStateOf("") }
    SheetHeader("数字键盘", "本地模拟拨号，不会拨打真实电话。")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            number.ifEmpty { "输入电话号码" },
            color = if (number.isEmpty()) c.text3 else c.text,
            fontSize = if (number.isEmpty()) 24.sp else 30.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = if (number.isEmpty()) 0.sp else 1.2.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("*", "0", "#"))
        keys.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                row.forEach { key ->
                    Box(
                        Modifier.size(68.dp).padding(4.dp).clip(CircleShape).background(c.field)
                            .pressClickable(scaleDown = 0.88f, onClick = {
                                if (number.length < 18) number += key
                            }),
                        contentAlignment = Alignment.Center
                    ) { Text(key, color = c.text, fontSize = 25.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DsIconButton("backspace", "删除最后一位", { number = number.dropLast(1) }, tint = c.text2)
            Spacer(Modifier.width(16.dp))
            Box(
                Modifier.size(66.dp).clip(CircleShape).background(if (number.length >= 3) c.accent else c.surface2)
                    .pressClickable(scaleDown = 0.9f, onClick = {
                        if (number.length < 3) {
                            store.showToast("请输入至少 3 位数字")
                        } else {
                            val target = CallTarget(name = number, phone = number, avatar = "blue", icon = "person")
                            store.dismissTransientOverlays()
                            store.startCall(target)
                        }
                    }),
                contentAlignment = Alignment.Center
            ) { AppIcon("call", size = 30.dp, tint = if (number.length >= 3) c.onAccent else c.text3) }
            Spacer(Modifier.width(16.dp))
            Box(Modifier.size(48.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text("数字键盘仅用于演示，不会请求电话权限", color = c.text3, fontSize = 11.5.sp)
    }
}

@Composable
private fun ScheduleSheet(store: ChatDeskStore) {
    val c = dsColors
    SheetHeader("安排通话", "为联系人安排一次稍后的通话提醒。")
    listOf("15 分钟后" to "今天稍后回电", "今天 18:00" to "下班前跟进", "明天 09:30" to "晨间跟进").forEach { (time, note) ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(15.dp)).background(c.surface)
                .border(1.dp, c.line, RoundedCornerShape(15.dp))
                .pressClickable(scaleDown = 0.987f, onClick = { store.dismissTransientOverlays(); store.showToast("已安排「$time」（演示）") })
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
                AppIcon("clock", size = 20.dp, tint = c.accentInk)
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(time, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(note, color = c.text2, fontSize = 12.5.sp)
            }
            AppIcon("chevron", size = 20.dp, tint = c.text3)
        }
    }
    Text("演示版不会创建系统日历事件，也不会发送提醒。", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(top = 9.dp))
}

@Composable
private fun FavoritesSheet(store: ChatDeskStore) {
    val c = dsColors
    SheetHeader("特别关注", "特别关注的联系人。")
    val chats = store.data.settings.favorites.mapNotNull { store.chat(it) }
    if (chats.isEmpty()) {
        DsEmptyState("heart", "还没有特别关注的联系人", "在联系人资料或聊天中管理特别关注。")
    } else {
        chats.forEach { chat ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).pressClickable(scaleDown = 0.99f, onClick = { store.openContact(chat.id) }).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DsAvatar(chat.avatar, chat.initials, chat.name, chat.icon, size = 46.dp, online = chat.online)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(chat.name, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (chat.online) "在线 · 示例状态" else "特别关注", color = c.text2, fontSize = 12.5.sp)
                    }
                }
                DsIconButton("call", "呼叫 ${chat.name}", {
                    store.dismissTransientOverlays()
                    store.startCall(chat.toCallTarget())
                })
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    DsButton("管理特别关注", { store.dismissTransientOverlays(); store.showToast("特别关注管理在完整版中提供") }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "heart")
}

@Composable
private fun CallSearchSheet(store: ChatDeskStore) {
    val c = dsColors
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim().lowercase()
    val results = if (q.isEmpty()) emptyList() else store.data.chats.filter { chat ->
        chat.kind != "self" && (chat.name.lowercase().contains(q) || (chat.phone ?: "").lowercase().contains(q))
    }
    SheetHeader("搜索通话", "按联系人或号码搜索，然后开始模拟通话。")
    DsSearchField(query, { query = it }, placeholder = "搜索联系人或号码")
    Spacer(Modifier.height(9.dp))
    if (q.isEmpty()) {
        Text("输入姓名或电话号码开始搜索。", color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
    } else if (results.isEmpty()) {
        DsEmptyState("search", "没有找到联系人", "可以尝试输入姓名或号码中的几个字符。")
    } else {
        results.forEach { chat ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .pressClickable(scaleDown = 0.99f, onClick = {
                        store.dismissTransientOverlays()
                        store.startCall(chat.toCallTarget())
                    }).padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DsAvatar(chat.avatar, chat.initials, chat.name, chat.icon, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(chat.name, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(chat.phone ?: "示例号码", color = c.text2, fontSize = 12.5.sp)
                }
                AppIcon("call", size = 21.dp, tint = c.accentInk)
            }
        }
    }
}

private fun openSettingTarget(store: ChatDeskStore, key: String) {
    when (key) {
        "update" -> store.navigate(Screen.Update)
        "about" -> store.navigate(Screen.About)
        else -> store.navigate(Screen.SettingsDetail(key))
    }
}

@Composable
private fun SettingsSearchSheet(store: ChatDeskStore) {
    val c = dsColors
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim().lowercase()
    val results = if (q.isEmpty()) emptyList() else SETTINGS_ITEMS.filter {
        it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
    }
    SheetHeader("搜索设置", "查找设置项，例如“主题”“通知”或“隐私”。")
    DsSearchField(query, { query = it }, placeholder = "搜索设置")
    Spacer(Modifier.height(7.dp))
    if (q.isEmpty()) {
        Text("输入关键词开始搜索。", color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
    } else if (results.isEmpty()) {
        DsEmptyState("search", "没有匹配的设置", "试试“主题”“通知”“隐私”或“在线更新”。")
    } else {
        results.forEach { spec ->
            DsSettingsRow(spec.icon, spec.title, spec.subtitle, onClick = { openSettingTarget(store, spec.key) })
        }
    }
}

@Composable
private fun ChatSearchSheet(store: ChatDeskStore, chatId: String?) {
    val c = dsColors
    val chat = chatId?.let { store.chat(it) }
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim().lowercase()
    val results = if (q.isEmpty() || chat == null) emptyList() else store.messages(chat.id).filter {
        it.text.lowercase().contains(q) || (it.sender ?: "").lowercase().contains(q)
    }
    SheetHeader("搜索聊天", if (chat != null) "在 ${chat.name} 中查找消息" else "没有打开会话")
    DsSearchField(query, { query = it }, placeholder = "搜索消息")
    Spacer(Modifier.height(7.dp))
    if (q.isEmpty()) {
        Text("输入关键词开始搜索。", color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
    } else if (results.isEmpty()) {
        DsEmptyState("search", "没有找到消息", "换一个关键词试试。")
    } else {
        results.forEach { message ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp))
                    .background(c.surface).border(1.dp, c.line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (message.from == "me") "我" else (message.sender ?: chat?.name ?: "对方"), color = c.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(message.time, color = c.text3, fontSize = 10.5.sp)
                }
                Text(message.text.ifBlank { if (message.type == "image") "[图片]" else "[位置]" }, color = c.text, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun StatusComposerSheet(store: ChatDeskStore) {
    val c = dsColors
    var text by rememberSaveable { mutableStateOf("") }
    var bg by rememberSaveable { mutableStateOf("mint") }
    SheetHeader("发布近况", "文字近况只会保存在这台设备，不会上传到服务器，也不会请求相机或相册权限。")
    Box(
        Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(storyGradient(bg)))
    ) {
        Box(Modifier.fillMaxWidth().height(85.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .42f)))))
        Box(Modifier.fillMaxSize().padding(bottom = 20.dp), contentAlignment = Alignment.Center) {
            Text(
                text.trim().take(2).ifEmpty { "C" }, color = Color.White.copy(alpha = .88f),
                fontSize = 50.sp, fontWeight = FontWeight.Bold
            )
        }
        Text(
            text.trim().ifEmpty { "你的文字会显示在这里" }, color = Color.White,
            fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 3,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)
        )
    }
    Spacer(Modifier.height(11.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("mint" to "薄荷", "sunset" to "日落", "forest" to "森林", "ocean" to "海洋", "lilac" to "紫藤", "sand" to "沙丘", "night" to "夜空").forEach { (value, label) ->
            val active = bg == value
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).border(if (active) 3.dp else 1.dp, if (active) c.accent else c.lineStrong, CircleShape)
                        .padding(3.dp).clip(CircleShape).background(Brush.linearGradient(storyGradient(value)))
                        .pressClickable(scaleDown = 0.88f, onClick = { bg = value }),
                    contentAlignment = Alignment.Center
                ) { if (active) AppIcon("check", size = 17.dp, tint = Color.White) }
                Text(label, color = if (active) c.text else c.text2, fontSize = 10.5.sp, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    DsTextArea(text, { if (it.length <= 120) text = it }, "写下此刻的想法…", minHeight = 84)
    Text("${text.length}/120", color = c.text3, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
    Spacer(Modifier.height(8.dp))
    DsButton("发布近况", {
        if (text.trim().isEmpty()) {
            store.showToast("先写点近况文字")
        } else {
            store.dismissTransientOverlays()
            store.publishStatus(text, bg)
        }
    }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "sparkle")
}

@Composable
private fun ProfileSheet(store: ChatDeskStore) {
    val c = dsColors
    SheetHeader("个人资料")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        DsAvatar("ink", initials = "C", size = 86.dp)
        Spacer(Modifier.height(10.dp))
        Text("Ctomall", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("ChatDesk 本地仓账户 · @ctomall", color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DsChip("本地演示账户", background = c.accentSoft, foreground = c.accentInk)
            DsChip("Android")
        }
    }
    Spacer(Modifier.height(12.dp))
    DsSettingsRow("person", "编辑名称", "Ctomall", { store.dismissTransientOverlays(); store.showToast("资料编辑在完整版中提供") })
    DsSettingsRow("info", "关于 ChatDesk", "v${BuildConfig.VERSION_NAME} · 本地演示版", { store.navigate(Screen.About) })
    Spacer(Modifier.height(9.dp))
    DsButton("管理账户", { store.dismissTransientOverlays(); store.showToast("账户管理在正式版中提供") }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "settings")
}

private fun qrPattern(): Array<BooleanArray> {
    val n = 25
    val m = Array(n) { BooleanArray(n) }
    fun finder(top: Int, left: Int) {
        for (r in 0 until 7) for (c in 0 until 7) {
            val ring = r == 0 || r == 6 || c == 0 || c == 6
            val center = r in 2..4 && c in 2..4
            m[top + r][left + c] = ring || center
        }
        for (r in -1..7) for (c in -1..7) {
            val rr = top + r; val cc = left + c
            if (rr in 0 until n && cc in 0 until n && !(r in 0..6 && c in 0..6)) m[rr][cc] = false
        }
    }
    finder(0, 0); finder(0, n - 7); finder(n - 7, 0)
    for (r in 0 until n) for (c in 0 until n) {
        val inFinder = (r < 8 && c < 8) || (r < 8 && c >= n - 8) || (r >= n - 8 && c < 8)
        val inLogo = r in 9..15 && c in 9..15
        if (!inFinder && !inLogo) {
            val bit = ((r * 7 + c * 11 + r * c * 3 + 5) % 13) < 6
            m[r][c] = bit
        }
    }
    return m
}

@Composable
private fun QrSheet(store: ChatDeskStore) {
    val c = dsColors
    val matrix = remember { qrPattern() }
    SheetHeader("二维码", "仅用于展示占位。这不是 WhatsApp 登录二维码，也不包含任何真实凭据。")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(218.dp).clip(RoundedCornerShape(18.dp)).background(Color.White).padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cell = size.width / 25f
                for (r in 0 until 25) for (col in 0 until 25) if (matrix[r][col]) {
                    drawRect(Color(0xFF151713), Offset(col * cell, r * cell), Size(cell + .2f, cell + .2f))
                }
                drawRect(Color(0xFF0B7558), Offset(9 * cell, 9 * cell), Size(7 * cell, 7 * cell))
                drawCircle(Color.White, radius = cell * 2.25f, center = Offset(12.5f * cell, 12.5f * cell))
                drawRect(Color(0xFF0B7558), Offset(11.6f * cell, 11.6f * cell), Size(1.8f * cell, 1.8f * cell))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("本地演示 · 不可扫描", color = c.text3, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(12.dp))
    DsInfo("正式版的设备配对", "管理员在内部后台生成一次性二维码（120 秒有效、单次使用）；员工用公司账号登录的 App 扫码后绑定的是内部设备会话。可在后台随时撤销。")
    Spacer(Modifier.height(12.dp))
    DsButton("刷新二维码", { store.showToast("已刷新本地占位码") }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "refresh")
}

@Composable
private fun DsInfo(title: String, body: String) {
    val c = dsColors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(16.dp)).padding(13.dp)
    ) {
        Text(title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(body, color = c.text2, fontSize = 12.5.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

