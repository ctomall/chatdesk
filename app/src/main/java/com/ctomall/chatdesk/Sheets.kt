package com.ctomall.chatdesk

import android.content.ClipData
import android.content.Intent
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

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
                SheetKind.NewSession -> ChatDeskNewSessionSheet(store)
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
        SheetKind.Link -> SimpleSheet("链接", "没有需要打开的链接。本机会话不会访问外部链接。")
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
    var adding by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    Column {
        SheetHeader(
            if (forCall) "发起新通话" else "新建会话",
            if (forCall) "选择联系人打开系统拨号器，或新建联系人。" else "选择联系人开始本机记录，或新建本机联系人。"
        )
        if (!forCall) {
            StarterRow("megaphone", "新建推广", "向顾客介绍你的业务") { store.navigate(Screen.Feature("promo")) }
            StarterRow("list", "新建列表", "按业务场景整理联系人与群组") { store.navigate(Screen.SettingsDetail("lists")) }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Spacer(Modifier.height(8.dp))
        }
        Text("联系人", color = c.text2, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 5.dp))
        if (contacts.isEmpty()) {
            DsEmptyState("person", "还没有联系人", "新建本机联系人后，即可开始记录或拨号。")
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
                        Text(chat.phone?.takeIf { it.isNotBlank() } ?: "未填写号码", color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 1.dp))
                    }
                    if (forCall) AppIcon("call", size = 22.dp, tint = c.accentInk) else AppIcon("chevron", size = 21.dp, tint = c.text3)
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        DsButton(if (adding) "取消添加" else "新建本机联系人", { adding = !adding }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = if (adding) "close" else "user-plus")
        if (adding) {
            Spacer(Modifier.height(10.dp))
            DsTextArea(newName, { newName = it }, "姓名", minHeight = 54)
            Spacer(Modifier.height(8.dp))
            DsTextArea(newPhone, { newPhone = it }, "电话号码（可选）", minHeight = 54)
            Spacer(Modifier.height(8.dp))
            DsButton("保存联系人", {
                val id = store.addLocalContact(newName, newPhone)
                if (id == null) {
                    store.showToast("至少填写姓名或电话号码")
                } else {
                    newName = ""; newPhone = ""; adding = false
                    if (!forCall) store.openChat(id) else store.showToast("联系人已保存在本机")
                }
            }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "check")
        }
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
    SheetHeader("添加内容", "通过系统选择器选择文件并交给其他应用分享，不会上传到 ChatDesk。")
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SheetOption("photo", "图片", "选择设备上的图片并分享") {
            if (chatId != null) store.openSheet(SheetKind.PhotoPicker, chatId)
        }
        SheetOption("doc", "文件", "选择文档或其他文件分享") {
            if (chatId != null) store.openSheet(SheetKind.PhotoPicker, chatId)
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
    val context = LocalContext.current
    fun share(uri: android.net.Uri) {
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = context.contentResolver.getType(uri) ?: "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("附件", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "选择接收应用"))
        }.onFailure { store.showToast("无法打开分享面板") }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { share(uri); store.dismissTransientOverlays() }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { share(uri); store.dismissTransientOverlays() }
    }
    SheetHeader("附件分享", "选择设备上的图片或文件，交给其他应用处理。文件不会被上传。")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DsButton("选择图片并分享", { runCatching { pickImage.launch(arrayOf("image/*")) }.onFailure { store.showToast("无法打开文件选择器") } }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "image")
        DsButton("选择文件并分享", { runCatching { pickFile.launch(arrayOf("*/*")) }.onFailure { store.showToast("无法打开文件选择器") } }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "paperclip")
        Text("文件只在目标应用中打开；此操作不会自动向联系人发送消息，也不会保存聊天附件。", color = c.text3, fontSize = 12.sp, lineHeight = 18.sp)
    }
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
    SheetHeader("数字键盘", "输入号码后交给系统拨号器，由你确认拨出。")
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
        Text("本应用不会直接拨出电话，也不会录音或读取通话记录", color = c.text3, fontSize = 11.5.sp)
    }
}

@Composable
private fun ScheduleSheet(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    fun openCalendar(start: Long) {
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
            putExtra(CalendarContract.Events.TITLE, "回电提醒")
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 15 * 60_000L)
            putExtra(CalendarContract.Events.DESCRIPTION, "由 ChatDesk 发起，请选择日历并保存；本应用不自动写入提醒。")
        }
        runCatching { context.startActivity(intent) }.onSuccess { store.dismissTransientOverlays() }.onFailure { store.showToast("未找到可编辑日程的日历应用") }
    }
    SheetHeader("安排回电", "选择时间后打开系统日历编辑页面。是否保存及通知由日历应用决定。")
    val soon = System.currentTimeMillis() + 15 * 60_000L
    val tonight = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 18); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis
    val morning = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 30); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    listOf(Triple("15 分钟后", "今天稍后回电", soon), Triple("今天 18:00", "下班前跟进", tonight), Triple("明天 09:30", "晨间跟进", morning)).forEach { (time, note, start) ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(15.dp)).background(c.surface)
                .border(1.dp, c.line, RoundedCornerShape(15.dp))
                .pressClickable(scaleDown = 0.987f, onClick = { openCalendar(start) })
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
    Text("系统日历保存后才会产生提醒。ChatDesk 不会在后台创建日程。", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(top = 9.dp))
}

