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
                            Text("Ctomall", color = c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text("ChatDesk 本地账户 · @ctomall", color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                    DsIconButton("qr", "二维码", { store.openSheet(SheetKind.Qr) })
                    DsIconButton("plus", "添加账户", { store.showToast("多账户管理在完整版中提供") })
                }
            }
            items(SETTINGS_ITEMS, key = { it.key }) { spec ->
                val subtitle = when (spec.key) {
                    "update" -> if (updateController.hasUpdate) "发现新版本 v${updateController.state.latest?.versionName.orEmpty()}" else "当前 v${BuildConfig.VERSION_NAME} · 从 GitHub Releases 检查"
                    "about" -> "ChatDesk v${BuildConfig.VERSION_NAME} · 本地演示版"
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
        BridgeCard()
        return
    }
    val c = dsColors
    if (BuildConfig.BUILD_TYPE == "release") {
        BridgeCard()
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
                Text("Android · 本机演示 · 当前版本 ${BuildConfig.VERSION_NAME}", color = c.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            DsChip("已关联", background = c.accentSoft, foreground = c.accentInk)
        }
    }
    Spacer(Modifier.height(11.dp))
    DsInfoNote("关于设备关联", "正式版将用公司账号 + 管理员一次性二维码绑定员工设备，绑定时会生成设备密钥。管理员可随时撤销设备并清除本地缓存。本演示中的二维码仅展示占位信息，不代表任何真实登录。")
    Spacer(Modifier.height(14.dp))
    DsButton("关联新设备（演示）", { store.openSheet(SheetKind.Qr) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "qr")
    Spacer(Modifier.height(10.dp))
    DsButton("退出登录", { store.showToast("本地演示账户无需登录") }, Modifier.fillMaxWidth(), kind = ButtonKind.Ghost, icon = "key")
}

@Composable
private fun AccountDetail(store: ChatDeskStore) {
    val c = dsColors
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        DsInfoNote("本地账户", "当前为 ChatDesk 本地演示账户（Ctomall）。不会连接 WhatsApp 账号，也不会上传联系人、消息或设置。")
        Spacer(Modifier.height(12.dp))
        DsSettingsRow("key", "安全通知", "开启后会在新设备登录时提醒", { store.showToast("安全通知设置仅作演示") })
        DsSettingsRow("person", "更改号码", "当前 +86 138 0000 8882", { store.showToast("演示版本不修改真实号码") })
        DsSettingsRow("shield", "两步验证", "使用六位 PIN 保护账户", { store.showToast("演示版本不启用真实验证") })
        Spacer(Modifier.height(6.dp))
        DsInfoNote("隐私提示", "以上操作均为界面演示。正式版应由公司统一身份认证管理员工账户。", Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun PrivacyDetail(store: ChatDeskStore) {
    val s = store.data.settings
    DsCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column {
            DsSwitchRow("已读回执", "开启后，对方可看到你已读取消息", s.readReceipts, { checked -> store.updateSettings { it.copy(readReceipts = checked) } })
            Box(Modifier.fillMaxWidth().height(1.dp).background(dsColors.line))
            DsSwitchRow("在线状态", "允许他人看到你最近在线的时间", s.onlinePresence, { checked -> store.updateSettings { it.copy(onlinePresence = checked) } })
        }
    }
    Spacer(Modifier.height(12.dp))
    DsInfoNote("限时消息与拉黑", "开启已读回执、在线状态等设置只会影响本地演示界面；不会向服务器发送任何数据。")
    Spacer(Modifier.height(6.dp))
    DsActionRow("block", "已拉黑的账户", "0 个 · 在联系人资料页可拉黑/解除") { store.showToast("暂无已拉黑账户") }
    DsActionRow("clock", "限时消息", "默认关闭 · 仅保留当前会话") { store.showToast("限时消息仅作演示") }
}

@Composable
private fun ListsDetail(store: ChatDeskStore) {
    val c = dsColors
    Column(Modifier.fillMaxWidth()) {
        DsInfoNote("管理列表", "列表用于将联系人、群组按业务场景分组，例如「VIP 客户」「待回访」。正式版列表会保存在服务端并在多设备间同步。")
        Spacer(Modifier.height(12.dp))
        listOf(
            "VIP 客户" to "3 位联系人",
            "售后跟进" to "新会话可手动添加",
            "同事" to "仅内部演示"
        ).forEach { (title, sub) ->
            DsSettingsRow("list", title, sub, { store.showToast("列表编辑在完整版中提供") })
        }
        Spacer(Modifier.height(12.dp))
        DsButton("创建新列表", { store.showToast("列表创建在完整版中提供") }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "plus")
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
    DsActionRow("refresh", "重置演示数据", "恢复默认聊天、通话与近况", onClick = { store.openDialog(DialogKind.ClearData) })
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
    DsInfoNote("关于通知", "这些开关会被保存，但当前演示版不会请求系统通知权限，也不会发送真实的推送通知。")
    Spacer(Modifier.height(9.dp))
    DsActionRow("bell", "通知铃声", "默认铃声") { store.showToast("铃声设置仅作演示") }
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
                    Text("本地演示数据", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("全部保存于本机 SharedPreferences，不上传", color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.height(15.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.surface2)) {
                Box(Modifier.fillMaxWidth(.28f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.accent))
            }
            Text("约 0.3 MB / 不占用云端存储", color = c.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
    Spacer(Modifier.height(8.dp))
    DsSwitchRow("自动下载媒体", "Wi-Fi 下自动下载图片和文件（演示）", s.autoDownload, { checked -> store.updateSettings { it.copy(autoDownload = checked) } }, Modifier.padding(horizontal = 4.dp))
    Spacer(Modifier.height(6.dp))
    DsActionRow("refresh", "清除缓存", "不会删除已保存的演示消息", onClick = { store.showToast("本地演示版没有可清除的媒体缓存") })
    DsInfoNote("正式版存储", "正式版会将媒体缓存、消息数据库和 AI 上下文分开管理，并允许管理员设置保留期限与远程擦除。", Modifier.padding(top = 10.dp))
}

@Composable
private fun SocialDetail(store: ChatDeskStore) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CenteredIcon("link")
        Spacer(Modifier.height(12.dp))
        Text("社交关联", color = dsColors.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("将 ChatDesk 的内容关联到更多顾客渠道", color = dsColors.text2, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, start = 18.dp, end = 18.dp))
        Spacer(Modifier.height(18.dp))
        DsInfoNote("尚未关联", "正式版会在管理员批准后接入官方 Cloud API / 企业网站等渠道。当前本地演示没有关联任何外部账号，也不会读取你的社交媒体资料。")
        Spacer(Modifier.height(14.dp))
        DsButton("关联新渠道", { store.showToast("社交关联在正式版中提供") }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "plus")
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
                else -> ActivityDetail(store)
            }
        }
    }
}

@Composable
private fun CatalogFeature(store: ChatDeskStore) {
    val c = dsColors
    DsInfoNote("商品目录", "用目录展示你的产品与服务。这里的数据是本地示例，不连接任何真实店铺或目录。")
    Spacer(Modifier.height(15.dp))
    val items = listOf(
        Triple("Ceramic Pour-over", "¥168", "g1"),
        Triple("Citrus No. 01", "¥238", "g2"),
        Triple("Linen Table Set", "¥129", "g3"),
        Triple("Garden Room Candle", "¥158", "g4")
    )
    items.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (name, price, variant) ->
                Column(
                    Modifier.weight(1f).padding(vertical = 5.dp).clip(RoundedCornerShape(18.dp))
                        .background(c.surface).border(1.dp, c.line, RoundedCornerShape(18.dp))
                        .pressClickable(scaleDown = 0.985f, onClick = { store.showToast("目录详情仅作演示") })
                        .padding(7.dp)
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(13.dp))
                            .background(Brush.linearGradient(photoGradient(variant))),
                        contentAlignment = Alignment.Center
                    ) { AppIcon("catalog", size = 29.dp, tint = Color.White.copy(alpha = .85f)) }
                    Text(name, color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 3.dp, top = 8.dp))
                    Text(price, color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(start = 3.dp, top = 2.dp, bottom = 4.dp))
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(13.dp))
    DsButton("管理目录", { store.showToast("目录管理在正式版中提供") }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "settings")
}

