package com.ctomall.chatdesk

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(store: ChatDeskStore, updateController: UpdateController) {
    val c = dsColors
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(
            title = "设置", onBack = { store.goBack() },
            actions = { DsIconButton("search", "搜索设置", { store.openSheet(SheetKind.SettingsSearch) }) }
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 26.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .pressClickable(scaleDown = 0.992f, onClick = { store.openSheet(SheetKind.Profile) })
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DsAvatar("ink", initials = "C", size = 58.dp)
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text("本机用户", color = c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text("数据保存在这台设备 · 无需登录", color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                    DsIconButton("qr", "连接 WhatsApp", { store.navigate(Screen.Link) })
                    DsIconButton("plus", "添加账户", { store.showToast("本机模式无需多账户") })
                }
            }
            items(SETTINGS_ITEMS, key = { it.key }) { spec ->
                val subtitle = when (spec.key) {
                    "update" -> if (updateController.hasUpdate) "发现新版本 v${updateController.state.latest?.versionName.orEmpty()}" else "当前 v${BuildConfig.VERSION_NAME} · 从 GitHub Releases 检查"
                    "about" -> "ChatDesk v${BuildConfig.VERSION_NAME} · 本机工作台"
                    else -> spec.subtitle
                }
                DsSettingsRow(spec.icon, spec.title, subtitle, onClick = {
                    when (spec.key) {
                        "update" -> store.navigate(Screen.Update)
                        "about" -> store.navigate(Screen.About)
                        else -> store.navigate(Screen.SettingsDetail(spec.key))
                    }
                })
            }
            item {
                Text(
                    "ChatDesk v${BuildConfig.VERSION_NAME} · 所有设置仅保存在这台设备",
                    color = c.text3, fontSize = 11.5.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 15.dp)
                )
            }
        }
    }
}