@Composable
private fun FavoritesSheet(store: ChatDeskStore) {
    val c = dsColors
    SheetHeader("特别关注", "特别关注的联系人。")
    val chats = store.data.chats.filter { it.favorite && it.kind == "contact" }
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
                        Text(chat.phone?.takeIf { it.isNotBlank() } ?: "特别关注", color = c.text2, fontSize = 12.5.sp)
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
    DsButton("管理特别关注", { store.switchTab(TabId.Chats) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "heart")
}

@Composable
private fun CallSearchSheet(store: ChatDeskStore) {
    val c = dsColors
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim().lowercase()
    val results = if (q.isEmpty()) emptyList() else store.data.chats.filter { chat ->
        chat.kind != "self" && (chat.name.lowercase().contains(q) || (chat.phone ?: "").lowercase().contains(q))
    }
    SheetHeader("搜索通话", "按联系人或号码搜索，然后打开系统拨号器。")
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
                    Text(chat.phone?.takeIf { it.isNotBlank() } ?: "未填写号码", color = c.text2, fontSize = 12.5.sp)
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
    val context = LocalContext.current
    val bridge = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    val bridgeConnected = bridge.state.phase == "connected" && bridge.state.connected
    val profile = bridge.profileUi
    var pushName by rememberSaveable { mutableStateOf("") }
    var aboutText by rememberSaveable { mutableStateOf("") }
    SheetHeader("个人资料")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        DsAvatar("ink", initials = "C", size = 86.dp)
        Spacer(Modifier.height(10.dp))
        Text("本机用户", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("数据保存在此设备 · 无需登录", color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DsChip("本机模式", background = c.accentSoft, foreground = c.accentInk)
            DsChip("Android")
        }
    }
    Spacer(Modifier.height(14.dp))
    Text("WhatsApp 资料（真实后端）", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    Text("通过 whatsapp-rust 更新本人账号的推送名称与文本个性签名。输入框不会读取当前值，也不会修改上方本机资料。", color = c.text2, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 3.dp, bottom = 8.dp))
    DsTextArea(pushName, { pushName = it }, "输入新的 WhatsApp 推送名称", minHeight = 54)
    Spacer(Modifier.height(6.dp))
    DsButton(
        if (profile.pushNamePending) "正在提交推送名称…" else "更新 WhatsApp 推送名称",
        { bridge.setPushName(pushName) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "person",
        enabled = bridgeConnected && !profile.pushNamePending && pushName.isNotBlank()
    )
    if (profile.pushNameMessage.isNotBlank()) {
        Text(profile.pushNameMessage, color = if (profile.pushNameOk == false) c.danger else c.text2, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 5.dp))
    }
    Spacer(Modifier.height(10.dp))
    DsTextArea(aboutText, { aboutText = it }, "输入新的个性签名；留空提交将清除", minHeight = 54)
    Spacer(Modifier.height(6.dp))
    DsButton(
        if (profile.aboutPending) "正在提交个性签名…" else ChatDeskProfilePolicy.aboutActionLabel(aboutText),
        { bridge.setAboutText(aboutText) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "info",
        enabled = bridgeConnected && !profile.aboutPending
    )
    if (profile.aboutMessage.isNotBlank()) {
        Text(profile.aboutMessage, color = if (profile.aboutOk == false) c.danger else c.text2, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 5.dp))
    }
    if (!bridgeConnected) {
        Text("连接 WhatsApp 后才能提交这些资料；本机资料不受影响。", color = c.text3, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))
    }
    Spacer(Modifier.height(14.dp))
    DsSettingsRow("info", "关于 ChatDesk", "v${BuildConfig.VERSION_NAME} · 本机工作台", { store.navigate(Screen.About) })
    Spacer(Modifier.height(9.dp))
    DsButton("管理账户", { store.dismissTransientOverlays(); store.navigate(Screen.Settings) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "settings")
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
    SheetHeader("设备配对", "当前版本不提供登录二维码，也不会生成不可扫描的假二维码。")
    DsEmptyState("qr", "尚未连接设备配对服务", "这个页面保留用于后续接入官方账号和设备管理。")
                DsInfo("本机可用能力", "可以新建本机联系人、记录文字、管理常用语和近况。WhatsApp 聊天使用 ChatDesk 自有 Rust 协议桥；从聊天页“＋”可搜索已有会话、输入手机号发起私聊，或新建只保存在本机的记录。")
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