@Composable
private fun PromoFeature(store: ChatDeskStore) {
    val c = dsColors
    DsInfoNote("推广内容", "用有吸引力的推广内容引导顾客了解更多。正式版中，推广消息需遵守 WhatsApp 模板和同意规则，不能绕过官方审核。")
    Spacer(Modifier.height(15.dp))
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1E5F50), Color(0xFF0D3E37)))).padding(17.dp)
    ) {
        Column {
            DsChip("示例推广", background = Color.White.copy(alpha = .16f), foreground = Color.White)
            Spacer(Modifier.height(30.dp))
            Text("把周末留给一杯好咖啡", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 28.sp)
            Text("精选器具与咖啡豆，让慢下来的理由多一点。", color = Color.White.copy(alpha = .78f), fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(24.dp))
            DsButton("查看商品", { store.navigate(Screen.Feature("catalog")) }, kind = ButtonKind.Soft, small = true)
        }
    }
    Spacer(Modifier.height(15.dp))
    DsInfoNote("发送规则", "本地演示不会向任何顾客发送推广。正式版应由有权限的员工逐条确认，并遵守当地法律和 WhatsApp Business 政策。")
}

@Composable
private fun QuickRepliesFeature(store: ChatDeskStore) {
    val c = dsColors
    val replies = store.data.settings.quickReplies
    var newReply by rememberSaveable { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingText by remember { mutableStateOf("") }
    DsInfoNote("快速回复", "在会话中点击闪电按钮即可把常用回复填入输入框。所有文字仅保存在本机。")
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
    val desc = if (greeting) "当新顾客第一次发来消息时，自动发送一条友好的欢迎语。"
    else "在你无法及时回复时告诉对方，并说明什么时候会回来。"
    DsInfoNote(title, desc)
    Spacer(Modifier.height(12.dp))
    DsCard(Modifier.fillMaxWidth()) {
        Column {
            DsSwitchRow("启用$title", desc, enabled, { checked ->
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
    DsInfoNote("本地演示说明", "开启或关闭只会修改本地状态；当前版本不会在真实顾客发来消息时自动发送。")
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
                    DsChip("本地演示版")
                }
            }
            DsInfoNote("关于 ChatDesk", "ChatDesk 是公司内部使用的客服工作台交互基线。这一版按照 v1.0.2 的页面与交互，用 Kotlin + Jetpack Compose 原生重写；当前未接入真实的 WhatsApp、通话或 AI 后端，所有联系人、消息、通话与近况都是本地虚构示例。")
            Spacer(Modifier.height(12.dp))
            DsInfoNote("正式版的合规路线", "正式接入只使用 WhatsApp Business Platform（Cloud API）及公司授权的 AI 服务。不连接个人 WhatsApp 账号，不使用非官方协议桥，不读取员工手机中的个人聊天。")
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
            DsActionRow("refresh", "重置演示数据", "恢复默认的聊天、通话和近况示例", onClick = { store.openDialog(DialogKind.ClearData) })
            Spacer(Modifier.height(10.dp))
            Text(
                "ChatDesk 与 WhatsApp 无隶属或背书关系。本应用是独立的本地交互演示版，不连接 WhatsApp 服务。",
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