@Composable
private fun DsInfoNote(title: String, body: String, modifier: Modifier = Modifier) {
    val c = dsColors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(15.dp)
    ) {
        if (title.isNotBlank()) {
            Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
        }
        Text(body, color = c.text2, fontSize = 13.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun CenteredIcon(icon: String, background: Color = dsColors.accentSoft, tint: Color = dsColors.accentInk) {
    Box(Modifier.size(62.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        AppIcon(icon, size = 30.dp, tint = tint)
    }
}

@Composable
fun SettingsDetailScreen(store: ChatDeskStore, key: String) {
    val c = dsColors
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(title = settingsTitle(key), onBack = { store.goBack() })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(top = 6.dp, bottom = 28.dp)
        ) {
            when (key) {
                "devices" -> DevicesDetail(store)
                "account" -> AccountDetail(store)
                "privacy" -> PrivacyDetail(store)
                "lists" -> ListsDetail(store)
                "chats" -> ChatsSettingsDetail(store)
                "activity" -> ActivityDetail(store)
                "notifications" -> NotificationsDetail(store)
                "storage" -> StorageDetail(store)
                "social" -> SocialDetail(store)
                else -> DsInfoNote("设置", "此页面尚未提供更多内容。", Modifier.padding(top = 10.dp))
            }
        }
    }
}

@Composable
private fun DevicesDetail(store: ChatDeskStore) {
    if (BuildConfig.BUILD_TYPE == "bridge") {
        BridgeCard({ store.navigate(Screen.Link) })
        return
    }
    val c = dsColors
    if (BuildConfig.BUILD_TYPE == "release") {
        BridgeCard({ store.navigate(Screen.Link) })
        Spacer(Modifier.height(12.dp))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
        CenteredIcon("device")
        Spacer(Modifier.height(12.dp))
        Text("已关联的设备", color = c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("在这台设备上继续使用 ChatDesk", color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
    }
    Spacer(Modifier.height(20.dp))
    DsCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
                AppIcon("device", size = 22.dp, tint = c.accentInk)
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text("当前设备", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text("Android · 本机模式 · 当前版本 ${BuildConfig.VERSION_NAME}", color = c.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            DsChip("当前设备", background = c.accentSoft, foreground = c.accentInk)
        }
    }
    Spacer(Modifier.height(11.dp))
    DsInfoNote("关于设备关联", "ChatDesk 本机工作台不需要登录。上方“连接 WhatsApp”使用 ChatDesk 自有 Rust 协议桥（基于 whatsapp-rust），把你本人已登录的 WhatsApp 账号关联为独立伴随设备；配对需要手机的官方 WhatsApp 确认。已支持连接/配对、文本/图片/语音/文件/视频/贴纸、位置、联系人名片、投票与回执，以及群组、联系人资料/标签/头像、真实隐私设置、引用/星标/清空删除、消失消息、链接预览与 WhatsApp 状态；语音/视频通话单独立项暂未接入，目录与语音输入按约定不做。具体入口见工具 → 功能与用法。")
    Spacer(Modifier.height(14.dp))
    DsButton("账户与隐私", { store.navigate(Screen.SettingsDetail("account")) }, Modifier.fillMaxWidth(), kind = ButtonKind.Ghost, icon = "key")
}

@Composable
private fun AccountDetail(store: ChatDeskStore) {
    val c = dsColors
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        DsInfoNote("本地账户", "这里管理的是 ChatDesk 本机工作台资料（联系人、记录、偏好），只保存在这台设备，不会上传服务器。若要关联或更新本人 WhatsApp 账号资料，请到「已关联的设备」连接自有 Rust 协议桥；或在「个人资料」的 WhatsApp 资料区提交推送名称/个性签名。")
        Spacer(Modifier.height(12.dp))
        DsSettingsRow("person", "个人资料", "本机用户", { store.openSheet(SheetKind.Profile) })
        Spacer(Modifier.height(6.dp))
        DsInfoNote("隐私提示", "更换号码、安全通知与两步验证需要先接入账户服务。当前不会提交或同步这些信息。", Modifier.padding(top = 8.dp))
    }
}

private fun privacyLabel(value: String?): String = when (value) {
    "all" -> "所有人"
    "contacts" -> "我的联系人"
    "none" -> "无人"
    "contact_blacklist" -> "我的联系人（除外名单）"
    "match_last_seen" -> "与最后上线一致"
    "known" -> "已知联系人"
    "off" -> "关闭"
    "on_standard" -> "标准"
    else -> value?.ifBlank { "未返回" } ?: "未返回"
}

internal fun ephemeralLabel(seconds: Int): String = when (seconds) {
    0 -> "关闭"
    86400 -> "24 小时"
    604800 -> "7 天"
    7776000 -> "90 天"
    else -> "$seconds 秒"
}

@Composable
private fun PrivacyDetail(store: ChatDeskStore) {
    val s = store.data.settings
    val c = dsColors
    val context = LocalContext.current
    val manager = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    LaunchedEffect(manager.state.connected) { if (manager.state.connected) manager.refreshPrivacy() }
    var showDefaultEphemeral by remember { mutableStateOf(false) }
    var privacyEdit by remember { mutableStateOf<String?>(null) }
    DsCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column {
            DsSwitchRow("已读回执（本机偏好）", "仅保存本机工作台偏好；不会更改 WhatsApp 的已读回执设置", s.readReceipts, { checked -> store.updateSettings { it.copy(readReceipts = checked) } })
            Box(Modifier.fillMaxWidth().height(1.dp).background(dsColors.line))
            DsSwitchRow("在线状态（本机偏好）", "仅保存本机工作台偏好；不会提交到 WhatsApp", s.onlinePresence, { checked -> store.updateSettings { it.copy(onlinePresence = checked) } })
        }
    }
    Spacer(Modifier.height(14.dp))
    DsSectionHeading("WhatsApp 隐私（真实账号设置）", modifier = Modifier.padding(start = 0.dp, end = 0.dp, top = 4.dp, bottom = 5.dp))
    val wp = manager.whatsappPrivacy
    if (!manager.state.connected) {
        Text("尚未连接 WhatsApp，真实隐私设置未读取。", color = c.text2, fontSize = 13.sp)
    } else {
        val readPending = "readreceipts" in manager.pendingPrivacy
        val onlinePending = "online" in manager.pendingPrivacy
        val waiting = wp == null
        DsCard(Modifier.fillMaxWidth()) {
            Column {
                DsSwitchRow(
                    "已读回执（WhatsApp）",
                    when { waiting -> "正在读取 WhatsApp 隐私设置…"; readPending -> "等待 WhatsApp 确认…"; else -> "真实写入 WhatsApp 账号：${privacyLabel(wp?.readReceipts)}" },
                    wp?.readReceipts == "all",
                    { checked -> if (wp != null && !readPending) manager.setPrivacy("readreceipts", if (checked) "all" else "none") }
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(dsColors.line))
                DsSwitchRow(
                    "显示在线状态（WhatsApp）",
                    when { waiting -> "正在读取 WhatsApp 隐私设置…"; onlinePending -> "等待 WhatsApp 确认…"; else -> "真实写入 WhatsApp 账号：${if (wp?.online == "all") "显示在线" else "与最后上线一致"}" },
                    wp?.online == "all",
                    { checked -> if (wp != null && !onlinePending) manager.setPrivacy("online", if (checked) "all" else "match_last_seen") }
                )
            }
        }
        if (wp != null) {
            DsCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column {
                    DsActionRow("clock", "最后上线时间", privacyLabel(wp.lastSeen)) { privacyEdit = "last" }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(dsColors.line))
                    DsActionRow("person", "头像可见范围", privacyLabel(wp.profile)) { privacyEdit = "profile" }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(dsColors.line))
                    DsActionRow("pencil", "个人简介可见范围", privacyLabel(wp.status)) { privacyEdit = "status" }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(dsColors.line))
                    DsActionRow("users", "谁可以拉我入群", privacyLabel(wp.groupAdd)) { privacyEdit = "groupadd" }
                }
            }
        }
        Row(Modifier.padding(top = 2.dp)) {
            DsTextButton(if (waiting) "读取中…" else "刷新 WhatsApp 隐私", { manager.refreshPrivacy() }, color = c.accentInk, fontSize = 12)
        }
        Spacer(Modifier.height(8.dp))
        val defaultPending = "__default__" in manager.pendingEphemeral
        val linkPending = "__linkpreviews__" in manager.pendingEphemeral
        DsCard(Modifier.fillMaxWidth()) {
            Column {
                DsActionRow(
                    "clock", "新聊天默认消失消息",
                    when {
                        defaultPending -> "等待 WhatsApp 确认…"
                        manager.defaultEphemeralSeconds != null -> "已确认：${ephemeralLabel(manager.defaultEphemeralSeconds!!)} · 点按更改"
                        else -> "未读取当前值 · 点按设置"
                    }
                ) { showDefaultEphemeral = true }
                Box(Modifier.fillMaxWidth().height(1.dp).background(dsColors.line))
                DsSwitchRow(
                    "关闭链接预览（WhatsApp）",
                    when {
                        linkPending -> "等待 WhatsApp 确认…"
                        manager.linkPreviewsDisabled == null -> "上游无读取接口 · 切换即提交"
                        manager.linkPreviewsDisabled == true -> "已关闭链接预览"
                        else -> "已开启链接预览"
                    },
                    manager.linkPreviewsDisabled == true,
                    { checked -> if (!linkPending) manager.setLinkPreviewsDisabled(checked) }
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    DsInfoNote("WhatsApp 隐私与拉黑", "上方第一组仅是本机工作台偏好，不会提交到 WhatsApp；第二组「WhatsApp 隐私（真实账号设置）」会真实读写你的 WhatsApp 账号隐私设置（成功回执后才更新显示）。真实聊天已读/播放回执也遵循该账号设置。联系人拉黑在资料页执行真实拉黑/解除。")
    Spacer(Modifier.height(6.dp))
    DsActionRow("block", "已在本机拉黑的联系人", "${store.data.chats.count { it.blocked }} 个 · 在联系人资料页可标记/解除") { store.showToast("共 ${store.data.chats.count { it.blocked }} 个本机拉黑标记") }
    if (showDefaultEphemeral) AlertDialog(
        onDismissRequest = { showDefaultEphemeral = false },
        title = { Text("新聊天默认消失消息") },
        text = {
            Column {
                Text("选择后向 WhatsApp 提交账号默认值；成功回执后显示确认。", color = c.text2, fontSize = 12.5.sp)
                Spacer(Modifier.height(8.dp))
                for (seconds in listOf(0, 86400, 604800, 7776000)) {
                    Text(
                        ephemeralLabel(seconds) + if (seconds == 0) "（不自动删除）" else "",
                        color = c.text, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().pressClickable(scaleDown = 0.98f, onClick = {
                            showDefaultEphemeral = false
                            manager.setDefaultEphemeral(seconds)
                        }).padding(vertical = 9.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton({ showDefaultEphemeral = false }) { Text("取消") } }
    )
    val editing = privacyEdit
    if (editing != null) {
        val title = when (editing) {
            "last" -> "最后上线时间"
            "profile" -> "头像可见范围"
            "status" -> "个人简介可见范围"
            else -> "谁可以拉我入群"
        }
        val optionLabel = if (editing == "groupadd") {
            mapOf("all" to "所有人", "contacts" to "我的联系人", "contact_blacklist" to "我的联系人（除外名单）", "none" to "无人")
        } else {
            mapOf("all" to "所有人", "contacts" to "我的联系人", "contact_blacklist" to "我的联系人（除外名单）", "none" to "无人")
        }
        val pending = editing in manager.pendingPrivacy
        AlertDialog(
            onDismissRequest = { privacyEdit = null },
            title = { Text(title) },
            text = {
                Column {
                    Text("真实写入 WhatsApp 账号隐私设置；成功回执后自动重读并更新显示。", color = c.text2, fontSize = 12.5.sp)
                    Spacer(Modifier.height(8.dp))
                    if (pending) Text("等待 WhatsApp 确认…", color = c.text3, fontSize = 12.sp)
                    for ((value, label) in optionLabel) {
                        val current = when (editing) {
                            "last" -> manager.whatsappPrivacy?.lastSeen
                            "profile" -> manager.whatsappPrivacy?.profile
                            "status" -> manager.whatsappPrivacy?.status
                            else -> manager.whatsappPrivacy?.groupAdd
                        }
                        Text(
                            label + if (value == current) "  ✓" else "", color = c.text, fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().pressClickable(enabled = !pending && manager.state.connected, scaleDown = 0.98f, onClick = {
                                privacyEdit = null
                                manager.setPrivacy(editing, value)
                            }).padding(vertical = 9.dp)
                        )
                    }
                    Text("contact_blacklist 表示对「除外名单」中的人不可见；编辑除外名单的 UI 暂未提供。", color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
                }
            },
            confirmButton = { TextButton({ privacyEdit = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun ListsDetail(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val manager = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    LaunchedEffect(manager.state.connected) { if (manager.state.connected) manager.refreshLabels() }
    Column(Modifier.fillMaxWidth()) {
        DsInfoNote("管理列表", "这里的列表是 WhatsApp 的 Labels，由自有协议桥从账号 app-state 同步；未返回时如实显示空态。给会话添加/移除列表，请到联系人资料页“添加到列表”。")
        Spacer(Modifier.height(9.dp))
        DsButton("刷新列表", { manager.refreshLabels() }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "refresh")
        Spacer(Modifier.height(12.dp))
        if (!manager.state.connected) {
            Text("尚未连接 WhatsApp，列表未读取。", color = c.text2, fontSize = 13.sp)
        } else if (manager.labels.isEmpty()) {
            DsEmptyState("list", "还没有 WhatsApp 列表", "连接后可在联系人资料页“添加到列表”新建。")
        }
        manager.labels.forEach { label ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label.name, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                val pending = "delete|${label.id}|" in manager.pendingLabelActions
                DsTextButton(if (pending) "删除中…" else "删除", {
                    if (manager.state.connected) manager.labelAction("delete", label.id)
                }, color = c.danger, fontSize = 12)
            }
        }
        Spacer(Modifier.height(12.dp))
        DsButton("返回聊天", { store.switchTab(TabId.Chats) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "chat")
    }
}

@Composable
private fun ChatsSettingsDetail(store: ChatDeskStore) {
    val c = dsColors
    DsSectionHeading("外观", modifier = Modifier.padding(start = 0.dp, end = 0.dp, top = 8.dp, bottom = 5.dp))
    val themes = listOf(
        Triple("light", "浅色", "明亮的背景与深色文字"),
        Triple("dark", "深色", "低光环境下更舒适"),
        Triple("system", "跟随系统", "随设备的深浅色自动切换")
    )
    themes.forEach { (value, title, desc) ->
        val active = store.data.settings.theme == value
        Row(
            Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(17.dp))
                .background(if (active) c.accentSoft else c.surface)
                .border(if (active) 2.dp else 1.dp, if (active) c.accentInk else c.line, RoundedCornerShape(17.dp))
                .pressClickable(scaleDown = 0.985f, onClick = { store.setTheme(value) })
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThemePreview(value)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(desc, color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
            }
            if (active) {
                Box(Modifier.size(23.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                    AppIcon("check", size = 16.dp, tint = c.onAccent)
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    DsInfoNote("全局交互动效", "按压回弹与着色、开关滑块拉伸、搜索聚焦光晕、页面交叉淡入和 Toast 进出场使用统一的 DsMotion 动效 token；动画时长遵循系统 animator 缩放，关闭动画时立即完成过渡。")
    Spacer(Modifier.height(8.dp))
    DsInfoNote("主题保存", "外观会立即应用并保存在本机。")
    Spacer(Modifier.height(8.dp))
    DsActionRow("refresh", "清除本机数据", "删除本机联系人、记录、近况和设置", onClick = { store.openDialog(DialogKind.ClearData) })
}

@Composable
private fun ThemePreview(value: String) {
    val c = dsColors
    val colors = when (value) {
        "dark" -> listOf(Color(0xFF111411), Color(0xFF3A5948))
        "system" -> listOf(Color(0xFFF7F5EF), Color(0xFF242922))
        else -> listOf(Color(0xFFF8F8F3), Color(0xFFCBE6D8))
    }
    Box(
        Modifier.size(width = 44.dp, height = 52.dp).clip(RoundedCornerShape(11.dp))
            .background(Brush.verticalGradient(colors)).border(1.dp, c.line, RoundedCornerShape(11.dp))
    ) {
        Box(Modifier.align(Alignment.BottomStart).padding(7.dp).width(22.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (value == "dark") Color(0xFF65D6A6) else c.accent))
    }
}

@Composable
private fun ActivityDetail(store: ChatDeskStore) {
    DsInfoNote("最近活动", "暂无可处理的活动。正式版中，这里会显示你参与的群组、收到的提及或需要确认的邀请。")
    Spacer(Modifier.height(10.dp))
    DsActionRow("calendar", "活动状态", "过去 30 天没有新的活动") { store.showToast("暂无更多活动") }
}

@Composable
private fun NotificationsDetail(store: ChatDeskStore) {
    val s = store.data.settings
    DsCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column {
            DsSwitchRow("消息通知", "接收新消息提醒", s.notificationsMessages, { checked -> store.updateSettings { it.copy(notificationsMessages = checked) } })
            Box(Modifier.fillMaxWidth().height(1.dp).background(dsColors.line))
            DsSwitchRow("显示消息预览", "在通知中显示发送者和内容", s.notificationsPreviews, { checked -> store.updateSettings { it.copy(notificationsPreviews = checked) } })
            Box(Modifier.fillMaxWidth().height(1.dp).background(dsColors.line))
            DsSwitchRow("群组通知", "接收群组中的新消息提醒", s.notificationsGroups, { checked -> store.updateSettings { it.copy(notificationsGroups = checked) } })
        }
    }
    Spacer(Modifier.height(12.dp))
    DsInfoNote("关于通知", "这些开关只会保存在本机；当前版本不会发送推送通知，也不会请求系统通知权限。")
    Spacer(Modifier.height(9.dp))
    DsActionRow("bell", "通知铃声", "由系统通知设置管理") { store.showToast("本应用不发送通知，请在系统设置中管理铃声") }
}

@Composable
private fun StorageDetail(store: ChatDeskStore) {
    val c = dsColors
    val s = store.data.settings
    DsCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CenteredIcon("storage", c.accentSoft, c.accentInk)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("本机数据", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("保存在本机应用存储，不上传", color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.height(15.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.surface2)) {
                Box(Modifier.fillMaxWidth(.12f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.accent))
            }
            Text("${store.data.chats.size} 个会话 · ${store.data.messages.values.sumOf { it.size }} 条文字 · ${store.data.statuses.size} 条近况 · 仅本机", color = c.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
    Spacer(Modifier.height(8.dp))
    DsSwitchRow("自动下载媒体（偏好）", "当前应用不自动下载任何媒体", s.autoDownload, { checked -> store.updateSettings { it.copy(autoDownload = checked) } }, Modifier.padding(horizontal = 4.dp))
    Spacer(Modifier.height(6.dp))
    DsActionRow("refresh", "清除缓存", "没有媒体缓存；如需清除文字请在“聊天 → 清除本机数据”操作", onClick = { store.showToast("没有可清除的媒体缓存") })
    DsInfoNote("隐私与备份", "本机数据不会上传或自动备份到云端。卸载应用或清除应用数据会删除本机内容，请自行保留需要的信息。", Modifier.padding(top = 10.dp))
}

@Composable
private fun SocialDetail(store: ChatDeskStore) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CenteredIcon("link")
        Spacer(Modifier.height(12.dp))
        Text("社交关联", color = dsColors.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("将 ChatDesk 的内容关联到更多顾客渠道", color = dsColors.text2, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, start = 18.dp, end = 18.dp))
        Spacer(Modifier.height(18.dp))
        DsInfoNote("尚未关联", "当前版本没有关联任何外部账号、WhatsApp 服务或社交媒体，也不会读取你的社交资料。")
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
fun FeatureScreen(store: ChatDeskStore, key: String) {
    val c = dsColors
    val meta = FEATURE_META[key] ?: FeatureMeta(key, "info")
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(meta.title, onBack = { store.goBack() })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(top = 6.dp, bottom = 28.dp)
        ) {
            when (key) {
                "catalog" -> CatalogFeature(store)
                "promo" -> PromoFeature(store)
                "quickReplies" -> QuickRepliesFeature(store)
                "greeting" -> MessageFeature(store, greeting = true)
                "away" -> MessageFeature(store, greeting = false)
                "bridgeGuide" -> BridgeGuideFeature(store)
                else -> ActivityDetail(store)
            }
        }
    }
}

@Composable
private fun CatalogFeature(store: ChatDeskStore) {
    DsInfoNote("商品目录", "商品目录用于展示产品与服务。当前版本未连接库存、店铺或 WhatsApp 商品目录，因此这里不会显示虚构商品。")
    Spacer(Modifier.height(15.dp))
    DsEmptyState("catalog", "目录服务尚未接入", "可以在“聊天”里记录本机联系人，在“工具”里保存常用语与推广文案。")
    Spacer(Modifier.height(8.dp))
    DsButton("管理本机常用语", { store.navigate(Screen.Feature("quickReplies")) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "bolt")
}

@Composable
private fun PromoFeature(store: ChatDeskStore) {
    val c = dsColors
    val saved = store.data.settings.promoText
    var text by rememberSaveable { mutableStateOf(saved) }
    DsInfoNote("推广内容", "在这里编写并保存自己的推广文案。文字仅保存在这台设备，不会群发或上传。")
    Spacer(Modifier.height(15.dp))
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1E5F50), Color(0xFF0D3E37)))).padding(17.dp)
    ) {
        Column {
            DsChip("本机推广文案", background = Color.White.copy(alpha = .16f), foreground = Color.White)
            Spacer(Modifier.height(30.dp))
            Text(text.trim().ifEmpty { "还没有推广文案" }, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 28.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
    }
    Spacer(Modifier.height(15.dp))
    DsTextArea(text, { if (it.length <= 1000) text = it }, "写下想推广的文字…", minHeight = 120)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DsButton("保存文案", {
            store.updateSettings { it.copy(promoText = text.trim()) }
            store.showToast("推广文案已保存到本机")
        }, kind = ButtonKind.Primary, icon = "check")
        DsButton("清空", { text = "" }, kind = ButtonKind.Ghost)
    }
    Spacer(Modifier.height(10.dp))
    DsInfoNote("发送说明", "推广文案不会自动发送给任何人。需要分享时，请在会话中复制文字并通过系统分享应用发送。")
}

@Composable
private fun QuickRepliesFeature(store: ChatDeskStore) {
    val c = dsColors
    val replies = store.data.settings.quickReplies
    var newReply by rememberSaveable { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingText by remember { mutableStateOf("") }
    DsInfoNote("常用语", "在会话中点击闪电按钮即可把常用文字填入输入框，随后可作为本机记录保存。所有文字仅保存在本机。")
    Spacer(Modifier.height(12.dp))
    replies.forEachIndexed { index, reply ->
        if (editingIndex == index) {
            DsCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column {
                    DsTextArea(editingText, { editingText = it }, "输入快速回复", minHeight = 72)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DsButton("保存", {
                            val t = editingText.trim()
                            if (t.isNotEmpty()) {
                                store.updateSettings { s -> s.copy(quickReplies = s.quickReplies.mapIndexed { i, old -> if (i == index) t else old }) }
                                editingIndex = null
                                store.showToast("快速回复已更新")
                            }
                        }, kind = ButtonKind.Primary, small = true)
                        DsButton("取消", { editingIndex = null }, kind = ButtonKind.Ghost, small = true)
                    }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                    .background(c.surface).border(1.dp, c.line, RoundedCornerShape(16.dp)).padding(start = 13.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(reply, color = c.text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                DsIconButton("pencil", "编辑快速回复", {
                    editingIndex = index; editingText = reply
                }, size = 36.dp, iconSize = 19.dp, tint = c.text2)
                DsIconButton("close", "删除快速回复", {
                    store.updateSettings { s -> s.copy(quickReplies = s.quickReplies.filterIndexed { i, _ -> i != index }) }
                    store.showToast("已删除快速回复")
                }, size = 36.dp, iconSize = 19.dp, tint = c.text3)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    DsTextArea(newReply, { newReply = it }, "添加一条新的快速回复…", minHeight = 76)
    Spacer(Modifier.height(8.dp))
    DsButton("添加快速回复", {
        val t = newReply.trim()
        if (t.isEmpty()) {
            store.showToast("先写一条快速回复")
        } else if (replies.any { it == t }) {
            store.showToast("这条快速回复已经存在")
        } else {
            store.updateSettings { s -> s.copy(quickReplies = s.quickReplies + t) }
            newReply = ""
            store.showToast("已添加快捷回复")
        }
    }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "plus", enabled = replies.size < 12)
    if (replies.size >= 12) Text("快速回复最多保留 12 条。", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(top = 7.dp))
}

@Composable
private fun MessageFeature(store: ChatDeskStore, greeting: Boolean) {
    val c = dsColors
    val s = store.data.settings
    val enabled = if (greeting) s.greetingEnabled else s.awayEnabled
    var text by rememberSaveable(greeting) { mutableStateOf(if (greeting) s.greetingText else s.awayText) }
    val title = if (greeting) "问候消息" else "离开消息"
    val desc = if (greeting) "保存一条欢迎文案，可在本机会话中手动引用。"
    else "保存一条暂时离开时的说明文案，可手动复制或分享。"
    DsInfoNote(title, desc)
    Spacer(Modifier.height(12.dp))
    DsCard(Modifier.fillMaxWidth()) {
        Column {
            DsSwitchRow("启用$title（本机偏好）", "仅保存本机工作台偏好；不会提交到 WhatsApp，也不会自动发送。", enabled, { checked ->
                if (greeting) store.updateSettings { it.copy(greetingEnabled = checked) }
                else store.updateSettings { it.copy(awayEnabled = checked) }
            })
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Spacer(Modifier.height(12.dp))
            DsTextArea(text, { text = it }, "输入${title}内容", minHeight = 100)
            Spacer(Modifier.height(10.dp))
            DsButton("保存$title", {
                val t = text.trim()
                if (t.isEmpty()) store.showToast("消息内容不能为空") else {
                    if (greeting) store.updateSettings { it.copy(greetingText = t) }
                    else store.updateSettings { it.copy(awayText = t) }
                    store.showToast("$title 已保存")
                }
            }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "check")
        }
    }
    Spacer(Modifier.height(12.dp))
    DsInfoNote("本机说明", "开启或关闭只会修改本机偏好；当前版本不会自动发送或回复。")
}

@Composable
fun AboutScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val repoUrl = "https://github.com/${BuildConfig.OTA_OWNER}/${BuildConfig.OTA_REPO}"
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("关于 ChatDesk", onBack = { store.goBack() })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(top = 8.dp, bottom = 28.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                DsAvatar("biz", icon = "chat", size = 74.dp)
                Spacer(Modifier.height(12.dp))
                Text("ChatDesk", color = c.text, fontSize = 29.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp)
                Text("v${BuildConfig.VERSION_NAME} · build ${BuildConfig.VERSION_CODE}", color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    DsChip("原生 Android", background = c.accentSoft, foreground = c.accentInk)
                    DsChip("本机工作台")
                }
            }
            DsInfoNote("关于 ChatDesk", "ChatDesk 是 Kotlin + Jetpack Compose 原生 Android 工作台。聊天、通话、更新、工具与设置页面完整保留；没有预置联系人、消息、通话或近况。你录入的内容保存在本机；真实 WhatsApp 数据由自有 Rust 协议桥在连接本人账号后读写，未接入云端同步或 AI 后端。")
            Spacer(Modifier.height(12.dp))
                DsInfoNote("原生桥说明", "真实会话由 ChatDesk 自有 Rust 协议桥（基于 whatsapp-rust，自有 JNI 与事件契约）提供；仅在你主动操作下连接本人账号。已支持连接/配对、文本/媒体/位置/联系人名片/投票/引用/星标/清空删除/消失消息/链接预览，群组/联系人资料与标签/头像/在线与输入状态/真实隐私设置，以及 WhatsApp 状态查看/回应/回复/文本发布/媒体下载；具体入口见聊天页“＋”、回形针、会话选项、资料页与工具页。")
            Spacer(Modifier.height(12.dp))
            DsCard(Modifier.fillMaxWidth()) {
                Column {
                    AppInfoRow("shield", "权限", "仅网络与安装更新所需权限")
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                    AppInfoRow("storage", "数据", "全部保存在本机，不会上传")
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                    AppInfoRow("refresh", "在线更新", "从 GitHub Releases 获取已签名 APK")
                }
            }
            Spacer(Modifier.height(14.dp))
            DsButton("检查在线更新", { store.navigate(Screen.Update) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "refresh")
            Spacer(Modifier.height(8.dp))
            DsButton("打开 GitHub 仓库", {
                openExternal(context, repoUrl, store)
            }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "external")
            Spacer(Modifier.height(18.dp))
            DsActionRow("refresh", "清除本机数据", "删除本机联系人、记录、近况和设置", onClick = { store.openDialog(DialogKind.ClearData) })
            Spacer(Modifier.height(10.dp))
            Text(
                "ChatDesk 与 WhatsApp 无隶属或背书关系。本应用是独立的 Android 本机工作台，未连接 WhatsApp 服务。",
                color = c.text3, fontSize = 11.5.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun AppInfoRow(icon: String, title: String, body: String) {
    val c = dsColors
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(27.dp), contentAlignment = Alignment.CenterStart) { AppIcon(icon, size = 22.dp, tint = c.text2) }
        Spacer(Modifier.width(9.dp))
        Text(title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(66.dp))
        Text(body, color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}

fun openExternal(context: Context, url: String, store: ChatDeskStore) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        store.showToast("没有可用的浏览器")
    }
}
